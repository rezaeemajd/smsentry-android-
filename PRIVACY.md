# SMSentry Privacy Notes | یادداشت حریم خصوصی SMSentry

SMSentry is an open-source Android SMS application. This document describes the current app behavior; it is not a legal privacy policy or a Play Store compliance statement.

SMSentry یک برنامهٔ متن‌باز پیامک اندروید است. این سند رفتار فعلی برنامه را توضیح می‌دهد و جایگزین سیاست حقوقی حریم خصوصی یا تعهدات Google Play نیست.

## Data processed on-device | داده‌های پردازش‌شده روی دستگاه

- SMS sender, body, timestamp and status may be read to display conversations, apply local rules and write accepted messages to the Android SMS Provider.
- User allow/block rules are stored in app-private preferences.
- Blocked messages are kept in an app-private quarantine (up to 100 items) for recovery.
- OTP extraction and heuristic classification run locally.
- Clipboard copying of OTP is disabled by default and occurs only after the user explicitly enables it.
- Custom fonts selected by the user are copied to app-private storage.

- فرستنده، متن، زمان و وضعیت پیامک برای نمایش گفتگو، اجرای قوانین محلی و ذخیرهٔ پیام‌های پذیرفته‌شده در SMS Provider اندروید پردازش می‌شوند.
- قوانین مجاز/مسدود در تنظیمات خصوصی برنامه ذخیره می‌شوند.
- پیام‌های مسدود در قرنطینهٔ خصوصی برنامه (حداکثر ۱۰۰ مورد) برای بازیابی نگهداری می‌شوند.
- استخراج OTP و طبقه‌بندی heuristic روی خود دستگاه انجام می‌شود.
- کپی OTP در کلیپ‌بورد به‌طور پیش‌فرض خاموش است و فقط با فعال‌سازی صریح کاربر انجام می‌شود.
- فونت‌های سفارشی در فضای خصوصی برنامه کپی می‌شوند.

## Network and backup | شبکه و پشتیبان‌گیری

The app currently declares network-related permissions for carrier MMS transport and connectivity handling. It does not implement a remote service for uploading message content or filtering rules. MMS may use carrier data/APN connectivity to send or retrieve multimedia messages.

Android Auto Backup is disabled to avoid silently backing up private quarantine data. CSV export is user-initiated and lets the user choose a destination; exported files may contain sensitive message contents and should be protected.

برنامه برای ارتباط MMS با شبکهٔ اپراتور و بررسی اتصال، مجوزهای شبکه را اعلام می‌کند؛ اما سرویس راه‌دور برای بارگذاری متن پیام یا قوانین فیلتر پیاده‌سازی نشده است. MMS ممکن است برای ارسال/دریافت رسانه از اینترنت سیم‌کارت و APN اپراتور استفاده کند.

Android Auto Backup برای جلوگیری از پشتیبان‌گیری ناخواسته از قرنطینه خاموش است. خروجی CSV با اقدام کاربر و انتخاب مقصد ذخیره می‌شود و ممکن است اطلاعات حساس پیام‌ها را شامل شود؛ فایل خروجی را محافظت کنید.

## Permissions | مجوزها

SMS permissions are used for default SMS handling, inbox access and sending. Contacts permission is used only for contact selection. Phone-state access supports listing SIM subscriptions where Android permits it. Notifications are used for app notifications.

مجوزهای SMS برای مدیریت پیامک پیش‌فرض، دسترسی به صندوق و ارسال استفاده می‌شوند. مجوز مخاطبان فقط برای انتخاب مخاطب است. دسترسی وضعیت تلفن برای نمایش سیم‌کارت‌ها در نسخه‌های سازگار Android استفاده می‌شود. اعلان‌ها برای اعلان‌های برنامه هستند.

## MMS status and limitations | وضعیت MMS و محدودیت‌ها

MMS composition supports multiple media parts, but actual sending/receiving depends on Android, carrier/APN configuration, SIM and device-specific behavior. This has not been validated across all carriers and devices. A queued send is not a delivery receipt. Keep an alternative SMS app available until you have tested your carrier setup.

ساخت پیام MMS چندپیوستی پیاده‌سازی شده، اما ارسال و دریافت واقعی به Android، تنظیمات APN، اپراتور، سیم‌کارت و دستگاه وابسته است و هنوز در همهٔ ترکیب‌ها آزمایش نشده. ثبت درخواست ارسال به معنی تأیید تحویل نیست. تا تست اپراتور خود، برنامهٔ پیامک جایگزین را نگه دارید.

## Contact | ارتباط

Developer / توسعه‌دهنده: **Amir Majd (امیر مجد)**  
Repository / مخزن: https://github.com/rezaeemajd/smsentry-android-
