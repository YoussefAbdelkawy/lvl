# 0008: Rest timer and lock-screen "Set done"

## Compared
- **openGym**: rest timer inside the web view, plus a local notification scheduled through Capacitor. No lock-screen action.
- **LiftLog**: an in-app timer and a notification when the rest ends.
- **A foreground service with a ticking countdown** (the usual Android "timer app" approach). It needs a foreground-service type; `shortService` caps at 3 minutes, which is less than a heavy rest, and `specialUse` needs Play review.

## Picked
No service. One ongoing notification, **driven only by the database**:
- `SessionNotifier` watches the open workout and redraws the notification: progress, next set, and during rest a
  system chronometer counting down to `restEndsAt` (no ticking code needed). It has a **"Set done"** action.
- `SetDoneReceiver` logs the next open set and nothing else. The notification follows from the database change.
  It works from the lock screen and after the process was killed (the receiver restarts the app).
- The end of a rest is an `AlarmManager` alarm: exact if the user allowed exact alarms, otherwise a 5-second window.
  `RestEndReceiver` clears the countdown and posts a short, high-importance "Rest over" buzz.
- Android 13+ asks for notification permission on the first workout. Saying no only removes the notification.
