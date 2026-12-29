# AGENTS.md

midiconnection is an Android companion app for the Boss GT-1B bass multi-effects board, inspired by
FxFloorBoard. It lets you use the board over USB without a laptop.

## Layout

Base package `io.github.prefectatearth.midiconnection`, single module `app`.

| Path | Content |
|---|---|
| `di/` | Metro graph, view model factory, `NavScope` type |
| `navscopes/` | One nav scope per feature, contributed into the graph with `@IntoSet` |
| `routes/` | Navigation 3 keys and their `NavTrigger`s |
| `ui/` | Compose screens and theme. `UsbDeviceViewModel` owns the USB connection and exposes `DeviceUiState` |
| `gt1b/` | `Gt1bSession`: reads the current preset over a `MidiTransport` and follows changes |
| `gt1b/protocol/` | Pure Kotlin GT-1B protocol: SysEx, checksum, USB-MIDI packets, patch decoding |
| `usb/` | `MidiTransport` interface, `UsbBulkMidiTransport` over raw bulk endpoints, hex logging |

## Build and test

- Tests: `./gradlew testDebugUnitTest --console=plain`
- Compile check: `./gradlew assembleDebug --console=plain`

## Rules

- Never work on `main`; use a feature branch.
- TDD: write the failing test first, watch it fail, then make it pass.
- Conventional Commits, subject line only.
- `gt1b/` stays free of `android.*` imports, so it can be tested on the JVM. Kotlin only, no NDK.
- Never write to the board's patch memory. The app sends only read requests (RQ1) and editor mode on/off.
- Never mention other projects on this machine in code, docs or commits.
- Keep this file up to date.

## USB lifecycle

The session runs while the app is in the foreground: `onStart` connects and turns editor mode on, `onStop` turns it off
and releases the interface. `UsbDeviceViewModel` serializes connect and disconnect with a mutex.
`HomeScreen` is stateless and renders one `DeviceUiState`; each state has a preview.

## GT-1B protocol facts

Community reverse-engineered, not official. Update the last column once checked on a real board.

| Fact | Value | Verified on device |
|---|---|---|
| SysEx frame | `F0 41 00 00 00 00 3E <cmd> <address 4> <data or size 4> <checksum> F7`; cmd `11` = RQ1, `12` = DT1 | no |
| Checksum | `(128 - (sum(address + data or size) % 128)) & 0x7F` | no |
| Patch number | address `00 01 00 00`, 2 bytes, index = `msb * 128 + lsb` | no |
| Patch labels | index 0–98 = U01–U99, 99–197 = P01–P99 | no |
| Temporary patch name | address `60 00 00 00`, 16 ASCII bytes | no |
| Editor mode | DT1 to `7F 00 00 01`, data `01` on, `00` off; when on, the board reports patch changes | no |
| USB framing | USB-MIDI 1.0 event packets (4 bytes) on the bulk endpoints of a vendor-specific interface | no |

## Checking on a real board

Debug builds log every USB read and write as hex: `adb logcat | grep "USB \(IN\|OUT\)"`

- [ ] Preset number matches the board (also check a P preset)
- [ ] Preset name matches the board
- [ ] Stepping presets on the board updates the screen
- [ ] Unplugging shows "Connect your GT-1B via USB"; plugging in again reads the preset
- [ ] The board leaves editor mode after leaving the app
