package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

object SmsBundleNotificationHelper {

    private const val CHANNEL_ID = "sms_bundle_alerts"
    private const val NOTIFICATION_ID = 2026

    fun showUnsentSmsRechargeAlert(context: Context, unsentCount: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "POS SMS Bundle & Queue Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when attendance SMS alerts fail to send due to depleted POS SIM SMS bundle"
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("SMS Bundle Alert ($unsentCount Unsent Messages)")
            .setContentText("Please recharge POS internal SIM SMS bundle. Retrying automatic dispatch in 10 mins.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$unsentCount attendance SMS alert(s) could not be sent to parents. Please recharge the POS machine's internal SIM SMS bundle or verify network balance. Automatic retry will run every 10 minutes."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    fun clearAlert(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        notificationManager.cancel(NOTIFICATION_ID)
    }
}
