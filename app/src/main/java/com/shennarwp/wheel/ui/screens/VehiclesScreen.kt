package com.shennarwp.wheel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.core.model.Cost
import com.shennarwp.wheel.core.model.Reminder
import com.shennarwp.wheel.core.model.ReminderStatus
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.photo.PhotoCrop
import com.shennarwp.wheel.core.stats.FuelLog
import com.shennarwp.wheel.core.stats.LOW_TANK
import com.shennarwp.wheel.core.stats.YearSpending
import com.shennarwp.wheel.core.stats.isUpToDate
import com.shennarwp.wheel.core.stats.kmToNextFillUp
import com.shennarwp.wheel.core.stats.tankLeft
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.CountDrums
import com.shennarwp.wheel.ui.components.DeleteDialog
import com.shennarwp.wheel.ui.components.DrumSize
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.Key
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LabeledFigure
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalFloatingBar
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.LocalKeysOnPicture
import com.shennarwp.wheel.ui.components.MeterRow
import com.shennarwp.wheel.ui.components.NumberPlate
import com.shennarwp.wheel.ui.components.OdometerReadout
import com.shennarwp.wheel.ui.components.OneUiColors
import com.shennarwp.wheel.ui.components.OneUiFigure
import com.shennarwp.wheel.ui.components.PageTitle
import com.shennarwp.wheel.ui.components.RowDivider
import com.shennarwp.wheel.ui.components.ScreenBar
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.TonalStrip
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.VehiclePhoto
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.chromeBar
import com.shennarwp.wheel.ui.components.framedPicture
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.components.photoFade
import com.shennarwp.wheel.ui.components.wide
import com.shennarwp.wheel.ui.components.wideCard
import com.shennarwp.wheel.ui.components.woodConsole
import com.shennarwp.wheel.ui.components.woodTrim
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatShortDay
import com.shennarwp.wheel.ui.formatVehicleName
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.ModernColors
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** A vehicle with what the vehicle screens show about it. */
internal data class VehicleSummary(
    val vehicle: Vehicle,
    val photo: File?,
    val tripCount: Int,
    val meters: Double,
    val isDefault: Boolean,
    val fuelLog: FuelLog = FuelLog(emptyList()),
    val costs: List<Cost> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
)

private suspend fun loadSummaries(repository: WheelRepository): List<VehicleSummary> {
    val trips = repository.listTripSummaries()
    val defaultId = repository.loadSettings().defaultVehicleId
    return repository.listVehicles().map { vehicle ->
        val vehicleTrips = trips.filter { it.vehicleId == vehicle.id }
        VehicleSummary(
            vehicle = vehicle,
            photo = repository.vehiclePhoto(vehicle.id),
            tripCount = vehicleTrips.size,
            meters = vehicleTrips.sumOf { it.stats?.distanceMeters ?: 0.0 },
            isDefault = vehicle.id == defaultId,
            fuelLog = FuelLog(repository.listFuelings(vehicle.id)),
            costs = repository.listCosts(vehicle.id),
            reminders = repository.listReminders(vehicle.id),
        )
    }
}

private fun makeAndYear(vehicle: Vehicle): String =
    listOfNotNull(vehicle.make.takeIf { it.isNotBlank() }, vehicle.year?.toString()).joinToString(", ")

private fun fuelSummary(log: FuelLog): String {
    if (log.entries.isEmpty()) return "No fill-ups yet"
    return listOfNotNull(log.litersPer100Km?.let(::formatConsumption), formatCount(log.entries.size, "fill-up")).joinToString(", ")
}

private fun costSummary(costs: List<Cost>): String =
    if (costs.isEmpty()) "No costs yet" else monthSummary(costs.size, "cost", costs.map { it.amount to it.currency })

private fun wholeKilometres(vehicle: Vehicle): Long = (vehicle.odometerKm ?: 0.0).toLong()

@Composable
fun VehiclesScreen(repository: WheelRepository, onAdd: () -> Unit, onOpen: (String) -> Unit, onReminders: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var vehicles by remember { mutableStateOf<List<VehicleSummary>?>(null) }
    LaunchedEffect(repository, dataVersion) { vehicles = loadSummaries(repository) }
    VehiclesContent(
        vehicles = vehicles,
        onAdd = onAdd,
        onOpen = onOpen,
        onDefaultChange = { id, isDefault ->
            vehicles = vehicles?.map { it.copy(isDefault = isDefault && it.vehicle.id == id) }
            scope.launch { repository.setDefaultVehicle(id.takeIf { isDefault }) }
        },
        onReminders = onReminders,
        today = rememberToday(),
    )
}

@Composable
internal fun VehiclesContent(
    vehicles: List<VehicleSummary>?,
    onAdd: () -> Unit,
    onOpen: (String) -> Unit,
    onDefaultChange: (String, Boolean) -> Unit,
    onReminders: (String) -> Unit = {},
    today: LocalDate = LocalDate.now(),
) {
    val isViewer = LocalIsViewer.current
    WheelPage(
        header = {
            PageTitle("Vehicles") {
                if (isViewer) return@PageTitle
                if (ClusterStyle.isW206 || ClusterStyle.isW220 || ClusterStyle.isModern) {
                    SmallKey("Add", onAdd, icon = WheelIcons.Plus)
                } else {
                    KeyTray { LabelKey("Add", onAdd, icon = WheelIcons.Plus, height = 38.dp, textStyle = WheelType.RowBold) }
                }
            }
        },
    ) {
        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (isLargeScreen()) {
                vehicles?.chunked(2)?.forEach { pair ->
                    // Both cards of a row are as tall as the taller one.
                    Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(24.dp)) {
                        pair.forEach { VehicleCard(it, today, onOpen, onReminders, onDefaultChange, Modifier.weight(1f).fillMaxHeight(), inColumns = true) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                vehicles?.forEach { VehicleCard(it, today, onOpen, onReminders, onDefaultChange) }
            }
            if (vehicles != null && (vehicles.isEmpty() || !isViewer)) {
                Caption(
                    if (isViewer) {
                        "No vehicles yet."
                    } else if (vehicles.isEmpty()) {
                        "Add your car to track its odometer and trips."
                    } else {
                        "You can change the vehicle on any trip."
                    },
                )
            }
        }
    }
}

/** A vehicle with its photo above the figures, or beside them on a phone held sideways. On a tablet, two are [inColumns] next to each other. */
@Composable
private fun VehicleCard(
    summary: VehicleSummary,
    today: LocalDate,
    onOpen: (String) -> Unit,
    onReminders: (String) -> Unit,
    onDefaultChange: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    inColumns: Boolean = false,
) {
    val isViewer = LocalIsViewer.current
    val vehicle = summary.vehicle
    val carded = ClusterStyle.isW201 || ClusterStyle.isModern
    val shape = RoundedCornerShape(if (ClusterStyle.isModern) 24.dp else 14.dp)
    val card = Modifier.clip(shape).background(WheelColors.Panel).border(1.dp, WheelColors.PanelBorder, shape)
    // In the W204 and W206 designs, photos span an upright phone.
    val inset = cardInset
    val face = if (ClusterStyle.isW212 || (ClusterStyle.isOneUi && !inColumns)) Modifier.wideCard() else if (carded) card else Modifier
    Column(modifier.fillMaxWidth().then(face)) {
        val openable = Modifier.clickable(role = Role.Button) { onOpen(vehicle.id) }
        val description = "Photo of ${formatVehicleName(vehicle)}"
        if (ClusterStyle.isW212) {
            ScreenBar(formatVehicleName(vehicle), openable) { VehicleMarks(summary, today) { onReminders(vehicle.id) } }
        }
        if (isLandscape() && !inColumns) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                VehiclePhoto(
                    summary.photo,
                    description,
                    Modifier.weight(1f).fillMaxHeight().then(openable).photoFrame(),
                )
                Column(Modifier.weight(1f).padding(start = if (carded) 0.dp else 24.dp)) {
                    VehicleFigures(summary, today, { onReminders(vehicle.id) }, openable)
                    if (!ClusterStyle.isModern && !isViewer) RowDivider()
                    Box(Modifier.padding(start = inset, end = inset, bottom = if (ClusterStyle.isR50) 6.dp else 0.dp)) { DefaultSwitch(summary, onDefaultChange) }
                }
            }
        } else {
            Column(openable) {
                val frame = (if (carded) Modifier else if (ClusterStyle.isW220) Modifier.wide() else if (inColumns) Modifier else Modifier.overMargins()).photoFrame()
                // Lower on a tablet held sideways, so that the figures fit below it.
                VehiclePhoto(summary.photo, description, frame.fillMaxWidth().aspectRatio(if (isLandscape()) 2f else PhotoCrop.ASPECT_RATIO))
                VehicleFigures(summary, today, { onReminders(vehicle.id) })
            }
            if (!ClusterStyle.isModern && !isViewer) RowDivider()
            Box(Modifier.padding(start = inset, end = inset, bottom = if (ClusterStyle.isR50) 6.dp else 0.dp)) { DefaultSwitch(summary, onDefaultChange) }
        }
    }
}

/** Two silver trims in the W204 design. In the W206 design the photo fades into the page. */
private fun Modifier.photoFrame(): Modifier = when (ClusterStyle.design) {
    ClusterDesign.W201 -> this
    ClusterDesign.W204 -> chromeBar()
    ClusterDesign.W206 -> photoFade()
    ClusterDesign.W220 -> framedPicture()
    ClusterDesign.W212, ClusterDesign.R50, ClusterDesign.LIGHT_BLUE, ClusterDesign.DARK_GREEN, ClusterDesign.ONE_UI_DARK -> this
}

/** Beside the name: what is due, and the arrow of a card that opens. */
@Composable
private fun VehicleMarks(summary: VehicleSummary, today: LocalDate, onReminders: () -> Unit) {
    DueBadge(ReminderStatus.of(summary.reminders, today, summary.vehicle.odometerKm).filter { it.isDue }, onReminders)
    Icon(WheelIcons.Chevron, null, Modifier.size(20.dp), WheelColors.WheelInk)
}

/** The space inside of a vehicle's card. Designs without cards have none. */
private val cardInset get() = if (ClusterStyle.isOneUi) 24.dp else if (ClusterStyle.isW201) 20.dp else if (ClusterStyle.isW212) 12.dp else if (ClusterStyle.isModern) 16.dp else 0.dp

@Composable
private fun VehicleFigures(summary: VehicleSummary, today: LocalDate, onReminders: () -> Unit, modifier: Modifier = Modifier) {
    val vehicle = summary.vehicle
    val inset = cardInset
    val fuel = fuelFigures(summary.fuelLog, vehicle, today)
    Column(modifier.padding(start = inset, end = inset, top = 16.dp, bottom = 14.dp)) {
        // The W212 has the name in a bar above the photo.
        if (!ClusterStyle.isW212) Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                formatVehicleName(vehicle),
                style = WheelType.Figure.copy(fontSize = 21.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            VehicleMarks(summary, today, onReminders)
        }
        makeAndYear(vehicle).takeIf { it.isNotEmpty() }?.let { Caption(it) }
        if (ClusterStyle.isModern) {
            TonalStrip(
                "Odometer, km" to wholeKilometres(vehicle).toString(),
                "Trips" to summary.tripCount.toString(),
                modifier = Modifier.padding(top = 12.dp),
                isOnCard = true,
            )
            if (fuel.isNotEmpty()) TonalStrip(*fuel.toTypedArray(), modifier = Modifier.padding(top = 8.dp), isOnCard = true)
            return@Column
        }
        if (!ClusterStyle.isW201) {
            Odometer(summary, Modifier.padding(top = 12.dp))
            FuelFigures(fuel)
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Caption("Odometer, km", Modifier.padding(bottom = 6.dp))
                val km = wholeKilometres(vehicle)
                CountDrums(km, DrumSize.Large, "$km km", digits = 6)
            }
            Column(horizontalAlignment = Alignment.End) {
                Caption("Trips", Modifier.padding(bottom = 6.dp))
                CountDrums(
                    summary.tripCount.toLong(),
                    DrumSize.Large,
                    formatCount(summary.tripCount, "trip"),
                    digits = 2,
                )
            }
        }
        FuelFigures(fuel)
    }
}

/** It is not known any better than that. */
internal fun inTens(km: Double): Int = (km / 10).roundToInt() * 10

/** What the fuel log says in short. Without a fill-up for long, the distance to the next one means nothing. */
private fun fuelFigures(log: FuelLog, vehicle: Vehicle, today: LocalDate): List<Pair<String, String>> {
    val last = log.entries.lastOrNull()?.fueling?.date
    val isRecent = log.isUpToDate(today)
    return listOfNotNull(
        log.litersPer100Km?.let { "l/100 km" to String.format(Locale.ROOT, "%.2f", it) },
        // A recent day needs no year, which leaves room for the third figure.
        last?.let { "Last fill-up" to formatShortDay(it, if (isRecent) it else today) },
        if (isRecent) log.kmToNextFillUp(vehicle.odometerKm, vehicle.tankLiters)?.let { "Next in, km" to inTens(it).toString() } else null,
    )
}

@Composable
private fun FuelFigures(figures: List<Pair<String, String>>) {
    if (figures.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp)) {
        figures.forEach { (label, value) -> LabeledFigure(label, value, Modifier.weight(1f)) }
    }
}

/** A bell with the number of reminders that are [due], red once one of them is overdue. */
@Composable
private fun DueBadge(due: List<ReminderStatus>, onOpen: () -> Unit) {
    if (due.isEmpty()) return
    val color = if (due.any { it.isReached }) WheelColors.RedInk else WheelColors.Accent
    Row(
        Modifier
            .clip(CircleShape)
            // The gloss bar of the W212 is too bright for the colours.
            .background(if (ClusterStyle.isW212) Color(0xD9101214) else color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.6f), CircleShape)
            .clickable(role = Role.Button, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = "${formatCount(due.size, "reminder")} due"
                role = Role.Button
                onClick {
                    onOpen()
                    true
                }
            }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        Arrangement.spacedBy(5.dp),
        Alignment.CenterVertically,
    ) {
        Icon(WheelIcons.Bell, null, Modifier.size(18.dp), color)
        Text(due.size.toString(), style = WheelType.RowBold, color = color)
    }
}

/** The photo at the top of a vehicle's page in the modern designs. */
private val HeroClip = Modifier.clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))

/** Whether the vehicle needs anything, and how much is left of the tank, of the time to the next reminder and of the year's costs. */
@Composable
private fun VehicleStatus(summary: VehicleSummary, today: LocalDate, onReminders: () -> Unit, onFuelPrices: () -> Unit) {
    val vehicle = summary.vehicle
    val log = summary.fuelLog
    val isRecent = log.isUpToDate(today)
    val tank = if (isRecent) log.tankLeft(vehicle.odometerKm, vehicle.tankLiters) else null
    val next = ReminderStatus.of(summary.reminders, today, vehicle.odometerKm).firstOrNull()
    val spending = YearSpending.of(today.year, log.entries.map { it.fueling }, summary.costs)?.takeIf { it.fuel + it.other > 0.0 }
    Column(Modifier.padding(top = 14.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
        if (tank != null || next != null) {
            val isLow = tank != null && tank <= LOW_TANK
            val (title, color) = when {
                next?.isReached == true -> "Overdue" to WheelColors.RedInk
                next?.isDue == true -> "Due soon" to WheelColors.Warning
                isLow -> "Fill up soon" to WheelColors.Warning
                else -> "Good" to WheelColors.Green
            }
            val fillUp = if (isRecent) log.kmToNextFillUp(vehicle.odometerKm, vehicle.tankLiters) else null
            val detail = when {
                next?.isDue == true -> "${next.reminder.title}, ${timeLeft(next)}"
                fillUp != null && inTens(fillUp) > 0 -> "Next fill-up in about ${inTens(fillUp)} km"
                fillUp != null -> "Time for a fill-up"
                else -> "No reminder is due"
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .wideCard()
                    .drawBehind {
                        val glow = Brush.radialGradient(listOf(color.copy(alpha = 0.32f), Color.Transparent), Offset(size.width / 2, size.height * 1.1f), size.width * 0.5f)
                        drawRect(glow)
                    }
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                Arrangement.spacedBy(4.dp),
                Alignment.CenterHorizontally,
            ) {
                Text(title, style = OneUiFigure, color = color)
                Text(detail, style = WheelType.Caption, color = WheelColors.Muted, textAlign = TextAlign.Center)
                // Only what helps with the status. Without anything to do, there is no key.
                val key = if (next?.isDue == true) "Reminders" to onReminders else if (isLow) "Fuel prices" to onFuelPrices else null
                key?.let { (label, onClick) -> LabelKey(label, onClick, Modifier.padding(top = 8.dp).widthIn(min = 160.dp), height = 44.dp) }
            }
        }
        if (tank == null && next == null && spending == null) return@Column
        Column(Modifier.fillMaxWidth().wideCard().padding(horizontal = 24.dp, vertical = 4.dp)) {
            if (tank != null) {
                val left = vehicle.tankLiters?.let { "about ${(it * tank).roundToInt()} of ${tankText(it)} l" }.orEmpty()
                val colors = if (tank <= LOW_TANK) listOf(OneUiColors.Red, OneUiColors.Amber) else listOf(OneUiColors.LightGreen, OneUiColors.Teal)
                MeterRow(WheelIcons.Fuel, "Tank", "${(tank * 100).roundToInt()}% left", left, tank.toFloat(), colors, divider = next != null || spending != null)
            }
            if (next != null) {
                val colors = when {
                    next.isReached -> listOf(OneUiColors.Red, OneUiColors.Red)
                    next.isDue -> listOf(OneUiColors.Amber, OneUiColors.Amber)
                    else -> listOf(OneUiColors.LightBlue, OneUiColors.Blue)
                }
                MeterRow(WheelIcons.Bell, next.reminder.title, timeLeft(next).replaceFirstChar { it.uppercase() }, "", next.progress.toFloat().takeIf { it > 0f }, colors, divider = spending != null)
            }
            if (spending != null) {
                val all = spending.fuel + spending.other
                val fuel = "${formatMoney(spending.fuel, spending.currency, decimals = 0)} for fuel"
                val colors = listOf(OneUiColors.Teal, OneUiColors.LightBlue)
                MeterRow(WheelIcons.Receipt, "Costs this year", formatMoney(all, spending.currency, decimals = 0), fuel, (spending.fuel / all).toFloat(), colors, divider = false)
            }
        }
    }
}

@Composable
private fun ModernOdometer(km: Long, modifier: Modifier) {
    if (ClusterStyle.hasRaisedKeys) {
        TonalStrip("Odometer" to "$km km", modifier = modifier)
        return
    }
    Row(
        modifier.fillMaxWidth().background(ModernColors.TonalPanel, RoundedCornerShape(24.dp)).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Caption("Odometer")
            Text("$km km", style = WheelType.Figure.copy(fontSize = 34.sp, lineHeight = 42.sp), maxLines = 1)
        }
        Box(Modifier.size(56.dp).background(ModernColors.TonalTrack, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Icon(WheelIcons.Car, null, Modifier.size(32.dp), WheelColors.Accent)
        }
    }
}

@Composable
private fun Odometer(summary: VehicleSummary, modifier: Modifier) =
    OdometerReadout(wholeKilometres(summary.vehicle), summary.meters, formatCount(summary.tripCount, "trip"), modifier)

@Composable
private fun DefaultSwitch(summary: VehicleSummary, onDefaultChange: (String, Boolean) -> Unit) {
    if (LocalIsViewer.current) return
    SwitchRow(
        title = "Default vehicle",
        subtitle = "Used for new trips",
        icon = WheelIcons.Car,
        checked = summary.isDefault,
        onCheckedChange = { onDefaultChange(summary.vehicle.id, it) },
        divider = false,
    )
}

@Composable
fun VehicleScreen(
    repository: WheelRepository,
    vehicleId: String,
    onEdit: () -> Unit,
    onShowTrips: () -> Unit,
    onFuelLog: () -> Unit,
    onCosts: () -> Unit,
    onReminders: () -> Unit,
    onStats: () -> Unit,
    onFuelPrices: () -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dataVersion by repository.dataVersion.collectAsStateWithLifecycle()
    var summary by remember { mutableStateOf<VehicleSummary?>(null) }
    var photoVersion by remember { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repository, vehicleId, dataVersion) {
        summary = loadSummaries(repository).firstOrNull { it.vehicle.id == vehicleId }
        if (summary == null) onBack()
    }
    val current = summary ?: return

    fun updatePhoto(change: suspend () -> Unit) {
        scope.launch {
            runCatching { change() }.onFailure { message = "Could not change the photo: ${it.message}" }
            summary = current.copy(photo = repository.vehiclePhoto(vehicleId))
            photoVersion++
        }
    }

    VehicleContent(
        summary = current,
        photoVersion = photoVersion,
        message = message,
        onPhoto = { jpeg -> updatePhoto { repository.saveVehiclePhoto(vehicleId, jpeg) } },
        onPhotoError = { message = it },
        onRemovePhoto = { updatePhoto { repository.deleteVehiclePhoto(vehicleId) } },
        onEdit = onEdit,
        onDelete = {
            scope.launch {
                // The reload that follows finds no vehicle and leaves the screen.
                runCatching { repository.deleteVehicle(vehicleId) }
                    .onFailure { message = "Could not delete the vehicle: ${it.message}" }
            }
        },
        onDefaultChange = { isDefault ->
            summary = current.copy(isDefault = isDefault)
            scope.launch { repository.setDefaultVehicle(vehicleId.takeIf { isDefault }) }
        },
        onShowTrips = onShowTrips,
        onBack = onBack,
        onFuelLog = onFuelLog,
        onCosts = onCosts,
        onReminders = onReminders,
        onStats = onStats,
        onFuelPrices = onFuelPrices,
    )
}

@Composable
internal fun VehicleContent(
    summary: VehicleSummary,
    photoVersion: Int,
    message: String?,
    onPhoto: (ByteArray) -> Unit,
    onPhotoError: (String) -> Unit,
    onRemovePhoto: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDefaultChange: (Boolean) -> Unit,
    onShowTrips: () -> Unit,
    onBack: () -> Unit,
    onFuelLog: () -> Unit = {},
    onCosts: () -> Unit = {},
    onReminders: () -> Unit = {},
    onStats: () -> Unit = {},
    onFuelPrices: () -> Unit = {},
) {
    val isViewer = LocalIsViewer.current
    val vehicle = summary.vehicle
    var showPhotoSheet by rememberSaveable { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    val description = "Photo of ${formatVehicleName(vehicle)}"
    val keys = @Composable {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BackKey(onBack)
            if (!isViewer) IconKeyTray {
                IconKey(WheelIcons.Camera, "Vehicle photo", { showPhotoSheet = true })
                IconKey(WheelIcons.Edit, "Edit vehicle", onEdit)
                IconKey(
                    WheelIcons.Trash,
                    "Delete vehicle",
                    { showDelete = true },
                    contentColor = WheelColors.RedInk,
                )
            }
        }
    }
    val details = @Composable {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Column(Modifier.padding(start = if (ClusterStyle.isOneUi) 4.dp else 0.dp)) {
                Text(formatVehicleName(vehicle), style = WheelType.TripTitle)
                makeAndYear(vehicle).takeIf { it.isNotEmpty() }?.let { Caption(it) }
            }
            message?.let { Caption(it, Modifier.padding(top = 8.dp), WheelColors.RedInk) }
            if (ClusterStyle.isOneUi) {
                VehicleStatus(summary, rememberToday(), onReminders, onFuelPrices)
            } else if (ClusterStyle.isModern) {
                ModernOdometer(wholeKilometres(vehicle), Modifier.padding(top = 14.dp, bottom = 12.dp))
            } else if (!ClusterStyle.isW201) {
                Odometer(summary, Modifier.padding(top = 14.dp, bottom = 10.dp))
            } else {
                Caption("Odometer, km", Modifier.padding(top = 18.dp, bottom = 6.dp))
                val km = wholeKilometres(vehicle)
                CountDrums(km, DrumSize.Huge, "$km km", digits = 6)
                Spacer(Modifier.height(14.dp))
                ValueRow("Logged with Wheel", formatDistance(summary.meters))
            }
            Group {
                if (ClusterStyle.isOneUi) ValueRow("Odometer", "${wholeKilometres(vehicle)} km")
                if (ClusterStyle.isModern) ValueRow("Logged with Wheel", formatDistance(summary.meters))
                if (vehicle.plate.isBlank()) {
                    ValueRow("Plate", "Not set")
                } else {
                    ValueRow("Plate") {
                        Spacer(Modifier.weight(1f))
                        NumberPlate(vehicle.plate)
                    }
                }
                ValueRow("Fuel type", vehicle.fuelType.ifBlank { "Not set" })
                vehicle.tankLiters?.let { ValueRow("Tank", "${tankText(it)} l") }
                if (vehicle.notes.isNotBlank()) ValueRow("Notes", vehicle.notes)
                summary.fuelLog.kmToNextFillUp(vehicle.odometerKm, vehicle.tankLiters)?.let { km ->
                    ValueRow("Next fill-up", if (inTens(km) == 0) "About now" else "In about ${inTens(km)} km")
                }
                LinkRow("Fuel log", fuelSummary(summary.fuelLog), onFuelLog, icon = WheelIcons.Fuel)
                LinkRow("Costs", costSummary(summary.costs), onCosts, icon = WheelIcons.Receipt)
                LinkRow("Reminders", reminderSummary(summary.reminders, vehicle, rememberToday()), onReminders, icon = WheelIcons.Bell)
                LinkRow("Statistics", "Consumption, CO₂ and costs", onStats, icon = WheelIcons.Chart)
                DefaultSwitch(summary) { _, isDefault -> onDefaultChange(isDefault) }
            }
        }
    }
    val showTrips = @Composable {
        val console = if (ClusterStyle.isW220 && !isLandscape()) Modifier.padding(top = 3.dp).woodConsole().padding(top = 6.dp, bottom = 4.dp) else Modifier
        KeyTray(
            console
                .navigationBarsPadding()
                .padding(bottom = LocalFloatingBar.current)
                .padding(horizontal = if (ClusterStyle.isW204) 0.dp else 20.dp)
                .padding(top = 8.dp, bottom = 12.dp)
                .fillMaxWidth(),
        ) {
            Key(onShowTrips, Modifier.weight(1f).height(56.dp), if (ClusterStyle.isModern) KeyTone.Primary else KeyTone.Neutral) {
                Spacer(Modifier.width(18.dp))
                val style = WheelType.BodyBold.copy(fontSize = 17.sp)
                Text("Show trips", style = style, modifier = Modifier.weight(1f))
                Text(summary.tripCount.toString(), style = style)
                Spacer(Modifier.width(10.dp))
                Icon(WheelIcons.Chevron, null, Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
            }
        }
    }

    if (isLandscape()) {
        // The photo and the key below it stay in place. Only the details scroll.
        Row(Modifier.fillMaxSize().pageBackground()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Box(Modifier.weight(1f)) {
                    VehiclePhoto(summary.photo, description, Modifier.fillMaxSize(), photoVersion)
                    CompositionLocalProvider(LocalKeysOnPicture provides true, content = keys)
                }
                showTrips()
            }
            Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = LocalFloatingBar.current)) { details() }
        }
    } else {
        Column(Modifier.fillMaxSize().pageBackground()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Box {
                    VehiclePhoto(
                        summary.photo,
                        description,
                        Modifier
                            .then(if (ClusterStyle.isW220) Modifier.woodTrim() else Modifier.photoFrame())
                            .then(if (ClusterStyle.isModern) HeroClip else Modifier)
                            .fillMaxWidth()
                            // Otherwise it would fill half of an upright tablet.
                            .aspectRatio(if (isLargeScreen()) 2f else PhotoCrop.ASPECT_RATIO),
                        photoVersion,
                    )
                    CompositionLocalProvider(LocalKeysOnPicture provides true, content = keys)
                }
                details()
            }
            showTrips()
        }
    }

    if (showPhotoSheet) {
        VehiclePhotoSheet(
            photo = summary.photo,
            photoVersion = photoVersion,
            onPhoto = {
                showPhotoSheet = false
                onPhoto(it)
            },
            onError = {
                showPhotoSheet = false
                onPhotoError(it)
            },
            onRemove = {
                showPhotoSheet = false
                onRemovePhoto()
            },
            onDismiss = { showPhotoSheet = false },
        )
    }
    if (showDelete) {
        val trips = if (summary.tripCount == 0) {
            ""
        } else {
            " Its ${formatCount(summary.tripCount, "trip")} will stay, without a vehicle."
        }
        DeleteDialog(
            title = "Delete this vehicle?",
            text = "“${formatVehicleName(vehicle)}” and its photo will be deleted.$trips This can’t be undone.",
            keepLabel = "Keep vehicle",
            onDelete = {
                showDelete = false
                onDelete()
            },
            onDismiss = { showDelete = false },
        )
    }
}
