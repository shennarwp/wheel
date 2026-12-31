package com.shennarwp.wheel.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.shennarwp.wheel.core.model.FuelGrade
import com.shennarwp.wheel.core.model.FuelOffer
import com.shennarwp.wheel.core.model.FuelOrder
import com.shennarwp.wheel.core.model.FuelSearch
import com.shennarwp.wheel.core.model.FuelStation
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.PriceLevel
import com.shennarwp.wheel.core.model.fuelOffers
import com.shennarwp.wheel.core.provider.EtaEstimate
import com.shennarwp.wheel.core.provider.FoundPlace
import com.shennarwp.wheel.core.provider.MapsProviderException
import com.shennarwp.wheel.core.stats.FuelDetour
import com.shennarwp.wheel.core.stats.FuelUse
import com.shennarwp.wheel.core.stats.bestFirst
import com.shennarwp.wheel.core.stats.detourFrom
import com.shennarwp.wheel.data.FoundStations
import com.shennarwp.wheel.data.UsualFuel
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.BackKey
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.EntryLine
import com.shennarwp.wheel.ui.components.EntryRow
import com.shennarwp.wheel.ui.components.FuelMap
import com.shennarwp.wheel.ui.components.Group
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.KeyTone
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LinkRow
import com.shennarwp.wheel.ui.components.LocalIsViewer
import com.shennarwp.wheel.ui.components.MapWithSheet
import com.shennarwp.wheel.ui.components.MonthList
import com.shennarwp.wheel.ui.components.OneUiColors
import com.shennarwp.wheel.ui.components.PillTab
import com.shennarwp.wheel.ui.components.ScreenColors
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.components.bottomDivider
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.monthRows
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatConsumption
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDay
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatHours
import com.shennarwp.wheel.ui.formatMoment
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.formatTime
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What the page shows. The [centre] is the place the user chose, or else their position. */
internal data class FuelPricesState(
    val grade: FuelGrade,
    val search: FuelSearch,
    val place: FoundPlace? = null,
    val centre: GeoPoint? = null,
    val position: GeoPoint? = null,
    val found: FoundStations? = null,
    val isLoading: Boolean = false,
    /** Why there is no position to search around. */
    val problem: String? = null,
    val canLocate: Boolean = true,
    val usual: UsualFuel? = null,
) {
    /** What the vehicle takes and uses, unless the prices are for another kind of fuel. */
    val use: FuelUse? get() = usual?.takeIf { (it.grade == FuelGrade.DIESEL) == (grade == FuelGrade.DIESEL) }?.use
}

private val PlaceSaver = listSaver<FoundPlace?, Any>(
    save = { if (it == null) emptyList() else listOf(it.name, it.point.lat, it.point.lng) },
    restore = { if (it.isEmpty()) null else FoundPlace(it[0] as String, GeoPoint(it[1] as Double, it[2] as Double)) },
)

/** The petrol stations around the user or a place, with their prices. */
@Composable
fun FuelPricesScreen(repository: WheelRepository, onFuelUp: (vehicleId: String, FuelStop) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val permissions = rememberPermissionRequests()
    val canLocate = PermissionLamp.Location !in permissions.missing
    var place by rememberSaveable(stateSaver = PlaceSaver) { mutableStateOf<FoundPlace?>(null) }
    var refreshes by remember { mutableIntStateOf(0) }
    var doneRefreshes by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<FuelPricesState?>(null) }

    LaunchedEffect(repository) {
        val search = repository.loadSettings().fuelSearch
        val usual = repository.usualFuel()
        state = FuelPricesState(search.grade ?: usual.grade, search, usual = usual)
    }
    val radiusKm = state?.search?.radiusKm
    LaunchedEffect(place, canLocate, refreshes, radiusKm) {
        if (radiusKm == null) return@LaunchedEffect
        val isRefresh = refreshes != doneRefreshes
        state = state?.copy(place = place, isLoading = true, problem = null, canLocate = canLocate)
        val position = if (canLocate) currentPosition(context) else null
        val centre = place?.point ?: position
        if (centre == null) {
            val problem = if (canLocate) "Your position is not known yet. Try again, or choose a place." else null
            state = state?.copy(isLoading = false, position = null, centre = null, found = null, problem = problem)
            return@LaunchedEffect
        }
        state = state?.copy(centre = centre, position = position)
        val found = repository.fuelPrices.find(centre, radiusKm, isRefresh)
        doneRefreshes = refreshes
        state = state?.copy(found = found, isLoading = false)
    }

    FuelPricesContent(
        state = state ?: return,
        onSearch = {
            state = state?.copy(search = it, grade = it.grade ?: state!!.grade)
            repository.saveFuelSearch(it)
        },
        onRefresh = { refreshes++ },
        findPlace = { placeByPhone(context, it) ?: repository.fuelPrices.place(it) },
        findWay = repository.fuelPrices::way,
        onPlace = { place = it },
        onAllowLocation = { permissions.request(PermissionLamp.Location) },
        onNavigate = { showWay(context, it, "driving") },
        onFuelUp = onFuelUp,
        onBack = onBack,
    )
}

@Composable
internal fun FuelPricesContent(
    state: FuelPricesState,
    onSearch: (FuelSearch) -> Unit,
    onRefresh: () -> Unit,
    findPlace: suspend (String) -> FoundPlace?,
    findWay: suspend (GeoPoint, GeoPoint) -> EtaEstimate?,
    onPlace: (FoundPlace?) -> Unit,
    onAllowLocation: () -> Unit,
    onNavigate: (GeoPoint) -> Unit,
    onFuelUp: (vehicleId: String, FuelStop) -> Unit,
    onBack: () -> Unit,
    startsWithMap: Boolean = false,
) {
    // Held sideways, the map is beside the list.
    val hasBoth = isLandscape()
    var showsMap by rememberSaveable { mutableStateOf(startsWithMap) }
    var showsFilter by rememberSaveable { mutableStateOf(false) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var brand by rememberSaveable { mutableStateOf<String?>(null) }
    val search = state.search
    val stations = state.found?.stations.orEmpty()
    // The nearest open station of any brand is what the others are compared with.
    val nearest = remember(stations, state.centre, state.grade, search.radiusKm) {
        state.centre?.let { fuelOffers(stations, it, state.grade, FuelSearch(radiusKm = search.radiusKm, order = FuelOrder.NEAREST)) }?.firstOrNull { it.station.isOpen != false }
    }
    val use = state.use
    // Without figures from the fuel log, there is no saving to sort by.
    val canSave = use != null && nearest != null
    val order = if (search.order == FuelOrder.SAVING && !canSave) FuelOrder.CHEAPEST else search.order
    val offers = remember(stations, state.centre, state.grade, search, brand, order, nearest, use) {
        val found = state.centre?.let { fuelOffers(stations, it, state.grade, search, brand) }.orEmpty()
        if (order == FuelOrder.SAVING && use != null && nearest != null) found.bestFirst(nearest, use) else found
    }
    val detourOf = { offer: FuelOffer -> if (use == null || nearest == null) null else offer.detourFrom(nearest, use) }
    BackHandler(enabled = showsMap && !hasBoth) { showsMap = false }

    val map = @Composable { modifier: Modifier ->
        val centre = state.centre
        if (centre == null) {
            Box(modifier.padding(20.dp), Alignment.Center) { Status(state, offers, onAllowLocation) }
        } else {
            FuelMap(centre, state.position, search.radiusKm, offers, { openId = it.station.id }, modifier)
        }
    }
    val header = @Composable {
        BackHeader("Fuel", onBack) {
            IconKeyTray {
                if (!hasBoth) {
                    IconKey(if (showsMap) WheelIcons.List else WheelIcons.Map, if (showsMap) "Show the list" else "Show the map", { showsMap = !showsMap })
                }
                IconKey(WheelIcons.Settings, "Place and filters", { showsFilter = true })
            }
        }
    }
    val grades = @Composable {
        SelectorKeys(
            Grades,
            state.grade,
            { onSearch(search.copy(grade = it)) },
            Modifier.edgeToEdge().fillMaxWidth(),
        )
    }
    val nextOrder = {
        val orders = FuelOrder.entries.filter { it != FuelOrder.SAVING || canSave }
        onSearch(search.copy(order = orders[(orders.indexOf(order) + 1) % orders.size]))
    }
    val sorting = @Composable {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${state.place?.name ?: "Around you"}, ${search.radiusKm} km", style = WheelType.RowBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.isLoading || state.found != null) Caption(if (state.isLoading) "Looking up prices…" else summary(state, offers, brand))
            }
            IconKeyTray { IconKey(WheelIcons.Refresh, "Look up the prices again", onRefresh, enabled = !state.isLoading) }
            SmallKey(order.label, nextOrder)
        }
    }
    if (ClusterStyle.isOneUi && showsMap && !hasBoth) {
        MapWithSheet(corner = { BackKey(onBack) }, map = { if (state.centre != null) map(it) }) {
            StationsOnSheet(
                state,
                offers,
                summary(state, offers, brand),
                order,
                detourOf,
                nearest?.takeIf { use != null },
                onOpen = { openId = it.station.id },
                onRefresh = onRefresh,
                onFilter = { showsFilter = true },
                onGrade = { onSearch(search.copy(grade = it)) },
                onOrder = nextOrder,
                onList = { showsMap = false },
                onAllowLocation = onAllowLocation,
            )
        }
    } else Row(Modifier.fillMaxSize().then(rowBackground())) {
        Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Box(Modifier.padding(top = 8.dp, bottom = 10.dp)) { header() }
            grades()
            if (showsMap && !hasBoth) {
                Column(Modifier.padding(vertical = 5.dp)) { if (state.centre != null) Status(state, offers, onAllowLocation) }
                map(Modifier.overMargins().fillMaxWidth().weight(1f))
            } else {
                sorting()
                Status(state, offers, onAllowLocation)
                Offers(offers, nearest?.takeIf { use != null }, detourOf, state.found != null, { openId = it.station.id })
            }
        }
        if (hasBoth) map(Modifier.weight(1.2f).fillMaxHeight())
    }

    if (showsFilter) {
        val brands = remember(stations) { stations.map { it.name }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() } }
        FilterSheet(state, brands, brand, { brand = it }, onSearch, findPlace, onPlace, onDismiss = { showsFilter = false })
    }
    val fuelUp = state.usual?.vehicleId?.let { vehicleId ->
        { stop: FuelStop ->
            openId = null
            onFuelUp(vehicleId, stop)
        }
    }
    offers.firstOrNull { it.station.id == openId }?.let { StationSheet(it, state.centre, nearest, use, findWay, onNavigate, fuelUp, onDismiss = { openId = null }) }
}

private val Grades = listOf(FuelGrade.SUPER_95 to "E5", FuelGrade.E10 to "E10", FuelGrade.DIESEL to "Diesel")

/** The stations below the map in the One UI design. The bar at the top hides them, which leaves more of the map. */
@Composable
private fun StationsOnSheet(
    state: FuelPricesState,
    offers: List<FuelOffer>,
    summary: String,
    order: FuelOrder,
    detourOf: (FuelOffer) -> FuelDetour?,
    nearest: FuelOffer?,
    onOpen: (FuelOffer) -> Unit,
    onRefresh: () -> Unit,
    onFilter: () -> Unit,
    onGrade: (FuelGrade) -> Unit,
    onOrder: () -> Unit,
    onList: () -> Unit,
    onAllowLocation: () -> Unit,
) {
    var isOpen by rememberSaveable { mutableStateOf(true) }
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { isOpen = !isOpen }
            .semantics { contentDescription = if (isOpen) "Hide the stations" else "Show the stations" }
            .padding(vertical = 12.dp),
        Alignment.Center,
    ) { Box(Modifier.size(36.dp, 4.dp).background(WheelColors.WellBorder, CircleShape)) }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Fuel prices", Modifier.semantics { heading() }, style = WheelType.ScreenTitle)
            if (state.isLoading || state.found != null) Caption(if (state.isLoading) "Looking up prices…" else summary)
        }
        IconKeyTray {
            IconKey(WheelIcons.Refresh, "Look up the prices again", onRefresh, enabled = !state.isLoading)
            IconKey(WheelIcons.Settings, "Place and filters", onFilter)
        }
    }
    Box(Modifier.padding(horizontal = 20.dp)) { Status(state, offers, onAllowLocation) }
    if (isOpen && offers.isNotEmpty()) {
        val list = rememberLazyListState()
        LaunchedEffect(offers) { list.scrollToItem(0) }
        LazyColumn(
            Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp).fillMaxWidth().heightIn(max = 216.dp).clip(RoundedCornerShape(24.dp)).background(OneUiColors.Inner),
            list,
        ) {
            itemsIndexed(offers, key = { _, offer -> offer.station.id }) { index, offer ->
                val saving = if (offer.station.id == nearest?.station?.id) "nearest" else detourOf(offer)?.label()?.replaceFirstChar { it.lowercase() }
                SheetStation(offer, saving, divider = index < offers.lastIndex) { onOpen(offer) }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
        val grade = Grades.indexOfFirst { it.first == state.grade }
        PillTab(Grades.getOrNull(grade)?.second ?: state.grade.label, WheelIcons.Fuel, true, { onGrade(Grades[(grade + 1) % Grades.size].first) }, Modifier.weight(1f).height(54.dp))
        PillTab(order.label, WheelIcons.Chart, true, onOrder, Modifier.weight(1f).height(54.dp))
        PillTab("List", WheelIcons.List, false, onList, Modifier.weight(1f).height(54.dp))
    }
}

@Composable
private fun SheetStation(offer: FuelOffer, saving: String?, divider: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .bottomDivider(divider, start = 66.dp, end = 16.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).background(OneUiColors.square(WheelIcons.Fuel), CircleShape), Alignment.Center) { Icon(WheelIcons.Fuel, contentDescription = null, Modifier.size(20.dp), Color.White) }
        Column(Modifier.weight(1f)) {
            Text(offer.station.title, style = WheelType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val state = if (offer.station.isOpen == false) "closed" else saving
            Caption(listOfNotNull(formatDistance(offer.distanceMeters), "maximum price".takeIf { offer.price.isMaximum }, state).joinToString(" · "))
        }
        PriceText(offer)
    }
}

private val FuelOrder.label: String
    get() = when (this) {
        FuelOrder.CHEAPEST -> "Cheapest"
        FuelOrder.NEAREST -> "Nearest"
        FuelOrder.SAVING -> "Best deal"
    }

private fun summary(state: FuelPricesState, offers: List<FuelOffer>, brand: String?): String = listOfNotNull(
    formatCount(offers.size, "station"),
    brand,
    "open only".takeIf { state.search.openOnly },
    state.found?.loadedUtcMs?.let(::formatTime),
).joinToString(" · ")

/** What keeps prices from being shown, or what is missing among them. */
@Composable
private fun Status(state: FuelPricesState, offers: List<FuelOffer>, onAllowLocation: () -> Unit) {
    Column {
        if (state.centre == null && !state.canLocate) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Caption("Allow Wheel to use your location, or choose a place in the filters.", Modifier.weight(1f))
                SmallKey("Allow", onAllowLocation)
            }
        }
        state.usual?.takeIf { it.isLow }?.let {
            val percent = (it.tankLeft!! * 20).roundToInt() * 5
            val left = if (percent == 0) "The tank is nearly empty" else "About $percent% of the tank is left"
            Caption("$left, going by your fuel log.", Modifier.padding(vertical = 4.dp), WheelColors.Warning)
        }
        val notes = listOfNotNull(state.problem) + state.found?.notes.orEmpty()
        notes.forEach { Caption(it, Modifier.padding(vertical = 4.dp), WheelColors.Ink) }
        if (state.found != null && !state.isLoading && offers.isEmpty() && state.found.stations.isNotEmpty()) {
            Caption("No station matches. Try a larger distance or fewer filters.", Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun ColumnScope.Offers(
    offers: List<FuelOffer>,
    nearest: FuelOffer?,
    detourOf: (FuelOffer) -> FuelDetour?,
    isLoaded: Boolean,
    onOpen: (FuelOffer) -> Unit,
) {
    val columns = if (isLargeScreen() && !isLandscape()) 2 else 1
    val list = rememberLazyGridState()
    // The list would stay at the station that was at its top, or at the credits, wherever they are now.
    LaunchedEffect(offers) { list.scrollToItem(0) }
    MonthList(list, isEmpty = offers.isEmpty()) {
        monthRows(offers, columns, keyOf = { it.station.id }, hasHeading = false) { _, offer, divider ->
            OfferRow(offer, detourOf(offer), isNearest = offer.station.id == nearest?.station?.id, divider) { onOpen(offer) }
        }
        if (isLoaded) item(key = "credits") { Credits() }
    }
}

/** Without a name, as in France, the street stands for the station. */
private val FuelStation.title: String get() = name.ifEmpty { street.ifEmpty { town } }

@Composable
private fun OfferRow(offer: FuelOffer, detour: FuelDetour?, isNearest: Boolean, divider: Boolean, onClick: () -> Unit) {
    val station = offer.station
    EntryRow(
        title = station.title,
        lines = listOf(if (station.name.isEmpty()) "" else station.street, station.town),
        onClick = onClick,
        modifier = Modifier,
        divider = divider,
        onlyEdits = false,
    ) {
        Column(horizontalAlignment = Alignment.End) {
            PriceText(offer)
            val instead = if (offer.grade == FuelGrade.SUPER_98) offer.grade.label + " · " else ""
            if (offer.price.isMaximum) EntryLine("Maximum price")
            EntryLine(instead + formatDistance(offer.distanceMeters))
            when {
                station.isOpen == false -> EntryLine("Closed")
                isNearest -> EntryLine("Nearest")
                detour != null -> EntryLine(detour.label(), WheelColors.Green.takeIf { detour.saving >= SAME_PRICE })
                else -> offer.price.sinceUtcMs?.takeIf { !offer.price.isMaximum }?.let { EntryLine(formatMoment(it)) }
            }
        }
    }
}

/** Less than ten cents make no difference. */
private const val SAME_PRICE = 0.1

private fun FuelDetour.label(): String = when {
    saving >= SAME_PRICE -> "Saves ${formatMoney(saving, "EUR")}"
    saving <= -SAME_PRICE -> "${formatMoney(-saving, "EUR")} more"
    else -> "About the same"
}

@Composable
private fun PriceText(offer: FuelOffer) {
    val price = formatMoney(offer.price.perLiter, "EUR", decimals = 3)
    val meaning = when (offer.level) {
        PriceLevel.LOWEST -> ", the lowest price"
        PriceLevel.HIGH -> ", a high price"
        PriceLevel.NORMAL -> ""
        null -> ", closed"
    }
    Text(
        price,
        Modifier.semantics { contentDescription = price + meaning },
        style = WheelType.Figure.onSurface().let { style ->
            offer.level.color()?.let { style.copy(color = it) } ?: style
        }.copy(textDecoration = if (offer.level == null) TextDecoration.LineThrough else null),
        maxLines = 1,
    )
}

/** Null for the usual ink. */
private fun PriceLevel?.color(): Color? = when (this) {
    PriceLevel.LOWEST -> WheelColors.Green
    PriceLevel.HIGH -> WheelColors.Warning
    PriceLevel.NORMAL -> null
    null -> WheelColors.Muted
}

@Composable
private fun Credits() {
    val uriHandler = LocalUriHandler.current
    fun open(address: String) = runCatching { uriHandler.openUri(address) }
    // An item of a list does not put its rows below each other by itself.
    Column(if (ClusterStyle.isW220) Modifier.background(ScreenColors.Row).padding(horizontal = 12.dp) else Modifier) {
        Group {
            LinkRow("Germany: MTS-K, by Tankerkönig", "Licence CC BY 4.0", { open("https://www.tankerkoenig.de/") }, icon = WheelIcons.Share)
            LinkRow("France: prix-carburants.gouv.fr", "Licence Ouverte 2.0", { open("https://www.prix-carburants.gouv.fr/") }, icon = WheelIcons.Share)
            LinkRow("Luxembourg: petrol.lu", "Official maximum prices", { open("https://www.petrol.lu/en/official-prices/") }, icon = WheelIcons.Share)
            LinkRow("Stations in Luxembourg: OpenStreetMap", "Open Database Licence", { open("https://www.openstreetmap.org/copyright") }, divider = false, icon = WheelIcons.Share)
        }
    }
}

@Composable
private fun StationSheet(
    offer: FuelOffer,
    from: GeoPoint?,
    nearest: FuelOffer?,
    use: FuelUse?,
    findWay: suspend (GeoPoint, GeoPoint) -> EtaEstimate?,
    onNavigate: (GeoPoint) -> Unit,
    onFuelUp: ((FuelStop) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val station = offer.station
    val estimated = if (use == null || nearest == null) null else offer.detourFrom(nearest, use)
    // Until the ways by road are known, and without a connection, the figures are estimated.
    val way by produceState<EtaEstimate?>(null, station.id, from) { value = from?.let { findWay(it, station.point) } }
    val nearestWay by produceState<EtaEstimate?>(null, estimated?.nearest?.station?.id, from) {
        value = estimated?.let { detour -> from?.let { findWay(it, detour.nearest.station.point) } }
    }
    val farther = way?.distanceMeters?.let { it - (nearestWay?.distanceMeters ?: return@let null) }
    val detour = if (farther == null || use == null || nearest == null) estimated else offer.detourFrom(nearest, use, farther)
    WheelSheet(station.title, onDismiss) {
        val address = listOf(if (station.name.isEmpty()) "" else station.street, station.town).filter { it.isNotEmpty() }.joinToString(", ")
        Caption(address)
        val opening = when (station.isOpen) {
            true -> "Open now"
            false -> "Closed now"
            null -> "Opening hours unknown"
        }
        val distance = way?.let { "${formatDistance(it.distanceMeters!!)}, ${formatHours(it.durationSeconds.coerceAtLeast(60).toDouble())} by car" }
            ?: "${formatDistance(offer.distanceMeters)} in a straight line"
        Caption("$opening · $distance", Modifier.padding(bottom = 10.dp))
        Group {
            val prices = listOf(FuelGrade.SUPER_95, FuelGrade.SUPER_98, FuelGrade.E10, FuelGrade.DIESEL).mapNotNull { grade -> station.prices[grade]?.let { grade to it } }
            prices.forEachIndexed { index, (grade, price) ->
                val since = price.sinceUtcMs?.takeIf { !price.isMaximum }?.let { ", ${formatMoment(it)}" }.orEmpty()
                ValueRow(grade.label + since, formatMoney(price.perLiter, "EUR", decimals = 3), divider = index < prices.lastIndex)
            }
        }
        offer.price.takeIf { it.isMaximum }?.sinceUtcMs?.let {
            val day = formatDay(Instant.ofEpochMilli(it).atZone(ZoneId.of("Europe/Luxembourg")).toLocalDate())
            Caption("The maximum prices in Luxembourg since $day. The station may charge less.", Modifier.padding(top = 4.dp))
        }
        if (detour != null && use != null) DetourFigures(detour, use, nearestWay?.distanceMeters.takeIf { farther != null })
        KeyTray(Modifier.edgeToEdge().fillMaxWidth().padding(top = 16.dp)) {
            if (onFuelUp != null && !LocalIsViewer.current) {
                val stop = FuelStop(listOf(station.title, station.town.trimStart { it.isDigit() || it == ' ' }).filter { it.isNotEmpty() }.distinct().joinToString(", "), offer.grade, offer.price.perLiter)
                LabelKey("Filled up", { onFuelUp(stop) }, Modifier.weight(1f), WheelIcons.Fuel, height = 52.dp)
            }
            LabelKey("Navigate", { onNavigate(station.point) }, Modifier.weight(1f), WheelIcons.Navigation, KeyTone.Primary, height = 52.dp)
        }
    }
}

/** How the saving comes about. [nearestByRoad] is the way to the nearest station, or null if the ways are estimated. */
@Composable
private fun DetourFigures(detour: FuelDetour, use: FuelUse, nearestByRoad: Double?) {
    fun signed(amount: Double) = (if (amount < 0) "−" else "+") + formatMoney(abs(amount), "EUR")
    val nearest = detour.nearest
    Caption("Instead of the nearest, ${nearest.station.title}, ${formatDistance(nearestByRoad ?: nearest.distanceMeters)}", Modifier.padding(top = 14.dp, bottom = 4.dp), WheelColors.Ink)
    Group {
        val comparison = if (abs(detour.less) < 0.005) "the same" else if (detour.less > 0) "less" else "more"
        ValueRow("${use.liters.roundToInt()} litres cost $comparison", signed(-detour.less))
        ValueRow("${if (detour.extraKm < 0) "Less" else "Extra"} driving, ${formatDistance(abs(detour.extraKm) * 1_000)}", signed(detour.driving))
        ValueRow("In all", detour.label(), divider = false)
    }
    val estimate = if (nearestByRoad == null) " The way by road is estimated." else ""
    Caption("With your usual fill-up and ${formatConsumption(use.litersPer100Km)}, there and back.$estimate", Modifier.padding(top = 4.dp))
}

@Composable
private fun FilterSheet(
    state: FuelPricesState,
    brands: List<String>,
    brand: String?,
    onBrand: (String?) -> Unit,
    onSearch: (FuelSearch) -> Unit,
    findPlace: suspend (String) -> FoundPlace?,
    onPlace: (FoundPlace?) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val search = state.search
    var text by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var choosesBrand by rememberSaveable { mutableStateOf(false) }

    fun find() {
        if (text.isBlank() || isSearching) return
        focus.clearFocus()
        isSearching = true
        message = null
        scope.launch {
            try {
                val found = findPlace(text.trim())
                if (found == null) message = "Wheel found no such place." else {
                    text = ""
                    onPlace(found)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: MapsProviderException) {
                message = "The search does not work at the moment. Try again later."
            } catch (_: Exception) {
                message = "Could not search. Check your internet connection."
            } finally {
                isSearching = false
            }
        }
    }
    WheelPopup("Place and filters", onDismiss) {
        Caption("Around")
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(state.place?.name ?: "Your position", Modifier.weight(1f), style = WheelType.BodyBold)
            if (state.place != null) SmallKey("My position", { onPlace(null) }, icon = WheelIcons.Gps)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            WheelTextField(
                "Postcode, town or address",
                text,
                { text = it },
                Modifier.weight(1f),
                placeholder = "Postcode, town or address",
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { find() }),
                showsLabel = false,
            )
            IconKeyTray { IconKey(WheelIcons.Search, "Search", ::find, enabled = text.isNotBlank() && !isSearching) }
        }
        message?.let { Caption(it, Modifier.padding(top = 6.dp), WheelColors.Ink) }
        Caption("Distance", Modifier.padding(top = 16.dp, bottom = 6.dp))
        SelectorKeys(listOf(2, 5, 10, 25).map { it to "$it km" }, search.radiusKm, { onSearch(search.copy(radiusKm = it)) }, Modifier.fillMaxWidth())
        Group(Modifier.padding(top = 12.dp)) {
            SwitchRow("Open now", "Hides closed stations", WheelIcons.Fuel, search.openOnly, { onSearch(search.copy(openOnly = it)) }, divider = brands.isNotEmpty())
            if (brands.isNotEmpty()) {
                ValueRow("Brand", brand ?: "All brands", divider = choosesBrand) { choosesBrand = !choosesBrand }
                if (choosesBrand) {
                    val choices = listOf<String?>(null) + brands
                    choices.forEachIndexed { index, choice ->
                        ValueRow(choice ?: "All brands", if (choice == brand) "✓" else "", divider = index < choices.lastIndex) {
                            onBrand(choice)
                            choosesBrand = false
                        }
                    }
                }
            }
        }
        KeyTray(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            LabelKey("Show stations", onDismiss, Modifier.weight(1f), tone = KeyTone.Primary, height = 52.dp)
        }
    }
}

/** The place that the address search of the phone finds, which needs no key and has no daily limit. Null without a result. */
private suspend fun placeByPhone(context: Context, text: String): FoundPlace? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    // A postcode alone is taken as a German one.
    val geocoder = Geocoder(context, Locale.Builder().setLanguage("en").setRegion("DE").build())
    @Suppress("DEPRECATION")
    val address = runCatching { geocoder.getFromLocationName(text, 1) }.getOrNull()?.firstOrNull() ?: return@withContext null
    FoundPlace(address.getAddressLine(0) ?: text, GeoPoint(address.latitude, address.longitude))
}

/** Where the phone is now. If that takes too long, the last position it knows. */
@SuppressLint("MissingPermission")
private suspend fun currentPosition(context: Context): GeoPoint? {
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    fun pointOf(location: Location) = GeoPoint(location.latitude, location.longitude)
    val providers = manager.getProviders(true)
    try {
        providers.mapNotNull { manager.getLastKnownLocation(it) }
            .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos < RECENT_NANOS && it.accuracy < 500f }
            .minByOrNull { it.accuracy }
            ?.let { return pointOf(it) }
        val fused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null
        val provider = listOfNotNull(fused, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in providers }
        val location = provider?.let {
            withTimeoutOrNull(POSITION_WAIT_MS) {
                suspendCancellableCoroutine { continuation ->
                    val listener = object : LocationListenerCompat {
                        override fun onLocationChanged(found: Location) {
                            manager.removeUpdates(this)
                            if (continuation.isActive) continuation.resume(found)
                        }
                    }
                    continuation.invokeOnCancellation { manager.removeUpdates(listener) }
                    // Otherwise, GPS stays off, and a phone without a position from the network finds none.
                    val request = LocationRequestCompat.Builder(1_000L).setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY).build()
                    LocationManagerCompat.requestLocationUpdates(manager, provider, request, listener, Looper.getMainLooper())
                }
            }
        }
        return location?.let(::pointOf) ?: lastKnownPosition(context)
    } catch (_: SecurityException) {
        // With the approximate permission only.
        return lastKnownPosition(context)
    }
}

private const val RECENT_NANOS = 60_000_000_000L
private const val POSITION_WAIT_MS = 10_000L
