# Gym Hunter RPG: Design Spec v1

Working title: **Gatebound** (placeholder, needs a trademark check). Android, offline-first, free, no ads.

## 1. Vision and pillars

A professional gym tracker that turns real training into a hunter character, who fights short procedurally generated dungeons. It's inspired by "hunter and gate" fiction such as Solo Leveling, but with no shadow army and none of its names or art.

1. **The gym is the only source of power.** Levels and stats come from real training. Dungeons give items, style and story.
2. **Showing up always pays.** Nothing decays and nothing punishes. Every session visibly moves something.
3. **The player is in control.** Any routine, any schedule, any build, play anytime. Systems create the variety, so content never runs dry.
4. **Clean and professional.** One glowing focus per screen. The game never interrupts logging.

## 2. Who it's for and the gap it fills

- People who lift and want a reason to keep going: beginners who quit by week 3, and experienced lifters bored by spreadsheet apps.
- Competitors such as ARISE SOLO, LEVELING and SYSTEM are daily checklists plus a stat sheet. They have no real combat, use ads and paywalls, punish missed days and have buggy rewards. Users keep asking for battles. Fitocracy died from slowness and points that felt arbitrary.
- **Our gap:** a tracker as good as Strong or Hevy, real combat whose build comes from how you train, no punishment, and no paying for power.

Research: [research-competitors.md](research-competitors.md)

## 3. Core loops

| Scale | What happens | Why it doesn't get repetitive |
|---|---|---|
| **Session** (gym) | Today's workout is prefilled. 1 tap per set, the rest timer starts on its own, then Finish leads to the **Results screen**: stat gains, body map glow, PRs, quest and raid progress | The Results screen highlights the single biggest change of the day |
| **Game run** (3–8 min, anytime) | Choose from the Gate Board (3–5 rolled gates), run, loot, equip | The board re-rolls daily. Format × biome × enemy mix × modifier × rank |
| **Day** | One daily quest that fits your plan (a step or mobility goal on rest days) | Generated from your own plan |
| **Week** | Pick 2 of 4 weekly quests based on gaps in your training, plus the party Raid Boss | Built from your own data, so they change as your training changes |
| **Month** | A story arc with 4 chapters that unlock at 4/8/12/16 sessions (never by date). Around day 21–30, a **baseline re-test** shows "+18% squat since day 1" | This targets the 30-day drop-off with visible progress |
| **Season** (3 months) | New biome, enemy family, raid boss and cosmetic track, earned by *active weeks* | Content is never removed. Old content joins an Archive pool |
| **Year** | "Hunter's Chronicle" recap, a "then vs now" card, an aura that can't be bought | Long-term identity |

## 4. The gym tracker (stands on its own)

The rule: someone who never opens a dungeon should still find it the best logger they've used.

**Baseline features:** exercise library (~200–300 exercises, tagged by muscle and stat), custom exercises, routines and splits with full customization, supersets, set types (warm-up sets give no XP), notes per exercise, rest timer with lock-screen controls, history and calendar, charts, estimated 1RM, PR detection, kg/lb, bodyweight and measurements, **CSV import from Strong and Hevy** (so your rank and baseline are right on day 1), and export.

**Gaps competitors miss, in order:**
- **Phase 1:** a crash-safe offline session that saves after every set; a "machine busy" swap that gives 3 alternatives for the same muscle, with the weight converted; an inline plate calculator; a one-tap warm-up generator; Health Connect.
- **Later:** injury mode (swaps exercises and offers rehab quests, with no penalty), deload detection (accepting it turns into a full-reward "Recovery Week" quest), progression hints shown as ghost text, a Wear OS tile, a widget, voice logging, and private progress photos.
- **Not doing:** nutrition, AI form checks, a public feed with comments.

**openGym** is a feature reference only. Check its licence. If it's GPL, its code can't go into a closed app.

## 5. Zero-friction logging

- Cold start to the first logged set takes **2 taps** (Start, then check the set), or 1 from the lock-screen "Set done" button.
- Each set is prefilled from last time. Tap the checkbox to log it. To change a value, tap it for steppers (1–2 extra taps). The next sets inherit the change.
- A PR shows as a small gold chip plus a vibration, with **no pop-ups**. All celebration waits for the Results screen.
- **"Did it as planned"**: 1 tap logs the whole session after the fact. It earns full show-up and quest credit and 90% of the stat XP, and it can't count toward PRs or rank. *(To be confirmed.)*
- Cardio and steps come in automatically from Health Connect, with no taps.

## 6. App layout (4 tabs, plus Guild later)

| Tab | Contents |
|---|---|
| **Today** | Today's workout card (the one glowing item), daily and weekly quests, raid strip, comeback or rest-day state |
| **Train** | Routines, history, charts, measurements, community split library. Plain gym language |
| **Hunter** | Body map, 5 stats, Hunter Rank and Rank-Up Trials, gear, titles, story. System language |
| **Gates** | Gate Board, formats, party raid boss |
| **Guild** (from Phase 4) | Friends, party, guild, sharing, friends-only boards |

The active workout is a full-screen view reachable from any tab. A "Focus mode" setting hides the game strips on Today.

## 7. Character progression

**Two layers:**
1. **Body map:** a level for each muscle group (chest, back, shoulders, arms, core, legs). It doubles as a "what am I skipping?" tool.
2. **Five combat stats:**

| Stat | Fed by | Combat role |
|---|---|---|
| STR | Hard sets of 1–6 reps (a set of 6 splits with VIT) | Damage, breaking armor |
| VIT | Hard sets of 6–15 reps | HP, defense, sustain |
| AGI | Explosive work: plyometrics, sprints, HIIT, Olympic lifts | Speed, dodge, crits |
| STA | Cardio minutes and steps from Health Connect (daily cap, weighted by heart rate) | Skill energy, regen, resisting debuffs |
| SENSE | Mobility, core, active weeks | Skill power, revealing enemy tells, rarer loot |

How you train decides your build: a powerlifter becomes a tank, a runner a fast crit fighter, a balanced lifter an all-rounder.

**Formula sketch (tune with simulations):**
```
e1RM      = load × (1 + reps/30)
intensity = clamp(e1RM / best_e1RM_90d, 0.5, 1.05)
effort    = intensity² × min(reps,15)/10 × 0.85^(sets beyond 6 for that muscle that day)
StatXP   += effort × 10   → routed to stats by set type
StatLevel = floor(5 × (StatXP/100)^0.6)        # fast early, slower later
PR bonus  = 200 × ln(new/old) / ln(1.025)      # based on ratios, so +5 at 225 is worth more than +5 at 5
```
- Only hard sets get full XP. Warm-ups get none.
- **Stats never go down.** A separate "Current Form" readout shows any detraining as information, not as a penalty.
- A 2-week calibration period, plus a floor based on population standards, stops people from sandbagging their baseline.

**Hunter Rank (E to S, prestige only):** based on a DOTS-normalized squat + bench + deadlift total, shown to users as bodyweight multiples. It uses a rolling 30-day bodyweight average. Example thresholds: male D/C/B/A/S = 2.5/3.5/4.5/5.5/6.5× bodyweight; female 1.75/2.5/3.25/4.0/4.75×. Reaching a threshold unlocks a **Rank-Up Trial** boss that gives a title and an aura. Rank **never** gates content. *Open question:* add parallel Calisthenics and Endurance rank paths, plus a Consistency title anyone can max out.

## 8. Dungeons and combat

- **Controls:** top-down 2D, move stick, dodge with invincibility frames, 2–3 skills on cooldown, automatic basic attack. Playable with one thumb. An optional assist mode helps after a heavy session.
- **Formats:** **Hunt** (one big monster, drops crafting parts, ~4 min), **Tower** (5–7 floors, pick 1 of 3 buffs between floors, ~7 min), **Survival** (5 minutes of waves), **Crimson Rift** (renamed from "Red Gate"; an elite version you opt into, with better loot).
- **Enemy types vs stats:** Brute/Armored → STR · Swarm → VIT · Skirmisher → AGI · Attrition/Poison → STA · Caster/Illusion → SENSE. Each gate mixes 2–3 types, so every build is sometimes favored and sometimes challenged.
- **Generation:** hand-built room chunks stitched together by a rule set (entrance → fight → choice → fight → elite → boss), seeded. Parties can share a "same seed" challenge.
- **Ranks:** gates are E to S and are compared with your **Power Rating** (stats × gear), not your Hunter Rank. Badges show green, yellow or red. You can attempt anything, but an E-power hunter can't beat an A gate. Hidden adaptive difficulty (0.85–1.15×) works only within a rank.
- **Death:** in normal gates you lose only that run's loot, but your Codex and pity progress still count. Crimson Rift risks one equipped item, shown before you enter. Ironman (full loss) is an option.

## 9. Gear and loot

- **5 slots:** Weapon (sets skill 1), Armor, Relic (sets skill 2), 2 Rings.
- Gear gives **% of a stat** and its level follows your level when it drops, so loot never replaces training.
- Rarity runs Common to Mythic, with at most 3 affixes. Epic and above have one **signature effect** that changes how you play (e.g. "dodging leaves a shockwave").
- Auto-salvage below a chosen rarity. Crafting from Hunt parts gives a guaranteed Legendary of your choice. Bad-luck protection applies.
- **Training feeds loot:** each workout gives **Essence charges** (~3 per session, 1 per daily quest) that improve the drops of one run each. Playing without charges is always allowed. *(Alternative under discussion: full loot from the first 3 runs a day.)*

## 10. Quests

- **Daily (1):** fits your planned workout ("add 1 rep to your top bench set"). On rest days it's 6k steps or 10 minutes of mobility.
- **Weekly (pick 2 of 4):** built from gaps in your training ("your back is behind your chest, train it twice this week"). Worded as invitations, with the option to mute a muscle group.
- **Story arcs:** chapters that unlock by session count. They introduce new formats and bosses.
- **Party quests:** shared targets.
- Never mandatory, with reroll and "not this week" options. Rewards are Essence, materials, gate keys and cosmetics.

## 11. Social

- **Sharing:** share cards from the Results screen. Raw weights are hidden on public cards ("PR +5%") and visible to friends, party and guild. Friends get 3 fixed reactions and no comments.
- **Community split library:** filter by goal, days, equipment and level. Each card shows the build it creates ("STR-heavy"). Copy with one tap. Only people who've done 2+ sessions of a split can rate it. Light moderation, since splits are structured data. Classic programs are seeded.
- **Parties (2–6):** a weekly **Raid Boss** with a shared HP bar. It takes damage from dungeon runs and from workout effort **relative to each member's own baseline**, so a beginner and a strong lifter count equally. Daily caps apply. Phase buffs at 75/50/25%. A failed raid costs nothing. You can borrow a friend's build as an AI ally. Live co-op may come later.
- **Guilds (~30):** guild quests, plus boards for consistency and improvement.
- **Privacy:** private by default. Bodyweight, sex, photos and injuries are never shown. No account is needed for solo play. Full export and deletion.

## 12. Honesty and verification

Cheating only matters in three places: B/A/S rank badges, raw-weight comparisons within friend groups, and raid damage.
- **Plausibility check (base layer):** flags sudden jumps. Long, steady history counts as evidence.
- **Ranks up to C:** self-reported.
- **B:** plausible history *or* one in-person buddy vouch.
- **A/S:** a vouch *plus* plausible history.
- **Buddy vouch:** a short-lived QR/NFC token exchanged in person at the gym.
- **Video:** optional, only as a link a friend checks. The app never hosts video.
- **Watch heart rate:** a supporting signal only, read on the device.
- **Unverified badge:** always allowed.

## 13. Retention and wellbeing

- **First session:** onboarding takes under 2 minutes (goal, days, experience, units, then import or a starter split). The first workout ends with the **Awakening**: a starting rank estimate, a first gear drop and a 3-minute tutorial gate. You get a payoff on day 1.
- **Streaks:** a weekly goal (e.g. 3 sessions a week), never daily. You get 2 automatic Rest Tokens a month. Your best streak is kept as a record.
- **Notifications:** at most 1 a day, only on planned training days, at your chosen time. They drop to weekly after 2 are ignored. No guilt, no countdowns, no marketing.
- **Comeback after 10+ days away:** a "Return of the Hunter" card with no shame. It offers 2 lighter sessions with bonus XP, and a one-tap injury mode.
- **Milestones:** day 30 First Month Report, day 90 training block review, day 365 Hunter's Year.

## 14. Visual direction

Two candidates, chosen from mockups in Phase 0:
- **(a)** A dark "System" holographic UI with 2D illustrated characters and monsters.
- **(b)** Pixel art.

Either way: one glowing focus per screen, plain gym language in Today and Train, System voice in Hunter and Gates. The System gets its own original name and voice. Budget about $500–2k for one coherent asset pack plus a commissioned hero and UI kit, and use palettes and modifiers for variety instead of new sprites.

## 15. Tech stack and architecture

**Recommendation: Kotlin + Jetpack Compose for the app, with libGDX embedded as a full-screen activity for gate combat.**
- About 90% of daily use is tracker screens, which need to feel native and start fast.
- Health Connect, Room (local database), WorkManager (background jobs), widgets and a future Wear OS app are all first-party in Kotlin.
- libGDX is mature, light and free for 2D. The app and the game talk through a narrow interface: a RunConfig goes in (stats, gear, seed, rank) and a RunResult comes back (loot, time, death). The combat can be tested on desktop.
- **Runner-up:** Flutter + Flame, if iOS matters soon or you already know Dart.
- **Rejected:** Unity (heavy, slow cold start, licensing history) and Godot for the whole app (the tracker would feel like a game menu).
- *This replaces my earlier Unity/Godot suggestion.*

**Architecture:** offline-first, with Room as the single source of truth. An append-only event log (workout_logged, run_finished…) makes sync, backup and **retroactive rebalancing** easy: fix a formula, then recompute. All stat formulas live in one unit-tested module.

**Server:** Supabase only from Phase 3, for accounts, friends, verification, parties, raids and the library. Raw health data never leaves the phone. Estimated cost: $0 at 1k users, ~$25/month at 10k, ~$60–150/month at 100k. These prices are from memory, so check them before committing.

**Play Store:** new personal developer accounts need **12 testers for 14 days** before going public, so recruit them in Phase 1. Also budget for the health-permission declaration, the Data Safety form and an account-deletion flow.

## 16. Phased roadmap

Each phase gets a fixed feature list. It's polished, released to testers, and has to meet its exit criteria before the next phase starts.

| Phase | Scope | Exit criteria | Effort (full-time weeks) |
|---|---|---|---|
| **0: Prove it** | Mockups of both art styles; a combat-feel prototype (1 room, move/dodge, 2 skills, 3 enemies); tests of Health Connect and of launching libGDX from the app | Art style chosen; 3 of 5 playtesters want another run; 60 fps on a mid-range phone | 4–6 |
| **1: Hunter's Log** | Full tracker plus the gap features, logging flow, Health Connect, stat engine and body map, daily and weekly quests, Results screen, CSV import, backup | You log every session for 6 weeks without another app; median set log is 1 tap; 12+ testers; ships publicly as a free tracker | 12–16 |
| **2: Gates** | Hunt, then Tower; 3–4 enemy types; E–C ranks; gear with % stats; Essence; death rule; Awakening | Runs take 3–8 min; testers play 3+ runs a week unprompted for 4 weeks; no build dominates in simulations | 14–18 |
| **3: Hunters** | Accounts and sync, Hunter Rank and Trials, verification v1, friends and sharing | 30 days of offline testing with no data loss; account deletion works | 8–10 |
| **4: Parties** | Parties and Raid Boss, AI allies, guilds, split library | 3 real friend groups raid for 4 weeks in a row | 10–12 |
| **5+: Longevity** | Story arcs, Survival, Crimson Rift, Ironman, seasons, more biomes, Wear OS, cosmetics and tip jar, voice, maybe live co-op | Ongoing | — |

**Honest timeline:** about 50–60 full-time weeks to finish Phase 4, which is roughly **3–5 years at evening pace**. That's why every phase has to work on its own, starting with Phase 1.

## 17. Legal and IP

- **Safe genre ideas:** hunters, gates, E–S ranks, a status "System", daily quests, a glowing UI.
- **Avoid:** the names "Solo Leveling", "Arise", "Shadow Monarch", any characters, "Penalty Zone", "Red Gate", "Double Dungeon", copied art or exact window layouts, and the soundtrack.
- Never put "Solo Leveling" in the store title, description or keywords. Play removes apps for that.
- Name ideas: Gatebound, Iron Ascent, Rankforge, Hunter Protocol, LiftGate. Run a trademark search before choosing.

## 18. Top risks

1. **Scope.** *Mitigation:* phases that each work on their own, and the tracker first.
2. **The amount of art and content needed.** *Mitigation:* a cheap, coherent style, plus procedural variety.
3. **Balance that feels arbitrary**, which is what killed Fitocracy. *Mitigation:* simulated test lifters (powerlifter, runner, casual), retroactive recompute, published formula notes.
4. **Social features that are empty at launch.** *Mitigation:* AI allies and solo-scaled raids, and launch with your own gym circle.
5. **Store compliance and burnout.** *Mitigation:* health data stays on the device, and 10% of each phase goes to compliance.

## 19. Open questions for you

1. **Tech:** what languages have you used before, and is iOS ever planned? This decides Kotlin vs Flutter.
2. **Time and art:** how many hours a week, and is there an art budget?
3. **Loot and training link:** Essence charges (training improves loot, play is unlimited), or full loot from only the first 3 runs a day?
4. **"Did it as planned":** 90% of the stat XP and no PRs, or full credit?
5. **Rank paths:** strength only, or also Calisthenics and Endurance paths?
6. **Names:** OK to rename "Red Gate" to Crimson Rift, and to give the System its own name?

---
*Council method: the arena skill was used, with three parallel drafts (game designer, fitness product lead, tech lead / devil's advocate). The game design is based on draft 1, the tracker, UX and retention on draft 2, and the tech, roadmap, verification and IP on draft 3. Conflicts were resolved toward the decisions you already agreed. Drafts are in design/arena/.*
