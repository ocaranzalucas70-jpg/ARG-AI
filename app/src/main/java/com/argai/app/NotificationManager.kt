
package com.argai.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager as AndroidNotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NotificationManager {

    private const val CHANNEL_ID = "arg_ai_notifications"
    private const val CHANNEL_NAME = "ARG AI"
    private const val CHANNEL_DESCRIPTION =
        "Notificaciones de ARG AI"

    private const val RESPONSE_ID = 1001
    private const val PROCESS_ID = 1002
    private const val STATUS_ID = 1003

    fun initialize(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                AndroidNotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = CHANNEL_DESCRIPTION
            }

            val manager = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as AndroidNotificationManager

            manager.createNotificationChannel(channel)
        }
    }

    private fun hasPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun show(
        context: Context,
        id: Int,
        title: String,
        message: String,
        ongoing: Boolean = false
    ) {
        initialize(context)

        if (!hasPermission(context)) return

        val intent = Intent(
            context,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(
            context,
            CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(message)
            )
            .setContentIntent(pendingIntent)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat
            .from(context)
            .notify(id, notification)
    }

    fun showResponse(
        context: Context,
        message: String
    ) {
        show(
            context,
            RESPONSE_ID,
            "ARG AI",
            message
        )
    }

    fun showProcessing(context: Context) {
        show(
            context,
            PROCESS_ID,
            "ARG AI está trabajando",
            "Procesando tu solicitud...",
            ongoing = true
        )
    }

    fun hideProcessing(context: Context) {
        NotificationManagerCompat
            .from(context)
            .cancel(PROCESS_ID)
    }

    fun showStatus(
        context: Context,
        message: String
    ) {
        show(
            context,
            STATUS_ID,
            "Estado de ARG AI",
            message
        )
    }

    fun cancelAll(context: Context) {
        NotificationManagerCompat
            .from(context)
            .cancelAll()
    }
}
