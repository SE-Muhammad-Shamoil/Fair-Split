# FairSplit

An Android app for people who share a home, a trip or a life: split expenses Splitwise-style,
share chores fairly, and run your own budget, all in one place.

- **Shared money:**
  - groups and 1-on-1 ledgers
  - equal, exact, %, shares and itemised splits, with several payers
  - "you lent / you borrowed" on every expense
  - simplify debts (or show every pairwise debt)
  - Remind and Settle, with payments the receiver confirms
  - search, category filters, custom categories, currency per home
- **Personal finance (private):**
  - spending and income, accounts with balances, categories
  - a monthly budget split (by amount or %, or start from 50/30/20)
  - spending against each budget, savings goals, CSV export
- **Duties:**
  - any chores you set up, each with its own fair rotation and people per turn
  - **Mark done** and pick who did it
  - away vs approved excuses
  - optional paid buy-out from a duty fund
- **Everything else:**
  - a calculator in every amount field
  - profile pictures (copied from your Google account by default)
  - photos and voice notes that stay on phones and sync phone to phone
  - animated splash, walkthrough, self-hosted updates with an in-app popup

Built with Kotlin and Jetpack Compose, on Firebase Auth and Firestore's free Spark plan.

## Project

| Item | Value |
|---|---|
| Firebase project | `hamara-khata-315189` (account shamoil003@gmail.com) |
| Package | `com.shamoil.hamarakhata` |
| Firebase Android app ID | `1:487155168330:android:ed7dcd3880f2d7864862b3` |
| Firestore | `(default)`, asia-south1 |

## Firebase CLI (this folder only)

Always use `./tools/firebase`, never the global `firebase`. It keeps its own login in
`.firebase-cli/`, so it never touches the Firebase login of other projects on this laptop.

```bash
./tools/firebase login:list
./tools/firebase deploy --only firestore:rules
```

## Build

```bash
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # splits, balances, backlog, buy-out tests
```

## Signing

The release key is `secrets/hamarakhata-release.jks` (never committed). **Back it up.** Without it
you can't publish updates to the installed app.

Create `secrets/keystore.properties` yourself (it holds your password, so don't share it):

```properties
storeFile=../secrets/hamarakhata-release.jks
storePassword=YOUR_PASSWORD
keyAlias=hamarakhata
keyPassword=YOUR_PASSWORD
```

## Release to flatmates

Updates are self-hosted on GitHub Releases, with no Play Store and no tester sign-in. Every release
build checks `https://github.com/<update_repo>/releases/latest/download/version.json` when it
opens. If a newer `versionCode` is there, it shows an **Update** popup. Tapping it downloads
`hamara-khata.apk`, checks its sha256 and hands it to Android's installer.

One-time setup:
1. `gh auth login`
2. Set `update_repo` in `app/src/main/res/values/config.xml` (e.g. `yourname/hamara-khata-releases`).
3. Create `secrets/keystore.properties` (see Signing).

Each release:

```bash
./tools/release.sh "What changed"
```

It raises `versionCode`, builds a signed release, writes `dist/version.json` and publishes both files
as a GitHub release. New flatmates install once from:
`https://github.com/<update_repo>/releases/latest/download/hamara-khata.apk`

On a flatmate's phone, the first update asks Android once to "allow installs from this app".
After that, each update is the popup plus Android's own Install tap.

## How it fits together

```
app/src/main/java/com/shamoil/hamarakhata/
  data/       Models, Firestore mapping, Repo (all cloud reads and writes)
  domain/     Pure logic with unit tests: Money, Splits, Balances, Duty
  media/      LocalMedia (files + SQLite index), photo/voice capture, NearbySync
  auth/       Google sign-in via Credential Manager
  ui/         AppViewModel, theme, shared components, screens
firestore.rules   Who can read and write what
```

### Firestore layout

```
users/{uid}                         name, email, flatId
users/{uid}/personal/{id}           personal ledger (owner only)
invites/{code}                      flatId
flats/{flat}                        name, adminId, inviteCode, memberIds, rule settings
  members/{uid}                     name, colour, role, joinedAt
  private/nearby                    shared secret for the phone-to-phone handshake
  groups/{g}                        name, members (or allMembers), buyoutEnabled, fundHolderId
    expenses/{id}, settlements/{id}
  pairs/{a_b}                       1-on-1 ledger between two uids
    expenses/{id}, settlements/{id}
  water/{id}                        water requests with slots, doers, credits
  away/{id}, excuses/{id}, advances/{id}
  media/{id}                        attachment details: sha256, audience, holders, tiny preview
  activity/{id}                     recent activity feed
```

### Backlog rule

For every finished duty, 2 slots of fair share are split between the members who had joined and
were not on an approved excuse at that moment. Credits go to whoever did the work. A paid cover
credits the buyer and posts a ledger entry (the fund holder owes the person who covered). A duty
done alone counts as 1 slot by default (admin can set 2).

## Security

- **Rules (`firestore.rules`):** deny by default; membership on every path. Schema validation on
  every write covers types, ranges, lengths and list sizes. There are ownership checks, and only
  the receiver can confirm a payment. Duty covers are bound to a real advance in the same batch,
  and excuse votes can only add or remove your own vote.
- **Input:**
  - Control and bidi-override characters are stripped and lengths are capped.
  - CSV export is formula-safe.
  - Invite codes are format-checked before being used in a path.
  - The calculator is a hand-written parser, never `eval`.
- **Images:**
  - Size is capped and dimensions are checked before any decode (decompression-bomb guard).
  - Photos are re-encoded from pixels (no EXIF, no payloads).
  - Stored avatars and previews are bounds-checked again on display.
- **Phone-to-phone sync:** an HMAC handshake on a home secret, rotated when someone is removed.
  Only whole-home media is shared, with a 20 MB cap, a sha256 check and content checks.
- **Updates:** https from GitHub hosts only, a sha256 is required, and downloads are capped at
  80 MB. Android's same-signing-key check is the final guard.
- **Throttling:** a client-side double-submit guard and a per-action rate limit. Firestore listeners
  stop when idle and re-attach with backoff.

## Known limits

- No push notifications (needs Blaze). People see new requests when they open the app.
- Photos and voice notes only move when two phones are near each other with the app open. If the
  only phone holding a file is lost before it syncs, the file is gone.
- Firestore writes made offline are kept on the phone and upload once back online.
