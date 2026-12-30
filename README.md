# Click It

Turn an Android phone into a Windows mouse and game controller.

Click It includes:
- Touchpad pointer movement, tap-to-click, two-finger scrolling and mouse buttons.
- Bluetooth HID mouse pairing (phone acts as the HID device).
- Wi-Fi control through an authenticated, locally generated TLS session.
- USB control through ADB reverse.
- Xbox/Nintendo-style controller layout, analog sticks and triggers.
- Optional gyroscope/tilt air-mouse mode and adjustable haptics.

> **Project status:** This repository is based on the source ZIP supplied for
> Click It. The Wi-Fi certificate lifetime defect has been fixed and automated
> protocol/report checks have been added. Hardware behavior still needs to be
> verified on the target Android phone and Windows PC; CI cannot certify
> Bluetooth HID compatibility or Windows input injection.

## Repository layout

```text
ClickIt/
├── src/                 # Native Android Java sources
├── res/                 # App icon resources
├── AndroidManifest.xml
├── usb_receiver.py      # Windows USB/ADB receiver
├── lan_receiver.py      # Windows Wi-Fi/TLS receiver
├── LocalCert.java       # Local TLS certificate export helper
├── install.py           # Android SDK build/sign/install helper
├── tests/               # Python protocol tests + Java report smoke test
└── .github/workflows/   # CI checks
```

## Requirements

**Android build/install**
- Windows 10/11
- Python 3
- JDK 17 or 21 (`java`, `javac`, and `keytool` on `PATH`)
- Android SDK Platform-Tools, Android 35 platform and Build Tools 35.0.0.
  `install.py` can download the SDK command-line tools and requested packages
  after you review and accept Google's SDK terms.

**Windows receiver**
- Windows 10/11
- Python 3
- USB mode: Android Platform-Tools (`adb`) and USB debugging enabled.
- Wi-Fi mode: JDK 17+ (`java` and `keytool`) to create a temporary TLS
  identity. Allow the receiver through Windows Firewall on a private network.
- Optional virtual Xbox controller output: `vgamepad` and its required
  virtual gamepad driver. Without it, the receiver uses keyboard mapping.

## Build the APK

Extract the repository, open a terminal in the `ClickIt` folder, and run:

```bat
MAKE-APK.cmd
```

Or run `python install.py --apk-only` after installing the requirements.
The build script compiles the Java sources with the Android SDK, packages
resources, aligns and signs the APK with a local development key. The key is
stored under the Windows user's local application data and should not be
committed or shared.

To install over USB, enable Developer options → USB debugging, connect the
unlocked phone, approve the debugging prompt, then run:

```bat
INSTALL-ON-PHONE.cmd
```

## Connect over Bluetooth

1. Install and open Click It on the phone.
2. Tap **Pair computer** and allow the Nearby devices permission.
3. On Windows, open **Settings → Bluetooth & devices → Add device → Bluetooth**.
4. Select the phone and confirm the pairing prompt.
5. Keep Click It in the foreground while using it.

Bluetooth HID availability varies by phone firmware. The phone must support
Android's Bluetooth HID Device profile.

## Connect over Wi-Fi

1. Put the phone and Windows PC on the same private Wi-Fi network.
2. Run `Click It Wireless.cmd` on Windows.
3. Allow the receiver on the private network if Windows Firewall asks.
4. In Click It, open **Settings → Wi-Fi**, enter the one-time code printed by
   the receiver, then tap **Connect**.
5. If discovery fails, enter the PC's Wi-Fi IPv4 address in the optional
   address field.

The receiver listens on UDP and TCP port `43927`. Guest networks or router
client isolation may prevent devices from reaching one another. The receiver
generates a fresh authentication code and TLS certificate each time it starts.
Do not share the code while a session is active.

## Connect over USB

1. Enable USB debugging and approve the PC.
2. Run `Start Click It.cmd` on Windows.
3. Keep the receiver window and Click It open on the phone.
4. The launcher installs the included APK if the expected app version is not
   installed, then creates an ADB reverse tunnel to the phone.

## Tests

```bash
python -m compileall -q .
python -m unittest discover -s tests -p "test_*.py" -v
mkdir -p build/classes
javac -d build/classes src/Reports.java tests/ReportsSmokeTest.java
java -cp build/classes dev.inkremote.mouse.ReportsSmokeTest
```

GitHub Actions runs these checks on pushes and pull requests. They test the
Python receiver protocol and the pure Java HID report encoder; they do not
replace real-device testing.

## Security and privacy

- Wi-Fi mode is local-network only and uses a one-time code plus TLS
  certificate pinning.
- USB mode uses ADB reverse and a per-session random token.
- The app does not require an account or cloud service.
- Do not commit signing keys, private certificates, session codes or tokens.
- Run the receiver only on trusted private networks.

## Licensing

No license was included in the supplied source archive. Until the project
owner adds a license, GitHub visitors should treat the code as **all rights
reserved** and should not assume reuse or redistribution is permitted.
