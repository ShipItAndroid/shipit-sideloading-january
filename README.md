# Key Check: is the build you ship the build you registered?

A small demo app for the Ship It Android video *Sideloading Changes Worldwide in January. What Breaks for Developers*.

Android developer verification requires apps on certified devices to be registered by a verified developer. Registration is "a formal, verifiable link between your app's unique package name and signing keys" ([guide](https://developer.android.com/developer-verification/guides)). Per the same guide, an unregistered app "can only be installed or updated when the advanced flow is enabled or by using ADB."

Here is the failure teams hit. The release key is registered, but the APKs that testers and customers actually receive are signed with a different key: a CI key, a laptop debug key, or an old key nobody tracks. The package name is registered. That build is not.

## What the app does

The app reads its own facts from the platform:

- **Package name**: `Context.packageName`
- **Signing certificate SHA-256**: `PackageManager.GET_SIGNING_CERTIFICATES` → `PackageInfo.signingInfo` → `SigningInfo.getSigningCertificateHistory()`, using the last entry, which is the current signer. Multi-signer APKs use `getApkContentsSigners()` instead.
- **Install source**: `PackageManager.getInstallSourceInfo()`, which gives the installer, the initiator and `getPackageSource()` (API 33+).

It then compares the package name and SHA-256 with `assets/registration.json`, a bundled file that stands in for your registration in the Android Developer Console.

| Flavor | Registration record | Result |
|---|---|---|
| `broken` (`dev.shipit.sideloadingjanuary.broken`) | Release key only. This is a hand-written, clearly labeled placeholder in `app/src/broken/assets/registration.json`. | **KEY NOT REGISTERED** (red) |
| `fixed` (`dev.shipit.sideloadingjanuary.fixed`) | Release key **plus** the key this build is actually signed with. The second key is generated at build time by `RegistrationRecordTask` in `app/build.gradle.kts`, from the same keystore Gradle signs with. | **KEY REGISTERED** (green) |

The fix mirrors what Google documents: "The Android Developer Console lets you add and verify multiple signing keys for a single package" ([FAQ](https://developer.android.com/developer-verification/guides/faq)). The other option is to sign every distributed build with the key you registered. **Show what to register** displays the exact package name and SHA-256 to enter, and **Copy registration details** copies them.

## What this demo does not show

There is no system install block in this app. Enforcement runs in a Google system service on certified devices. It starts with installs from participating stores in Brazil, Indonesia, Singapore and Thailand on Sep 30, 2026, and expands globally in 2027. It can't be triggered on demand on an emulator. The app never draws or imitates system UI. Every verdict is the app's own check, and the screen says so. See `notReproducible` in `manifest.json`.

## Build and run

Requirements: JDK 17+ and Android SDK 37.

```sh
./gradlew assembleBrokenDebug assembleFixedDebug
adb install -r app/build/outputs/apk/broken/debug/app-broken-debug.apk
adb install -r app/build/outputs/apk/fixed/debug/app-fixed-debug.apk
```

Open **Key Check (broken)** and you'll see the red verdict. Open **Key Check (fixed)** and you'll see the green one. Both show "Installed via: ADB / shell", because Google's FAQ says "Apps installed using ADB won't require verification."

To see the SHA-256 for your own builds, which is the value you register, run:

```sh
./gradlew :app:signingReport
```

## Files worth reading

- `app/src/main/java/dev/shipit/demo/RegistrationCheck.kt` reads the signing key, the install source and the registration record.
- `app/src/broken/assets/registration.json` is the broken record: release key only.
- `app/build.gradle.kts` (`RegistrationRecordTask`) is the fix: the record includes the key the build is actually signed with.
- `app/src/main/java/dev/shipit/demo/MainActivity.kt` is the Compose UI (dark theme, large text).

## Sources

- https://developer.android.com/developer-verification
- https://developer.android.com/developer-verification/guides
- https://developer.android.com/developer-verification/guides/faq
- https://developer.android.com/reference/android/content/pm/SigningInfo
- https://developer.android.com/reference/android/content/pm/InstallSourceInfo
