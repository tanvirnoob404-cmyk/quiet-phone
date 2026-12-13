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

## Version 0.3
- **Focus hours:** set a start and end time. In between, every app except Quiet Phone, the Phone app,
  the home screen, the keyboard and the apps you tick is sent back to the home screen. Settings and the
  Play Store are closed too, so the blocker can't be turned off or the app removed until focus ends.
  Quiet Phone's own settings are locked while focus is on. Instagram and Facebook stay blocked all day.
- **Limits:** restarting the phone in safe mode turns off all downloaded apps, Quiet Phone included.

## Version 0.4
- Blocks Instagram and Facebook in any form: any app whose package name or app name contains
  Instagram or Facebook (clones, Lite and other versions), plus Messenger.
- Also checks the address bar of Brave, Edge, Samsung Internet, Opera, Firefox, Mi Browser and the Oppo/Realme browser.
- The Setup section now says whether the blocker is actually running, which Instagram and Facebook apps
  it found, and which apps it saw opening, to help find out why something isn't blocked.

## Version 0.5
- Quiet Phone never sends anything on its own. A reply goes out only after you type it, tap Send,
  and tap Send again on a screen that shows who it goes to and the exact words. Claude only sorts
  messages; it never writes or sends replies.

## Version 0.6
- **New look:** a home screen with a status card and message cards, and a separate Settings page.
- **Clearer times:** 12-hour times with AM/PM, scroll-wheel pickers, a line that says how long focus lasts,
  and a check before saving new focus hours.
- **Protection:** while on, Quiet Phone closes its own App info page, its uninstall screen, its Accessibility
  page and the device admin page. Switching it off takes 15 minutes. While it's on, the all-day
  Instagram and Facebook block can't be switched off.
- **Uninstall guard:** optional device admin; Android won't uninstall Quiet Phone while it's on.
- **Can't be prevented:** safe mode, a factory reset, or a computer with USB debugging.

## Version 0.7
- **App icon:** a crescent moon with two small stars on deep teal (also used for Quiet Phone's notifications).
- **Home screen:** greeting, a hero card with a progress bar and time left during focus, three numbers
  (need you, can wait, distractions stopped today), a "Focus now" card for 30 minutes, 1 hour or 2 hours,
  a segmented Important / Can wait switch, and message cards with a coloured initial for each app.

## Version 0.8
- **Ask:** type a question like "who messaged me on Instagram today?" or "did Arman message me?".
  Answered on the phone from the messages Quiet Phone kept (which app, today / yesterday / last hour / this week,
  who, how many). If Claude sorting is on, Claude answers instead, using up to a week of kept messages.

## Version 0.9

- Short Instagram and Facebook breaks: a few a day (1 to 5), 5, 10 or 15 minutes each, only after a time you pick (6:00 PM by default).
- Start a break from the home page. It ends by itself, or tap End break now. No breaks during focus.
- While protection is on, break settings can only get stricter.

## Version 0.10

- Money apps are never touched: bKash, Nagad, Rocket, Upay, Tap, CellFin, banks, wallets and Pay apps. Quiet Phone doesn't read, keep, show, sort or send their notifications, and the blocker ignores them on screen, even during focus.
- Any message that looks like a one-time code, PIN or money alert is left alone in its own app: not kept, not sorted, not sent to Claude.
- Old kept messages that match are deleted when the app opens.
- Settings > Never touched lets you add more names, like your bank.

## Version 0.11

- Messenger is no longer blocked all day, and messenger.com opens in the browser. Only Instagram and Facebook stay blocked.
- During focus hours Messenger closes like any other app, unless you tick it under Apps allowed during focus hours.

## Version 0.12

- New look: dusk colours, softer cards, and a bar at the bottom with Today, Ask and Settings.
- New icon: a glowing crescent moon over a dusk sky and hills.
- Settings are grouped into sections that open when you tap them.
- Breaks work at any time of day. You still choose how many a day and how long.
- Fixes text running under the status bar on Android 15.

## Version 0.13

- Paper and ink look, like a small e-ink screen: black outlined cards and bold black type.
- The Today page opens with a status screen: "All quiet" with the moon, or "Needs attention, N need you now".
- Messages are rows marked PASS (needs you) or wait. Tap a row to read it all and reply.
- Settings: "What I care about" in plain words, and "Apps to include" switches for WhatsApp, Messenger, Instagram, Facebook and Gmail.

## Version 0.14

- Fix: with protection on, longer or extra breaks were thrown away on Save. Now they start 15 minutes after you save, the same wait as switching protection off. Shorter or fewer breaks still start at once.
- The Short breaks section shows what's in use now and any change that's waiting.

## Status
Builds on GitHub Actions on every push to main; the app file is on the "latest" release page.
