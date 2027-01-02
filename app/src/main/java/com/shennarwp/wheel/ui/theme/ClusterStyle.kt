package com.shennarwp.wheel.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shennarwp.wheel.core.model.ClusterDesign
import kotlin.reflect.KProperty
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The design chosen in Settings. Everything that reads it, drawings included, is redrawn when it changes. */
object ClusterStyle {
    private val _designs = MutableStateFlow<ClusterDesign?>(null)

    /** The design for code outside of the app's pages. Null until it has been read from the settings. */
    val designs: StateFlow<ClusterDesign?> = _designs.asStateFlow()

    private var current by mutableStateOf<ClusterDesign?>(null)

    var design: ClusterDesign
        get() = current ?: ClusterDesign.W201
        set(value) {
            current = value
            _designs.value = value
        }

    /** Leaves out glow, soft shadows and moving needles, for slow phones. */
    var isSimple by mutableStateOf(false)

    /** Whether the dials are lit after sunset, and the recording page is dimmer then. */
    var dimsAtNight by mutableStateOf(true)

    /** False until the design has been read from the settings, so that the app never starts in the wrong one. */
    val isLoaded: Boolean get() = current != null

    val isW201: Boolean get() = design == ClusterDesign.W201
    val isW204: Boolean get() = design == ClusterDesign.W204
    val isW206: Boolean get() = design == ClusterDesign.W206
    val isW212: Boolean get() = design == ClusterDesign.W212
    val isW220: Boolean get() = design == ClusterDesign.W220

    /** The designs with cards. All but those with [hasRaisedKeys] are flat. */
    val isModern: Boolean get() = design == ClusterDesign.LIGHT_BLUE || design == ClusterDesign.DARK_GREEN || isOneUi || hasRaisedKeys

    /** The modern design with cards from edge to edge on black, which has some pages of its own. */
    val isOneUi: Boolean get() = design == ClusterDesign.ONE_UI_DARK

    /** The dials, switches and displays of a Mini, on cards. */
    val isR50: Boolean get() = design == ClusterDesign.R50

    /** Whether the rows of a long list share a card. In the other designs with cards, each row is one of its own. */
    val sharesCards: Boolean get() = isOneUi || hasRaisedKeys

    /** The designs with cards whose keys look like those in a car. */
    val hasRaisedKeys: Boolean get() = isR50 || isW212

    /** Whether the dials of all pages are lit after sunset, and not only those of a recording. */
    val hasLitDials: Boolean get() = isR50 || isW212

    /** Whether the speedometer itself clearly looks different at night. In the other designs, only the recording page gets dimmer. */
    val hasNightDial: Boolean get() = isW201 || hasLitDials

    /** True for dark text on a light page. */
    val isLight: Boolean get() = design == ClusterDesign.LIGHT_BLUE
}

/** A value that differs between the designs. */
internal class ByDesign<T>(
    private val w201: T,
    private val w204: T,
    private val w206: T,
    private val w220: T,
    private val lightBlue: T,
    private val darkGreen: T = lightBlue,
    private val oneUi: T = darkGreen,
    private val r50: T = darkGreen,
    private val w212: T = darkGreen,
) {
    operator fun getValue(owner: Any?, property: KProperty<*>): T = when (ClusterStyle.design) {
        ClusterDesign.W201 -> w201
        ClusterDesign.W204 -> w204
        ClusterDesign.W206 -> w206
        ClusterDesign.W212 -> w212
        ClusterDesign.W220 -> w220
        ClusterDesign.R50 -> r50
        ClusterDesign.LIGHT_BLUE -> lightBlue
        ClusterDesign.DARK_GREEN -> darkGreen
        ClusterDesign.ONE_UI_DARK -> oneUi
    }
}
