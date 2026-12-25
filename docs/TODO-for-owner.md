# Things only the owner can do

Collected while building Phase 1. Each item says what I did instead, so nothing is blocked.

## Repository
- [ ] **Delete merged branches.** This sandbox can't delete remote branches (the git proxy answers HTTP 403). Easiest
  fix: turn on *Settings → General → Automatically delete head branches*, then delete the old ones in
  GitHub → Branches. Every `feat/*`, `chore/*` and `fix/*` branch whose PR shows "Merged" can go.
- [ ] **Optional: allow `dl.google.com` for cloud sessions** (claude.ai project settings → cloud environment →
  network). Without it the Android SDK can't download in the cloud sandbox, so every Android build and UI test runs
  only on GitHub Actions. The pure Kotlin modules (`core:model`, `core:stats`) are tested locally either way.

## Release
- [ ] **Create the release key** once (command in `keystore.properties.example`), copy that file to
  `keystore.properties` and fill it in. Keep the `.jks` file and passwords somewhere safe: losing them means you can't
  update the app on Google Play.
- [ ] **Host the privacy policy** (`docs/store/privacy-policy.md`), for example with GitHub Pages, and put the URL in
  the Play listing and the Health Connect declaration. Answers for the Play forms are in `docs/store/data-safety.md`.
- [ ] **Decide on R8 shrinking.** Release builds are unshrunk for now. Turning on `isMinifyEnabled` needs keep rules
  for libGDX, Room and kotlinx.serialization and a test run on a phone.

## Phone checks (no emulator or phone here)
- [ ] **Health Connect + Fitbit:** install a debug build, Gates → Tech checks → *Health Connect: last 7 days*. Grant
  access. The screen should list 7 days of steps and `com.fitbit.FitbitMobile` under sources once Fitbit has synced
  into Health Connect.
- [ ] **Gates (Phase 2, M2 and M4):** open the Gates tab (test build). Your stats with today's buffs and worn gear
  are at the top, with your Essence and Shards. Enter the Gate. Move with your left
  thumb; attacks are automatic; Dodge, Bash and Slam are on the right. Red rings and lines are warnings. Heal at
  the green shrine, beat the Warden, step on the gold portal. Back in the app, the drops show under "Last run";
  equip them and watch the stats at the top rise. Tap Forge on an item to refine or reroll it with
  Essence from your workouts. Weapons and Relics carry a skill; the Skills list shows what each needs.
  The Gates tab is now a daily Gate Board: green gates you're ready for, yellow ones are risky, red ones are too strong (you can still try). Tell Claude what felt too easy, too hard or awkward.
- [ ] **Describe a workout:** Train → *Describe a workout*, tap the microphone and say a real plan, in a quiet room and
  then in the gym with music on. Tell Claude which exercises it heard wrong. The app ships the smallest speech model
  (45 MB); a better one is 142 MB.
- [ ] **Exercise videos:** open Train, then the exercise library. Pictures should scroll smoothly, and tapping one should play its
  video within a moment. Try it from *Add exercise* in a plan too. The videos can't be played in the automatic tests.
- [ ] **First run:** uninstall, install, and go through onboarding. At the end Android should ask for notifications
  once. Pick "Import my history" once to check it lands on the import screen.
- [ ] **Reminder:** set the reminder a few minutes ahead in Settings on a training day, don't log anything, and lock
  the phone. One notification should arrive; tapping it opens Today.
- [ ] **Speed:** cold start should be under 1.5 s on a mid-range phone, and logging sets should never stutter. Check
  with *Developer options → Profile HWUI rendering* while logging a full workout.
- [ ] **Large text and TalkBack:** set the font size to the largest, then try Today, a session and Settings with
  TalkBack on. Every button should read out what it does.
