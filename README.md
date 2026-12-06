<p align="center">
  <img src="docs/images/app-icon.png" width="112" alt="AirDeck S3 App Icon" />
</p>

<h1 align="center">AirDeck S3</h1>

> **Turn a \$4 ESP32-S3 SuperMini + any Android phone into a driverless wireless USB Trackpad, Gyro Air Mouse, Dual Keyboard, Xbox 360 / PS4 Gamepad, and Android TV Remote.**

Plug a tiny ESP32-S3 SuperMini dongle into any PC, laptop, Android TV, Steam Deck, or media box via USB, pair once over encrypted Bluetooth Low Energy (JustWorks, no PIN), and control everything from a native **Material Design 3** Android app. Because the target device only sees a standard wired USB input device, **zero drivers or companion PC/TV software are needed** — it works in BIOS/login screens, streaming boxes, Smart TVs, Linux, macOS, Windows, and Android OTG hosts.

> **Prebuilt Downloads (v1.2.1):** Grab the latest minified Android APK (`1.44 MiB`, R8 Full Mode + API 33+ Material You monochrome adaptive icon) and ready-to-flash ESP32-S3 factory firmware bins on the [Releases page](https://github.com/v0idspace/airdeck-s3/releases/latest).

---

## ✨ Features

| Mode | Capabilities |
| :--- | :--- |
| **Trackpad & Scroll** | Smooth 1-finger cursor with acceleration curves, 2-finger vertical & horizontal (`AC Pan`) scroll, pinch-to-zoom (`Ctrl + Wheel`), tap / 2-finger / 3-finger click, double-tap Drag Lock, holdable physical Left / Mid / Right / Gaming **Back (`0x08`) & Forward (`0x10`)** mouse buttons, dedicated horizontal side-scroll strip, and an **empty Material 3 pop-out vertical edge jog bar** with independent direction inversion. |
| **Gyro Air Mouse** | Gravity-compensated 6-DOF aiming (`SENSOR_DELAY_FASTEST` gyroscope + `TYPE_GRAVITY` / accelerometer fallback) with zero-drop BLE delta coalescing and 7.5–11.25 ms connection intervals so wrist yaw & pitch feel crisp whether held flat, tilted toward a TV, or rotated in landscape. Includes an **on-screen Gyro Sensitivity slider**, raised tactile **Left Click (Hold to Drag)** / **Right Click** pads, and a **Hold to Pause & Recenter Wrist** clutch bar. |
| **Portrait `Phone KB`** | Vertical live-forwarding typing surface using your phone's default keyboard (Gboard, swipe, voice dictation, autocorrect) with cursor-aware mid-line editing, serialized FIFO BLE/USB sequencing, and cursor-aware **`Paste Clip`**, **`Bksp`**, **`Ctrl+C/V/X/A/Z`**, `Enter`, `Tab`, `Esc`, and `Del` chips. |
| **Landscape `Keyboard`** | Full 6-row physical hardware layout (`Esc`, `F1–F12`, `Del`, digits, `QWERTY`, sticky `Shift`/`Ctrl`/`Alt`/`Win`/`AltGr`, arrow keys), host `CAPS` / `NUM` / `SCRL` LED sync, macros (`Alt+Tab`, `Win+D`), and a direct **Clipboard / IME Burst** sender. |
| **Gamepad Deck** | Landscape dual analog thumbsticks with circular deadzones, `L1`/`L2`/`R1`/`R2`, 8-way D-pad, `L3`/`R3`, Select/Home/Start, optional **Gyro Steering** tilt-to-steer, plus a **persistent USB Controller Profile selector** (`Generic HID`, `Xbox 360 XInput`, `PlayStation DualShock 4`) remembered across phone & dongle reboots. |
| **Remote & Shutter** | Android TV D-pad (`OK`, `Back`, `Home`, `Search`, `Menu`), Media Transport (`Prev`, `Play/Pause`, `Next`, `Vol-`, `Mute`, `Vol+`, `Power/Sleep`), and **Camera Shutter** (via HID Consumer `Volume Up`, optionally triggered by your phone's physical volume rockers). |
| **Security & Craft** | BLE 5.0 NimBLE **LE Secure Connections + NVS Bonding** (no PIN code prompt), discrete click queue + delta-coalesced `WRITE_TYPE_NO_RESPONSE`, **Material You** Dynamic Color + **`System` / `Light` / `Dark` / `AMOLED` Pure Black** theme override, persisted **Natural Scroll** + **Reverse Edge Scrollbar**, intuitive Android Back-stack navigation, Android 13+ monochrome adaptive icon, and a `1.44 MiB` R8-minified APK. |

---

## 📸 Screenshots & Hardware

### Hardware Setup: ESP32-S3 SuperMini (Gear-Logo Variant)

<p align="center">
  <img src="docs/images/hardware-esp32-s3-supermini.png" width="280" alt="ESP32-S3 SuperMini Gear-Logo Board" />
</p>

Built and tested specifically around the compact **ESP32-S3 SuperMini (`esp32-s3-fh4r2`)** gear-logo revision (with `B+`/`B-` battery solder pads on top and an onboard WS2812 RGB LED):

- **SoC:** ESP32-S3 (`QFN56`), 4 MB Quad Flash (`dio` / `dio_qspi`), 2 MB embedded PSRAM (PSRAM disabled in firmware for low latency & small SRAM footprint)
- **Native USB OTG:** `GPIO19` (`USB D-`) & `GPIO20` (`USB D+`) wired directly to the onboard USB-C port (`ARDUINO_USB_MODE=0`)
- **Onboard Status RGB LED:** `GPIO48` in **`GRB` color order** (`-DSUPERMINI_LED_PIN=48`, `-DSUPERMINI_LED_ORDER=LED_COLOR_ORDER_GRB`)
- **Safety / Control Button:** `GPIO0` (`BOOT` button, active-low with internal pull-up):
  - **Short press (`< 3 s`):** Emergency **Panic Release** (releases any held keys, mouse buttons, or gamepad inputs).
  - **Hold (`>= 3 s`):** Clears all stored BLE pairing bonds on the dongle and opens fresh pairing.

| RGB LED Indicator (`GPIO48`) | State |
| :--- | :--- |
| 🟠 **Amber breathing** | Waiting for USB host mount or USB host suspended |
| 🔵 **Blue pulsing** | USB mounted & active; advertising `S3 HID Bridge` over BLE |
| 🩵 **Teal blinking** | BLE connected, completing JustWorks encryption |
| 🟢 **Emerald steady** | Paired, encrypted, and ready |
| 💠 **Cyan flash** | Live HID packets streaming to USB host |
| 🔴 **Red flash** | Emergency Panic Release triggered |
| 🟣 **Magenta flash** | BLE bonds cleared via 3-second `BOOT` hold |

> **Using a different ESP32-S3 board?**
> Other ESP32-S3 DevKits or SuperMini variants may place the WS2812 LED on `GPIO21` or `GPIO38` or use `RGB` color order instead of `GRB`. Edit `-DSUPERMINI_LED_PIN`, `-DSUPERMINI_LED_ORDER`, and `-DBOOT_BTN_PIN` in [firmware/platformio.ini](firmware/platformio.ini).

---

### Android App Demo Gallery

#### Trackpad, Empty Pop-Out Edge Scrollbar & Gyro Air Mouse
| Multi-Touch Trackpad (AMOLED) | Empty Pop-Out Edge Jog Bar | Gyro Air Mouse Mode | Light Material You Theme |
| :---: | :---: | :---: | :---: |
| <img src="docs/images/demo-trackpad.png" width="205" alt="Trackpad AMOLED Dark" /> | <img src="docs/images/demo-scrollbar-popout.png" width="205" alt="Pop-out Edge Scrollbar" /> | <img src="docs/images/demo-air-mouse.png" width="205" alt="Air Mouse Deck" /> | <img src="docs/images/demo-trackpad-light.png" width="205" alt="Trackpad Light" /> |

#### Keyboards, Gamepad Controller Profiles & TV Remote
| Portrait `Phone KB` (IME + Clipboard) | Android TV Remote & Camera Shutter | Connect, Pairing & Tuning |
| :---: | :---: | :---: |
| <img src="docs/images/demo-phone-keyboard.png" width="250" alt="Portrait Phone Keyboard" /> | <img src="docs/images/demo-remote-shutter.png" width="250" alt="TV Remote & Shutter" /> | <img src="docs/images/demo-connect-settings.png" width="250" alt="Connect & Settings" /> |

| Landscape Full Hardware Keyboard | Gamepad Deck | Persistent USB Controller Selector |
| :---: | :---: | :---: |
| <img src="docs/images/demo-landscape-keyboard.png" width="320" alt="Landscape Keyboard" /> | <img src="docs/images/demo-gamepad.png" width="320" alt="Gamepad Deck" /> | <img src="docs/images/demo-gamepad-profiles.png" width="320" alt="Gamepad Controller Dropdown" /> |

---

## 🏗️ System Architecture

```mermaid
flowchart LR
    Phone["Android Phone\n(Jetpack Compose + Material 3)"]
    BLE["BLE 5.0 NimBLE GATT\nJustWorks Encrypted + Bonded\n(Fast No-Rsp + Reliable Cmds)"]
    ESP["ESP32-S3 SuperMini\nFreeRTOS Queues + Coalescer\n+ TinyUSB Stack"]
    USB["Target Host USB Port\n(PC / Laptop / Android TV)\nDriverless Plug & Play"]

    Phone <-->|"Custom 128-bit GATT Service\na7e40001-... (256 MTU, 7.5-15ms interval)"| BLE
    BLE -->|"Binary HID + Control Packets"| ESP
    ESP -->|"USB OTG Full Speed\nComposite HID / XInput / DS4"| USB
    ESP -.->|"0x80 Host Status Notify\n(USB state, Caps/Num/Scrl LEDs, Profile)"| Phone
```

### USB Controller Profiles

Selected persistently inside the **Gamepad** dropdown (`Android DataStore` + `ESP32 Preferences NVS`). Switching profiles stores your selection on both devices, reboots the ESP32-S3 cleanly in ~1.5 s to re-enumerate the chosen USB descriptors, and auto-reconnects over BLE:

| Profile | USB VID : PID | Interface Layout | Target Compatibility |
| :--- | :--- | :--- | :--- |
| **Generic HID** *(Default)* | `0x303A : 0x1001` | Single Composite HID (`Mouse + Gamepad + Consumer + Keyboard`) | Universal plug & play across Windows, macOS, Linux, ChromeOS, Android TV |
| **Xbox 360 (XInput)** | `0x045E : 0x02A9` | Composite: Interface 0 = HID (`Mouse/Consumer/Keyboard`), Interface 1 = Vendor XInput (`0xFF/0x5D/0x01`) + MS OS 1.0 `XUSB10` | Windows `xusb22.sys` (`Xbox 360 Controller for Windows`), Linux & Android `xpad` |
| **PlayStation (DualShock 4)** | `0x054C : 0x09CC` | Composite: Interface 0 = HID (`Mouse/Consumer/Keyboard`), Interface 1 = Sony DS4 v2 HID (`Report ID 0x01`, Calibration `0x02/0xA3/0x12`) | Windows/Steam Input, DS4Windows, WebHID (`gamepad-tester`), Linux/Android `hid-sony` |

> **Implementation note:** `Generic HID` mode is live-tested end-to-end on Windows and Android; `Xbox 360` and `PlayStation DualShock 4` custom USB drivers compile cleanly into the latest firmware (`supermini_dev` / `supermini_pure_hid`) and are wired through the Android app selector & NVS persistence.

---

## 🛠️ Replication Guide (Step by Step)

### 1. What You Need
- **Hardware:** 1x **ESP32-S3 SuperMini** board (`esp32-s3-fh4r2` / `ESP32-S3FN4R2`) — ~\$3–\$5.
- **Cable:** USB-C **data** cable (or USB-C to USB-A data adapter) connecting ESP32-S3 to your PC/TV. *(Verify it carries `D+`/`D-` data lines, not charge-only!)*
- **Phone:** Any Android device running **Android 8.0+ (API 26+)** with Bluetooth LE (gyroscope recommended for Air Mouse mode).
- **Software Toolchains:**
  - [PlatformIO Core CLI](https://docs.platformio.org/en/latest/core/installation/index.html) (or VS Code + PlatformIO IDE extension)
  - **JDK 17** + **Android SDK** (`compileSdk 36`, `build-tools 36.0.0`) or Android Studio

---

### 2. Step 1 — Build & Flash the ESP32-S3 Firmware

Clone the repository and navigate to `firmware/`:

```bash
git clone https://github.com/v0idspace/airdeck-s3.git
cd airdeck-s3/firmware
```

Two PlatformIO environments are provided in [firmware/platformio.ini](firmware/platformio.ini):
- **`supermini_pure_hid` *(Recommended for everyday PC / Smart TV use)*:** Strips USB CDC Serial so the host sees **only** clean USB HID / Gamepad interfaces (no extra COM port clutter, ideal for picky Android TVs).
- **`supermini_dev`:** Keeps USB CDC Serial alongside HID for serial diagnostics (`115200` baud).

1. **Enter ROM Download Bootloader Mode on the ESP32-S3 SuperMini:**
   - Hold the **`BOOT` (`GPIO0`)** button,
   - Plug the board into your PC (or tap **`RST`** while holding **`BOOT`**),
   - Release **`BOOT`**. A `USB JTAG/serial debug unit` / COM port (e.g. `COM14` on Windows, `/dev/ttyACM0` on Linux) will appear.

2. **Compile and upload:**
   ```bash
   pio run -e supermini_pure_hid -t upload
   ```
   *(If PlatformIO doesn't auto-detect the port, pass `--upload-port COM14` on Windows or `--upload-port /dev/ttyACM0` on Linux/macOS.)*

3. **Reset out of download mode:**
   Unplug and replug the ESP32-S3 (or run `esptool --port COM14 --after watchdog-reset read-mac`).
   - Your onboard LED (`GPIO48`) will breathe **blue** once USB enumerates cleanly!
   - *(Note: Once flashed with `supermini_pure_hid`, the COM port disappears because it is now acting as a real USB keyboard/mouse/controller. To re-flash later, simply hold `BOOT` + tap `RST` to bring back ROM download mode.)*

---

### 3. Step 2 — Build & Sideload the Android App

Navigate to `android/` and verify tests, Compose/Android lint rules, and APKs:

```bash
cd ../android
# Ensure JAVA_HOME points to JDK 17+
./gradlew testDebugUnitTest lintDebug assembleRelease --no-daemon
```

On Windows PowerShell:
```powershell
cd ..\android
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease --no-daemon
```

Install the generated release APK via USB or wireless ADB:
```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```
*(Or transfer `app/build/outputs/apk/release/app-release.apk` to your phone and open it to sideload.)*

---

### 4. Step 3 — Pair & Control

1. Plug your flashed **ESP32-S3 SuperMini** into the target computer, laptop, or Android TV USB port.
2. Wait ~1 second until the LED pulses **blue** (USB mounted & ready for BLE).
3. Open **AirDeck S3** on your phone -> **Connect** tab -> grant Bluetooth permission -> tap **Scan for S3 Bridge**.
4. Tap **`S3 HID Bridge`** to pair automatically via BLE **JustWorks** (no PIN entry needed). LED turns steady **emerald** and the app shows a green **`S3 HID Bridge • USB Ready`** pill!
5. Switch cleanly between modes via the bottom bar (portrait), side rail (tablet), or top mode menu (landscape):
   - **Trackpad / Air Mouse:** Toggle **Air Mouse** chip for gyro wrist steering + on-screen **Gyro Sensitivity** slider (`0.4x–3.5x`) + large **LEFT CLICK** / **RIGHT CLICK** pads + **Hold to Pause & Recenter Wrist**. Use the bottom **`Back` / `Fwd` side-arrow buttons** (tap or press-and-hold) for mouse buttons 4 & 5, or drag along the **empty pop-out vertical jog bar** along the right edge (`Reverse Edge Scrollbar` & `Natural Scroll` are persisted in **Connect & Settings** along with **`System` / `Light` / `Dark` / `AMOLED`** theme).
   - **Phone KB:** Type fast vertically using Gboard/swipe/voice dictation, or paste directly with **Paste Clip** / **`Ctrl+C`** / **`Ctrl+V`**.
   - **Keyboard:** Full landscape hardware key matrix (`F1–F12`, modifiers, arrows, clipboard burst).
   - **Gamepad:** Choose **`Generic HID`**, **`Xbox 360 (XInput)`**, or **`PlayStation (DualShock 4)`** from the top dropdown — remembered permanently on both phone & dongle.
   - **Remote:** Navigate Android TV menus, adjust volume/playback, or trigger your phone's camera shutter with volume keys.

---

## 📡 BLE GATT Protocol Reference

Custom Service UUID: `a7e40001-3b72-4a9c-b81d-9c54e8120000`

| Characteristic | UUID | Properties | Purpose |
| :--- | :--- | :--- | :--- |
| **Fast Input** | `a7e40002-...` | `WRITE_NR \| WRITE \| WRITE_ENC` | Latest-wins mouse deltas & live gamepad axis/button state |
| **Reliable Cmd** | `a7e40003-...` | `WRITE \| WRITE_ENC` | Key taps, UTF-8 text bursts, panic release, config & USB profile |
| **Host Status** | `a7e40004-...` | `READ \| READ_ENC \| NOTIFY` | 6-byte USB mount, suspend, Caps/Num/Scroll LED & active USB profile |

| Opcode | Name | Payload |
| :---: | :--- | :--- |
| `0x01` | `OP_MOUSE_MOVE` | `int8 dx, int8 dy, int8 wheel, int8 pan, uint8 buttons` |
| `0x02` | `OP_MOUSE_BUTTONS` | `uint8 buttons` |
| `0x03` | `OP_KB_RAW_REPORT` | `uint8 modifiers, uint8 keys[6]` |
| `0x04` | `OP_KB_TAP` | `uint8 modifiers, uint8 hidKey, uint8 holdMs` |
| `0x05` | `OP_TEXT_BURST` | `uint8 delayMs, utf8[]` *(up to 180 B chunks)* |
| `0x06` | `OP_GAMEPAD_STATE` | `int8 lx, ly, rx, ry, lt, rt, uint8 hat, uint32 buttons` |
| `0x07` | `OP_CONSUMER_CTL` | `uint16 usageId, uint8 action (0=tap,1=press,2=release)` |
| `0x08` | `OP_PANIC_RELEASE` | *(none)* — releases all HID states immediately |
| `0x09` | `OP_CONFIG` | `uint8 ledBrightness, uint8 reserved` |
| `0x0A` | `OP_SET_CONTROLLER_PROFILE` | `uint8 profile (0=Generic, 1=Xbox360, 2=DS4)` |
| `0x0B` | `OP_KB_TAP_REPEAT` | `uint8 modifiers, uint8 hidKey, uint8 holdMs, uint16 count` |
| `0x80` | `OP_HOST_STATUS` *(Notify)* | `uint8 usbMounted, usbSuspended, kbLeds, linkEncrypted, usbProfile, capabilities` |

---

## 🔧 Troubleshooting

- **LED stays amber breathing / PC shows nothing on USB:**
  You are likely using a charge-only USB-C cable without `D+/D-` data wires, or plugged into the wrong port if your board has dual USB ports (make sure it's the native USB-OTG port, wired to `GPIO19`/`GPIO20`).
- **Cannot see a COM port when trying to re-flash:**
  Expected when running `supermini_pure_hid` — USB CDC serial is disabled so Smart TVs and consoles only see HID. Hold **`BOOT` (`GPIO0`)**, tap **`RST`** (or replug USB while holding **`BOOT`**), then run `pio run -t upload`.
- **BLE connects once, then fails after flashing a different device or clearing NVS (`GATT 8 / 62`):**
  Hold **`BOOT`** on the ESP32-S3 for **3 seconds** (until magenta flash) AND tap **Unpair** in the app's **Connect** tab (or Forget `S3 HID Bridge` in Android Bluetooth settings), then re-scan & pair cleanly.

---

## 📁 Repository Structure

```text
airdeck-s3/
├── firmware/                  # ESP32-S3 PlatformIO project (C++20 / Arduino-ESP32 + NimBLE + TinyUSB)
│   ├── platformio.ini         # supermini_dev (CDC+HID) & supermini_pure_hid environments
│   ├── add_fs_include.py      # IDF 5.5 FS header helper for framework-arduinoespressif32
│   └── src/
│       ├── main.cpp           # NVS persistence, loop scheduling, safe profile switch reboot
│       ├── protocol.h         # Binary BLE GATT packets & opcodes
│       ├── usb_profiles.h/.cpp# Generic HID, Xbox 360 XInput (MS OS 1.0), DualShock 4 drivers
│       ├── hid_bridge.h/.cpp  # FreeRTOS command/text queues & USB HID execution
│       ├── ble_hid_server.*   # NimBLE GATT server + JustWorks bonding
│       └── status_hardware.*  # GPIO48 RGB status LED & GPIO0 BOOT button
├── android/                   # Kotlin + Jetpack Compose Material 3 Android app (API 26–36)
│   └── app/src/
│       ├── main/kotlin/.../
│       │   ├── ble/           # BleHidClient, HidProtocol, AirMouseMath, TrackpadMath, GamepadMath
│       │   ├── data/          # DataStore SettingsRepository
│       │   └── ui/            # Navigation 3 scaffold, Trackpad + AirMouse, PhoneKB, LandscapeKB, Gamepad, Remote, Connect
│       └── test/kotlin/.../   # JVM unit tests (HidProtocolTest, TrackpadAndGamepadMathTest, BridgeBackStackTest)
├── docs/images/               # Curated hardware photo & Material 3 demo screenshots
└── LICENSE                    # MIT License
```

## 📄 License

Distributed under the [MIT License](LICENSE).
