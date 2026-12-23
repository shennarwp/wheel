package com.shennarwp.wheel.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.data.VehiclePhotos
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A vehicle photo cropped to fill its space, or a car symbol without one. Change [version] when the file changes. */
@Composable
fun VehiclePhoto(photo: File?, description: String, modifier: Modifier = Modifier, version: Int = 0) {
    val bitmap by produceState<Bitmap?>(initialValue = null, photo, version) {
        value = photo?.let { file ->
            withContext(Dispatchers.IO) { runCatching { VehiclePhotos.decode(file, 1000) }.getOrNull() }
        }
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
        } else if (photo == null) {
            Icon(WheelIcons.Car, contentDescription = null, tint = WheelColors.WellBorder, modifier = Modifier.size(72.dp))
        }
    }
}
