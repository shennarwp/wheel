package com.shennarwp.wheel.widget

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.recording.RecordingStatus
import com.shennarwp.wheel.ui.theme.WheelColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The part of the recording status that the widget shows. */
internal data class WidgetState(
    val isRecording: Boolean = false,
    val isSaving: Boolean = false,
    val startedAtUtcMs: Long? = null,
)

private fun RecordingStatus.toWidgetState() = WidgetState(isRecording, isFinalizing, startedAtUtcMs)

/** Changes when a recording starts, stops or is saved, but not with every GPS fix. */
private val widgetStates: Flow<WidgetState> =
    RecordingController.status.map { it.toWidgetState() }.distinctUntilChanged()

class WheelWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WheelWidget()
}

class WheelWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(Small, Short, Wide, Narrow, Tall))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = RecordingController.status.value.toWidgetState()
        provideContent {
            val state by widgetStates.collectAsState(initial)
            WheelWidgetContent(state)
        }
    }

    companion object {
        internal val Small = DpSize(110.dp, 40.dp)
        internal val Short = DpSize(150.dp, 40.dp)
        internal val Wide = DpSize(230.dp, 40.dp)
        internal val Narrow = DpSize(110.dp, 110.dp)
        internal val Tall = DpSize(150.dp, 110.dp)

        /** Redraws the widgets on the home screen whenever a recording starts or stops, however that happened. */
        suspend fun keepUpdated(context: Context) {
            widgetStates.collect {
                try {
                    WheelWidget().updateAll(context)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w("WheelWidget", "Could not update the widget", error)
                }
            }
        }
    }
}

@Composable
internal fun WheelWidgetContent(state: WidgetState) {
    val size = LocalSize.current
    val narrow = size.width < WheelWidget.Tall.width
    val panel = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .background(ImageProvider(R.drawable.widget_panel))
        .padding(8.dp)
    when {
        size.height >= WheelWidget.Tall.height -> Column(panel) {
            Status(state, narrow, GlanceModifier.fillMaxWidth().defaultWeight())
            Spacer(GlanceModifier.height(6.dp))
            RecordKey(state, narrow, GlanceModifier.fillMaxWidth().height(52.dp))
        }
        size.width >= WheelWidget.Wide.width -> Row(panel, verticalAlignment = Alignment.CenterVertically) {
            Status(state, narrow, GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(8.dp))
            RecordKey(state, narrow, GlanceModifier.defaultWeight().fillMaxHeight())
        }
        else -> Column(panel) { RecordKey(state, narrow, GlanceModifier.fillMaxSize()) }
    }
}

@Composable
private fun Status(state: WidgetState, narrow: Boolean, modifier: GlanceModifier) {
    Row(modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(if (state.isRecording) R.drawable.widget_dial_recording else R.drawable.widget_dial_idle),
            contentDescription = null,
            modifier = GlanceModifier.size(40.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Column {
            if (!narrow) Text("Wheel", style = widgetText(WheelColors.Ink, 15, bold = true), maxLines = 1)
            val since = state.startedAtUtcMs?.let {
                TimeFormat.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))
            }
            Text(
                when {
                    !state.isRecording || since == null -> "Ready"
                    narrow -> since
                    else -> "Since $since"
                },
                style = widgetText(if (state.isRecording) WheelColors.Amber else WheelColors.Muted, 13),
                maxLines = 1,
            )
        }
    }
}

/** Starts a trip, or stops the current one. */
@Composable
private fun RecordKey(state: WidgetState, narrow: Boolean, modifier: GlanceModifier) {
    val (label, face, content) = when {
        state.isSaving -> Triple("Saving", R.drawable.widget_key_saving, WheelColors.Muted)
        state.isRecording -> Triple(if (narrow) "Stop" else "Stop trip", R.drawable.widget_key_stop, WheelColors.Ink)
        else -> Triple(if (narrow) "Start" else "Start trip", R.drawable.widget_key_start, WheelColors.OnAmber)
    }
    val action = when {
        state.isSaving -> GlanceModifier
        state.isRecording -> GlanceModifier.clickable(actionRunCallback<WidgetStopCallback>())
        else -> GlanceModifier.clickable(actionRunCallback<WidgetStartCallback>())
    }
    Row(
        modifier.background(ImageProvider(face)).then(action),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!state.isSaving) {
            Image(
                ImageProvider(if (state.isRecording) R.drawable.ic_stop else R.drawable.ic_play),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(content)),
                modifier = GlanceModifier.size(16.dp),
            )
            Spacer(GlanceModifier.width(8.dp))
        }
        Text(label, style = widgetText(content, 15, bold = true), maxLines = 1)
    }
}

private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

private fun widgetText(color: Color, size: Int, bold: Boolean = false) = TextStyle(
    color = ColorProvider(color),
    fontSize = size.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
)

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
