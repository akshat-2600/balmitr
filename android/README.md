# Android data-layer scaffold — Week 3

This Week 3 scaffold contains a Compose welcome screen, navigation, presentation-only login and Student 2's data foundation. Authentication, sync and real API endpoints are not implemented. It is not ready for real child data.

Use JDK 17, Android SDK 35 and Gradle 8.9. From `android/`, run `gradle assembleDevDebug lintDevDebug testDevDebugUnitTest`. Instrumented Room tests require an Android emulator/device: `gradle connectedDevDebugAndroidTest`. A Gradle wrapper has not been generated because Gradle was unavailable in the authoring environment.

The dev flavour points to `10.0.2.2:8000` for an Android emulator. The current backend Compose port is bound to the host loopback address; verify emulator-to-host access in your setup. A physical phone needs a separately configured reachable development server and network policy. Only debug builds permit cleartext HTTP for local development; do not send real child data or credentials over it. A production flavour with HTTPS must be designed before release.

Room currently includes minimal User, Centre and Child entities only. Outbox/sync, migration strategy and secure credential storage are not implemented. DataStore is for non-sensitive preferences, not tokens. Network logging is disabled to avoid exposing child data and credentials. API calls and token refresh are Week 4 work.
