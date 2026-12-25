# Google Play Data safety answers (draft)

_Draft answers for the Play Console "Data safety" form. Check them against the form's current wording before
submitting; Play changes the questions now and then._

## Data collection and security

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | Play counts data as "collected" only when it is sent off the device. lvl has no internet permission and keeps everything on the phone. |
| Is all of the user data collected by your app encrypted in transit? | Not applicable | Nothing is transmitted. |
| Do you provide a way for users to request that their data is deleted? | **Yes** | Settings → Delete all data, and uninstalling. |

Because the answer to the first question is "No", the data-type sections stay empty.

**Microphone (`RECORD_AUDIO`):** used only while the user dictates a workout. The audio is turned into text on the device,
kept in memory only, and never transmitted, so it does not count as collected either.

## Health Connect declaration (separate Play Console form)

Health Connect access needs its own declaration. Draft answers:

- **Permissions requested:** Read steps, Read exercise, Read heart rate, Read sleep, Read heart rate variability, Read resting heart rate.
- **Use:** fitness features inside the app only: step quests, cardio quests, the Stamina and Sense stats, and daily recovery buffs and debuffs.
- **Shared with third parties:** No.
- **Used for advertising:** No.
- **Stored off device:** No.
- **Privacy policy URL:** host `docs/store/privacy-policy.md` (for example with GitHub Pages) and give that URL. The
  in-app permission rationale screen should link to the same page.

## Other declarations

- **Ads:** No ads.
- **Target audience:** 13+ (not designed for children).
- **Exact alarms (`SCHEDULE_EXACT_ALARM`):** used by the rest timer so it fires on time during a workout. If Play
  questions it, the rest timer is the core use case; otherwise switch to inexact alarms.
