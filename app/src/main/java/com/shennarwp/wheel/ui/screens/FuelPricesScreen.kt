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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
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
import com.shennarwp.wheel.core.model.FuelSearch
import com.shennarwp.wheel.core.model.FuelStation
import com.shennarwp.wheel.core.model.GeoPoint
import com.shennarwp.wheel.core.model.PriceLevel
import com.shennarwp.wheel.core.model.fuelOffers
import com.shennarwp.wheel.core.provider.FoundPlace
import com.shennarwp.wheel.core.provider.MapsProviderException
import com.shennarwp.wheel.data.FoundStations
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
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
import com.shennarwp.wheel.ui.components.MonthList
import com.shennarwp.wheel.ui.components.SelectorKeys
import com.shennarwp.wheel.ui.components.SmallKey
import com.shennarwp.wheel.ui.components.SwitchRow
import com.shennarwp.wheel.ui.components.ValueRow
import com.shennarwp.wheel.ui.components.WheelPopup
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.components.edgeToEdge
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.isLargeScreen
import com.shennarwp.wheel.ui.components.monthRows
import com.shennarwp.wheel.ui.components.onSurface
import com.shennarwp.wheel.ui.components.overMargins
import com.shennarwp.wheel.ui.components.rowBackground
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatDistance
import com.shennarwp.wheel.ui.formatMoment
import com.shennarwp.wheel.ui.formatMoney
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.util.Locale
import kotlin.coroutines.resume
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
)

private val PlaceSaver = listSaver<FoundPlace?, Any>(
    save = { if (it == null) emptyList() else listOf(it.name, it.point.lat, it.point.lng) },
    restore = { if (it.isEmpty()) null else FoundPlace(it[0] as String, GeoPoint(it[1] as Double, it[2] as Double)) },
)

/** The petrol stations around the user or a place, with their prices. */
@Composable
fun FuelPricesScreen(repository: WheelRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val permissions = rememberPermissionRequests()
    val canLocate = PermissionLamp.Location !in permissions.missing
    var place by rememberSaveable(stateSaver = PlaceSaver) { mutableStateOf<FoundPlace?>(null) }
    var refreshes by remember { mutableIntStateOf(0) }
    var doneRefreshes by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf<FuelPricesState?>(null) }

    LaunchedEffect(repository) {
        val search = repository.loadSettings().fuelSearch
        state = FuelPricesState(search.grade ?: repository.usualFuel(), search)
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
        onPlace = { place = it },
        onAllowLocation = { permissions.request(PermissionLamp.Location) },
        onNavigate = { showWay(context, it, "driving") },
        onBack = onBack,
    )
}

@Composable
internal fun FuelPricesContent(
    state: FuelPricesState,
    onSearch: (FuelSearch) -> Unit,
    onRefresh: () -> Unit,
    findPlace: suspend (String) -> FoundPlace?,
    onPlace: (FoundPlace?) -> Unit,
    onAllowLocation: () -> Unit,
    onNavigate: (GeoPoint) -> Unit,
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
    val offers = remember(stations, state.centre, state.grade, search, brand) {
        state.centre?.let { fuelOffers(stations, it, state.grade, search, brand) }.orEmpty()
    }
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
        BackHeader("Fuel prices", onBack) {
            IconKeyTray {
                if (!hasBoth) {
                    IconKey(if (showsMap) WheelIcons.List else WheelIcons.Map, if (showsMap) "Show the list" else "Show the map", { showsMap = !showsMap })
                }
                IconKey(WheelIcons.Settings, "Place and filters", { showsFilter = true })
            }
        }
    }
    val controls = @Composable {
        SelectorKeys(
            listOf(FuelGrade.SUPER_95 to "E5", FuelGrade.E10 to "E10", FuelGrade.DIESEL to "Diesel"),
            state.grade,
            { onSearch(search.copy(grade = it)) },
            Modifier.edgeToEdge().fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${state.place?.name ?: "Around you"}, ${search.radiusKm} km", style = WheelType.RowBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (state.isLoading || state.found != null) Caption(if (state.isLoading) "Looking up prices…" else summary(state, offers, brand))
            }
            IconKeyTray { IconKey(WheelIcons.Refresh, "Look up the prices again", onRefresh, enabled = !state.isLoading) }
            SmallKey(if (search.nearestFirst) "Nearest" else "Cheapest", { onSearch(search.copy(nearestFirst = !search.nearestFirst)) })
        }
    }
    Row(Modifier.fillMaxSize().then(rowBackground())) {
        Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Box(Modifier.padding(top = 8.dp, bottom = 10.dp)) { header() }
            controls()
            if (showsMap && !hasBoth) {
                map(Modifier.overMargins().fillMaxWidth().weight(1f))
            } else {
                Status(state, offers, onAllowLocation)
                Offers(offers, state.found != null, { openId = it.station.id })
            }
        }
        if (hasBoth) map(Modifier.weight(1.2f).fillMaxHeight())
    }

    if (showsFilter) {
        val brands = remember(stations) { stations.map { it.name }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() } }
        FilterSheet(state, brands, brand, { brand = it }, onSearch, findPlace, onPlace, onDismiss = { showsFilter = false })
    }
    offers.firstOrNull { it.station.id == openId }?.let { StationSheet(it, onNavigate, onDismiss = { openId = null }) }
}

private fun summary(state: FuelPricesState, offers: List<FuelOffer>, brand: String?): String = listOfNotNull(
    formatCount(offers.size, "station"),
    brand,
    "open only".takeIf { state.search.openOnly },
    state.found?.loadedUtcMs?.let(::formatMoment),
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
        val notes = listOfNotNull(state.problem) + state.found?.notes.orEmpty()
        notes.forEach { Caption(it, Modifier.padding(vertical = 4.dp), WheelColors.Ink) }
        if (state.found != null && !state.isLoading && offers.isEmpty() && state.found.stations.isNotEmpty()) {
            Caption("No station matches. Try a larger distance or fewer filters.", Modifier.padding(vertical = 4.dp))
        }
    }
}

@Composable
private fun ColumnScope.Offers(offers: List<FuelOffer>, isLoaded: Boolean, onOpen: (FuelOffer) -> Unit) {
    val columns = if (isLargeScreen() && !isLandscape()) 2 else 1
    val list = rememberLazyGridState()
    // The list would stay at the station that was at its top, or at the credits, wherever they are now.
    LaunchedEffect(offers) { list.scrollToItem(0) }
    MonthList(list, isEmpty = offers.isEmpty()) {
        monthRows(offers, columns, keyOf = { it.station.id }) { _, offer, divider -> OfferRow(offer, divider) { onOpen(offer) } }
        if (isLoaded) item(key = "credits") { Credits() }
    }
}

/** Without a name, as in France, the street stands for the station. */
private val FuelStation.title: String get() = name.ifEmpty { street.ifEmpty { town } }

@Composable
private fun OfferRow(offer: FuelOffer, divider: Boolean, onClick: () -> Unit) {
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
            EntryLine(instead + formatDistance(offer.distanceMeters))
            if (station.isOpen == false) EntryLine("Closed") else offer.price.sinceUtcMs?.let { EntryLine(formatMoment(it)) }
        }
    }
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
    Group {
        LinkRow("Germany: MTS-K, by Tankerkönig", "Licence CC BY 4.0", { open("https://www.tankerkoenig.de/") }, icon = WheelIcons.Share)
        LinkRow("France: prix-carburants.gouv.fr", "Licence Ouverte 2.0", { open("https://www.prix-carburants.gouv.fr/") }, divider = false, icon = WheelIcons.Share)
    }
}

@Composable
private fun StationSheet(offer: FuelOffer, onNavigate: (GeoPoint) -> Unit, onDismiss: () -> Unit) {
    val station = offer.station
    WheelSheet(station.title, onDismiss) {
        val address = listOf(if (station.name.isEmpty()) "" else station.street, station.town).filter { it.isNotEmpty() }.joinToString(", ")
        Caption(address)
        val opening = when (station.isOpen) {
            true -> "Open now"
            false -> "Closed now"
            null -> "Opening hours unknown"
        }
        Caption("$opening · ${formatDistance(offer.distanceMeters)} as the crow flies", Modifier.padding(bottom = 10.dp))
        Group {
            val prices = listOf(FuelGrade.SUPER_95, FuelGrade.SUPER_98, FuelGrade.E10, FuelGrade.DIESEL).mapNotNull { grade -> station.prices[grade]?.let { grade to it } }
            prices.forEachIndexed { index, (grade, price) ->
                val since = price.sinceUtcMs?.let { ", ${formatMoment(it)}" }.orEmpty()
                ValueRow(grade.label + since, formatMoney(price.perLiter, "EUR", decimals = 3), divider = index < prices.lastIndex)
            }
        }
        KeyTray(Modifier.edgeToEdge().fillMaxWidth().padding(top = 16.dp)) {
            LabelKey("Navigate", { onNavigate(station.point) }, Modifier.weight(1f), WheelIcons.Navigation, KeyTone.Primary, height = 52.dp)
        }
    }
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
