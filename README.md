# Hamara Khata

An Android app for a shared flat: splitting expenses (like Splitwise, with insights) and a fair,
on-demand water duty rota.

- **Expenses:** groups you create, 1-on-1 ledgers between any two flatmates, and a private
  personal ledger. Equal, exact, percentage, shares and itemised splits; several payers;
  fewest-transfer settle-up; payments the receiver confirms.
- **Water duty:** anyone taps *Water needed*. The two available people with the highest backlog
  are asked. *Not available now* swaps in the next person. Backlog = fair share − duties done.
  Being away still builds backlog; an approved excuse doesn't. No penalties.
- **Buy-out:** in groups where it's switched on, pay in advance for N slots. Your slot is offered as
  paid cover; whoever does it is paid from the duty fund and you get the credit. Unused slots carry
  forward.
- **Photos and voice notes** stay on phones and copy phone-to-phone over Bluetooth / Wi-Fi
  (Nearby Connections) when flatmates are near each other with the app open. Only a tiny blurred
  preview goes to the cloud.
- **Updates** are self-hosted on GitHub Releases: the app shows an Update popup when a newer version is published.

Everything runs on Firebase's free Spark plan. No card, no Blaze.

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

## Known limits

- No push notifications (needs Blaze). People see new requests when they open the app.
- Photos and voice notes only move when two phones are near each other with the app open. If the
  only phone holding a file is lost before it syncs, the file is gone.
- Firestore writes made offline are kept on the phone and upload once back online.
