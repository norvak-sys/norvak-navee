//! Prints the demo session that the Android app builds.
//!
//! Use it to test the Windows import path:
//!   cargo run --example android_demo > demo.json
//!   cargo run -- import demo.json

fn main() {
    println!("{}", ferrum_navee::bridge::demo_session_json());
}
