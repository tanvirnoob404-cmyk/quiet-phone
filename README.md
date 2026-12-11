# Quiet Phone (first version, not built yet)

An Android app that reads notifications from WhatsApp, Instagram, Facebook, Messenger and Gmail,
sorts each one against rules you write in plain words, and:

- **Important:** shows one clear alert that opens the original app.
- **Can wait / ignore:** removes it from the notification shade and keeps it in a list, with a quiet
  "N can wait" summary every 3 hours.

Sorting happens in two layers:
1. **On the phone (free, private):** names you list as "always important" alert at once.
2. **Claude (optional, off by default):** everything else is sent to the Claude API with your rules.
   This sends the sender name and message preview to Anthropic and needs your own API key.
   If Claude can't be reached, the notification is held, not lost.

Best results: in Android settings, set WhatsApp, Instagram, Facebook and Gmail notifications to Silent,
so only Quiet Phone's own alerts make a sound.

## Files
- `FilterService.kt` reads notifications (Android NotificationListenerService).
- `Classifier.kt` VIP check, then the Claude call (model and effort set here; effort LOW).
- `HeldStore.kt` held items, kept in a file on the phone.
- `DigestWorker.kt` the summary every 3 hours.
- `MainActivity.kt` the one settings screen.

## Version 0.2
- **Blocking:** an Accessibility service sends you to the home screen when Instagram, Instagram Lite,
  Facebook, Facebook Lite or Messenger opens, and makes Chrome go back on instagram.com, facebook.com
  or messenger.com. It only works while it's turned on in Accessibility settings.
- **Inbox and replies:** every sorted message is kept in Quiet Phone (Important / Can wait).
  Where the app put a Reply button on its notification (usually WhatsApp, Messenger, Instagram DMs),
  you can answer from Quiet Phone. Gmail, Facebook posts and comments can't be answered this way,
  and messages from before a phone restart can't be answered either.
- **Fixed signing key:** from this version, new builds install over the old one.

## Status
Builds on GitHub Actions on every push to main; the app file is on the "latest" release page.
