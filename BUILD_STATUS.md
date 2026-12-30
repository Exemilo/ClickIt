# Build and validation status

- [x] Source archive extracted and inventoried.
- [x] Fixed Wi-Fi TLS certificate lifetime: the temporary certificate files
  now remain available for the full receiver lifetime.
- [x] Added Python tests for IPv4/IPv6 endpoint parsing, token rejection and
  authenticated mouse/gamepad frame handling.
- [x] Added a JVM smoke test for HID report encoding.
- [x] Added GitHub Actions checks.
- [ ] Android APK rebuild: requires Android SDK Platform 35 and Build Tools
  35.0.0. The current execution environment does not contain the Android SDK.
- [ ] Hardware validation: needs the target Android device and Windows PC.
- [ ] Add a project license after the owner chooses the intended terms.

The supplied `ClickIt-2.8.apk` and `ClickIt.apk` are preserved separately in
`prebuilt/` as historical binaries. They are not represented as builds of
the repaired source snapshot.
