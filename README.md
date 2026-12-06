# RYUKO REMOTE Android Target

Native Kotlin Android target for the RYUKO REMOTE pairing flow.

The app requests Internet access only, stays visibly open during pairing, and requires explicit approval for every host request. It does not capture the screen, send input, transfer files, or control the device.

## Build

Open this directory in Android Studio with JDK 17+, or run:

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
