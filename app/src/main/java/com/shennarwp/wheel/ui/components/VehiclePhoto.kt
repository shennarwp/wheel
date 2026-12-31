package com.shennarwp.wheel.ui.components

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.shennarwp.wheel.R
import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.data.VehiclePhotos
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A vehicle photo cropped to fill its space, or the picture of the current design without one. Change [version] when the file changes. */
@Composable
fun VehiclePhoto(photo: File?, description: String, modifier: Modifier = Modifier, version: Int = 0) {
    if (photo == null) {
        DefaultVehiclePicture(modifier)
        return
    }
    val bitmap by produceState<Bitmap?>(initialValue = null, photo, version) {
        value = withContext(Dispatchers.IO) { runCatching { VehiclePhotos.decode(photo, 1000) }.getOrNull() }
    }
    Box(modifier.background(WheelColors.Tile), contentAlignment = Alignment.Center) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                loaded.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** What stands behind the car of a design: the colours of the edges, the middle and the ground, and how high the ground is. */
private class Scene(@param:DrawableRes val car: Int, edge: Long, middle: Long, ground: Long, val groundY: Float) {
    val background = Brush.verticalGradient(0f to Color(edge), 0.58f to Color(middle), 1f to Color(edge))
    val ground = Color(ground)
}

private val W201Scene = Scene(R.drawable.car_w201, 0xFF131516, 0xFF24282A, 0xFF6A6F72, 199.84f)
private val W204Scene = Scene(R.drawable.car_w204, 0xFF0A0B0C, 0xFF2C3033, 0xFF8C9194, 201.56f)
private val W206Scene = Scene(R.drawable.car_w206, 0xFF040A17, 0xFF17499C, 0xFF8CC2FF, 201.65f)
private val W220Scene = Scene(R.drawable.car_w220, 0xFF0B0B0C, 0xFF3A2417, 0xFFB8743C, 197.65f)
/** The car stands on a [drawStage] instead of a line. */
private val W212Scene = Scene(R.drawable.car_w212, 0xFF050506, 0xFF101316, 0xFF101316, 201.65f)
private val R50Scene = Scene(R.drawable.car_r50, 0xFF34383B, 0xFF33363A, 0xFF8E9397, 214f)
private val LightBlueScene = Scene(R.drawable.car_light_blue, 0xFFDFEAFE, 0xFFDFEAFE, 0xFF86AFFB, 201.65f)
private val DarkGreenScene = Scene(R.drawable.car_dark_green, 0xFF1E2223, 0xFF26352A, 0xFF50744B, 201.65f)
private val OneUiScene = Scene(R.drawable.car_one_ui, 0xFF171717, 0xFF1C2740, 0xFF48484A, 201.65f)

/** The whole car at any size, with the background filling the rest. It is not saved, so it always follows the design. */
@Composable
fun DefaultVehiclePicture(modifier: Modifier = Modifier) {
    val scene = when (ClusterStyle.design) {
        ClusterDesign.W201 -> W201Scene
        ClusterDesign.W204 -> W204Scene
        ClusterDesign.W206 -> W206Scene
        ClusterDesign.W220 -> W220Scene
        ClusterDesign.W212 -> W212Scene
        ClusterDesign.R50 -> R50Scene
        ClusterDesign.LIGHT_BLUE -> LightBlueScene
        ClusterDesign.DARK_GREEN -> DarkGreenScene
        ClusterDesign.ONE_UI_DARK -> OneUiScene
    }
    Image(
        painterResource(scene.car),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.drawBehind {
            if (scene === W212Scene) {
                drawStage()
                return@drawBehind
            }
            drawRect(scene.background)
            val unit = minOf(size.width / 390f, size.height / 260f)
            val y = size.height / 2f + (scene.groundY - 130f) * unit
            drawLine(scene.ground, Offset(0f, y), Offset(size.width, y), 1.43f * unit)
        },
    )
}
