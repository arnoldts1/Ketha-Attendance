package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.example.repository.AttendanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsRetryReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "SmsRetryReceiver"
        const val ACTION_RETRY_SMS = "com.example.action.RETRY_UNSENT_SMS"
        const val RETRY_INTERVAL_MS = 10 * 60 * 1000L // 10 minutes

        fun scheduleRetry(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, SmsRetryReceiver::class.java).apply {
                action = ACTION_RETRY_SMS
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                1010,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + RETRY_INTERVAL_MS,
                    pendingIntent
                )
                Log.d(TAG, "Scheduled SMS retry alarm in 10 minutes")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule SMS retry alarm: ${e.message}")
            }
        }

        fun cancelRetry(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, SmsRetryReceiver::class.java).apply {
                action = ACTION_RETRY_SMS
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                1010,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.i(TAG, "10-minute automatic retry triggered for unsent attendance SMS messages")
                val repository = AttendanceRepository(context.applicationContext)
                val result = repository.retryUnsentSms()
                Log.i(TAG, "SMS Retry complete: sent=${result.sentCount}, failed=${result.failedCount}, remaining=${result.remainingPending}")

                if (result.remainingPending > 0) {
                    // Reschedule for next 10 minutes
                    scheduleRetry(context.applicationContext)
                } else {
                    cancelRetry(context.applicationContext)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error in SmsRetryReceiver: ${e.message}", e)
                scheduleRetry(context.applicationContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
