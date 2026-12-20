package com.plad.app.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.plad.app.recording.StartRecordingActivity

object CallNotifications {
    private const val CHANNEL = "calls"
    private const val ID = 3

    /** "Gravar esta chamada?": o toque abre a atividade, que é o que deixa o Android liberar o microfone. */
    fun ask(ctx: Context, source: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Chamadas", NotificationManager.IMPORTANCE_DEFAULT))
        val go = PendingIntent.getActivity(ctx, 0,
            Intent(ctx, StartRecordingActivity::class.java).putExtra(StartRecordingActivity.EXTRA_SOURCE, source), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(ID, Notification.Builder(ctx, CHANNEL).setSmallIcon(com.plad.app.R.drawable.ic_stat_plad)
            .setContentTitle("Gravar esta chamada?").setContentText("Toque para começar. Use o viva-voz.")
            .setContentIntent(go).setAutoCancel(true).setTimeoutAfter(60_000).build())
    }

    fun cancel(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(ID)
}
