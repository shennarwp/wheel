package com.shennarwp.wheel.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shennarwp.wheel.core.storage.CsvImportResult
import com.shennarwp.wheel.data.SafFiles
import com.shennarwp.wheel.ui.components.Caption
import com.shennarwp.wheel.ui.components.Thumbwheel
import com.shennarwp.wheel.ui.components.WheelTextField
import com.shennarwp.wheel.ui.formatCount
import com.shennarwp.wheel.ui.formatMoney
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets the user choose a CSV file, hands a copy of it to [import] and shows what that says. */
@Composable
internal fun rememberCsvImport(onMessage: (String) -> Unit, import: suspend (File) -> String): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val directory = File(context.cacheDir, "csv-import-${System.nanoTime()}")
            onMessage(
                runCatching { import(withContext(Dispatchers.IO) { SafFiles.copyToTempFile(context, uri, directory) }) }
                    .getOrElse { "Could not import the file: ${it.message}." },
            )
            withContext(Dispatchers.IO) { directory.deleteRecursively() }
        }
    }
    // Not every file app knows the type of a CSV file.
    return { picker.launch(arrayOf("*/*")) }
}

internal fun importSummary(result: CsvImportResult, noun: String): String = buildString {
    append("Imported ${formatCount(result.added, noun)}.")
    if (result.duplicateCount > 0) append(" Skipped ${result.duplicateCount} you already have.")
    if (result.unreadable > 0) append(" ${formatCount(result.unreadable, "line")} could not be read.")
}

/** "2 fill-ups, 177.26 €". [amounts] in different currencies aren't added up. */
internal fun monthSummary(count: Int, noun: String, amounts: List<Pair<Double, String>>): String {
    val currency = amounts.map { it.second }.distinct().singleOrNull()
    return formatCount(count, noun) + if (currency == null) "" else ", " + formatMoney(amounts.sumOf { it.first }, currency)
}

/** A number typed with a comma or a point. */
internal fun String.toNumber(): Double? = replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }

internal fun numberText(value: Double?, decimals: Int): String = value?.let { String.format(Locale.ROOT, "%.${decimals}f", it) }.orEmpty()

@Composable
internal fun NumberField(label: String, value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "") = WheelTextField(
    label,
    value,
    { text -> onValue(text.filter { it.isDigit() || it == ',' || it == '.' }.take(9)) },
    modifier,
    placeholder,
    KeyboardOptions(keyboardType = KeyboardType.Decimal),
)

@Composable
internal fun Choice(label: String, keys: @Composable () -> Unit) {
    Column {
        Caption(label, Modifier.padding(bottom = 6.dp))
        keys()
    }
}

/** A wheel each for the day, month and year of a date up to [latest], or of any date. */
@Composable
internal fun DateWheels(date: LocalDate, latest: LocalDate?, onChange: (LocalDate) -> Unit) {
    @Composable
    fun Wheel(name: String, text: (LocalDate) -> String, step: (Long) -> LocalDate, position: Float, steps: Int, modifier: Modifier) {
        val next = step(1).takeIf { latest == null || it <= latest }
        Thumbwheel(
            description = name,
            previous = text(step(-1)),
            current = text(date),
            next = next?.let(text),
            onStep = { direction -> onChange(step(direction.toLong())) },
            modifier = modifier,
            textSize = 21f,
            sideTextSize = 15f,
            position = position,
            knobSteps = steps,
        )
    }
    val lastYear = latest?.year ?: (LocalDate.now().year + 5)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Wheel("Day", { it.dayOfMonth.toString() }, date::plusDays, (date.dayOfMonth - 1) / 30f, 30, Modifier.weight(1f))
        Wheel("Month", { it.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }, date::plusMonths, (date.monthValue - 1) / 11f, 11, Modifier.weight(1f))
        Wheel("Year", { it.year.toString() }, date::plusYears, ((date.year - lastYear + 10) / 10f).coerceIn(0f, 1f), 10, Modifier.weight(1f))
    }
}
