package com.shennarwp.wheel.core.search

import com.shennarwp.wheel.core.model.Trip
import com.shennarwp.wheel.core.model.Vehicle
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

/** A trip that was found. [reason] is the text that matched, if a list of trips doesn't show it anyway. */
data class TripMatch(val trip: Trip, val reason: String?)

/**
 * Finds [trips] by their title, places, addresses, notes, tags, vehicle, countries and date. Every word of a query has to
 * match one of these. Words with typos only count while nothing is spelled like them.
 *
 * @param titleOf the title that lists show for a trip, also for one without a title of its own
 * @param places the names of the user's own places that a trip starts or ends at, by the id of the trip
 */
class TripSearch(
    trips: List<Trip>,
    vehicles: List<Vehicle>,
    places: Map<String, List<String>> = emptyMap(),
    private val today: LocalDate = LocalDate.now(),
    titleOf: (Trip) -> String = Trip::title,
) {
    /** One detail of a trip. Lists show the text of those that are [visible]. */
    private class Detail(val text: String, val words: Set<String>, val visible: Boolean = false)

    /** [details] are in the order in which they explain a match. */
    private class Entry(val trip: Trip, val date: LocalDate, val details: List<Detail>)

    /** One part of a query, as the words of the trips that it stands for. A date stands for itself. */
    private class Term(val words: List<Set<String>>, val joined: Set<String>, val date: DateQuery?)

    private val vehicleDetails = vehicles.associate { it.id to vehicleDetail(it) }
    private val entries = trips.map { trip ->
        val date = Instant.ofEpochMilli(trip.startUtcMs).atOffset(ZoneOffset.ofTotalSeconds(trip.startUtcOffsetMinutes * 60)).toLocalDate()
        Entry(
            trip,
            date,
            buildList {
                add(detail(titleOf(trip), visible = true))
                add(Detail("", dateWords(date), visible = true))
                places[trip.id]?.forEach { add(detail(it)) }
                trip.startAddress?.let { add(detail(it)) }
                trip.endAddress?.let { add(detail(it)) }
                if (trip.notes.isNotBlank()) add(detail(trip.notes))
                trip.tags.forEach { add(detail(it)) }
                trip.vehicleId?.let { vehicleDetails[it] }?.let(::add)
                trip.countries.forEach { code ->
                    val name = countryName(code)
                    add(Detail(name, wordsOf(name) + code.lowercase(Locale.ROOT)))
                }
            },
        )
    }
    private val vocabulary = entries.flatMapTo(HashSet()) { entry -> entry.details.flatMap { it.words } }

    /** The trips that match all of [query], in their usual order. All trips if there is nothing to look for in it. */
    fun find(query: String): List<TripMatch> {
        val terms = query.split(whitespace).mapNotNull(::term)
        return entries.mapNotNull { entry ->
            val reasons = LinkedHashSet<String>()
            if (terms.all { matches(entry, it, reasons) }) TripMatch(entry.trip, reasons.joinToString(" · ").ifEmpty { null }) else null
        }
    }

    private fun term(part: String): Term? {
        DateQuery.of(part)?.let { return Term(emptyList(), emptySet(), it) }
        val words = splitWords(part)
        if (words.isEmpty()) return null
        // "S-AB" also stands for a plate that was saved as "SAB 123".
        val joined = if (words.size > 1) spelledLike(words.joinToString("")) else emptySet()
        return Term(words.map { word -> spelledLike(word).ifEmpty { similarTo(word) } }, joined, null)
    }

    private fun matches(entry: Entry, term: Term, reasons: MutableSet<String>): Boolean {
        if (term.date != null) return term.date.matches(entry.date)
        fun reasonFor(words: Set<String>): String? {
            val detail = entry.details.firstOrNull { detail -> detail.words.any(words::contains) } ?: return null
            return if (detail.visible) "" else excerpt(detail.text, words)
        }
        val found = term.words.map(::reasonFor).takeIf { null !in it }
            ?: listOf(reasonFor(term.joined) ?: return false)
        found.filterNotNullTo(reasons)
        reasons.remove("")
        return true
    }

    private fun spelledLike(word: String): Set<String> {
        val spellings = spellings(word)
        return vocabulary.filterTo(HashSet()) { known -> spellings.any { isSpelledLike(it, known) } }
    }

    private fun similarTo(word: String): Set<String> {
        val spellings = spellings(word)
        return vocabulary.filterTo(HashSet()) { known -> spellings.any { isSimilar(it, known) } }
    }

    private fun dateWords(date: LocalDate): Set<String> = buildSet {
        add(date.year.toString())
        add(date.dayOfMonth.toString())
        add(date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase(Locale.ROOT))
        add(date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase(Locale.ROOT))
        if (date == today) add("today")
        if (date == today.minusDays(1)) add("yesterday")
    }

    private companion object {
        val whitespace = Regex("""\s+""")
        val wordPattern = Regex("""[\p{L}\p{M}\p{N}]+""")
        val plateParts = Regex("""\p{L}+|\p{N}+""")
        val marks = Regex("""\p{M}+""")

        /** Lists have little space, so an excerpt only shows a few letters before the word that matched. */
        const val EXCERPT_LEAD = 8

        fun splitWords(text: String): List<String> = wordPattern.findAll(text).map { it.value }.toList()

        fun detail(text: String, visible: Boolean = false) = Detail(text, wordsOf(text), visible)

        fun wordsOf(text: String): Set<String> = splitWords(text).flatMapTo(LinkedHashSet(), ::spellings)

        fun vehicleDetail(vehicle: Vehicle): Detail {
            val name = listOf(vehicle.make, vehicle.model).filter { it.isNotBlank() }.joinToString(" ")
            val text = listOf(vehicle.nickname, name, vehicle.plate).filter { it.isNotBlank() }.joinToString(", ")
            // A plate can be typed with or without its gaps, from any part on.
            val plate = plateParts.findAll(vehicle.plate).map { it.value }.toList()
            val joined = plate.indices.flatMap { from -> (from + 1..plate.size).map { plate.subList(from, it).joinToString("") } }
            return Detail(text, wordsOf(text) + joined.flatMap(::spellings))
        }

        fun countryName(code: String): String =
            runCatching { Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH) }.getOrNull()?.ifBlank { null } ?: code

        /** A word in small letters without accents: "munchen" and "muenchen" for "München". */
        fun spellings(word: String): Set<String> {
            val small = Normalizer.normalize(word, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            return setOf(plain(small), plain(small.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")))
        }

        private fun plain(word: String) = Normalizer.normalize(word, Normalizer.Form.NFD).replace(marks, "")
            .replace("ß", "ss").replace("æ", "ae").replace("œ", "oe").replace("ø", "o").replace("ł", "l").replace("đ", "d").replace("ı", "i")

        /** Compares the beginning, or from four letters on any part, as in "bahnhof" for "Hauptbahnhof". */
        fun isSpelledLike(query: String, word: String): Boolean = when {
            // Short numbers are days and house numbers, and not the beginning of years and postcodes.
            query.length <= 2 && query.all(Char::isDigit) -> word == query
            query.length >= 4 && query.none(Char::isDigit) -> query in word
            else -> word.startsWith(query)
        }

        fun isSimilar(query: String, word: String): Boolean {
            val allowed = if (query.length < 4) 0 else if (query.length < 8) 1 else 2
            if (allowed == 0 || query[0] != word[0] || query.any(Char::isDigit) || word.any(Char::isDigit)) return false
            val distances = distancesToBeginnings(query, word)
            if (distances[word.length] <= allowed) return true
            // The rest of the word may still be missing. The last letter has to be right, or "Bern" would find "Berlin".
            return (query.length..word.length).any { distances[it] <= allowed && word[it - 1] == query.last() }
        }

        /**
         * The typos between [query] and the first n letters of [word], for every n. A wrong, missing or additional letter
         * counts as one typo, and so do two swapped ones.
         */
        private fun distancesToBeginnings(query: String, word: String): IntArray {
            var beforeLast = IntArray(word.length + 1)
            var last = IntArray(word.length + 1) { it }
            for (i in 1..query.length) {
                val row = IntArray(word.length + 1)
                row[0] = i
                for (j in 1..word.length) {
                    val same = query[i - 1] == word[j - 1]
                    row[j] = minOf(last[j] + 1, row[j - 1] + 1, last[j - 1] + if (same) 0 else 1)
                    if (i > 1 && j > 1 && query[i - 1] == word[j - 2] && query[i - 2] == word[j - 1]) row[j] = minOf(row[j], beforeLast[j - 2] + 1)
                }
                beforeLast = last
                last = row
            }
            return last
        }

        /** [text] in one line, from the first of [words] in it unless that is near the beginning. */
        fun excerpt(text: String, words: Set<String>): String {
            val line = text.trim().replace(whitespace, " ")
            val found = wordPattern.findAll(line).firstOrNull { match -> spellings(match.value).any(words::contains) }?.range?.first ?: 0
            return if (found <= EXCERPT_LEAD) line else "…" + line.substring(found)
        }
    }
}

/** A date in numbers: "25.12.", "25.12.2026", "12.2026", "2026-12" or "2026-12-25", also with slashes. */
private class DateQuery(private val year: Int?, private val month: Int, private val day: Int?) {
    fun matches(date: LocalDate) = (year == null || date.year == year) && date.monthValue == month && (day == null || date.dayOfMonth == day)

    companion object {
        private val dayFirst = Regex("""(\d{1,2})[./](\d{1,2})(?:[./](\d{4}|\d{2})?)?""")
        private val monthFirst = Regex("""(\d{1,2})[./](\d{4})""")
        private val yearFirst = Regex("""(\d{4})[-/](\d{1,2})(?:[-/](\d{1,2})?)?""")

        fun of(text: String): DateQuery? {
            fun MatchResult.number(group: Int) = groupValues[group].toIntOrNull()
            val query = dayFirst.matchEntire(text)?.let { DateQuery(it.number(3)?.let { year -> if (year < 100) 2000 + year else year }, it.number(2)!!, it.number(1)) }
                ?: monthFirst.matchEntire(text)?.let { DateQuery(it.number(2), it.number(1)!!, null) }
                ?: yearFirst.matchEntire(text)?.let { DateQuery(it.number(1), it.number(2)!!, it.number(3)) }
            return query?.takeIf { it.month in 1..12 && (it.day == null || it.day in 1..31) }
        }
    }
}
