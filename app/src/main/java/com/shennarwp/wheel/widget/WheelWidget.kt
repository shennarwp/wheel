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
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** The part of the recording status that the widget shows. */
internal data class WidgetState(
    val isRecording: Boolean = false,
    val isSaving: Boolean = false,
    val startedAtUtcMs: Long? = null,
    val design: ClusterDesign = ClusterDesign.W201,
)

/** The drawables of one design. Without a [key], keys are coloured by what they do. */
private class WidgetLook(val panel: Int, val idleDial: Int, val recordingDial: Int, val key: Int?)

private val ClusterDesign.widgetLook: WidgetLook
    get() = when (this) {
        ClusterDesign.W201 -> WidgetLook(
            R.drawable.widget_panel,
            R.drawable.widget_dial_idle,
            R.drawable.widget_dial_recording,
            key = null,
        )
        ClusterDesign.W204 -> WidgetLook(
            R.drawable.widget_panel_w204,
            R.drawable.widget_dial_idle_w204,
            R.drawable.widget_dial_recording_w204,
            R.drawable.widget_key_w204,
        )
        ClusterDesign.W206 -> WidgetLook(
            R.drawable.widget_panel_w206,
            R.drawable.widget_dial_idle_w206,
            R.drawable.widget_dial_recording_w206,
            R.drawable.widget_key_w206,
        )
        ClusterDesign.W220 -> WidgetLook(
            R.drawable.widget_panel_w220,
            R.drawable.widget_dial_idle_w220,
            R.drawable.widget_dial_recording_w220,
            R.drawable.widget_key_w220,
        )
        ClusterDesign.LIGHT_BLUE -> WidgetLook(
            R.drawable.widget_panel_light_blue,
            R.drawable.widget_dial_idle_light_blue,
            R.drawable.widget_dial_recording_light_blue,
            R.drawable.widget_key_light_blue,
        )
        ClusterDesign.DARK_GREEN -> WidgetLook(
            R.drawable.widget_panel_dark_green,
            R.drawable.widget_dial_idle_dark_green,
            R.drawable.widget_dial_recording_dark_green,
            R.drawable.widget_key_dark_green,
        )
    }

/** Changes with the design, and when a recording starts, stops or is saved, but not with every GPS fix. */
private val widgetStates: Flow<WidgetState> =
    combine(RecordingController.status, ClusterStyle.designs.filterNotNull()) { status, design ->
        WidgetState(status.isRecording, status.isFinalizing, status.startedAtUtcMs, design)
    }.distinctUntilChanged()

class WheelWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WheelWidget()
}

class WheelWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(Small, Short, Wide, Narrow, Tall))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = widgetStates.first()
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

        /** Redraws the widgets on the home screen whenever their state changes, wherever that happened. */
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
        .background(ImageProvider(state.design.widgetLook.panel))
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
            ImageProvider(
                if (state.isRecording) state.design.widgetLook.recordingDial else state.design.widgetLook.idleDial,
            ),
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
                style = widgetText(if (state.isRecording) WheelColors.Accent else WheelColors.Muted, 13),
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
        state.isRecording -> Triple(if (narrow) "Stop" else "Stop trip", R.drawable.widget_key_stop, KeyTone.Danger.content)
        else -> Triple(if (narrow) "Start" else "Start trip", R.drawable.widget_key_start, KeyTone.Primary.content)
    }
    // On W204, W206 and W220 keys, only the symbol tells the action by its colour.
    val background = state.design.widgetLook.key ?: face
    val symbol = when {
        ClusterStyle.isModern -> WheelColors.OnAccent
        state.design == ClusterDesign.W206 -> WheelColors.Yellow
        else -> content
    }
    val text = when {
        ClusterStyle.isModern -> WheelColors.OnAccent
        (state.design == ClusterDesign.W206 || state.design == ClusterDesign.W220) && !state.isSaving -> WheelColors.Ink
        else -> content
    }
    val action = when {
        state.isSaving -> GlanceModifier
        state.isRecording -> GlanceModifier.clickable(actionRunCallback<WidgetStopCallback>())
        else -> GlanceModifier.clickable(actionRunCallback<WidgetStartCallback>())
    }
    Row(
        modifier.background(ImageProvider(background)).then(action),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!state.isSaving) {
            Image(
                ImageProvider(if (state.isRecording) R.drawable.ic_stop else R.drawable.ic_play),
                contentDescription = null,
                colorFilter = ColorFilter.tint(ColorProvider(symbol)),
                modifier = GlanceModifier.size(16.dp),
            )
            Spacer(GlanceModifier.width(8.dp))
        }
        Text(label, style = widgetText(text, 15, bold = true), maxLines = 1)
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
