package com.shennarwp.wheel.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntSize
import com.shennarwp.wheel.ui.theme.ClusterStyle
import kotlin.math.ceil

/** A part of a drawing that stays the same as long as its [keys] do. They must cover everything that [draw] shows. */
internal class Still(vararg val keys: Any?, val draw: InstrumentScope.() -> Unit)

/**
 * Finished pictures of the parts of one drawing that seldom change, such as the face of a dial. While a needle moves,
 * only the needle is drawn anew.
 */
internal class Stills(private val context: GraphicsContext) : RememberObserver {
    private class Picture(val layer: GraphicsLayer) {
        var keys: List<Any?>? = null
    }

    private val pictures = mutableListOf<Picture>()
    private var next = 0

    /** Call this before each drawing. Its parts are then told apart by their order. */
    fun restart() {
        next = 0
    }

    fun draw(scope: DrawScope, keys: List<Any?>, block: DrawScope.() -> Unit) = with(scope) {
        val picture = pictures.getOrNull(next) ?: Picture(context.createGraphicsLayer()).also { pictures += it }
        next++
        if (size.width < 1f || size.height < 1f) return@with
        // The design is read here on every drawing, so that a change of it is always noticed.
        val current = keys + listOf(size, density, fontScale, ClusterStyle.design, ClusterStyle.isSimple)
        // Shadows reach beyond the edges.
        val margin = ceil(size.maxDimension * 0.08f)
        if (picture.keys != current) {
            picture.keys = current
            val area = IntSize(ceil(size.width + 2 * margin).toInt(), ceil(size.height + 2 * margin).toInt())
            val inner = size
            picture.layer.compositingStrategy = CompositingStrategy.Offscreen
            picture.layer.record(this, layoutDirection, area) {
                inset(margin, margin, area.width - margin - inner.width, area.height - margin - inner.height) { block() }
            }
        }
        translate(-margin, -margin) { drawLayer(picture.layer) }
    }

    private fun release() {
        pictures.forEach { context.releaseGraphicsLayer(it.layer) }
        pictures.clear()
    }

    override fun onRemembered() = Unit
    override fun onForgotten() = release()
    override fun onAbandoned() = release()
}

@Composable
internal fun rememberStills(): Stills {
    val context = LocalGraphicsContext.current
    return remember(context) { Stills(context) }
}
