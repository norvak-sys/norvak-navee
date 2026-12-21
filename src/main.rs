//! Ferrum NAVEE Diagnostics - command line entry point.

use std::path::PathBuf;

use anyhow::{anyhow, Result};
use clap::{Parser, Subcommand};

use ferrum_navee::proto::decode::{
    decode_battery, decode_firmware, decode_live, decode_params, decode_serial,
};
use ferrum_navee::proto::frame::{from_hex, to_hex, Frame};
use ferrum_navee::{ble, report, session};

#[derive(Parser)]
#[command(
    name = "ferrum-navee",
    version,
    about = "Read-only NAVEE BLE diagnostics (no writing, no flashing)"
)]
struct Cli {
    #[command(subcommand)]
    command: Command,
}

#[derive(Subcommand)]
enum Command {
    /// List NAVEE scooters in range.
    Scan {
        #[arg(long, default_value_t = 8)]
        seconds: u64,
    },
    /// Read firmware, serial, parameters and battery, then save a session.
    Read {
        /// Only connect to a name that contains this text.
        #[arg(long)]
        name: Option<String>,
        #[arg(long, default_value_t = 8)]
        scan: u64,
        /// Seconds to listen for live reports after the reads.
        #[arg(long, default_value_t = 8)]
        listen: u64,
        #[arg(long, default_value = "session.json")]
        out: PathBuf,
    },
    /// Build a session from a saved JSON or a text file with hex frames.
    Replay {
        file: PathBuf,
        #[arg(long, default_value = "session.json")]
        out: PathBuf,
    },
    /// Compare two session files.
    Compare { a: PathBuf, b: PathBuf },
    /// Decode one hex frame.
    Decode { hex: String },
    /// Validate a session file, for example one exported by the Android app.
    Import {
        file: PathBuf,
        /// Write the normalised session to this file.
        #[arg(long)]
        out: Option<PathBuf>,
    },
}

#[tokio::main]
async fn main() -> Result<()> {
    match Cli::parse().command {
        Command::Scan { seconds } => {
            let rows = ble::live::scan(seconds).await?;
            if rows.is_empty() {
                println!("Kein NAVEE-Roller gefunden.");
                return Ok(());
            }
            for r in rows {
                println!(
                    "{:<28}  {:<17}  {} dBm",
                    r.name,
                    report::mask_address(&r.address),
                    r.rssi
                        .map(|v| v.to_string())
                        .unwrap_or_else(|| "-".to_string())
                );
            }
        }
        Command::Read {
            name,
            scan,
            listen,
            out,
        } => {
            let s = ble::live::read(name, scan, listen).await?;
            println!("{}", report::summary(&s));
            s.save(&out)?;
            println!("Gespeichert: {}", out.display());
        }
        Command::Replay { file, out } => {
            let frames = ble::replay::load(&file)?;
            if frames.is_empty() {
                return Err(anyhow!("no frames found in {}", file.display()));
            }
            let device = session::Session::load(&file)
                .map(|s| s.device)
                .unwrap_or_default();
            let s = session::Session::from_frames(&frames, device, "replay");
            println!("{}", report::summary(&s));
            s.save(&out)?;
            println!("Gespeichert: {}", out.display());
        }
        Command::Compare { a, b } => {
            let sa = session::Session::load(&a)?;
            let sb = session::Session::load(&b)?;
            println!("{}", report::compare_table(&session::compare(&sa, &sb)));
        }
        Command::Import { file, out } => {
            let s = session::Session::load(&file)?;
            println!("{}", report::summary(&s));
            println!(
                "Sitzung gueltig: Schema {}, Quelle {}, Rahmen {}",
                s.schema,
                s.source,
                s.frames.len()
            );
            if let Some(path) = out {
                s.save(&path)?;
                println!("Gespeichert: {}", path.display());
            }
        }
        Command::Decode { hex } => {
            let bytes = from_hex(&hex).ok_or_else(|| anyhow!("kein gueltiges Hex"))?;
            if bytes.len() == 7 && bytes[0] == 0x55 && bytes[1] == 0xAA {
                println!("Leserahmen cmd=0x{:02x}  {}", bytes[3], to_hex(&bytes));
                return Ok(());
            }
            let f = Frame::parse(&bytes)?;
            println!("cmd=0x{:02x} err={} data={}", f.cmd, f.err, to_hex(&f.data));
            match f.cmd {
                0x73 => println!(
                    "{}",
                    serde_json::to_string_pretty(&decode_firmware(&f.data))?
                ),
                0x74 => println!("{}", serde_json::to_string_pretty(&decode_serial(&f.data))?),
                0x70 => println!("{}", serde_json::to_string_pretty(&decode_params(&f.data))?),
                0x72 => println!(
                    "{}",
                    serde_json::to_string_pretty(&decode_battery(&f.data))?
                ),
                0x90..=0x92 => {
                    println!(
                        "{}",
                        serde_json::to_string_pretty(&decode_live(f.cmd, &f.data))?
                    )
                }
                _ => {}
            }
        }
    }
    Ok(())
}
