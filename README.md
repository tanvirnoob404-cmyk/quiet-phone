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

## Status
Code written 2026-12-11. Not compiled yet: the Android SDK couldn't be downloaded in the build
environment. It needs a build with Android Studio or a GitHub Actions workflow before it can be installed.
