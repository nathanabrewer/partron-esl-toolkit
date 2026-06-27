# Barcode scanning — capture pipeline

How a scanned code gets *into* your app, reliably, across many scanner types. The reusable
spine is **transport → classify → dispatch**: get the bytes in, decide what kind of code it
is ([barcode-formats.md](barcode-formats.md)), then route it to the right handler.

## Capture transports

A scanned code can arrive over several independent transports — funnel them all into one
app-wide bus so downstream code never cares which engine fired.

### A. Keyboard-wedge / HID (the universal primary)

A USB or Bluetooth scanner enumerates as a plain HID **keyboard** and injects the code as
keystrokes, usually terminated by Enter. There is **no "I am a scanner" bit** (observed
devices report junk VIDs like `0xffff`), so you can't identify it by VID/PID. Override
`dispatchKeyEvent` in your Activity so you see every key **before focus routing** — this
fixes the classic bug where scans get swallowed by whatever text field has focus.

Two discriminators decide whether a key burst is a scan:

1. **Input source** — the on-screen soft keyboard is a virtual device (`deviceId == -1`)
   and is never a scan; a physical alphabetic keyboard (`deviceId >= 0`,
   `KEYBOARD_TYPE_ALPHABETIC`) is a scanner candidate. This lets a cashier type on the
   soft keyboard *and* fire the scanner simultaneously without cross-contamination.
2. **Cadence** — a wedge fires `< 5 ms`/char; a human is `> 80–100 ms` even when fast.
   Buffer chars, count "machine-fast" gaps (`<= ~50 ms`), and on a terminator (Enter) OR a
   quiet-gap timeout (~300 ms) emit only if it was a genuine burst (`len >= 3` AND `>= 2`
   fast gaps). **Consume** the keys on a real scan; pass Enter through otherwise so manual
   form submit still works.

> The quiet-flush timeout **must exceed the scanner's first-char USB warm-up latency**
> (~150–200 ms) or the leading digit gets flushed and dropped.

Snippets: [`WedgeScanCapture.kt`](../snippets/kotlin/WedgeScanCapture.kt) (Activity hook)
and [`WedgeBurstDetector.kt`](../snippets/kotlin/WedgeBurstDetector.kt) (standalone,
unit-testable heuristic with trailing-Enter swallow).

### B. USB serial (CDC-ACM), decode client-side

A serial scanner delivers raw byte chunks over generic USB-serial. Buffer until a CR/LF
terminator (the default suffix), with a safety cap (e.g. 8 KB) so an unterminated stream
can't grow unbounded. Transport gotchas worth keeping:

- **Assert DTR/RTS for CDC scanners** (they gate TX until asserted) but **not** for some
  bridge chips where DTR is a reset line (causes a re-enumeration loop).
- Use a **per-device PendingIntent request code** for the USB-permission dialog, or two
  peripherals requesting permission at once mis-route each other's grant.

Snippets: [`UsbSerialTransport.kt`](../snippets/kotlin/UsbSerialTransport.kt) (prober +
permission + read thread) and [`SerialScannerDecoder.kt`](../snippets/kotlin/SerialScannerDecoder.kt)
(CR/LF framing + AAMVA driver-license PDF417 handling).

### C. Vendor broadcast / Intent mode (rugged PDAs — prefer this when available)

Rugged Android PDAs expose their barcode engine through **OEM broadcast Intents**, each
vendor with a different action/extra contract. Broadcast decodes are **focus-independent**
— they reach the app no matter which field has focus, removing a whole class of bugs.

The pattern that scales to many devices from one APK:

- **Detect the platform by installed package**, then no-op on everything else. Examples:
  CipherLab (`com.cipherlab.barcodebaseapi`, `PASS_DATA_2_APP` / `Decoder_Data`),
  Chainway/"PANLING" (`com.barcode.scanner`, broadcast `OutputMode=2`), BLD/"rugline"
  (`com.bld.server.scan`, `OutputMode=0`).
- **Re-apply the broadcast config on `onResume`** — the scan service is often not ready at
  process start; config calls must be idempotent.
- **Trim the OEM end-mark** (newline/tab) and provide a "first non-blank String extra"
  fallback for units whose data-key was customized away from the default.

Snippets: [`RuggedScannerReceivers.kt`](../snippets/kotlin/RuggedScannerReceivers.kt),
[`RuggedScannerConfig.kt`](../snippets/kotlin/RuggedScannerConfig.kt).

### D. Camera (ML Kit) fallback

CameraX + ML Kit for devices with no laser/imager. The decoder returns a `symbology` field
directly, so no client classification is needed there. See
[`CameraScanFormat.kt`](../snippets/kotlin/CameraScanFormat.kt).

## Dispatch — one bus, LIFO intercept

All transports feed one singleton bus. Screens/modals `register` a handler on mount and
`cancel` on dispose; **only the top-most handler** receives a scan (LIFO), so an open modal
intercepts scans without the screen beneath also reacting. Enable native capture only while
≥1 handler is registered. See [`ScannerBus.kt`](../snippets/kotlin/ScannerBus.kt) (Kotlin)
and [`scan-dispatch.js`](../snippets/node/scan-dispatch.js) (the bus + a namespaced-command
router, JS).

## Gotchas worth a cheatsheet

- **Scanners double-fire** a decode (~2× within ~100 ms) → debounce/dedup
  (`if (code == last && now - lastAt < DEDUPE_MS) return`) or you double-count.
- On a camera-imager unit with **no laser**, leaving the UART-laser function enabled can
  make the OEM scan service SIGSEGV after the first shot — disable it to force the camera engine.
- If a launcher cleared the hardware trigger mapping, the trigger arrives as a plain keycode
  (F2/F3/BREAK) — intercept it in `dispatchKeyEvent` and soft-trigger via the OEM START broadcast.
- `JSONObject.optString` returns the literal `"null"` for a JSON-null field → scrub before
  using a value as a key.
- Compare UPCs **ignoring leading zeros** — the catalog may store the zero-pad, the scan may not.
