# Android data-layer scaffold — Week 3

This Week 3 scaffold contains a Compose welcome screen, navigation, presentation-only login and Student 2's data foundation. Authentication, sync and real API endpoints are not implemented. It is not ready for real child data.

Use JDK 17 and Android SDK 35. From `android/` in PowerShell, run `.\gradlew.bat assembleDevDebug lintDevDebug testDevDebugUnitTest`. Instrumented tests require an Android emulator/device: `.\gradlew.bat connectedDevDebugAndroidTest`. The Gradle wrapper pins version 8.9 and downloads it on first use.

The dev flavour points to `10.0.2.2:8000` for an Android emulator. The current backend Compose port is bound to the host loopback address; verify emulator-to-host access in your setup. A physical phone needs a separately configured reachable development server and network policy. Only debug builds permit cleartext HTTP for local development; do not send real child data or credentials over it. A production flavour with HTTPS must be designed before release.

Room currently includes minimal User, Centre and Child entities only. Outbox/sync, migration strategy and secure credential storage are not implemented. DataStore is for non-sensitive preferences, not tokens. Network logging is disabled to avoid exposing child data and credentials. API calls and token refresh are Week 4 work.
