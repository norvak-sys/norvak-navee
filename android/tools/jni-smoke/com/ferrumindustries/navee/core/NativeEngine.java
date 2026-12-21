package com.ferrumindustries.navee.core;

/**
 * Host-only JNI harness. It is not part of the APK.
 *
 * It loads the Windows build of the Rust cdylib and calls every native method
 * with the same signature as the Kotlin object. This proves that the symbol
 * names and the JNI argument mapping are correct. The Android .so is checked
 * with llvm-nm and loaded by the app on the device.
 */
public final class NativeEngine {

    private NativeEngine() {}

    public static native String version();

    public static native String readFrame(int cmd);

    public static native String decodeFrame(String hex);

    public static native String session(
            String framesJson,
            String deviceJson,
            String source,
            long durationMs,
            String commErrorsJson,
            boolean demo);

    public static native String demoSession();

    public static native String importJson(String text);

    public static native String compare(String a, String b);

    public static native String summary(String sessionJson);

    public static native String exportFileName(String startedAt);

    public static native String maskName(String name);

    public static native String hashAddress(String address);

    public static native long assemblerNew();

    public static native String assemblerPush(long handle, byte[] chunk);

    public static native boolean assemblerFree(long handle);

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void contains(String text, String part, String what) {
        check(text != null && text.contains(part), what + ": " + text);
    }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("usage: NativeEngine <path-to-ferrum_navee.dll>");
            System.exit(2);
        }
        System.load(args[0]);

        String v = version();
        contains(v, "\"schema\":\"ferrum-navee/1\"", "version schema");
        contains(v, "\"ok\":true", "version ok");

        contains(readFrame(0x70), "\"hex\":\"55aa00706ffefd\"", "0x70 request");
        contains(readFrame(0x74), "\"ok\":true", "0x74 allowed");
        contains(readFrame(0x58), "\"ok\":false", "0x58 refused");
        contains(readFrame(0x6E), "not a read command", "0x6E refused");
        contains(readFrame(0x170), "outside 0..255", "wrapped int refused");
        contains(readFrame(-1), "outside 0..255", "negative int refused");

        String firmware = decodeFrame("55aa00730d00333032333030313333333234d7fefd");
        contains(firmware, "\"ok\":true", "firmware decode");
        contains(firmware, "\"meter\":\"3023\"", "meter");
        contains(firmware, "\"bldc\":\"0013\"", "controller");
        contains(firmware, "\"bms\":\"3324\"", "bms");

        contains(decodeFrame("55aa00730d0033303233fefd"), "\"ok\":false", "bad checksum refused");

        // Session files are pretty-printed, so match without exact spacing.
        String demo = demoSession();
        contains(demo, "ferrum-navee/1", "demo schema");
        check(demo.contains("\"demo\": true") || demo.contains("\"demo\":true"), "demo flag: " + demo);
        contains(demo, "SIMULIERT", "demo note");

        contains(importJson(demo), "ferrum-navee/1", "import");
        contains(importJson("{\"hello\":\"world\"}"), "\"ok\":false", "foreign import refused");
        contains(compare(demo, demo), "\"diffs\":[]", "compare identical");
        contains(summary(demo), "\"ok\":true", "summary");

        check(exportFileName("2026-12-13T22:17:00Z")
                .equals("FERRUM_NAVEE_DIAGNOSTICS_2026-12-13_221700.json"), "export name");

        String masked = maskName("NAVEE 1234");
        check(!masked.contains("1234") && masked.contains("\u2022"), "name mask: " + masked);

        String hash = hashAddress("AA:BB:CC:DD:EE:FF");
        check(hash.length() == 64 && hash.matches("[0-9a-f]+"), "address hash: " + hash);

        String empty = session("[]", "{}", "demo", 0, "[]", true);
        contains(empty, "ferrum-navee/1", "session schema");
        check(empty.contains("\"demo\": true") || empty.contains("\"demo\":true"), "session demo");

        long handle = assemblerNew();
        check(handle != 0, "assembler handle");
        byte[] frame = new byte[] {
                0x55, (byte) 0xAA, 0x00, 0x73, 0x0D, 0x00,
                0x33, 0x30, 0x32, 0x33, 0x30, 0x30, 0x31, 0x33, 0x33, 0x33, 0x32, 0x34,
                (byte) 0xD7, (byte) 0xFE, (byte) 0xFD
        };
        contains(assemblerPush(handle, frame), "\"frames\":[{", "assembler frame");
        check(assemblerFree(handle), "assembler free");
        check(!assemblerFree(handle), "double free refused");

        System.out.println("JNI SMOKE OK");
    }
}
