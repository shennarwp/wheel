package com.shennarwp.wheel.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.model.Vehicle
import com.shennarwp.wheel.core.photo.PhotoCrop
import com.shennarwp.wheel.data.SharedFiles
import com.shennarwp.wheel.data.VehiclePhotos
import com.shennarwp.wheel.data.WheelRepository
import com.shennarwp.wheel.ui.components.BackHeader
import com.shennarwp.wheel.ui.components.CancelAndSaveKeys
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.DefaultVehiclePicture
import com.shennarwp.wheel.ui.components.KeyColumn
import com.shennarwp.wheel.ui.components.KeyTray
import com.shennarwp.wheel.ui.components.LabelKey
import com.shennarwp.wheel.ui.components.LocalSharedWheelPanel
import com.shennarwp.wheel.ui.components.StackedKey
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.VehiclePhoto
import com.shennarwp.wheel.ui.components.WheelPage
import com.shennarwp.wheel.ui.components.WheelSheet
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.components.sharedPanel
import com.shennarwp.wheel.ui.components.well
import com.shennarwp.wheel.ui.theme.ClusterStyle
import com.shennarwp.wheel.ui.theme.WheelColors
import com.shennarwp.wheel.ui.theme.WheelIcons
import com.shennarwp.wheel.ui.theme.WheelType
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ODOMETER_DIGITS = 6

private enum class PhotoChange { None, Replaced, Removed }

@Composable
fun VehicleEditScreen(repository: WheelRepository, vehicleId: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draftPhoto = remember { File(context.cacheDir, "vehicle-photo-draft.jpg") }
    var original by remember { mutableStateOf<Vehicle?>(null) }
    var savedPhoto by remember { mutableStateOf<File?>(null) }
    var loaded by remember { mutableStateOf(vehicleId == null) }
    var photoChange by rememberSaveable { mutableStateOf(PhotoChange.None) }
    var photoVersion by rememberSaveable { mutableStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(repository, vehicleId) {
        if (vehicleId != null) {
            original = repository.listVehicles().firstOrNull { it.id == vehicleId }
            savedPhoto = repository.vehiclePhoto(vehicleId)
            if (original == null) onBack() else loaded = true
        }
    }
    if (!loaded) return

    VehicleEditContent(
        original = original,
        photo = when (photoChange) {
            PhotoChange.None -> savedPhoto
            PhotoChange.Replaced -> draftPhoto
            PhotoChange.Removed -> null
        },
        photoVersion = photoVersion,
        error = error,
        saving = saving,
        onPhoto = { jpeg ->
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { draftPhoto.writeBytes(jpeg) } }
                    .onSuccess {
                        photoChange = PhotoChange.Replaced
                        photoVersion++
                        error = null
                    }
                    .onFailure { error = "Could not keep the photo: ${it.message}" }
            }
        },
        onRemovePhoto = { photoChange = PhotoChange.Removed },
        onError = { error = it },
        onSave = { vehicle ->
            saving = true
            scope.launch {
                runCatching {
                    val existing = repository.listVehicles()
                    repository.saveVehicles(
                        if (existing.any { it.id == vehicle.id }) {
                            existing.map {
                                when {
                                    it.id != vehicle.id -> it
                                    // Keeps what a trip added meanwhile, unless the odometer was set here.
                                    vehicle.odometerKm == original?.odometerKm -> vehicle.copy(odometerKm = it.odometerKm)
                                    else -> vehicle
                                }
                            }
                        } else {
                            existing + vehicle
                        },
                    )
                    when (photoChange) {
                        PhotoChange.None -> Unit
                        PhotoChange.Replaced -> {
                            val jpeg = withContext(Dispatchers.IO) { draftPhoto.readBytes() }
                            repository.saveVehiclePhoto(vehicle.id, jpeg)
                            draftPhoto.delete()
                        }
                        PhotoChange.Removed -> repository.deleteVehiclePhoto(vehicle.id)
                    }
                }.onSuccess {
                    onBack()
                }.onFailure {
                    saving = false
                    error = "Could not save the vehicle: ${it.message}"
                }
            }
        },
        onBack = onBack,
    )
}

@Composable
internal fun VehicleEditContent(
    original: Vehicle?,
    photo: File?,
    photoVersion: Int,
    error: String?,
    saving: Boolean,
    onPhoto: (ByteArray) -> Unit,
    onRemovePhoto: () -> Unit,
    onError: (String) -> Unit,
    onSave: (Vehicle) -> Unit,
    onBack: () -> Unit,
) {
    val id = rememberSaveable { original?.id ?: UUID.randomUUID().toString() }
    var nickname by rememberSaveable { mutableStateOf(original?.nickname.orEmpty()) }
    var make by rememberSaveable { mutableStateOf(original?.make.orEmpty()) }
    var model by rememberSaveable { mutableStateOf(original?.model.orEmpty()) }
    var year by rememberSaveable { mutableStateOf(original?.year?.toString().orEmpty()) }
    var plate by rememberSaveable { mutableStateOf(original?.plate.orEmpty()) }
    var fuelType by rememberSaveable { mutableStateOf(original?.fuelType.orEmpty()) }
    val originalTank = tankText(original?.tankLiters)
    var tank by rememberSaveable { mutableStateOf(originalTank) }
    var notes by rememberSaveable { mutableStateOf(original?.notes.orEmpty()) }
    val originalKm = original?.odometerKm?.toLong() ?: 0L
    var odometer by rememberSaveable { mutableStateOf(originalKm) }
    var showPhotoSheet by rememberSaveable { mutableStateOf(false) }

    WheelPage(
        header = { BackHeader(if (original == null) "Add vehicle" else "Edit vehicle", onBack) },
        footer = {
            Column {
                error?.let { Caption(it, Modifier.padding(bottom = 8.dp), WheelColors.RedInk) }
                CancelAndSaveKeys(
                    saveLabel = if (original == null) "Add vehicle" else "Save vehicle",
                    onCancel = onBack,
                    enabled = !saving,
                    height = 60.dp,
                    onSave = {
                        if (nickname.isBlank() && make.isBlank() && model.isBlank()) {
                            onError("Enter a nickname, make or model.")
                        } else {
                            onSave(
                                (original ?: Vehicle(id = id)).copy(
                                    nickname = nickname.trim(),
                                    make = make.trim(),
                                    model = model.trim(),
                                    year = year.toIntOrNull(),
                                    plate = plate.trim(),
                                    fuelType = fuelType.trim(),
                                    // Keeps an unset odometer and the tenths unless a wheel was turned.
                                    odometerKm = if (odometer == originalKm) original?.odometerKm else odometer.toDouble(),
                                    notes = notes.trim(),
                                    tankLiters = if (tank == originalTank) original?.tankLiters else tank.toNumber(),
                                ),
                            )
                        }
                    },
                )
            }
        },
        second = {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WheelTextField(
                        "Year",
                        year,
                        { text -> year = text.filter(Char::isDigit).take(4) },
                        Modifier.weight(0.65f),
                        "Year",
                        KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    WheelTextField("Plate", plate, { plate = it }, Modifier.weight(1f), "Plate")
                }
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WheelTextField("Fuel type", fuelType, { fuelType = it }, Modifier.weight(1f), "Not set")
                        NumberField("Tank, litres", tank, { tank = it }, Modifier.weight(1f), "Not set")
                    }
                    Caption("With the size of the tank, Wheel knows better when to fill up again.", Modifier.padding(top = 8.dp))
                }
                Column {
                    Caption("Odometer, km", Modifier.padding(bottom = 6.dp))
                    OdometerWheels(odometer, onChange = { change -> odometer = change(odometer) })
                    Caption("New trips are added automatically. Imported trips are not.", Modifier.padding(top = if (ClusterStyle.isW220) 16.dp else 8.dp))
                }
                WheelTextField("Notes", notes, { notes = it }, placeholder = "Add a note", singleLine = false)
            }
        },
    ) {
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photo == null) {
                AddPhotoPanel(onPhoto, onError)
            } else {
                val shape = RoundedCornerShape(12.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    VehiclePhoto(
                        photo,
                        "Vehicle photo",
                        Modifier.size(180.dp, 120.dp).clip(shape).border(1.dp, WheelColors.WellBorder, shape),
                        photoVersion,
                    )
                    KeyColumn(Modifier.weight(1f).height(120.dp)) {
                        LabelKey(
                            "Change",
                            { showPhotoSheet = true },
                            Modifier.fillMaxWidth().weight(1f),
                            WheelIcons.Camera,
                            textStyle = WheelType.RowBold,
                        )
                        LabelKey(
                            "Remove",
                            onRemovePhoto,
                            Modifier.fillMaxWidth().weight(1f),
                            WheelIcons.Trash,
                            contentColor = WheelColors.RedInk,
                            textStyle = WheelType.RowBold,
                        )
                    }
                }
            }
            WheelTextField("Nickname", nickname, { nickname = it }, placeholder = "Family car")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WheelTextField("Make", make, { make = it }, Modifier.weight(1f), "Make")
                WheelTextField("Model", model, { model = it }, Modifier.weight(1f), "Model")
            }
        }
    }

    if (showPhotoSheet) {
        VehiclePhotoSheet(
            photo = photo,
            photoVersion = photoVersion,
            onPhoto = {
                showPhotoSheet = false
                onPhoto(it)
            },
            onError = {
                showPhotoSheet = false
                onError(it)
            },
            onRemove = {
                showPhotoSheet = false
                onRemovePhoto()
            },
            onDismiss = { showPhotoSheet = false },
        )
    }
}

/** The size of a tank, with a tenth only if it has one. */
internal fun tankText(liters: Double?): String = numberText(liters, 1).removeSuffix(".0")

/** One wheel per digit. Each digit wraps around on its own, without carrying over. */
@Composable
internal fun OdometerWheels(km: Long, onChange: ((Long) -> Long) -> Unit) {
    val digits = km.toString().padStart(ODOMETER_DIGITS, '0')
    val frame = if (ClusterStyle.isW220) Modifier.sharedPanel(ODOMETER_DIGITS) else Modifier
    CompositionLocalProvider(LocalSharedWheelPanel provides ClusterStyle.isW220) {
        Row(frame.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (ClusterStyle.isW220) 3.dp else 5.dp)) {
            digits.forEachIndexed { index, char ->
                val digit = char.digitToInt()
                Thumbwheel(
                    description = "Odometer digit ${index + 1}",
                    previous = ((digit + 9) % 10).toString(),
                    current = digit.toString(),
                    next = ((digit + 1) % 10).toString(),
                    onStep = { direction ->
                        onChange { value ->
                            val latest = value.toString().padStart(ODOMETER_DIGITS, '0').toCharArray()
                            latest[index] = '0' + (latest[index].digitToInt() + 10 + direction) % 10
                            String(latest).toLong()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    width = 54.dp,
                    textSize = 26f,
                    sideTextSize = 18f,
                    position = digit / 9f,
                    knobSize = 54.dp,
                    knobSteps = 9,
                )
            }
        }
    }
}

@Composable
private fun AddPhotoPanel(onPhoto: (ByteArray) -> Unit, onError: (String) -> Unit) {
    val picker = rememberPhotoPicker(onPhoto, onError)
    Column(Modifier.fillMaxWidth().well(RoundedCornerShape(12.dp)).padding(14.dp)) {
        Row(
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DefaultVehiclePicture(Modifier.size(96.dp, 64.dp).clip(RoundedCornerShape(8.dp)))
            Column {
                Text("Add a photo", style = WheelType.BodyBold)
                Caption("Optional. Without one, the vehicle gets this picture.")
            }
        }
        KeyTray(Modifier.fillMaxWidth()) {
            LabelKey("Camera", picker.takePhoto, Modifier.weight(1f), WheelIcons.Camera, height = 46.dp)
            LabelKey("Gallery", picker.choosePhoto, Modifier.weight(1f), WheelIcons.Picture, height = 46.dp)
        }
    }
}

@Composable
internal fun VehiclePhotoSheet(
    photo: File?,
    photoVersion: Int,
    onPhoto: (ByteArray) -> Unit,
    onError: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val picker = rememberPhotoPicker(onPhoto, onError)
    WheelSheet("Vehicle photo", onDismiss) {
        if (photo != null) {
            VehiclePhoto(
                photo,
                "Current vehicle photo",
                Modifier.fillMaxWidth().aspectRatio(PhotoCrop.ASPECT_RATIO).clip(RoundedCornerShape(12.dp)),
                photoVersion,
            )
            Spacer(Modifier.height(16.dp))
        }
        KeyTray(Modifier.fillMaxWidth()) {
            StackedKey("Take photo", WheelIcons.Camera, picker.takePhoto, Modifier.weight(1f))
            StackedKey("Choose photo", WheelIcons.Picture, picker.choosePhoto, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        KeyTray(Modifier.fillMaxWidth()) {
            LabelKey("Cancel", onDismiss, Modifier.weight(1f), height = 52.dp)
            if (photo != null) {
                LabelKey(
                    "Remove photo",
                    onRemove,
                    Modifier.weight(1.7f),
                    WheelIcons.Trash,
                    contentColor = WheelColors.RedInk,
                    height = 52.dp,
                )
            }
        }
    }
}

private class PhotoPicker(val takePhoto: () -> Unit, val choosePhoto: () -> Unit)

/** Hands over a new photo once the user has cropped it. */
@Composable
private fun rememberPhotoPicker(onPhoto: (ByteArray) -> Unit, onError: (String) -> Unit): PhotoPicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = remember { File(context.cacheDir, "vehicle-photo-source.jpg") }
    var cropping by rememberSaveable { mutableStateOf(false) }

    fun read(uri: Uri) {
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { VehiclePhotos.readSource(context, uri, source) } }
                .onSuccess { cropping = true }
                .onFailure { onError("Could not use this photo: ${it.message}") }
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) read(SharedFiles.cameraUri(context))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) read(uri)
    }
    if (cropping) {
        CropPhotoDialog(
            source = source,
            onCropped = {
                cropping = false
                source.delete()
                onPhoto(it)
            },
            onError = {
                cropping = false
                onError(it)
            },
            onDismiss = {
                cropping = false
                source.delete()
            },
        )
    }
    return PhotoPicker(
        takePhoto = {
            try {
                camera.launch(SharedFiles.cameraUri(context))
            } catch (_: ActivityNotFoundException) {
                onError("No camera app found.")
            }
        },
        choosePhoto = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )
}
