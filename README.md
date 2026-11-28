# SMSentry Android

**SMSentry** is a Persian-first Android SMS inbox and offline spam-filtering project built with Kotlin and Jetpack Compose.

## Current development build (0.3.0)

- Conversation-style inbox grouped by Android SMS thread
- Search across sender/number and message preview
- Conversation screen with incoming and outgoing SMS bubbles
- New-message FAB and three-dot overflow menu
- Contact picker with search, multi-select, and group SMS sending
- Separate settings screen
- Persian / English interface with RTL/LTR switching
- Light, black, navy, and translucent navy themes
- Import custom TTF/OTF fonts from device storage (e.g. Vazirmatn, Shabnam, Sahel, Estedad); fonts are not bundled in this repository
- Local allow/block rules for sender numbers, short codes, words, and phrases
- Offline classifier with Persian/Arabic character and digit normalization
- OTP and banking/transaction protection heuristics
- Opt-in local OTP extraction and clipboard copy
- Reapply current rules to existing inbox SMS; blocked items are quarantined before removal
- Recoverable local quarantine, capped at 100 messages
- GitHub Actions build and unit tests

## Safety and limitations

- SMSentry must be selected as the default SMS app for the main SMS delivery/filter path and full SMS Provider access.
- Full MMS retrieval, decoding, and conversation support are not complete. Keep your previous SMS app as default if MMS is important.
- Re-filtering existing messages is bounded by available quarantine space. Messages that cannot be safely quarantined remain in the inbox; the app does not intentionally delete them.
- Filtering is rule-based and offline. No spam classifier can guarantee perfect accuracy; review the quarantine before permanently deleting anything.
- OTP clipboard copying is opt-in. Android may show clipboard notices or restrict background clipboard access depending on version.
- Custom font files are imported by the user from a local document picker and stored in app-private storage. The project does not redistribute font binaries.
- CI build/test is not a substitute for testing on a physical Samsung/Android device. Delivery reports, carrier behavior, MMS, dual-SIM routing, and Android default-role behavior still require device tests.

## Build

Open the repository in Android Studio and sync Gradle. CI uses JDK 17, Gradle 8.9, Android SDK 35, and runs:

```bash
gradle assembleDebug testDebugUnitTest
```

A debug APK is uploaded as a GitHub Actions artifact after successful build and tests.

## Privacy

See [PRIVACY.md](PRIVACY.md).

SMS content, contact data, rules, and quarantine are processed locally. The app currently does not request the Internet permission and does not upload SMS content. Android backup is disabled to avoid silently backing up private quarantine data.

## License

MIT for project source code. Font files are not included; use fonts whose license permits installation and embedding.
