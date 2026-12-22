package com.shennarwp.wheel.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.components.FilledButton
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController

class WheelWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WheelWidget()
}

class WheelWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { WheelWidgetContent() }
    }
}

@Composable
private fun WheelWidgetContent() {
    Column(
        modifier = GlanceModifier
            .background(Color(0xFF1F2937))
            .padding(12.dp),
    ) {
        Text(
            text = "Wheel",
            style = TextStyle(
                color = ColorProvider(Color.White),
                fontSize = 16.sp,
            ),
        )
        FilledButton(
            text = "Start",
            onClick = actionRunCallback<WidgetStartCallback>(),
            modifier = GlanceModifier.padding(top = 8.dp),
        )
        FilledButton(
            text = "Stop",
            onClick = actionRunCallback<WidgetStopCallback>(),
            modifier = GlanceModifier.padding(top = 4.dp),
        )
    }
}

class WidgetStartCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RecordingController.start(context.applicationContext, TriggerSource.WIDGET)
    }
}

class WidgetStopCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RecordingController.stop(context.applicationContext)
    }
}
