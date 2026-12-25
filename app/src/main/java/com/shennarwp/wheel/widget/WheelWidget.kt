package com.shennarwp.wheel.widget

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.TriggerSource
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.theme.ClusterStyle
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
) {
    /** Whether the key is the one that stops a trip. */
    val isActive: Boolean get() = isRecording || isSaving

    /** The time when the trip started, while it is recorded. */
    val since: String?
        get() = startedAtUtcMs?.takeIf { isRecording }?.let { TimeFormat.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }
}

private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** Changes with the design, and when a recording starts, stops or is saved, but not with every GPS fix. */
private val widgetStates: Flow<WidgetState> =
    combine(RecordingController.status, ClusterStyle.designs.filterNotNull()) { status, design ->
        WidgetState(status.isRecording, status.isFinalizing, status.startedAtUtcMs, design)
    }.distinctUntilChanged()

class WheelWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WheelWidget()
}

class WheelWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = widgetStates.first()
        provideContent {
            val state by widgetStates.collectAsState(initial)
            WheelWidgetContent(state)
        }
    }

    companion object {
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
    val context = LocalContext.current
    val size = LocalSize.current
    val picture = remember(state, size) { widgetPicture(context, state, size) }
    val key = widgetLayout(state, size).key
    val (label, action) = when {
        state.isSaving -> "Saving trip" to GlanceModifier
        state.isRecording -> "Stop trip" to GlanceModifier.clickable(actionRunCallback<WidgetStopCallback>())
        else -> "Start trip" to GlanceModifier.clickable(actionRunCallback<WidgetStartCallback>())
    }
    Box(GlanceModifier.fillMaxSize().appWidgetBackground()) {
        Image(
            ImageProvider(picture),
            contentDescription = state.since?.let { "Wheel, recording since $it" } ?: "Wheel",
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Box(GlanceModifier.fillMaxSize().padding(start = key.left, top = key.top)) {
            // Rounded like the key, so that the ripple stays on it.
            val corner = if (state.design == ClusterDesign.W201 || state.design == ClusterDesign.W220) key.height / 4 else key.height / 2
            Box(GlanceModifier.size(key.width, key.height).cornerRadius(corner).semantics { contentDescription = label }.then(action)) {}
        }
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
