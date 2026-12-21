//! Golden frames from the protocol analysis (reports 03 and 04).

use ferrum_navee::proto::frame::{checksum, read_frame, Assembler, Frame};
use ferrum_navee::session::{compare, Dir, RecordedFrame, Session};

fn rx(cmd: u8, err: u8, data: &[u8]) -> Frame {
    let len = 1 + data.len();
    let mut raw = vec![0x55, 0xAA, 0x00, cmd, len as u8, err];
    raw.extend_from_slice(data);
    let ck = checksum(&raw);
    raw.push(ck);
    raw.push(0xFE);
    raw.push(0xFD);
    Frame::parse(&raw).expect("test frame must parse")
}

#[test]
fn firmware_reply_from_issue_37() {
    // Meter 3023, controller 0013, BMS 3324.
    let f = rx(0x73, 0, b"302300133324");
    assert_eq!(f.cmd, 0x73);
    assert_eq!(f.err, 0);
    let s = Session::from_frames(
        &[RecordedFrame {
            t_ms: 1,
            dir: Dir::Rx,
            frame: f,
        }],
        Default::default(),
        "test",
    );
    assert_eq!(s.firmware.meter.as_deref(), Some("3023"));
    assert_eq!(s.firmware.bldc.as_deref(), Some("0013"));
    assert_eq!(s.firmware.bms.as_deref(), Some("3324"));
    assert!(s.notes.iter().any(|n| n.contains("0.0.1.3")));
}

#[test]
fn gear4_ack_is_not_a_speed_change() {
    // TX 55 AA 00 58 01 04 5C FE FD / RX 55 AA 00 58 01 00 58 FE FD
    let tx = read_frame(0x58);
    assert!(tx.is_err(), "0x58 must never be built by this tool");
    let ack = Frame::parse(&[0x55, 0xAA, 0x00, 0x58, 0x01, 0x00, 0x58, 0xFE, 0xFD]).unwrap();
    assert_eq!(ack.cmd, 0x58);
    assert_eq!(ack.err, 0);
    assert!(ack.data.is_empty());
}

#[test]
fn params_reply_has_drive_mode_4() {
    let mut data = [0u8; 41];
    data[26] = 4;
    data[25] = 0;
    data[19] = 3;
    let f = rx(0x70, 0, &data);
    let s = Session::from_frames(
        &[RecordedFrame {
            t_ms: 1,
            dir: Dir::Rx,
            frame: f,
        }],
        Default::default(),
        "test",
    );
    assert_eq!(s.params.drive_mode, Some(4));
    assert_eq!(s.params.max_speed_param, Some(0));
    assert_eq!(s.params.start_speed, Some(3));
}

#[test]
fn serial_reply_keeps_pid_and_region_only() {
    let f = rx(0x74, 0, b"T2529ABCDE12345\x00");
    let s = Session::from_frames(
        &[RecordedFrame {
            t_ms: 1,
            dir: Dir::Rx,
            frame: f,
        }],
        Default::default(),
        "test",
    );
    assert_eq!(s.scooter.pid.as_deref(), Some("2529"));
    assert_eq!(s.scooter.region.as_deref(), Some("DE"));
    assert_eq!(s.scooter.model_guess.as_deref(), Some("XT5 Max"));
    let sn = s.scooter.serial_masked.clone().unwrap();
    assert!(sn.starts_with("T2529"));
    assert!(!sn.contains("12345"));
    assert!(s.frames[0].redacted);
}

#[test]
fn assembler_joins_split_notifications() {
    let mut data = [0u8; 41];
    data[26] = 3;
    let f = rx(0x70, 0, &data);
    let raw = f.raw;
    let mut a = Assembler::new();
    assert!(a.push(&raw[..5]).is_empty());
    let out = a.push(&raw[5..]);
    assert_eq!(out.len(), 1);
    assert_eq!(out[0].cmd, 0x70);
}

#[test]
fn compare_reports_a_firmware_change() {
    let a = Session::default();
    let mut b = Session::default();
    b.firmware.bldc = Some("0013".to_string());
    let diffs = compare(&a, &b);
    assert!(diffs
        .iter()
        .any(|d| d.field == "Controller" && d.b == "0013"));
}
