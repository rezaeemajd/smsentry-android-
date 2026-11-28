# SMSentry Android

**SMSentry** is an early-stage, Persian-first Android SMS app and local spam-filtering experiment. It is built with Kotlin and Jetpack Compose.

## Implemented in the current development branch

- Persian RTL settings UI
- Local allow/block lists for sender numbers and keywords
- Offline rule engine with Persian/Arabic numeral and Arabic character normalization
- Conservative protection for messages that look like OTPs or banking/transaction alerts
- SMS-delivery receiver for the default SMS app
- Rule-based filtering of incoming SMS delivered through `SMS_DELIVER`
- Blocked messages are kept in a local, recoverable quarantine (up to 100 entries), rather than silently discarded
- Basic SMS inbox provider reader and SMS composition/sending flow
- OTP extraction with ambiguity rejection and opt-in clipboard copy
- Unit tests for classification and OTP parsing
- GitHub Actions build/test workflow

## Important limitations

This is **not production-ready**. The Android build and tests have not yet been confirmed on a physical device or by a completed CI run.

- Full MMS retrieval, decoding, and inbox support are not implemented. Keep your existing SMS app as default if MMS is important.
- The current UI is an MVP, not a complete polished conversation-based messaging experience.
- SMS filtering only applies when SMSentry is the system default SMS app and the system delivers messages through `SMS_DELIVER`.
- Spam heuristics are conservative and should be reviewed; no heuristic can guarantee perfect classification.
- OTP clipboard behavior depends on Android version and foreground/background clipboard policy.

## Build

Open the repository in Android Studio and sync Gradle. CI uses JDK 17, Gradle 8.9, Android SDK 35, and runs:

```bash
gradle assembleDebug testDebugUnitTest
```

The GitHub Actions workflow uploads a debug APK only after a successful build.

## Privacy

See [PRIVACY.md](PRIVACY.md) for the project's local-data and permission notes.

The rule engine and quarantine storage operate locally. SMS body and sender are not sent to a remote service by this project. The quarantine is stored in app preferences and currently has a limit of 100 messages.

## Roadmap

1. Finish robust default-SMS-role onboarding and runtime permission handling
2. Implement complete MMS support or explicitly exclude MMS from default-app candidacy
3. Add conversation UI, message status, search, and safe inbox operations
4. Add backup/export and quarantine retention controls
5. Expand Persian spam test corpus and verify on Samsung/Android 13+ devices
6. Complete CI verification, signing, release APK/AAB, and privacy documentation
