package com.shennarwp.wheel.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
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
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.shennarwp.wheel.WheelActivity
import com.shennarwp.wheel.WheelApplication
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.ReminderStatus
import com.shennarwp.wheel.core.stats.Highlights
import com.shennarwp.wheel.core.stats.MonthSummary
import com.shennarwp.wheel.core.stats.latestStarted
import com.shennarwp.wheel.data.DeviceSync
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.recording.RecordingController
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.formatMonth
import com.shennarwp.wheel.ui.formatTime
import com.shennarwp.wheel.ui.screens.timeLeft
import com.shennarwp.wheel.ui.screens.title
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The texts and the route in the overview widget. Lists of texts begin with the longest, and go on with shorter forms for a narrow widget. */
internal data class Overview(
    val design: ClusterDesign,
    val month: Month,
    /** The trip that is being recorded, or else what was chosen in the settings. Null if there is nothing to show yet. */
    val middle: Middle?,
    /** Not while driving. */
    val parked: Line?,
    val reminder: Line?,
    /** Whether the screen of the R50 is lit. */
    val isLit: Boolean = false,
) {
    data class Month(val name: String, val distance: String, val trips: String, val time: List<String>)

    /** A trip or a figure. Tapping it starts the [action] of the app with the [tripId] or the [vehicleId]. A figure has an [icon] instead of a [route]. */
    data class Middle(
        val title: String,
        val date: List<String>,
        val figures: List<String>,
        val route: List<List<GeoPoint>> = emptyList(),
        val action: String,
        val tripId: String? = null,
        val vehicleId: String? = null,
        val icon: ImageVector = WheelIcons.Car,
    ) {
        val isRecording get() = action == WheelActivity.ACTION_RECORDING
    }

    /** The [vehicleId] is that of a reminder. */
    data class Line(val text: String, val detail: List<String>, val vehicleId: String? = null)
}

/** Changes when a recording starts or ends and with every kilometre, but not with every GPS fix. */
private data class Recorded(val sinceUtcMs: Long, val km: Int)

private suspend fun loadOverview(repository: WheelRepository, design: ClusterDesign, isLit: Boolean, recorded: Recorded?, turn: Int): Overview {
    val today = LocalDate.now()
    val trips = repository.listTripSummaries()
    val month = YearMonth.from(today)
    val summary = MonthSummary.of(month, trips)
    fun km(meters: Double) = String.format(Locale.ROOT, "%.0f km", meters / 1_000)
    val vehicles = repository.listVehicles()
    val middle = if (recorded != null) {
        Overview.Middle("Recording", listOf("Since ${formatTime(recorded.sinceUtcMs)}"), listOf("${recorded.km} km"), action = WheelActivity.ACTION_RECORDING)
    } else {
        val settings = repository.loadSettings()
        val now = System.currentTimeMillis()
        val vehicle = listOf(settings.defaultVehicleId, trips.firstOrNull()?.vehicleId).firstNotNullOfOrNull { id -> vehicles.firstOrNull { it.id == id } } ?: vehicles.singleOrNull()
        val lastEnd = trips.latestStarted(now)?.let { repository.tripEndUtcMs(it.id) }
        Highlights(trips, repository.newRoadMeters(), vehicle, vehicle?.let { repository.listFuelings(it.id) }.orEmpty(), today, now, turn, lastEnd).find(settings.widgetHighlight)
            ?.let { found -> overviewMiddle(found, today) { trip -> repository.loadRoutePreview(trip.id).map { segment -> segment.points.map { it.geoPoint } } } }
    }
    val parked = if (recorded != null) null else repository.parkedCar()
    val reminder = vehicles
        .flatMap { vehicle -> ReminderStatus.of(repository.listReminders(vehicle.id), today, vehicle.odometerKm).map { vehicle.id to it } }
        .minWithOrNull(compareBy(ReminderStatus.byUrgency) { it.second })
    return Overview(
        design = design,
        month = Overview.Month(
            name = formatMonth(month, today),
            distance = km(summary?.meters ?: 0.0),
            trips = formatCount(summary?.tripCount ?: 0, "trip"),
            time = formatHours(summary?.seconds ?: 0.0).let { listOf("$it driving", it) },
        ),
        middle = middle,
        parked = parked?.let {
            val day = Instant.ofEpochMilli(it.sinceUtcMs).atZone(ZoneId.systemDefault()).toLocalDate()
            Overview.Line(it.place ?: "Parked car", listOf(if (day == today) formatTime(it.sinceUtcMs) else formatDay(day, today).substringAfter(' ')))
        },
        reminder = reminder?.let { (vehicleId, status) ->
            val left = timeLeft(status)
            Overview.Line(status.reminder.title, listOf(left, left.substringBefore(" or ").substringBefore(',')).distinct(), vehicleId)
        },
        isLit = isLit,
    )
}

class OverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OverviewWidget()

    /** Also once an hour. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        OverviewWidget.refresh(context)
        super.onUpdate(context, appWidgetManager, appWidgetIds)
    }
}

/** Sums up the month, the last trip or another figure, the parked car and the next reminder. Each part opens its page. */
class OverviewWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = overviews.filterNotNull().first()
        provideContent {
            val overview by overviews.collectAsState()
            OverviewWidgetContent(overview ?: initial)
        }
    }

    companion object {
        private const val TAG = "OverviewWidget"
        private const val SYNC_WORK = "widget-sync"
        private const val HOUR_MS = 60 * 60 * 1000L

        private val overviews = MutableStateFlow<Overview?>(null)
        private val refreshes = MutableStateFlow(0)

        private const val PREFERENCES = "overview-widget"
        private const val UNLOCKS = "unlocks"

        /** Loads everything again. A viewer looks for new trips of the main phone too, which it otherwise does when the app opens. */
        internal fun refresh(context: Context) {
            refreshes.update { it + 1 }
            if (!DeviceSync.isViewer) return
            WorkManager.getInstance(context).enqueueUniqueWork(SYNC_WORK, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<WidgetSyncWorker>().build())
        }

        /** Goes on to the next figure when the phone is unlocked. Android tells this only to apps that are running, so otherwise the next hour does. */
        fun changeWithUnlocking(context: Context) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val preferences = preferences(context)
                    preferences.edit { putInt(UNLOCKS, preferences.getInt(UNLOCKS, 0) + 1) }
                    refreshes.update { it + 1 }
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        }

        private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

        /** Counts hours and unlocks. The unlocks are kept, or the widget would go back to earlier figures after Android has closed the app. */
        internal fun turn(context: Context, nowUtcMs: Long): Int = (nowUtcMs / HOUR_MS).toInt() + preferences(context).getInt(UNLOCKS, 0)

        /** Loads what the widgets show whenever it may have changed, as long as there are any. */
        suspend fun keepUpdated(context: Context, repository: WheelRepository) {
            val recorded = RecordingController.status
                .map { status -> status.startedAtUtcMs?.takeIf { status.isRecording }?.let { Recorded(it, (status.liveTrack.meters / 1_000).toInt()) } }
                .distinctUntilChanged()
            combine(repository.dataVersion, refreshes, ClusterStyle.designs.filterNotNull(), WidgetLight.isLit.filterNotNull(), recorded) { _, _, design, isLit, trip -> Triple(design, isLit, trip) }
                .collectLatest { (design, isLit, trip) ->
                    // An import or a trip changes the data several times.
                    delay(500)
                    try {
                        if (GlanceAppWidgetManager(context).getGlanceIds(OverviewWidget::class.java).isEmpty()) return@collectLatest
                        overviews.value = loadOverview(repository, design, isLit, trip, turn(context, System.currentTimeMillis()))
                        OverviewWidget().updateAll(context)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Log.w(TAG, "Could not update the widget", error)
                    }
                }
        }
    }
}

@Composable
private fun OverviewWidgetContent(overview: Overview) {
    val context = LocalContext.current
    val size = LocalSize.current
    val layout = remember(overview, size) { overviewLayout(overview, size, context.resources.configuration.fontScale) }
    val picture = remember(overview, layout) { overviewPicture(context, overview, layout) }
    Box(GlanceModifier.fillMaxSize()) {
        Image(
            ImageProvider(picture),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        (layout.parts.toList() + listOfNotNull(layout.monthLine?.let { OverviewPart.MONTH to it }, layout.route?.let { OverviewPart.MIDDLE to it })).forEach { (part, area) ->
            val (label, intent) = when (part) {
                OverviewPart.MONTH -> with(overview.month) { listOf(name, distance, trips, time.first()).joinToString(", ") } to WheelActivity.intent(context, WheelActivity.ACTION_TRIPS)
                OverviewPart.MIDDLE -> {
                    val middle = overview.middle
                    (middle?.let { (listOf(it.title, it.date.first()) + it.figures).joinToString(", ") } ?: NO_TRIPS) to
                        WheelActivity.intent(context, middle?.action ?: WheelActivity.ACTION_TRIPS, vehicle = middle?.vehicleId, trip = middle?.tripId)
                }
                OverviewPart.PARKED -> "Parked car, ${overview.parked?.text}" to WheelActivity.intent(context, WheelActivity.ACTION_PARKED_CAR)
                OverviewPart.REMINDER -> with(overview.reminder) { "Reminder, ${this?.text}, ${this?.detail?.first()}" to WheelActivity.intent(context, WheelActivity.ACTION_REMINDERS, vehicle = this?.vehicleId) }
            }
            Box(GlanceModifier.fillMaxSize().padding(start = area.left, top = area.top)) {
                Box(
                    GlanceModifier
                        .size(area.width, area.height)
                        .cornerRadius(10.dp)
                        .semantics { contentDescription = label }
                        .clickable(actionStartActivity(intent)),
                ) {}
            }
        }
    }
}

/** Loads the file of the main phone while the app is closed. */
class WidgetSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        DeviceSync.load(applicationContext, (applicationContext as WheelApplication).repository)
        // Whatever went wrong is shown on the Sync page, and the next hour tries again.
        return Result.success()
    }
}
