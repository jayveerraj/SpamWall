# SpamWall

An offline spam call blocker for Android. Block single numbers, whole number series
(`+91 140*`) or entire countries (`+92*`) with one rule, and subscribe to shared rule lists
hosted on GitHub. Every call is checked on the phone, without internet, so spam doesn't slip
through when you're offline.

SpamWall doesn't replace your phone app. It works next to any dialer (Fossify Phone, Google
Phone, Samsung...) as Android's **Caller ID & spam app**. SpamWall doesn't read your SMS itself:
messaging and dialer apps you connect to it use its rules for messages too (see
[Connected apps](#connected-apps)).

## Features

- **Rules without syntax**: pick *One number*, *Starts with*, *Ends with*, *Contains*, *Whole
  country* or *Sender name*, type the digits or name, and see what the rule will match before
  saving. *Advanced* takes a pattern with wildcards or a regular expression.
- **Indian SMS senders made simple**: type a business name such as `HDFCBK` and pick a message
  type (promotional, service, transactional, government). The rule keeps working whichever
  operator delivers the message (`AD-HDFCBK-S`, `VM-HDFCBK-S`...). Indian phones get a one-tap
  suggestion to block every promotional message.
- **Calls, messages or both**: each rule applies to calls, messages, or both (the default).
- **Three actions**: *Block* (rejected, the phone never rings), *Silence* (shows on screen
  without ringing), *Allow* (always rings, overrides everything else).
- **Subscribed lists**: CSV or plain-text lists from any https address, refreshed daily in the
  background (only when changed, using ETags), checked offline.
- **Contacts always ring**: Android never sends calls from your contacts to a screening app
  that doesn't read contacts, and SpamWall doesn't ask for that permission.
- **Unknown callers**: one tap on Home switches calls from numbers not in your contacts between
  *Off*, *Silence* and *Block*, like a `*` rule. Allow rules still ring.
- **Quiet hours**: a start and end time (it may cross midnight, e.g. 22:00–07:00), the days of
  the week, and *Silence* or *Block* for unknown callers during those hours. The stricter of
  *Unknown callers* and quiet hours wins. A window belongs to the day it starts on (Friday
  22:00–07:00 covers Saturday 03:00); the same start and end time means 24 hours. **Quiet
  now** (a tile on Home) applies the same action right away, for example at bedtime, until you
  turn it off. Contacts, allow rules and the repeated-caller switch keep working; the history
  says *Silenced: quiet hours* (or *Blocked*).
- **Optional switches**: block hidden numbers, block spoofed caller IDs (STIR/SHAKEN,
  Android 11+), let a blocked number ring if it calls again within 5 minutes (emergencies).
  These switches apply to calls only.
- **History** of blocked and silenced calls and messages, filterable by calls or messages, with
  one-tap *Always allow* / *Always block*.
- **Test a number or sender** to see which rule would catch a call or a message.
- **Connected apps**: apps you approve can use your rules and history; disconnect them any time.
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
| `sender:AD-HDFCBK`  | messages from the sender name AD-HDFCBK (any letter case) |
| `sender:*-P`        | messages from any sender name ending in -P                |
| `sender:??-HDFCBK*-T` | transactional messages from HDFCBK through any operator |

Sender names are the text some messages come from instead of a number. `*` stands for any
characters and `?` for exactly one. In India, operators put two letters for the operator and
region in front of the business's name, which differ from one message to the next
(`AD-HDFCBK`, `VM-HDFCBK`), and business senders end in `-P` (promotional), `-S` (service),
`-T` (transactional) or `-G` (government) since May 2025. So `sender:??-HDFCBK*` catches every
message from HDFCBK and `sender:??-*-P` every promotional message. The editor and *Always
block* in the history write these patterns for Indian senders; `SenderPattern.forSender(name)`
in the rules library does the same for other apps. Sender rules never match calls.

When several rules match, the strongest action wins: **Allow > Block > Silence**.

## Rule lists

A list is a text file at an https address. Lines starting with `#` are comments. The header
line is optional; without it the columns are `pattern,action,label,scope`. A missing action
means `block`; a missing scope means `both`, otherwise `calls` or `messages`. A file with one
number per line is therefore a valid list.

```csv
# My list
pattern,action,label,scope
+91 140*,block,Telemarketing series
"/^92\d{2,5}$/",silence,"Quoted, because it contains a comma"
sender:*-P,silence,Promotional senders,messages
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

## Connected apps

Other apps can use SpamWall's rules: a messaging app can check each message's sender, a dialer
can show why a number is blocked. SpamWall works fully on its own, and those apps keep working
without SpamWall (see [For app developers](#for-app-developers)).

- An app asks once. SpamWall shows its name and package and what it will be able to do: check
  numbers and senders against your rules, add rules, add what it blocks to your history, and
  read your history.
- Until you allow it, SpamWall refuses everything except telling the app it isn't approved.
- An approval is tied to the app's signing certificate, so a different app installed later
  under the same package name is refused.
- *Home → Connected apps* lists approved apps; *Disconnect* takes the approval back
  immediately. Rules an app added stay in *My rules*, marked "added by".

Blocking a message never makes the sender's delivery report fail: the mobile network confirms
delivery as soon as the phone receives the message, before any app sees it.

### For app developers

The repository builds two libraries next to the app:

- **`com.jayveerraj.spamwall:rules`**: the rule engine in plain Kotlin (patterns, list parser,
  screening policy). Use it to screen with your own stored rules when SpamWall isn't installed.
- **`com.jayveerraj.spamwall:client`**: an Android library with `SpamWallClient` and the API
  contract `SpamWallContract`. It includes `rules`.

To use them from another Gradle project, either include this repository as a composite build,
or run `./gradlew publishToMavenLocal` here and add `mavenLocal()` to that project's repositories:

```kotlin
// settings.gradle.kts of your app
includeBuild("../SpamWall")

// app/build.gradle.kts
dependencies { implementation("com.jayveerraj.spamwall:client:0.1.0") }
```

```kotlin
val spamWall = SpamWallClient(context)

// Once, from an activity: ask the user to approve your app. It must be launched for a result,
// because that's how SpamWall learns which app is asking.
val connect = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    val approved = result.resultCode == Activity.RESULT_OK
}
if (spamWall.isInstalled() && !spamWall.isApproved()) connect.launch(spamWall.requestAccessIntent())

// For each incoming message (off the main thread). null: SpamWall is missing or not approved,
// so screen with your own rules (RuleSets + ScreeningPolicy from the rules library).
val verdict = spamWall.check(Channel.MESSAGE, sender, record = true)

// A "Block sender" button. forSender keeps matching Indian senders through other operators.
spamWall.addRule(SenderPattern.forSender(sender), RuleAction.BLOCK, label = "Blocked in Messages", scope = RuleScope.MESSAGES)

// Something your app blocked by its own logic, shown in SpamWall's history.
spamWall.log(Channel.MESSAGE, sender, RuleAction.BLOCK, label = "Keyword: lottery")

val recent = spamWall.history(limit = 50)
```

Every method returns null (or false) when SpamWall isn't installed, the app isn't approved, or
the call fails. For calls, Android runs SpamWall (as the *Caller ID & spam app*) alongside a
default dialer's own screening, and SpamWall records the calls it screens. A dialer can still
`check(Channel.CALL, number)` to show why a call was blocked; SpamWall won't record it twice.
The methods and their Bundle keys are documented in `SpamWallContract`, for apps that don't use
the client library.

The client sends its API version with every call, and SpamWall only answers with values that
version knows: a `quiet_hours` reason in the history reaches clients older than API 2 as
`unknown`. In the other direction, a reason from a newer SpamWall than the client library reads
as `VerdictReason.OTHER` instead of being dropped.

## Not covered (yet)

- **WhatsApp and other internet calls** don't go through Android's call screening, so no
  call-screening app can block them. Planned: reading the incoming-call notification. Until then,
  use WhatsApp → Settings → Privacy → Calls → *Silence unknown callers*.
- **Reading SMS**: SpamWall doesn't read or store messages itself. Messages are filtered by the
  messaging apps you connect to it.

## Building

Requires JDK 17+ and the Android SDK (compileSdk 37).

```sh
./gradlew :rules:test :app:assembleDebug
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
