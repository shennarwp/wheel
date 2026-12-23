package com.shennarwp.wheel.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.shennarwp.wheel.core.model.ClusterDesign
import kotlin.reflect.KProperty

/** The design chosen in Settings. Everything that reads it, drawings included, is redrawn when it changes. */
object ClusterStyle {
    var design by mutableStateOf(ClusterDesign.W201)

    /** False until the design has been read from the settings, so that the app never starts in the wrong one. */
    var isLoaded by mutableStateOf(false)

    val isW204: Boolean get() = design == ClusterDesign.W204
}

/** A value that differs between the designs. */
internal class ByDesign<T>(private val w201: T, private val w204: T) {
    operator fun getValue(owner: Any?, property: KProperty<*>): T = if (ClusterStyle.isW204) w204 else w201
}
