package com.plad.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.fillMaxSize
import com.plad.app.R
import com.plad.app.recording.StartRecordingActivity

class RecordWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        RecordWidgetContent(context.getString(R.string.plad_widget_record_description))
    }
}

/** Só o ícone (P de ondas); o toque abre a gravação. Alvo mínimo de 48dp. */
@androidx.compose.runtime.Composable
fun RecordWidgetContent(description: String) {
    Image(
        provider = ImageProvider(R.drawable.ic_widget_record),
        contentDescription = description,
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<StartRecordingActivity>()),
    )
}

class RecordWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = RecordWidget()
}
