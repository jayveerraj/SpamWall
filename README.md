# SpamWall

An offline spam call blocker for Android. Block single numbers, whole number series
(`+91 140*`) or entire countries (`+92*`) with one rule, and subscribe to shared rule lists
hosted on GitHub. Every call is checked on the phone, without internet, so spam doesn't slip
through when you're offline.

SpamWall doesn't replace your phone app. It works next to any dialer (Fossify Phone, Google
Phone, Samsung...) as Android's **Caller ID & spam app**.

## Features

- **Rules without syntax**: pick *One number*, *Starts with*, *Ends with*, *Contains* or *Whole
  country*, type the digits, and see what the rule will match before saving. *Advanced* takes a
  pattern with wildcards or a regular expression.
- **Three actions**: *Block* (rejected, the phone never rings), *Silence* (shows on screen
  without ringing), *Allow* (always rings, overrides everything else).
- **Subscribed lists**: CSV or plain-text lists from any https address, refreshed daily in the
  background (only when changed, using ETags), checked offline.
- **Contacts always ring**: Android never sends calls from your contacts to a screening app
  that doesn't read contacts, and SpamWall doesn't ask for that permission.
- **Optional switches**: block hidden numbers, block spoofed caller IDs (STIR/SHAKEN,
  Android 11+), let a blocked number ring if it calls again within 5 minutes (emergencies).
- **History** of blocked and silenced calls, with one-tap *Always allow* / *Always block*.
- **Test a number** to see which rule would catch it.
- Fail-safe: if SpamWall can't decide within Android's 5-second limit, the call rings.

Requires Android 10 or newer. Only permission: internet, used solely to download the lists you
subscribe to.

## Rule syntax

The rule editor writes these patterns for you; you only need the syntax for rule lists and the
editor's *Advanced* option.

Numbers are matched in international form, so always include the country code.
Spaces, dashes, dots, brackets and `+` are ignored.

| Rule                | Matches                                                   |
|---------------------|-----------------------------------------------------------|
| `+91 98765 43210`   | exactly this number                                       |
| `+91 140*`          | every number starting with +91 140                        |
| `+92*`              | every number from Pakistan                                |
| `+91 98765 432??`   | `?` is exactly one digit: +91 98765 43200 to 43299        |
| `+91 98*000`        | `*` in the middle: any digits                             |
| `/^92\d{10}$/`      | regular expression on the digits (no `+`), between slashes |
| `*`                 | every number not in your contacts                         |

When several rules match, the strongest action wins: **Allow > Block > Silence**.

## Rule lists

A list is a text file at an https address. Lines starting with `#` are comments. The header
line is optional; without it the columns are `pattern,action,label`, and a missing action
means `block`. A file with one number per line is therefore a valid list.

```csv
# My list
pattern,action,label
+91 140*,block,Telemarketing series
"/^92\d{2,5}$/",silence,"Quoted, because it contains a comma"
+91 98765 43210
```

The repository hosts [lists/india.csv](lists/india.csv); add it from the *Lists* tab.
Lists are limited to 10 MB and 200,000 rules.

### Contributing to the lists

Only **number series and ranges** that are spam by definition go into the shared lists, such
as series a regulator reserves for telemarketing. Individual people's numbers don't: numbers
are personal data, they get reassigned, and scammers spoof innocent people's numbers. Keep
those in your own rules. Pull requests changing a list must explain the source for each series.
The unit tests check that every list in `lists/` parses without errors.

## Not covered (yet)

- **WhatsApp and other internet calls** don't go through Android's call screening, so no
  call-screening app can block them. Planned: reading the incoming-call notification. Until then,
  use WhatsApp → Settings → Privacy → Calls → *Silence unknown callers*.
- SMS filtering.

## Building

Requires JDK 17+ and the Android SDK (compileSdk 37).

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Release builds on GitHub Actions are signed when the `SPAMWALL_KEYSTORE_BASE64`,
`SPAMWALL_KEYSTORE_PASSWORD` and `SPAMWALL_KEY_ALIAS` secrets are set.

## Releases

Download the newest signed APK: [SpamWall.apk](https://github.com/jayveerraj/SpamWall/releases/latest/download/SpamWall.apk).
Every signed build on `main` replaces the APK in the `latest-build` release; older versions stay
on [GitHub Releases](https://github.com/jayveerraj/SpamWall/releases).

The release signing key must never change: Android only installs an update over an existing
install if it is signed with the same key, so a new key would force users to uninstall first
(losing their rules and lists).

## Credits

- [SpamBlocker](https://github.com/aj3423/SpamBlocker) by aj3423 (MIT). Studying its call screening
  shaped several ideas here: how to read the caller's number, which call response flags to use for
  rejecting, letting repeated callers through, the STIR/SHAKEN check, and reading CSV
  lists as a stream. SpamWall is written from scratch and contains no SpamBlocker code.
- [Fossify](https://github.com/FossifyOrg) Phone, whose wildcard blocking showed how useful
  pattern rules are.

## License

[GPL-3.0](LICENSE)
