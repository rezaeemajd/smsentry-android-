# SMSentry Privacy Notes

SMSentry is an early-stage open-source Android SMS application.

## Data processed on the device

- Incoming SMS sender and body are read to classify the message and, when SMSentry is the default SMS app, write accepted messages to the Android SMS Provider.
- User allow/block rules are stored in app-private preferences.
- Blocked SMS messages are stored in an app-private local quarantine, limited to the latest 100 items.
- OTP extraction runs locally. Clipboard copying is disabled by default and only runs after the user enables it.

## Network and backup

The current Android manifest does not request the Internet permission. SMSentry does not send SMS content to a remote service.

Android Auto Backup is disabled in the current manifest to avoid unintentionally backing up the local quarantine. A future manual export/backup feature should be user-initiated and clearly explain what is exported.

## Permissions

SMS-related permissions are necessary for default SMS handling, reading the inbox, and sending text messages. The user must choose SMSentry as the default SMS app for system SMS delivery and provider writes to work.

## Limitations

This is a development build, not a production release. MMS handling, complete conversation management, and a formal release privacy review are not complete. Do not select SMSentry as the default app if you rely on MMS until MMS support is implemented and tested.

This document is a project privacy summary, not a legal privacy policy or Play Store compliance statement.
