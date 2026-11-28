# SMSentry Android

**SMSentry** is a Persian-first Android SMS inbox and offline filtering app built with Kotlin and Jetpack Compose.

## وضعیت پروژه | Project status

**Current baseline: 0.3.1 release candidate.** The current repository includes an SMS conversation inbox, contact-based compose, local filtering, quarantine, themes and Persian/English UI. The advanced features tracked in [Roadmap issue #1](https://github.com/rezaeemajd/smsentry-android-/issues/1) are still under implementation and must not be treated as shipped.

### قابلیت‌های فعلی | Current features
- صندوق پیامک گفتگو محور بر پایهٔ Android SMS Provider
- جست‌وجو در شماره، فرستنده و پیش‌نمایش پیام
- نمایش پیام‌های ورودی و خروجی و پاسخ در گفتگو
- نوشتن پیام جدید، انتخاب مخاطب، چندگیرنده و پیامک گروهی
- رابط فارسی/انگلیسی با RTL/LTR
- پوسته‌های روشن، مشکی، سرمه‌ای و سرمه‌ای شیشه‌ای
- واردکردن فونت TTF/OTF از فایل محلی؛ فونت‌ها در مخزن قرار ندارند
- قوانین محلی مجاز/مسدود برای شماره، سرشماره، واژه و عبارت
- طبقه‌بندی آفلاین و محافظت heuristic از OTP و پیام‌های بانکی
- کپی خودکار OTP با رضایت صریح کاربر
- بررسی دوبارهٔ پیام‌های موجود و قرنطینهٔ قابل‌بازیابی (حداکثر 100 مورد)

## محدودیت‌ها و ایمنی | Safety and limitations
- برای مسیر اصلی دریافت/فیلتر و دسترسی کامل به SMS Provider، SMSentry باید برنامهٔ پیامک پیش‌فرض باشد.
- دریافت، دانلود، رمزگشایی و ارسال کامل MMS هنوز تکمیل و روی دستگاه واقعی تأیید نشده است. تا آن زمان اگر MMS مهم است، برنامهٔ پیامک قبلی را پیش‌فرض نگه دارید.
- فیلترها محلی و مبتنی بر قانون/heuristic هستند؛ تشخیص اسپم قطعی نیست. قبل از حذف دائمی قرنطینه را بررسی کنید.
- پیام‌هایی که به دلیل پر بودن قرنطینه نمی‌توان امن ذخیره کرد، نباید از صندوق حذف شوند.
- محتوای پیام، مخاطب، قوانین و قرنطینه به سرور ارسال نمی‌شود. برنامه فعلاً مجوز INTERNET ندارد.
- هشدار Play Protect باید بر اساس علت واقعی و بررسی امضا/مجوزها رسیدگی شود؛ هرگز از کاربر نخواهید حفاظت امنیتی را خاموش یا هشدار را دور بزند.

## Build debug
Requirements: JDK 17, Gradle 8.9, Android SDK Platform 35.

```bash
gradle assembleDebug testDebugUnitTest
```

Debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk` and uploaded as a CI artifact.

## Signed release | انتشار نسخهٔ امضاشده
The repository workflow supports an optimized, signed release APK and publishing it to GitHub Releases when a `v*` tag is pushed. The private signing keystore is intentionally **not** committed to this public repository.

Configure these repository Actions secrets using your private signing kit:
- `RELEASE_KEYSTORE_BASE64`
- `RELEASE_KEYSTORE_PASSWORD`
- `RELEASE_KEY_ALIAS`
- `RELEASE_KEY_PASSWORD`

Then push a version tag, for example:

```bash
git tag v0.3.1
git push origin v0.3.1
```

The release workflow builds the optimized APK, verifies its signature with `apksigner`, generates a SHA-256 checksum, and attaches both files to the GitHub Release. **Never upload the keystore or passwords to the repository.** Back up the private key in multiple secure offline locations. Android app updates require the same signing certificate; losing the key prevents updates under the same package identity.

Private signing kit is delivered separately to the repository owner. Do not share it publicly.

## MMS and default SMS app
The app declares SMS/MMS receiver and compose intent filters, but intent declarations alone do not constitute full MMS implementation. Full MMS requires carrier/APN-compatible retrieval, PDU parsing, media storage/display and sending support, plus physical-device validation.

## حریم خصوصی | Privacy
See [PRIVACY.md](PRIVACY.md). Android backup is disabled to avoid silently backing up private quarantine data. Custom fonts are stored in app-private storage and are not redistributed.

## نقشهٔ راه | Roadmap
Track implementation, testing and release readiness in [Issue #1](https://github.com/rezaeemajd/smsentry-android-/issues/1).

## License
MIT for project source code. Font files are not included; use fonts whose license permits installation and embedding.
