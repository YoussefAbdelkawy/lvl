# Things only the owner can do

Collected while building Phase 1. Each item says what I did instead, so nothing is blocked.

## Repository
- [ ] **Delete merged branches.** This sandbox can't delete remote branches (the git proxy answers HTTP 403, and the GitHub tools have no branch-delete call). Delete them in GitHub → Branches, or turn on *Settings → General → Automatically delete head branches*. So far: `chore/project-skeleton`, `feat/health-connect-check`.

## Phone checks (no emulator or phone here)
- [ ] **Health Connect + Fitbit:** install a debug build, Gates → Tech checks → *Health Connect: last 7 days*. Grant access. The screen should list 7 days of steps and `com.fitbit.FitbitMobile` under sources once Fitbit has synced into Health Connect.
- [ ] **libGDX:** Gates → Tech checks → *libGDX: drag the square*. Drag the cyan square onto the gold one; the app should come back showing "Cleared in … s".
