//! Live BLE transport. Read-only: it sends only the four read frames.
//!
//! The GATT write below is necessary to send a read request. The bytes come
//! from `read_frame`, which accepts only 0x70, 0x72, 0x73 and 0x74. There is
//! no other write path.

use std::future::Future;
use std::time::Duration;

use anyhow::{anyhow, Context, Result};
use btleplug::api::{Central, Manager as _, Peripheral as _, ScanFilter, WriteType};
use btleplug::platform::{Adapter, Manager, Peripheral};
use futures::StreamExt;
use tokio::sync::mpsc;
use tokio::time::{timeout, Instant};

use crate::model::DeviceInfo;
use crate::proto::frame::{read_frame, Assembler, Frame};
use crate::report::{hash_address, mask_name};
use crate::session::{Dir, RecordedFrame, Session};

const SERVICE: &str = "0000d0ff-3c17-d293-8e48-14fe2e4da212";
const WRITE: &str = "0000b002-0000-1000-8000-00805f9b34fb";
const NOTIFY: &str = "0000b003-0000-1000-8000-00805f9b34fb";

pub struct ScanRow {
    pub name: String,
    pub address: String,
    pub rssi: Option<i16>,
}

async fn first_adapter() -> Result<Adapter> {
    let manager = Manager::new().await.context("Bluetooth manager failed")?;
    let mut adapters = manager.adapters().await.context("cannot list adapters")?;
    if adapters.is_empty() {
        return Err(anyhow!("no Bluetooth adapter found"));
    }
    Ok(adapters.remove(0))
}

async fn with_timeout<T, E: std::fmt::Display>(
    dur: Duration,
    what: &str,
    fut: impl Future<Output = std::result::Result<T, E>>,
) -> Result<T> {
    match timeout(dur, fut).await {
        Ok(Ok(value)) => Ok(value),
        Ok(Err(e)) => Err(anyhow!("{what}: {e}")),
        Err(_) => Err(anyhow!("{what} timed out")),
    }
}

pub async fn scan(seconds: u64) -> Result<Vec<ScanRow>> {
    let central = first_adapter().await?;
    central.start_scan(ScanFilter::default()).await?;
    tokio::time::sleep(Duration::from_secs(seconds)).await;
    let mut rows = Vec::new();
    for p in central.peripherals().await? {
        if let Ok(Some(props)) = p.properties().await {
            let name = props.local_name.unwrap_or_default();
            if name.to_uppercase().starts_with("NAVEE") {
                rows.push(ScanRow {
                    name,
                    address: props.address.to_string(),
                    rssi: props.rssi,
                });
            }
        }
    }
    central.stop_scan().await.ok();
    rows.sort_by_key(|a| std::cmp::Reverse(a.rssi.unwrap_or(-999)));
    Ok(rows)
}

pub async fn read(
    name_filter: Option<String>,
    scan_secs: u64,
    listen_secs: u64,
) -> Result<Session> {
    let central = first_adapter().await?;
    central.start_scan(ScanFilter::default()).await?;
    tokio::time::sleep(Duration::from_secs(scan_secs)).await;

    let mut candidates = Vec::new();
    for p in central.peripherals().await? {
        if let Ok(Some(props)) = p.properties().await {
            let name = props.local_name.clone().unwrap_or_default();
            if !name.to_uppercase().starts_with("NAVEE") {
                continue;
            }
            if let Some(filter) = &name_filter {
                if !name.contains(filter) {
                    continue;
                }
            }
            candidates.push((p, name, props.address.to_string(), props.rssi));
        }
    }
    central.stop_scan().await.ok();

    // Strongest signal first. With two scooters in range, use --name.
    candidates.sort_by_key(|c| std::cmp::Reverse(c.3.unwrap_or(-999)));
    let (peripheral, name, address, rssi) = candidates.into_iter().next().ok_or_else(|| {
        anyhow!("no NAVEE scooter found - switch it on and disconnect any phone app")
    })?;

    if let Err(e) = with_timeout(Duration::from_secs(20), "connect", peripheral.connect()).await {
        // A timed-out connect can leave a half-open attempt behind.
        peripheral.disconnect().await.ok();
        return Err(e).context("cannot connect to the scooter");
    }

    let frames = match read_frames(&peripheral, listen_secs).await {
        Ok(frames) => frames,
        Err(e) => {
            // Never leave a half-open connection behind.
            peripheral.disconnect().await.ok();
            return Err(e);
        }
    };
    peripheral.disconnect().await.ok();

    let device = DeviceInfo {
        name: Some(mask_name(&name)),
        address_hash: Some(hash_address(&address)),
        rssi,
    };
    Ok(Session::from_frames(&frames, device, "live"))
}

async fn read_frames(peripheral: &Peripheral, listen_secs: u64) -> Result<Vec<RecordedFrame>> {
    with_timeout(
        Duration::from_secs(10),
        "service discovery",
        peripheral.discover_services(),
    )
    .await?;

    if !peripheral
        .services()
        .iter()
        .any(|s| s.uuid.to_string() == SERVICE)
    {
        eprintln!("warning: service d0ff is not advertised; trying the characteristics anyway");
    }

    let chars = peripheral.characteristics();
    let write_ch = chars
        .iter()
        .find(|c| c.uuid.to_string() == WRITE)
        .cloned()
        .context("write characteristic b002 not found")?;
    let notify_ch = chars
        .iter()
        .find(|c| c.uuid.to_string() == NOTIFY)
        .cloned()
        .context("notify characteristic b003 not found")?;

    with_timeout(
        Duration::from_secs(5),
        "subscribe b003",
        peripheral.subscribe(&notify_ch),
    )
    .await?;
    let mut stream = with_timeout(
        Duration::from_secs(5),
        "notification stream",
        peripheral.notifications(),
    )
    .await?;

    let (tx, mut rx) = mpsc::unbounded_channel::<Vec<u8>>();
    tokio::spawn(async move {
        while let Some(n) = stream.next().await {
            if n.uuid.to_string() == NOTIFY {
                let _ = tx.send(n.value);
            }
        }
    });

    let start = Instant::now();
    let mut asm = Assembler::new();
    let mut recorded: Vec<RecordedFrame> = Vec::new();

    for cmd in [0x74u8, 0x73, 0x70, 0x72] {
        let frame = read_frame(cmd).map_err(|e| anyhow!("cannot build 0x{cmd:02x}: {e}"))?;
        // This GATT write carries a read request, not a vehicle command.
        with_timeout(
            Duration::from_secs(5),
            &format!("write 0x{cmd:02x}"),
            peripheral.write(&write_ch, &frame, WriteType::WithoutResponse),
        )
        .await?;
        recorded.push(RecordedFrame {
            t_ms: start.elapsed().as_millis() as u64,
            dir: Dir::Tx,
            frame: Frame::tx(cmd, frame),
        });
        let before = recorded.len();
        drain(
            &mut rx,
            &mut asm,
            &mut recorded,
            start,
            Duration::from_millis(1500),
        )
        .await;
        if !recorded[before..].iter().any(|r| r.frame.cmd == cmd) {
            eprintln!("warning: no reply to 0x{cmd:02x}");
        }
    }

    drain(
        &mut rx,
        &mut asm,
        &mut recorded,
        start,
        Duration::from_secs(listen_secs),
    )
    .await;
    Ok(recorded)
}

async fn drain(
    rx: &mut mpsc::UnboundedReceiver<Vec<u8>>,
    asm: &mut Assembler,
    rec: &mut Vec<RecordedFrame>,
    start: Instant,
    dur: Duration,
) {
    let end = Instant::now() + dur;
    loop {
        let now = Instant::now();
        if now >= end {
            break;
        }
        match timeout(end - now, rx.recv()).await {
            Ok(Some(chunk)) => {
                for f in asm.push(&chunk) {
                    rec.push(RecordedFrame {
                        t_ms: start.elapsed().as_millis() as u64,
                        dir: Dir::Rx,
                        frame: f,
                    });
                }
            }
            Ok(None) => break,
            Err(_) => break,
        }
    }
}
