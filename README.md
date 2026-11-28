# SMSentry Android

Persian-first SMS organizer and spam-filtering project for Android. Initial scaffold only; automatic filtering and complete default-SMS provider behavior are not yet implemented.

## Current status

- Compose-based RTL starter UI
- OTP extraction helper with Persian/Arabic digit normalization
- SMS receiver scaffold and optional clipboard copy preference
- GitHub Actions debug build workflow

**Not production-ready:** This starter has not been built or device-tested. Do not rely on it to block spam or handle OTPs until the SMS role, provider integration, rules engine, and tests are completed.

## Build

Open in Android Studio and run the Gradle sync/build. GitHub Actions builds a debug APK on pushes and pull requests.

## Planned milestones

1. Correct Android default SMS role and SMS_DELIVER/provider integration
2. Persistent inbox, sender allow/block rules, keyword rules, and filtering explanations
3. OTP parsing with user-controlled auto-copy and privacy controls
4. Persian normalization, unit/instrumentation tests, export/backup, and release pipeline
