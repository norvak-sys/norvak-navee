//! Thin JNI adapter for `com.ferrumindustries.navee.core.NativeEngine`.
//!
//! The Kotlin object declares these methods:
//!
//! ```text
//! version(): String
//! readFrame(cmd: Int): String
//! decodeFrame(hex: String): String
//! session(framesJson: String, deviceJson: String, source: String,
//!         durationMs: Long, commErrorsJson: String, demo: Boolean): String
//! demoSession(): String
//! importJson(text: String): String
//! compare(a: String, b: String): String
//! summary(sessionJson: String): String
//! exportFileName(startedAt: String): String
//! maskName(name: String): String
//! hashAddress(address: String): String
//! assemblerNew(): Long
//! assemblerPush(handle: Long, chunk: ByteArray): String
//! assemblerFree(handle: Long): Boolean
//! ```
//!
//! Every function returns JSON. A panic is caught and becomes a JSON error;
//! a panic must never cross the FFI boundary.

use jni::objects::{JByteArray, JObject, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

use crate::bridge;

fn err(message: &str) -> String {
    serde_json::json!({ "ok": false, "error": message }).to_string()
}

fn out(env: &mut JNIEnv<'_>, text: String) -> jstring {
    match env.new_string(text) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn string_arg(env: &mut JNIEnv<'_>, value: &JString<'_>) -> Result<String, String> {
    env.get_string(value)
        .map(String::from)
        .map_err(|_| "cannot read a Java string argument".to_string())
}

/// Run a pure bridge function. A panic becomes a JSON error.
fn safe<F: FnOnce() -> String + std::panic::UnwindSafe>(f: F) -> String {
    std::panic::catch_unwind(f).unwrap_or_else(|_| err("internal panic in the native engine"))
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_version(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jstring {
    out(&mut env, safe(bridge::version_info))
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_readFrame(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    cmd: jint,
) -> jstring {
    // A Java int is 32 bit. Reject values that would wrap into the allowlist.
    let value = if (0..=255).contains(&cmd) {
        safe(move || bridge::read_frame_json(cmd as u8))
    } else {
        err("command is outside 0..255")
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_decodeFrame(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    hex: JString<'_>,
) -> jstring {
    let value = match string_arg(&mut env, &hex) {
        Ok(hex) => safe(move || bridge::decode_frame_json(&hex)),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_session(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    frames: JString<'_>,
    device: JString<'_>,
    source: JString<'_>,
    duration_ms: jlong,
    comm_errors: JString<'_>,
    demo: jboolean,
) -> jstring {
    let args = (|| {
        Ok::<_, String>((
            string_arg(&mut env, &frames)?,
            string_arg(&mut env, &device)?,
            string_arg(&mut env, &source)?,
            string_arg(&mut env, &comm_errors)?,
        ))
    })();
    let value = match args {
        Ok((frames, device, source, comm_errors)) => safe(move || {
            bridge::session_json(
                &frames,
                &device,
                &source,
                duration_ms,
                &comm_errors,
                demo != JNI_FALSE,
            )
        }),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_demoSession(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jstring {
    out(&mut env, safe(bridge::demo_session_json))
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_importJson(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    text: JString<'_>,
) -> jstring {
    let value = match string_arg(&mut env, &text) {
        Ok(text) => safe(move || bridge::import_json(&text)),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_compare(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    a: JString<'_>,
    b: JString<'_>,
) -> jstring {
    let args = (|| Ok::<_, String>((string_arg(&mut env, &a)?, string_arg(&mut env, &b)?)))();
    let value = match args {
        Ok((a, b)) => safe(move || bridge::compare_json(&a, &b)),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_summary(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    text: JString<'_>,
) -> jstring {
    let value = match string_arg(&mut env, &text) {
        Ok(text) => safe(move || bridge::summary_json(&text)),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_exportFileName(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    started_at: JString<'_>,
) -> jstring {
    let value = match string_arg(&mut env, &started_at) {
        Ok(started_at) => safe(move || bridge::export_file_name(&started_at)),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_maskName(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    name: JString<'_>,
) -> jstring {
    let value = match string_arg(&mut env, &name) {
        Ok(name) => bridge::mask_name(&name),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_hashAddress(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    address: JString<'_>,
) -> jstring {
    let value = match string_arg(&mut env, &address) {
        Ok(address) => bridge::hash_address(&address),
        Err(e) => err(&e),
    };
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_assemblerNew(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
) -> jlong {
    match std::panic::catch_unwind(bridge::assembler_new) {
        Ok(handle) => handle as jlong,
        Err(_) => 0,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_assemblerPush(
    mut env: JNIEnv<'_>,
    _this: JObject<'_>,
    handle: jlong,
    chunk: JByteArray<'_>,
) -> jstring {
    let bytes = match env.convert_byte_array(&chunk) {
        Ok(b) => b,
        Err(_) => return out(&mut env, err("cannot read the byte array")),
    };
    let value = safe(move || bridge::assembler_push(handle as u64, &bytes));
    out(&mut env, value)
}

#[no_mangle]
pub extern "system" fn Java_com_ferrumindustries_navee_core_NativeEngine_assemblerFree(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
    handle: jlong,
) -> jboolean {
    match std::panic::catch_unwind(|| bridge::assembler_free(handle as u64)) {
        Ok(true) => JNI_TRUE,
        _ => JNI_FALSE,
    }
}
