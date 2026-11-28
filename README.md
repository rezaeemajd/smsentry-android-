# SMSentry Android

**SMSentry** is a Persian-first, privacy-oriented Android SMS application built with Kotlin and Jetpack Compose. It provides a conversation inbox, local message rules, a recoverable quarantine, OTP utilities, and SMS/MMS composition.

**Developer / توسعه‌دهنده:** Amir Majd (امیر مجد)  
**Repository / مخزن:** https://github.com/rezaeemajd/smsentry-android-  
**Package:** `ir.smsentry.app`  
**Current version / نسخه:** `0.3.2` (development release)

---

## فارسی

### امکانات پیاده‌سازی‌شده
- صندوق پیامک گفتگو‌محور با جست‌وجو و نمایش پیام‌های ورودی و خروجی
- نوشتن پیام، انتخاب مخاطب، چند گیرنده و ارسال پیامک گروهی
- انتخاب سیم‌کارت برای ارسال SMS و MMS در دستگاه‌های دو سیم‌کارتهٔ سازگار
- رابط فارسی RTL و انگلیسی LTR
- پوسته‌های روشن، مشکی، سرمه‌ای و سرمه‌ای شیشه‌ای
- واردکردن فونت TTF/OTF از فایل محلی
- قوانین محلی برای شماره/سرشماره و واژه/عبارت‌های مجاز یا مسدود
- طبقه‌بندی آفلاین مبتنی بر قانون و heuristic؛ محافظت احتمالی از OTP و پیام‌های بانکی
- کپی خودکار OTP فقط با فعال‌سازی کاربر
- قرنطینهٔ محلی قابل‌بازیابی و بررسی دوبارهٔ پیام‌های موجود
- انتخاب و حذف گروهی گفتگوها/پیام‌ها و خروجی CSV
- انتخاب چند فایل رسانه‌ای در MMS، پیش‌نمایش تصویر و بازکردن فایل‌های صوتی/ویدئویی/پیوست‌ها

### نکات مهم
- برای دریافت و مدیریت کامل صندوق پیامک، SMSentry باید به‌عنوان برنامهٔ پیامک پیش‌فرض انتخاب شود.
- دریافت/ارسال MMS وابسته به نسخهٔ Android، سیم‌کارت، تنظیمات APN، اپراتور و سازگاری دستگاه است. قابلیت MMS در حال توسعه است و هنوز در همهٔ دستگاه‌ها و اپراتورها تأیید نشده؛ برای پیام‌های مهم، برنامهٔ پیامک قبلی را تا زمان تست نگه دارید.
- درخواست ارسال SMS/MMS با ثبت درخواست در سیستم یکسان با تأیید تحویل به گیرنده نیست؛ وضعیت نهایی را اپراتور تعیین می‌کند.
- فیلترها قطعی نیستند؛ قبل از حذف دائمی قرنطینه را بررسی کنید.
- محتوای پیام و قوانین برای طبقه‌بندی به سرور ارسال نمی‌شود. فونت سفارشی و قرنطینه در فضای خصوصی برنامه نگهداری می‌شوند.
- این پروژه جایگزین توصیه‌های امنیتی Android/Play Protect نیست؛ هیچ حفاظتی را برای نصب برنامه خاموش نکنید.

## English

### Implemented features
- Conversation-based SMS inbox with search and incoming/outgoing message display
- Compose SMS, contact picker, multiple recipients and group SMS
- SIM selection for SMS and MMS on compatible dual-SIM devices
- Persian RTL and English LTR interface
- Light, black, navy and glass-navy themes
- Local TTF/OTF font import
- On-device allow/block rules for senders, short codes, words and phrases
- Offline rule/heuristic classification with OTP and banking-message safeguards
- OTP auto-copy only when explicitly enabled
- Recoverable local quarantine and inbox rule recheck
- Bulk conversation/message selection, deletion and CSV export
- Multi-file MMS composition, image previews and external opening of audio/video/other attachments

### Important limitations
- SMSentry must be selected as the default SMS app for full inbox and SMS-provider handling.
- MMS behavior depends on Android version, SIM, APN, carrier and device implementation. MMS is under active development and has not been validated across all carriers/devices. Keep your previous SMS app available until you have tested MMS.
- Submitting an SMS/MMS request is not proof of delivery; delivery status is controlled by the carrier.
- Filtering is heuristic and may produce false positives/negatives. Review quarantine before permanent deletion.
- Message content and filtering rules are not uploaded for classification. Custom fonts and quarantine data are stored in app-private storage.
- SMSentry does not replace Android/Play Protect security checks. Do not disable security protections to install it.

---

## Build / ساخت

Requirements: JDK 17, Gradle 8.9, Android SDK Platform 35.

Debug build and unit tests:

```bash
gradle assembleDebug testDebugUnitTest
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions uploads the debug APK as a temporary workflow artifact.

## Signed release / انتشار نسخهٔ امضاشده

A signed, optimized release is published by GitHub Actions when a version tag matching `v*` is pushed. The signing keystore is private and must never be committed.

Configure these repository Actions secrets:
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Example:

```bash
git tag v0.3.2
git push origin v0.3.2
```

The release job runs `assembleRelease` and `testReleaseUnitTest`, verifies the APK with `apksigner`, creates a SHA-256 checksum, and attaches both to GitHub Releases. The APK must be signed with the same private key used for previous releases to support in-place Android updates.

**Never publish the keystore or passwords.** Back up the private signing key securely offline.

## Project documents / مستندات
- [Privacy notes / حریم خصوصی](PRIVACY.md)
- [Changelog / تغییرات](CHANGELOG.md)
- [Roadmap issue #1](https://github.com/rezaeemajd/smsentry-android-/issues/1)

## License

MIT for project source code. Font files are not bundled; only import fonts whose licenses allow your intended use.
