# Read current preset from Boss GT-1B — Design

Date: 2026-12-20
Branch: `feat/read-current-preset`

## Intent

midiconnection is an Android companion app for the Boss GT-1B bass multi-effects
board, inspired by FxFloorBoard, so the board can be used without a laptop.
This step: when the GT-1B is plugged in over USB, read the **currently selected
preset's number and name** and show it on a Material 3 screen. The screen stays
live: switching presets on the board updates it.

Later steps (not now) will read and write effect parameters. This step should lay
a protocol foundation (SysEx request/response over USB) those steps can reuse.

## Goals

- Detect GT-1B attach/detach, request USB permission, connect (existing code).
- Read current preset number and name, show them (e.g. `U07` / `Funky Slap`).
- Live update when the preset changes on the board.
- Clear UI states: no device, permission denied, connecting, connected, error.
- Kotlin only, no NDK/C. Navigation 3 for screens. Material 3 guidelines.
- Protocol logic test-driven (failing test first), JVM unit tests.
- `AGENTS.md` written and kept current during development.

## Non-goals

- Effect chain, parameters, editing, writing to the board.
- Patch list / librarian, preset switching from the app.
- Other devices (GT-1, GT-100, …), Bluetooth.
- Release polish (icons, localisation beyond existing strings).

## Anti-goals

- Native code / libusb.
- Writing anything to the board's memory. The only messages sent are read
  requests (RQ1) and the editor-mode on/off command.
- Protocol logic tangled with Android types (it must stay unit-testable).

## Constraints

- Existing stack: Kotlin 2.4, Compose BOM, Material 3, Navigation 3 (1.2.0),
  Metro DI + metrox viewmodel, Timber, minSdk 34. Keep these; follow the existing
  NavScope-per-feature pattern (`navscopes/`, `routes/`, `ui/`).
- The GT-1B exposes a vendor-specific USB interface (class 0xFF), so Android's
  `android.media.midi` likely does not see it; we talk raw USB bulk transfers.
- Protocol facts are community reverse-engineered, not official. Must be
  verified on the real device by the user (agent has no hardware).
- Work never happens on `main`.

## Approaches considered

1. **Raw USB bulk + pure-Kotlin protocol layer (chosen).** Extends the existing
   `UsbDeviceViewModel` endpoint discovery. All SysEx building/parsing and
   USB-MIDI packet framing are plain Kotlin, fully JVM-testable. Works regardless
   of whether Android classifies the device as MIDI.
2. Android `MidiManager`. Cleaner API, but only works if Android recognises the
   GT-1B as a MIDI device, which the vendor class suggests it won't.
3. Transport abstraction with both implementations. Double the work, no current
   benefit. (The design still puts transport behind an interface, so 2 could be
   added later.)

The user chose 1, with live updates.

## Protocol (to verify on device)

Sources: VGuitarForums "GT-1B – Diving into MIDI", tone_gt_studio, FxFloorBoard.

- Roland SysEx: `F0 41 <dev> 00 00 00 3E <cmd> <addr 4> <data|size 4> <sum> F7`
  - Device ID `0x00`, model ID `00 00 00 3E`.
  - `cmd` `0x11` = RQ1 (request: 4-byte address + 4-byte size),
    `0x12` = DT1 (data: 4-byte address + data bytes).
  - Checksum: `(128 - (sum(address + data/size bytes) % 128)) & 0x7F`.
- Current patch number: address `00 01 00 00`, 2 bytes → index
  (`00 00` = U01). Index is 7-bit packed: `index = msb * 128 + lsb`.
- Current (temporary) patch name: address `60 00 00 00`, 16 ASCII bytes,
  trailing spaces trimmed.
- Editor mode on: DT1 `7F 00 00 01` data `01`
  (`F0 41 00 00 00 00 3E 12 7F 00 00 01 01 7F F7`). Off: data `00`.
  In editor mode the board sends DT1 messages on its own when the patch changes.
- USB framing: bulk endpoints carry USB-MIDI 1.0 event packets (4 bytes:
  cable/CIN header + 3 MIDI bytes). SysEx uses CIN `0x4` (start/continue, 3 bytes),
  `0x5`/`0x6`/`0x7` (end with 1/2/3 bytes). One SysEx may span many packets and
  many bulk transfers; the decoder must reassemble across reads.

Number display: index 0–98 → `U01`–`U99`; 99–197 → `P01`–`P99`
(assumption, verify on device; anything else → raw index `#<n>`).

## Design

### Layers

```
ui (Compose, M3)  ←  PresetViewModel / UsbDeviceViewModel  ←  Gt1bSession  ←  MidiTransport
                                                               (protocol/)     (usb/)
```

- **`gt1b/protocol/`** (pure Kotlin, no Android imports)
  - `RolandChecksum` — checksum calc.
  - `Gt1bSysEx` — build RQ1/DT1 bytes; parse an incoming SysEx into
    `Dt1(address, data)` or `Unknown`; reject bad checksum/model.
  - `UsbMidiPacketCodec` — encode SysEx bytes → USB-MIDI packets; stateful
    decoder: bulk-read bytes → complete SysEx messages (handles split packets,
    ignores non-SysEx CINs and zero padding).
  - `PatchNumber` — index ↔ display label; `PatchName` decode (ASCII, trim).
  - `Gt1bAddresses` — constants above.
- **`gt1b/Gt1bSession`** (pure Kotlin + coroutines): given a `MidiTransport`,
  on `start()` sends editor-mode on, then RQ1 for patch number and name; collects
  incoming DT1s and folds them into `StateFlow<Preset?>` where
  `Preset(number: PatchNumber, name: String)`. When a DT1 for the patch-number
  address arrives (patch change on the board), it re-requests the name. If the
  board pushes the name/temp area unsolicited, that is applied too. Timeout
  (e.g. 2 s) on initial read → error state. `stop()` sends editor-mode off.
- **`usb/MidiTransport`** interface: `suspend fun send(bytes)`,
  `val incoming: Flow<ByteArray>`, `close()`. **`usb/UsbBulkMidiTransport`**:
  Android implementation over `UsbDeviceConnection` bulk endpoints; a reader
  coroutine on `Dispatchers.IO` loops `bulkTransfer` with a short timeout.
- **`UsbDeviceViewModel`** keeps attach/permission/detach handling (existing),
  but on successful claim creates the transport + session and exposes
  `StateFlow<DeviceUiState>`:
  `NoDevice | PermissionDenied | Connecting | Connected(preset: Preset?) | Error(msg)`.
  On detach/destroy: stop session, close transport, release interface.

### Screens (Navigation 3, Material 3)

Single route for now, reusing the existing pattern: `HomeRoute` renders by state
(no navigation between screens needed for one view; `DeviceAttachedRoute`
is removed or folded in — builder's call, keep the nav scope wiring working).

```
┌──────────────────────────────┐
│ GT-1B                    (•) │  TopAppBar, connection indicator
│                              │
│  ┌────────────────────────┐  │
│  │ U07                    │  │  ElevatedCard: displayLarge number
│  │ Funky Slap             │  │  headlineMedium name
│  └────────────────────────┘  │
└──────────────────────────────┘
```
- NoDevice: centered icon + "Connect your GT-1B via USB".
- PermissionDenied: message + "Grant access" button (re-request permission).
- Connecting: `CircularProgressIndicator` + "Reading preset…".
- Error: message + "Retry".
- Dynamic color theme stays; previews for each state.

### Testing

- TDD: each protocol class and `Gt1bSession` behaviour gets a failing JUnit test
  first. Session tested with a `FakeMidiTransport` and `kotlinx-coroutines-test`.
- Test vectors: the known editor-mode message above; checksum examples
  from the forum; hand-built DT1 replies.
- Android USB transport and Compose UI: not unit-tested in this step (thin
  glue); verified by building and by the user on the device. Compose previews
  per state.

### AGENTS.md

Created at repo root and updated during work: project purpose, module layout,
build/test commands, branch rule (never `main`), TDD rule, Metro/NavScope
conventions, protocol facts with "verified on device: yes/no" markers.

## Decisions from review (designer's calls, user may override)

- **Session lifetime:** the session runs while the app is in the foreground.
  Start (editor mode on + initial read) on lifecycle `ON_START`, stop (editor
  mode off) on `ON_STOP`, plus on detach. Rotation causes a stop/start, which
  is acceptable (cheap re-read). Owner is `UsbDeviceViewModel`. If the app is
  killed without sending "off", we accept it: the board leaves editor mode
  when USB is unplugged or powered off (to verify on device).
- **Live update rule:** latest reply wins. Every patch-number DT1 triggers a
  fresh name RQ1; any DT1 covering the name address updates the name. No
  request correlation (the board answers in order; Roland DT1 carries no
  request id). Same-number re-selection and on-board renames are covered when
  the board pushes the corresponding DT1; nothing extra is built for them.
- **Uncommitted edits** on the branch (`usbManager` lazy init, unit test
  resources option) are kept and built on.
- **USB connection is proven (user):** the existing endpoint discovery connects
  on the real GT-1B, and plugging the board in auto-starts the app. So the plan
  goes straight through; the user tests the finished feature on the device.
- **Commits (user):** the agent may commit on `feat/read-current-preset`,
  Conventional Commits style, one commit per green TDD step.
- **Hex logging:** every USB bulk read/write logged as hex via Timber (debug
  builds) so the user can report logcat output from the device.

## Left to the builder

- Exact class/file names within the layout above.
- Timeout values, retry details, log messages.
- Whether to add `kotlinx-coroutines-test` and a newer `junit` setup.
- Fate of `DeviceAttachedRoute` placeholder.
