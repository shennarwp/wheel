package com.shennarwp.wheel.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shennarwp.wheel.core.photo.PhotoCrop
import com.shennarwp.wheel.data.VehiclePhotos
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.IconKey
import com.shennarwp.wheel.ui.components.IconKeyTray
import com.shennarwp.wheel.ui.components.isLandscape
import com.shennarwp.wheel.ui.components.pageBackground
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ZOOM_STEP = 1.25f

/** Position and zoom, kept while the phone is turned. */
private val CropSaver = listSaver<PhotoCrop?, Float>(
    save = { crop -> crop?.run { listOf(photoWidth.toFloat(), photoHeight.toFloat(), zoom, centerX, centerY) }.orEmpty() },
    restore = { if (it.isEmpty()) null else PhotoCrop.of(it[0].toInt(), it[1].toInt(), it[2], it[3], it[4]) },
)

/** Lets the user choose the part of a new vehicle photo to keep. The result is a JPEG in the shape of all vehicle photos. */
@Composable
internal fun CropPhotoDialog(source: File, onCropped: (ByteArray) -> Unit, onError: (String) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var crop by rememberSaveable(stateSaver = CropSaver) { mutableStateOf<PhotoCrop?>(null) }
    var saving by remember { mutableStateOf(false) }
    val photo by produceState<Result<Bitmap>?>(null, source) {
        value = withContext(Dispatchers.IO) { runCatching { VehiclePhotos.decodeSource(source) } }
    }
    LaunchedEffect(photo) {
        photo?.onSuccess { if (crop == null) crop = PhotoCrop.of(it.width, it.height) }
            ?.onFailure { onError("Could not use this photo: ${it.message}") }
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        CropPhotoContent(
            photo = photo?.getOrNull(),
            crop = crop,
            saving = saving,
            onCrop = { change -> crop = crop?.let(change) },
            onSave = {
                val bitmap = photo?.getOrNull()
                val chosen = crop
                if (bitmap != null && chosen != null) {
                    saving = true
                    scope.launch {
                        withContext(Dispatchers.Default) { runCatching { VehiclePhotos.crop(bitmap, chosen) } }
                            .onSuccess(onCropped)
                            .onFailure { onError("Could not crop this photo: ${it.message}") }
                    }
                }
            },
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun CropPhotoContent(
    photo: Bitmap?,
    crop: PhotoCrop?,
    saving: Boolean,
    onCrop: ((PhotoCrop) -> PhotoCrop) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val area = @Composable { modifier: Modifier ->
        Box(modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.Center) {
            if (photo != null && crop != null) CropArea(photo, crop, onCrop)
        }
    }
    val zoomKeys = @Composable {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Caption("Drag to move, pinch to zoom.", Modifier.weight(1f).padding(end = 12.dp))
            IconKeyTray {
                IconKey(WheelIcons.Minus, "Zoom out", { onCrop { it.zoomedBy(1 / ZOOM_STEP) } }, enabled = crop?.canZoomOut == true)
                IconKey(WheelIcons.Plus, "Zoom in", { onCrop { it.zoomedBy(ZOOM_STEP) } }, enabled = crop?.canZoomIn == true)
            }
        }
    }
    val saveKeys = @Composable {
        CancelAndSaveKeys("Use photo", onDismiss, onSave, enabled = crop != null && !saving, height = 60.dp)
    }
    if (isLandscape()) {
        Row(Modifier.fillMaxSize().pageBackground().safeDrawingPadding()) {
            area(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(0.8f).fillMaxHeight().padding(start = 4.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) {
                BackHeader("Crop photo", onDismiss)
                Spacer(Modifier.weight(1f))
                zoomKeys()
                Spacer(Modifier.height(14.dp))
                saveKeys()
            }
        }
    } else {
        Column(Modifier.fillMaxSize().pageBackground().safeDrawingPadding().padding(top = 8.dp, bottom = 12.dp)) {
            Box(Modifier.padding(horizontal = 20.dp)) { BackHeader("Crop photo", onDismiss) }
            area(Modifier.weight(1f).padding(vertical = 12.dp))
            Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp)) {
                zoomKeys()
                saveKeys()
            }
        }
    }
}

/** The photo behind a fixed frame. What lies outside the frame is dimmed. */
@Composable
private fun CropArea(photo: Bitmap, crop: PhotoCrop, onCrop: ((PhotoCrop) -> PhotoCrop) -> Unit) {
    val image = remember(photo) { photo.asImageBitmap() }
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = "Photo to crop, zoom ${(crop.zoom * 100).roundToInt()} percent" }
            .pointerInput(photo) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val frame = frameIn(size.toSize(), 20.dp.toPx())
                    onCrop { current ->
                        val scale = frame.width / current.width
                        val moved = current.movedBy(-pan.x / scale, -pan.y / scale)
                        moved.zoomedBy(
                            zoom,
                            moved.left + (centroid.x - frame.left) / scale,
                            moved.top + (centroid.y - frame.top) / scale,
                        )
                    }
                }
            },
    ) {
        val frame = frameIn(size, 20.dp.toPx())
        val scale = frame.width / crop.width
        drawImage(
            image,
            dstOffset = IntOffset((frame.left - crop.left * scale).roundToInt(), (frame.top - crop.top * scale).roundToInt()),
            dstSize = IntSize((crop.photoWidth * scale).roundToInt(), (crop.photoHeight * scale).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        drawFrame(frame)
    }
}

private fun frameIn(area: Size, margin: Float): Rect {
    val width = min(area.width - 2 * margin, (area.height - 2 * margin) * PhotoCrop.ASPECT_RATIO).coerceAtLeast(1f)
    val height = width / PhotoCrop.ASPECT_RATIO
    return Rect(Offset((area.width - width) / 2f, (area.height - height) / 2f), Size(width, height))
}

private fun DrawScope.drawFrame(frame: Rect) {
    clipRect(frame.left, frame.top, frame.right, frame.bottom, ClipOp.Difference) {
        drawRect(Color.Black.copy(alpha = 0.65f))
    }
    val line = Color.White.copy(alpha = 0.35f)
    for (third in 1..2) {
        val x = frame.left + frame.width * third / 3f
        val y = frame.top + frame.height * third / 3f
        drawLine(line, Offset(x, frame.top), Offset(x, frame.bottom), 1.dp.toPx())
        drawLine(line, Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
    }
    drawRect(WheelColors.Ink, frame.topLeft, frame.size, style = Stroke(2.dp.toPx()))
}
