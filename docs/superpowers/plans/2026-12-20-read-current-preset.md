# Read Current Preset Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** When a Boss GT-1B is plugged in, show its current preset number and name on a Material 3 screen, updating live when the preset changes on the board.

**Architecture:** A pure-Kotlin protocol layer (Roland SysEx RQ1/DT1, checksum, USB-MIDI packet framing, patch number/name decoding) is driven by a `Gt1bSession` over a `MidiTransport` interface. An Android `UsbBulkMidiTransport` implements the interface on the existing bulk endpoints. `UsbDeviceViewModel` owns transport + session and exposes a `DeviceUiState`; `HomeRoute` renders it.

**Tech Stack:** Kotlin 2.4, Jetpack Compose + Material 3, Navigation 3, Metro DI (metrox-viewmodel), kotlinx-coroutines, Timber, JUnit 4, kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-20-read-current-preset-design.md`

**Execution:** native — the user chose it (2026-12-20). Use superpowers:executing-plans in a single session, then one fresh whole-branch review. Do not switch to subagent-driven.

**Estimated effort:** about 1 hour, up to about 90 minutes, plus the final review.

## Global Constraints

- Work only on branch `feat/read-current-preset`; never on `main`.
- TDD: every protocol/session behaviour gets a failing test first; run it red, then green.
- Kotlin only, no NDK/C. Keep minSdk 34, existing Metro/NavScope patterns.
- `gt1b/protocol/` and `gt1b/Gt1bSession.kt` must not import `android.*`.
- The app sends only RQ1 requests and the editor-mode on/off DT1. Never write to patch memory.
- Device ID `0x00`, model ID `00 00 00 3E`, cable number 0 in USB-MIDI packets.
- Every USB bulk write/read is logged as hex via `Timber.d` (debug only; release tree already drops DEBUG).
- Never mention other projects on this machine in any file, doc, or commit.
- Commits: Conventional Commits subject line only + attribution trailer. No git identity is configured in the container, so commit with:
  `git -c user.name=prefectAtEarth -c user.email=prefect@earth commit -m "<type>: <summary>" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>"`
- Test command: `./gradlew testDebugUnitTest --console=plain` (compile check: `./gradlew assembleDebug --console=plain`).
- Base package `io.github.prefectatearth.midiconnection` (abbreviated `…` below). Sources under `app/src/main/java/…`, tests under `app/src/test/java/…`.

## Review Focus

1. A SysEx message split mid-packet across two bulk reads must be reassembled, not dropped (test in Task 3).
2. Non-SysEx traffic from the board (e.g. Program Change, CIN `0xC`), zero padding, wrong model ID or bad checksum must be ignored, not crash or corrupt the preset (tests in Tasks 2, 3, 5).
3. Patch names with non-printable/zero bytes must show as clean text (test in Task 4).
4. Board never answers → error state with working Retry, not an endless spinner (test in Task 5).
5. Unplugging during a read or while the reader loop runs must not crash; UI returns to "Connect your GT-1B" (manual check in Task 7; reader loop exits on close).

---

### Task 1: Test setup, AGENTS.md, Roland checksum

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts` (already contains the user's uncommitted `testOptions` line and `UsbDeviceViewModel.kt` has the user's uncommitted lazy `usbManager` init — both are kept and committed in this task per the spec)
- Create: `AGENTS.md`
- Create: `app/src/main/java/…/gt1b/protocol/RolandChecksum.kt`
- Test: `app/src/test/java/…/gt1b/protocol/RolandChecksumTest.kt`

**Interfaces:**
- Produces: `object RolandChecksum { fun of(bytes: ByteArray): Byte }` — `(128 - (sum % 128)) & 0x7F` over the given bytes (address + data/size only).

- [ ] **Step 1:** Add `kotlinxCoroutines = "1.9.0"` and library `kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "kotlinxCoroutines" }` to the catalog; `testImplementation(libs.kotlinx.coroutines.test)` in the app.
- [ ] **Step 2:** Write `AGENTS.md`: purpose (Android companion for Boss GT-1B, inspired by FxFloorBoard); layout (`di/`, `navscopes/`, `routes/`, `ui/`, `gt1b/protocol/`, `usb/`); build/test commands above; rules (never work on `main`; TDD red→green; Conventional Commits; protocol code stays Android-free; never mention other projects on this machine); a "GT-1B protocol facts" table with a "verified on device" column (all `no` for now): SysEx frame, checksum, patch number `00 01 00 00` (2 bytes), temp name `60 00 00 00` (16 bytes), editor mode `7F 00 00 01`, USB-MIDI 4-byte packets.
- [ ] **Step 3: Failing test** `RolandChecksumTest`:
  - `editorModeOn`: `of(byteArrayOf(0x7F,0,0,0x01,0x01))` == `0x7F`
  - `patchChangeU99`: `of(byteArrayOf(0,1,0,0,0,0x62))` == `0x1D`
  - `requestPatchName`: `of(byteArrayOf(0x60,0,0,0,0,0,0,0x10))` == `0x10`
  - `sumMultipleOf128`: `of(byteArrayOf(0x40,0x40))` == `0x00`
- [ ] **Step 4:** Run `./gradlew testDebugUnitTest --console=plain` → FAIL (unresolved `RolandChecksum`).
- [ ] **Step 5:** Implement `RolandChecksum.of`.
- [ ] **Step 6:** Run tests → PASS.
- [ ] **Step 7:** Commit `feat: add roland checksum, agents guide and coroutine test setup` (add `AGENTS.md`, catalog, `app/build.gradle.kts`, `UsbDeviceViewModel.kt`, new files).

### Task 2: GT-1B SysEx messages

**Files:**
- Create: `app/src/main/java/…/gt1b/protocol/Gt1bAddresses.kt`, `…/gt1b/protocol/Gt1bSysEx.kt`
- Test: `app/src/test/java/…/gt1b/protocol/Gt1bSysExTest.kt`

**Interfaces:**
- Consumes: `RolandChecksum.of`.
- Produces:
  - `object Gt1bAddresses { const val PATCH_NUMBER = 0x00010000; const val PATCH_NUMBER_SIZE = 2; const val TEMP_PATCH_NAME = 0x60000000; const val PATCH_NAME_LENGTH = 16; const val EDITOR_MODE = 0x7F000001 }` — address Ints are the 4 raw address bytes big-endian.
  - `class Dt1(val address: Int, val data: ByteArray)` (implement `equals`/`hashCode` with `contentEquals`).
  - `object Gt1bSysEx { fun rq1(address: Int, size: Int): ByteArray; fun dt1(address: Int, data: ByteArray): ByteArray; fun editorMode(on: Boolean): ByteArray; fun parseDt1(message: ByteArray): Dt1? }`
  - Size in RQ1 is encoded as four 7-bit bytes (big-endian base 128).
  - `parseDt1` returns null unless: starts `F0 41 00 00 00 00 3E 12`, ends `F7`, has ≥1 data byte, checksum matches.

- [ ] **Step 1: Failing tests** in `Gt1bSysExTest` (hex helper `fun hex(s: String): ByteArray` in the test file):
  - `editorModeOn`: `editorMode(true)` contentEquals `hex("F0 41 00 00 00 00 3E 12 7F 00 00 01 01 7F F7")`
  - `editorModeOff`: `editorMode(false)` contentEquals `hex("F0 41 00 00 00 00 3E 12 7F 00 00 01 00 00 F7")`
  - `requestPatchNumber`: `rq1(PATCH_NUMBER, 2)` == `hex("F0 41 00 00 00 00 3E 11 00 01 00 00 00 00 00 02 7D F7")`
  - `requestPatchName`: `rq1(TEMP_PATCH_NAME, 16)` == `hex("F0 41 00 00 00 00 3E 11 60 00 00 00 00 00 00 10 10 F7")`
  - `rq1EncodesSizeIn7BitBytes`: bytes 12..15 of `rq1(0, 200)` == `00 00 01 48`
  - `parsesPatchChange`: `parseDt1(hex("F0 41 00 00 00 00 3E 12 00 01 00 00 00 62 1D F7"))` == `Dt1(0x00010000, byteArrayOf(0x00, 0x62))`
  - `rejectsBadChecksum`: same message with checksum `1E` → null
  - `rejectsOtherModel`: model byte `3D` (checksum otherwise valid) → null
  - `rejectsRq1`: a valid RQ1 → null
  - `rejectsTruncated`: `hex("F0 41 00 00 F7")` → null
- [ ] **Step 2:** Run tests → FAIL (unresolved references).
- [ ] **Step 3:** Implement `Gt1bAddresses`, `Dt1`, `Gt1bSysEx`.
- [ ] **Step 4:** Run tests → PASS.
- [ ] **Step 5:** Commit `feat: build and parse gt-1b sysex messages`.

### Task 3: USB-MIDI packet codec

**Files:**
- Create: `app/src/main/java/…/gt1b/protocol/UsbMidiPacketCodec.kt`
- Test: `app/src/test/java/…/gt1b/protocol/UsbMidiPacketCodecTest.kt`

**Interfaces:**
- Produces:
  - `object UsbMidiPacketCodec { fun encodeSysEx(message: ByteArray): ByteArray }` — splits into 3-byte groups; CIN `0x4` for full groups not ending in `F7`; final group CIN `0x5`/`0x6`/`0x7` for 1/2/3 bytes, zero-padded to 4 bytes. Header byte = `(cable shl 4) or cin`, cable 0.
  - `class UsbMidiSysExDecoder { fun feed(bytes: ByteArray, length: Int = bytes.size): List<ByteArray> }` — stateful; buffers incomplete 4-byte packets across calls; CIN `0x4` appends 3 bytes, `0x5/0x6/0x7` append 1/2/3 and complete the message; an `F0` byte starts a fresh buffer; all other CINs (including `0x0` padding) are ignored; a completed message is only returned if it starts with `F0` and ends with `F7`.

- [ ] **Step 1: Failing tests** in `UsbMidiPacketCodecTest`:
  - `encodesEditorMode` (15 bytes): `encodeSysEx(Gt1bSysEx.editorMode(true))` == `hex("04 F0 41 00 04 00 00 00 04 3E 12 7F 04 00 00 01 07 01 7F F7")`
  - `encodesRequestWithTwoByteTail` (17 bytes): last packet of `encodeSysEx(rq1(PATCH_NUMBER,2))` == `hex("06 7D F7 00")`, total size 24
  - `encodesOneByteTail`: message of 16 bytes ending in F7 → last packet `05 F7 00 00`
  - `decodesRoundTrip`: `UsbMidiSysExDecoder().feed(encodeSysEx(m))` == listOf(m) (compare with contentEquals) for editor-mode message
  - `decodesAcrossReadsSplitMidPacket`: encoded bytes fed as `[0..5)` then `[5..end)` → first call empty, second returns the message
  - `decodesTwoMessagesInOneRead`
  - `ignoresProgramChangeAndPadding`: prepend `0C C0 05 00` and append `00 00 00 00` → still exactly the one message
  - `respectsLengthArgument`: buffer of 64 bytes with only first 20 valid → one message, no garbage
- [ ] **Step 2:** Run tests → FAIL.
- [ ] **Step 3:** Implement codec and decoder.
- [ ] **Step 4:** Run tests → PASS.
- [ ] **Step 5:** Commit `feat: encode and decode usb-midi sysex packets`.

### Task 4: Patch number and name

**Files:**
- Create: `app/src/main/java/…/gt1b/protocol/Patch.kt`
- Test: `app/src/test/java/…/gt1b/protocol/PatchTest.kt`

**Interfaces:**
- Produces:
  - `@JvmInline value class PatchNumber(val index: Int) { val label: String; companion object { fun fromData(data: ByteArray): PatchNumber } }` — `fromData`: `data[0] * 128 + data[1]`. `label`: 0–98 → `U01`–`U99`, 99–197 → `P01`–`P99`, else `#<index>`.
  - `object PatchName { fun decode(data: ByteArray): String }` — first `PATCH_NAME_LENGTH` bytes; bytes `0x20..0x7E` → char, others → space; `trimEnd()`.
  - `data class Preset(val number: PatchNumber, val name: String)`

- [ ] **Step 1: Failing tests** in `PatchTest`:
  - `labels`: index 0 → `U01`, 98 → `U99`, 99 → `P01`, 197 → `P99`, 198 → `#198`, -1 → `#-1`
  - `fromDataSevenBit`: `fromData(byteArrayOf(0x00,0x62)).index` == 98; `byteArrayOf(0x01,0x05)` → 133
  - `decodesAndTrims`: `"Funky Slap      "` as ASCII bytes → `"Funky Slap"`
  - `replacesNonPrintable`: `"AB"` + `0x00` + `"C"` + 12 × `0x00` → `"AB C"`
  - `ignoresBytesBeyond16`: 20 bytes `"ABCDEFGHIJKLMNOPQRST"` → `"ABCDEFGHIJKLMNOP"`
- [ ] **Step 2:** Run tests → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run tests → PASS.
- [ ] **Step 5:** Commit `feat: decode gt-1b patch number and name`.

### Task 5: MidiTransport and Gt1bSession

**Files:**
- Create: `app/src/main/java/…/usb/MidiTransport.kt`, `app/src/main/java/…/gt1b/Gt1bSession.kt`
- Test: `app/src/test/java/…/gt1b/Gt1bSessionTest.kt` (contains `FakeMidiTransport`)

**Interfaces:**
- Consumes: `Gt1bSysEx`, `Gt1bAddresses`, `PatchNumber`, `PatchName`, `Preset`.
- Produces:
  - `interface MidiTransport { val incoming: Flow<ByteArray>; suspend fun send(sysEx: ByteArray); fun close() }` — `incoming` emits complete SysEx messages; `send` takes one complete SysEx message (framing is the transport's job).
  - `sealed interface SessionState { data object Reading; data class Ready(val preset: Preset); data class Failed(val reason: String) }`
  - `class Gt1bSession(private val transport: MidiTransport, private val scope: CoroutineScope, private val readTimeout: Duration = 2.seconds) { val state: StateFlow<SessionState>; fun start(); suspend fun stop() }`
- Behaviour:
  - `start()`: state `Reading`; launch collector of `transport.incoming` with `CoroutineStart.UNDISPATCHED` *before* sending; then send `editorMode(true)`, `rq1(PATCH_NUMBER, 2)`, `rq1(TEMP_PATCH_NAME, 16)`; launch a timeout job: if not `Ready` after `readTimeout` → `Failed("timeout")`.
  - Incoming: `parseDt1`; null → ignore. DT1 at `PATCH_NUMBER` with ≥2 bytes → update number; if already Ready, emit `Ready` with new number and previous name, and send `rq1(TEMP_PATCH_NAME, 16)`. DT1 at `TEMP_PATCH_NAME` with ≥16 bytes → update name. State becomes `Ready` once both number and name are known.
  - `stop()`: cancel collector + timeout jobs, send `editorMode(false)` (swallow exceptions — device may be gone).

- [ ] **Step 1: Failing tests** in `Gt1bSessionTest` using `runTest`, `backgroundScope` for the session scope, and `FakeMidiTransport` (`MutableSharedFlow<ByteArray>` incoming, `sent: MutableList<ByteArray>`, `suspend fun reply(bytes)` = `incoming.emit`). Replies are built with `Gt1bSysEx.dt1`.
  - `startSendsEditorModeThenRequests`: `sent` == [editorMode(true), rq1(PATCH_NUMBER,2), rq1(TEMP_PATCH_NAME,16)] (contentEquals per element)
  - `readyAfterNumberAndName`: reply number `00 06`, name `"Funky Slap"` padded to 16 → `state.value == Ready(Preset(PatchNumber(6), "Funky Slap"))`, label `U07`
  - `nameBeforeNumberAlsoWorks`: replies in reverse order → same Ready
  - `staysReadingWithOnlyNumber`
  - `patchChangeUpdatesNumberAndRequestsName`: after Ready, reply number `00 07` → state Ready with `PatchNumber(7)` and old name, and last sent == rq1(TEMP_PATCH_NAME,16); then reply name `"Octave Fuzz"` → Ready with new name
  - `acceptsLongTempPatchDump`: name DT1 with 64 data bytes whose first 16 are the name → name applied
  - `ignoresGarbageAndOtherAddresses`: emit `hex("F0 7E 7F 06 02 F7")` and a DT1 at `0x60000100` → still `Reading`, no crash
  - `timesOutWithoutReply`: `advanceTimeBy(2.seconds + 1.milliseconds)` → `Failed("timeout")`
  - `noTimeoutOnceReady`: Ready before 2 s, advance 5 s → still Ready
  - `stopSendsEditorModeOff`: after `stop()`, last sent == editorMode(false); later replies don't change state
  - `stopSwallowsSendFailure`: fake `send` throws `IOException` → `stop()` completes
- [ ] **Step 2:** Run tests → FAIL.
- [ ] **Step 3:** Implement `MidiTransport` and `Gt1bSession` (`MutableStateFlow`, private `number: PatchNumber?`/`name: String?`).
- [ ] **Step 4:** Run tests → PASS.
- [ ] **Step 5:** Commit `feat: read current preset in gt-1b session`.

### Task 6: USB bulk transport

**Files:**
- Create: `app/src/main/java/…/usb/UsbBulkMidiTransport.kt`
- Create: `app/src/main/java/…/usb/HexLog.kt` (`fun ByteArray.toHex(length: Int = size): String` → `"F0 41 …"` uppercase, space-separated)
- Test: `app/src/test/java/…/usb/HexLogTest.kt`

**Interfaces:**
- Consumes: `MidiTransport`, `UsbMidiPacketCodec`, `UsbMidiSysExDecoder`.
- Produces: `class UsbBulkMidiTransport(connection: UsbDeviceConnection, inEndpoint: UsbEndpoint, outEndpoint: UsbEndpoint, scope: CoroutineScope) : MidiTransport`
  - Reader: one coroutine on `Dispatchers.IO` looping while active and not closed: `bulkTransfer(inEndpoint, buf, inEndpoint.maxPacketSize, 100)`; `n > 0` → `Timber.d("USB IN  %s", buf.toHex(n))`, feed decoder, emit each message to a `MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)`; `n < 0` → continue (timeout; detach comes via broadcast).
  - `send`: `withContext(Dispatchers.IO)`, encode, `Timber.d("USB OUT %s", …)`, `bulkTransfer(outEndpoint, packets, size, 1000)`; result `< 0` → throw `IOException("bulk write failed")`.
  - `close()`: set closed flag, cancel reader job. Does **not** close the `UsbDeviceConnection` (the ViewModel owns it).

- [ ] **Step 1: Failing test** `HexLogTest`: `byteArrayOf(0xF0.toByte(), 0x41, 0x00).toHex()` == `"F0 41 00"`; `toHex(2)` == `"F0 41"`.
- [ ] **Step 2:** Run → FAIL.
- [ ] **Step 3:** Implement `toHex` and `UsbBulkMidiTransport` (no unit test for the Android class; thin glue).
- [ ] **Step 4:** Run `./gradlew testDebugUnitTest assembleDebug --console=plain` → tests PASS, build SUCCESSFUL.
- [ ] **Step 5:** Commit `feat: add usb bulk midi transport with hex logging`.

### Task 7: Wire session into UsbDeviceViewModel and lifecycle

**Files:**
- Modify: `app/src/main/java/…/ui/UsbDeviceViewModel.kt`, `app/src/main/java/…/ui/AppContent.kt`

**Interfaces:**
- Consumes: `UsbBulkMidiTransport`, `Gt1bSession`, `SessionState`, `Preset`.
- Produces:
  - `sealed interface DeviceUiState { data object NoDevice; data object PermissionDenied; data object Reading; data class Connected(val preset: Preset); data class Error(val reason: String) }`
  - `UsbDeviceViewModel.uiState: StateFlow<DeviceUiState>` (replaces `UsbDeviceUiState`/`UsbDeviceNavTrigger`, delete them)
  - `fun onStart(context: Context)` (register receiver, find + connect), `fun onStop(context: Context)` (stop session, close transport, release interface, unregister receiver), `fun onDeviceAttachedIntent(context: Context, intent: Intent)` (existing), `fun retry(context: Context)` (disconnect + find + connect), `fun requestAccess(context: Context)` (find + connect, which re-requests USB permission).
- Behaviour:
  - All connect/disconnect work runs in `viewModelScope` on `Dispatchers.IO.limitedParallelism(1)` so stop→start during rotation is ordered and editor-mode off is sent before the interface is released.
  - After a successful claim: create transport + session (session scope = `viewModelScope`), `start()`, map `SessionState` → `DeviceUiState` (`Reading`→`Reading`, `Ready`→`Connected`, `Failed`→`Error`).
  - Permission denied → `PermissionDenied`; no Boss device or detach → `NoDevice` (detach: close without trying to send editor off beyond the swallowed attempt).
  - `onCleared()`: release synchronously without sending (best effort).
- AppContent:
  - Replace the `LaunchedEffect(lifecycleState…)` with `LifecycleStartEffect(Unit) { vm.onStart(context); onStopOrDispose { vm.onStop(context) } }`.
  - Replace `rememberIntent` with a `DisposableEffect` that adds an `addOnNewIntentListener` on the `ComponentActivity` (from `LocalActivity`) forwarding to `onDeviceAttachedIntent` (singleTask: plugging in while foreground delivers `onNewIntent`, not `onStart`). Keep the cold-start `activity.intent` handling once.

- [ ] **Step 1:** Implement the above. (No unit test: Android USB glue; covered by Task 5 tests + device check.)
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest assembleDebug --console=plain` → PASS / SUCCESSFUL.
- [ ] **Step 3:** Commit `feat: connect gt-1b session to usb lifecycle`.

### Task 8: Preset screen (Material 3)

**Files:**
- Modify: `app/src/main/java/…/ui/home/Home.kt`, `app/src/main/java/…/navscopes/HomeNavScope.kt`, `app/src/main/java/…/routes/Home.kt`, `app/src/main/res/values/strings.xml`
- Delete: `app/src/main/java/…/ui/home/DeviceAttached.kt`, `DeviceAttachedRoute` in `routes/Home.kt`
- Create: `app/src/main/res/drawable/ic_usb.xml` (Material Symbols "usb" 24dp vector)

**Interfaces:**
- Consumes: `UsbDeviceViewModel.uiState`, `retry`, `requestAccess`, `DeviceUiState`, `Preset`.
- Produces: `@Composable fun HomeScreen(state: DeviceUiState, onGrantAccess: () -> Unit, onRetry: () -> Unit)` (stateless); `Home(navTrigger)` obtains the shared `UsbDeviceViewModel` via `metroViewModel()` (entry already uses `shareViewModel()`), collects with `collectAsStateWithLifecycle`.
- Layout: `Scaffold` with `TopAppBar(title = "GT-1B")`; content centered:
  - `Connected`: `ElevatedCard` with `preset.number.label` in `displayLarge` and `preset.name` in `headlineMedium` (empty name → "(no name)").
  - `NoDevice`: `ic_usb` icon (48dp) + `no_device` text.
  - `PermissionDenied`: text + `Button` "Grant access".
  - `Reading`: `CircularProgressIndicator` + text.
  - `Error`: text + `FilledTonalButton` "Retry".
- Strings (exact copy): `top_bar_title`="GT-1B", `state_no_device`="Connect your GT-1B via USB", `state_permission_denied`="USB access to the GT-1B was denied.", `action_grant_access`="Grant access", `state_reading`="Reading preset…", `state_error`="Couldn\'t read the preset.", `action_retry`="Retry", `preset_no_name`="(no name)".

- [ ] **Step 1:** Implement `HomeScreen` with one `@Preview` per state (wrapped in `MidiConnectionTheme`), update `HomeNavScope` to drop `DeviceAttachedRoute`, delete `DeviceAttached.kt`.
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest assembleDebug --console=plain` → PASS / SUCCESSFUL; `grep -r DeviceAttached app/src` → no matches.
- [ ] **Step 3:** Commit `feat: show current preset on home screen`.

### Task 9: Finish AGENTS.md and verify

**Files:**
- Modify: `AGENTS.md`

- [ ] **Step 1:** Update `AGENTS.md` with final layout (`gt1b/`, `usb/`, `DeviceUiState`), how to read hex logs (`adb logcat | grep "USB \(IN\|OUT\)"`), and the device-verification checklist: number shown matches board, name matches, stepping presets on the board updates the screen, unplug shows "Connect your GT-1B", editor mode left after leaving the app.
- [ ] **Step 2:** Run `./gradlew clean testDebugUnitTest assembleDebug --console=plain` → all tests PASS, build SUCCESSFUL.
- [ ] **Step 3:** Commit `docs: complete agents guide for gt-1b preset reading`.
- [ ] **Step 4:** Hand over to the user for on-device check; they report logcat hex output if anything differs.
