package com.shennarwp.wheel.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel

/** What a page has loaded, for as long as one can go back to it. */
internal class KeptValues : ViewModel() {
    private val values = mutableMapOf<String, Any?>()

    operator fun set(name: String, value: Any?) {
        values[name] = value
    }

    @Suppress("UNCHECKED_CAST")
    operator fun <T> get(name: String): T? = values[name] as T?
}

/**
 * Loads a value whenever one of the [keys] changes. Coming back to the page, it starts with the last one instead of [initial].
 * Otherwise the page would be empty at first, too short to scroll back to where it was. The [name] has to be unique on the page.
 */
@Composable
internal fun <T> produceKeptState(name: String, initial: T, vararg keys: Any?, load: suspend () -> T): State<T> {
    val kept = viewModel<KeptValues>()
    return produceState(kept[name] ?: initial, *keys) {
        value = load()
        kept[name] = value
    }
}
