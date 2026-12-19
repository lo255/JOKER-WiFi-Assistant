package com.joker.netgate.autolaunch

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Schedules battery-friendly WorkManager jobs for captive portal re-checks across Doze cycles.
 * Never starts a persistent foreground service.
 */
class AutoLaunchScheduler(context: Context) {

    private val appContext = context.applicationContext

    private fun workManagerOrNull(): WorkManager? {
        return try {
            WorkManager.getInstance(appContext)
        } catch (_: IllegalStateException) {
            // WorkManager may not be initialized in isolated unit test sandboxes
            null
        }
    }

    /**
     * Enqueues a single one-time portal check constrained to connected networks.
     */
    fun scheduleImmediateCheck(): Boolean {
        val wm = workManagerOrNull() ?: return false
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<PortalCheckWorker>()
            .setConstraints(constraints)
            .addTag(TAG_PORTAL_CHECK)
            .build()

        return try {
            wm.enqueueUniqueWork(
                UNIQUE_ONE_TIME_WORK,
                ExistingWorkPolicy.REPLACE,
                request,
            )
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    /**
     * Schedules a periodic WorkManager portal check (15-minute minimum interval per Android policy).
     */
    fun schedulePeriodicCheck(): Boolean {
        val wm = workManagerOrNull() ?: return false
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<PortalCheckWorker>(
            PERIODIC_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .addTag(TAG_PORTAL_CHECK)
            .build()

        return try {
            wm.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun cancelPeriodicCheck() {
        try {
            workManagerOrNull()?.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
        } catch (_: RuntimeException) {
            // Safe guard
        }
    }

    companion object {
        const val UNIQUE_ONE_TIME_WORK = "joker_portal_check_once"
        const val UNIQUE_PERIODIC_WORK = "joker_portal_check_periodic"
        const val TAG_PORTAL_CHECK = "joker_portal_check"
        private const val PERIODIC_INTERVAL_MINUTES = 15L
    }
}
