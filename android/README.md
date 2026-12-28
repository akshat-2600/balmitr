# BalMitr Android 1.0.0

Use synthetic data only. Install JDK 17, Android SDK 35, build tools and platform
tools. The Gradle wrapper pins 8.9. Configure ANDROID_HOME or local.properties.
Use Android 7.0 or later. Run in PowerShell from android/.

## Development and regression

```powershell
.\gradlew.bat --version
.\gradlew.bat assembleDevDebug assembleDevDebugAndroidTest lintDevDebug testDevDebugUnitTest -PbalmitrUsbBackend=true
adb -d reverse tcp:8000 tcp:8000
.\gradlew.bat connectedDevDebugAndroidTest -PbalmitrUsbBackend=true
```

The dev package is org.balmitr.app.dev. Use a dedicated unlocked device.
Omit USB forwarding and the USB property for the emulator's 10.0.2.2 backend.
The development app can compile without Firebase. For sign-in place the
matching client configuration in app/google-services.json. For staging builds
with both variants enabled, supply separate dev and staging client configs.

## Signed college release

Keep the existing org.balmitr.app.staging Firebase identity, SHA fingerprints
and original signing key so the update preserves installed data. Copy the
staging client file privately to app/src/staging/google-services.json.
Set BALMITR_STORE_FILE (absolute path outside Git), BALMITR_STORE_PASSWORD,
BALMITR_KEY_ALIAS and BALMITR_KEY_PASSWORD in the current private session.
Never commit these values, private keys or Firebase configuration.

```powershell
.\gradlew.bat --no-daemon assembleStagingRelease lintStagingRelease testStagingReleaseUnitTest '-PbalmitrStagingHost=balmitr.duckdns.org'
$apk = '.\app\build\outputs\apk\staging\release\app-staging-release.apk'
$signer = Read-Host 'Full path to SDK build-tools apksigner.bat'
& $signer verify --verbose --print-certs $apk
if ($LASTEXITCODE) { throw 'Signature check failed' }
Get-FileHash -Algorithm SHA256 -LiteralPath $apk
```

Compare the certificate with the trusted Week 14 signing certificate before
running `adb -d install -r $apk`. Stop on mismatch. Do not uninstall to
work around an incompatible signature. Keep the R8 mapping privately with
the APK checksum. No USB forwarding is required for the HTTPS release.

## Runtime design

Navigation Compose opens authentication and the PIN gate. ViewModels expose
observable state to Compose. Repositories coordinate Retrofit and per-account
Room databases. WorkManager rechecks access before sending queued changes.
Keystore-backed encryption covers tokens and bounded offline access caches.
Room files are not independently encrypted. The installed release blocks
screen capture and requires PIN re-entry on backgrounding.

See [the manual](../docs/submission/manual.md) and
[the release process](../docs/submission/deployment.md).
