package lvl.feature.session

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import lvl.core.data.SessionRepository

/** Runs [block] off the main thread, keeping the receiver alive until it finishes. */
private fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try { block() } finally { pending.finish() }
    }
}

/** "Set done" on the notification: logs the next open set. The notification updates from the database. */
@AndroidEntryPoint
class SetDoneReceiver : BroadcastReceiver() {
    @Inject lateinit var sessions: SessionRepository

    override fun onReceive(context: Context, intent: Intent) = async { sessions.logNextSet() }
}

/** The rest alarm: buzz, and clear the countdown if this rest is still the current one. */
@AndroidEntryPoint
class RestEndReceiver : BroadcastReceiver() {
    @Inject lateinit var sessions: SessionRepository
    @Inject lateinit var notifier: SessionNotifier

    override fun onReceive(context: Context, intent: Intent) = async {
        val s = sessions.active() ?: return@async
        val ends = s.workout.restEndsAt ?: return@async
        if (ends > System.currentTimeMillis() + 1_000) return@async // the rest was extended; a new alarm is set
        sessions.setRest(s.workout.id, null)
        notifier.restOver(null)
    }
}
