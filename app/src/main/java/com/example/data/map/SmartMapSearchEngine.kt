package com.example.data.map

import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class ParsedPlaceQuery(
    val rawQuery: String,
    val correctedQuery: String,
    val category: String?,
    val radiusMeters: Double?,
    val openNow: Boolean,
    val alongRoute: Boolean,
    val wasCorrected: Boolean
) {
    val activeFiltersSummary: String
        get() = buildList {
            if (category != null) add(category.replaceFirstChar { it.uppercase() })
            if (openNow) add("Open now")
            if (radiusMeters != null) add("Within ${NavigationMath.formatDistance(radiusMeters)}")
            if (alongRoute) add("Along route")
        }.joinToString(" • ")
}

data class PredictedPlace(
    val id: String,
    val title: String,
    val subtitle: String,
    val point: GeoPoint?,
    val category: String,
    val reason: String,
    val score: Double,
    val isSaved: Boolean = false
)

/**
 * Pure Kotlin smart search helper providing:
 * - Typo tolerance (Levenshtein edit distance against place/category vocabulary & local places)
 * - Ghost typing inline completion suffix
 * - Natural language query parsing (e.g. "cafes open now within 2 km", "fuel along route")
 * - Simple transparent place prediction scoring (recency + saved + time of day + distance)
 */
object SmartMapSearchEngine {

    private val PLACE_VOCABULARY = listOf(
        "restaurant",
        "restaurants",
        "cafe",
        "cafes",
        "coffee",
        "bakery",
        "hospital",
        "pharmacy",
        "clinic",
        "fuel",
        "petrol",
        "gas station",
        "atm",
        "bank",
        "park",
        "picnic",
        "lake",
        "beach",
        "waterfall",
        "viewpoint",
        "garden",
        "forest",
        "hotel",
        "resort",
        "parking",
        "supermarket",
        "grocery",
        "market",
        "mall",
        "temple",
        "church",
        "mosque",
        "museum",
        "zoo",
        "airport",
        "train station",
        "bus stop",
        "police",
        "restroom",
        "ev charging"
    )

    private val CATEGORY_SYNONYMS = mapOf(
        "coffee" to "cafe",
        "cafes" to "cafe",
        "tea" to "cafe",
        "restaurants" to "restaurant",
        "food" to "restaurant",
        "dining" to "restaurant",
        "eatery" to "restaurant",
        "petrol" to "fuel",
        "diesel" to "fuel",
        "gas" to "fuel",
        "chemist" to "pharmacy",
        "medical" to "pharmacy",
        "medicine" to "pharmacy",
        "groceries" to "supermarket",
        "grocery" to "supermarket",
        "toilet" to "restroom",
        "washroom" to "restroom",
        "picnic" to "park",
        "lakes" to "lake",
        "parks" to "park",
        "hotels" to "hotel",
        "hospitals" to "hospital",
        "atms" to "atm"
    )

    private val STOP_WORDS = setOf(
        "find", "show", "me", "near", "nearby", "around", "the", "a", "an",
        "open", "now", "currently", "within", "in", "of", "less", "than",
        "under", "along", "route", "my", "on", "way", "to", "closest", "nearest", "best"
    )

    /**
     * Damerau-Levenshtein-like optimal string alignment distance supporting transpositions
     * (e.g. "caef" -> "cafe" distance 1) and missing letters ("resturant" -> "restaurant" distance 1).
     */
    fun editDistance(a: String, b: String): Int {
        val s = a.lowercase(Locale.US)
        val t = b.lowercase(Locale.US)
        if (s == t) return 0
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length

        val dp = Array(s.length + 1) { IntArray(t.length + 1) }
        for (i in 0..s.length) dp[i][0] = i
        for (j in 0..t.length) dp[0][j] = j

        for (i in 1..s.length) {
            for (j in 1..t.length) {
                val cost = if (s[i - 1] == t[j - 1]) 0 else 1
                var best = min(
                    dp[i - 1][j] + 1,
                    min(dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
                )
                if (i > 1 && j > 1 && s[i - 1] == t[j - 2] && s[i - 2] == t[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[s.length][t.length]
    }

    fun correctWord(word: String, extraCandidates: List<String> = emptyList()): Pair<String, Boolean> {
        val clean = word.trim().lowercase(Locale.US)
        if (clean.length < 4) return word to false
        if (clean in PLACE_VOCABULARY ||
            clean in CATEGORY_SYNONYMS.keys ||
            clean in OdishaPlacesDirectory.vocabularyWords
        ) {
            return clean to false
        }

        val maxAllowed = when {
            clean.length <= 5 -> 1
            clean.length <= 10 -> 2
            else -> 3
        }
        val pool = (
            PLACE_VOCABULARY +
                CATEGORY_SYNONYMS.keys +
                OdishaPlacesDirectory.vocabularyWords +
                extraCandidates.map { it.lowercase(Locale.US) }
            )
            .filter { it.isNotBlank() && !it.contains(' ') }
            .distinct()

        var bestWord = clean
        var bestDist = Int.MAX_VALUE
        for (candidate in pool) {
            if (kotlin.math.abs(candidate.length - clean.length) > maxAllowed) continue
            val d = editDistance(clean, candidate)
            if (d in 1..maxAllowed && d < bestDist) {
                bestDist = d
                bestWord = candidate
            }
        }
        return if (bestDist <= maxAllowed) bestWord to true else word to false
    }

    fun correctQuery(rawQuery: String, localPlaceNames: List<String> = emptyList()): Pair<String, Boolean> {
        val tokens = rawQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return "" to false

        val extraWords = localPlaceNames
            .flatMap { it.split(Regex("[^a-zA-Z0-9]+")) }
            .filter { it.length >= 4 }
            .distinct()

        var changed = false
        val fixed = tokens.map { token ->
            val (replacement, didChange) = correctWord(token, extraWords)
            if (didChange) changed = true
            replacement
        }
        return fixed.joinToString(" ") to changed
    }

    fun parseNaturalQuery(
        rawQuery: String,
        localPlaceNames: List<String> = emptyList()
    ): ParsedPlaceQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return ParsedPlaceQuery("", "", null, null, openNow = false, alongRoute = false, wasCorrected = false)
        }
        val lower = trimmed.lowercase(Locale.US)

        val openNow = Regex("\\bopen\\s+now\\b|\\bopen\\s+currently\\b|\\bopen\\s+today\\b").containsMatchIn(lower)
        val alongRoute = Regex("\\balong\\s+(the\\s+|my\\s+)?route\\b|\\bon\\s+(the\\s+|my\\s+)?way\\b").containsMatchIn(lower)

        var radiusMeters: Double? = null
        val distRegex = Regex("\\b(?:within|in|under|less\\s+than|near|radius)?\\s*(\\d+(?:\\.\\d+)?)\\s*(km|kilometers?|kilometres?|m|meters?|metres?|mi|miles?)\\b")
        val distMatch = distRegex.find(lower)
        if (distMatch != null) {
            val num = distMatch.groupValues[1].toDoubleOrNull()
            val unit = distMatch.groupValues[2]
            if (num != null && num > 0.0) {
                radiusMeters = when {
                    unit.startsWith("km") || unit.startsWith("kilo") -> num * 1000.0
                    unit.startsWith("mi") -> num * 1609.34
                    else -> num
                }
            }
        } else if (lower.contains("nearby") || lower.contains("around me") || lower.contains("closest") || lower.contains("nearest")) {
            radiusMeters = 3_000.0
        }

        // Strip natural language modifiers to isolate the core place / category search phrase
        var stripped = lower
            .replace(Regex("\\bopen\\s+(now|currently|today)\\b"), " ")
            .replace(Regex("\\balong\\s+(the\\s+|my\\s+)?route\\b"), " ")
            .replace(Regex("\\bon\\s+(the\\s+|my\\s+)?way\\b"), " ")
            .replace(distRegex, " ")

        val coreWords = stripped
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() && it !in STOP_WORDS }

        val (corrected, wasCorrected) = if (coreWords.isEmpty()) {
            correctQuery(trimmed, localPlaceNames)
        } else {
            correctQuery(coreWords.joinToString(" "), localPlaceNames)
        }

        val firstCategory = corrected
            .split(Regex("\\s+"))
            .firstNotNullOfOrNull { word ->
                CATEGORY_SYNONYMS[word] ?: word.takeIf { it in PLACE_VOCABULARY }
            }

        return ParsedPlaceQuery(
            rawQuery = trimmed,
            correctedQuery = corrected.ifBlank { trimmed },
            category = firstCategory,
            radiusMeters = radiusMeters,
            openNow = openNow,
            alongRoute = alongRoute,
            wasCorrected = wasCorrected
        )
    }

    /**
     * Computes grey inline ghost-typing suffix for the cursor position.
     * Example: input="emer", topSuggestion="Emerald Lake Park" -> "ald Lake Park"
     */
    fun ghostSuffix(input: String, topSuggestion: String?): String {
        if (input.isBlank() || topSuggestion.isNullOrBlank()) return ""
        val cleanInput = input.trimStart()
        val shortSuggestion = topSuggestion.substringBefore(",").trim()
        return when {
            shortSuggestion.startsWith(cleanInput, ignoreCase = true) && shortSuggestion.length > cleanInput.length ->
                shortSuggestion.substring(cleanInput.length)
            topSuggestion.startsWith(cleanInput, ignoreCase = true) && topSuggestion.length > cleanInput.length ->
                topSuggestion.substring(cleanInput.length)
            else -> ""
        }
    }

    /**
     * Simple fuzzy match score in [0.0, 1.0] for local saved places / recent queries.
     */
    fun fuzzyMatchScore(query: String, candidate: String): Double {
        val q = query.trim().lowercase(Locale.US)
        val c = candidate.trim().lowercase(Locale.US)
        if (q.isEmpty() || c.isEmpty()) return 0.0
        if (c.startsWith(q)) return 1.0
        if (c.contains(q)) return 0.85

        val cWords = c.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val qWords = q.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        if (cWords.isEmpty() || qWords.isEmpty()) return 0.0

        var total = 0.0
        for (qw in qWords) {
            val best = cWords.maxOf { cw ->
                if (cw.startsWith(qw)) 0.92
                else {
                    val d = editDistance(qw, cw)
                    val maxLen = max(qw.length, cw.length).coerceAtLeast(1)
                    (1.0 - d.toDouble() / maxLen.toDouble()).coerceAtLeast(0.0)
                }
            }
            total += best
        }
        return total / qWords.size
    }

    /**
     * Ranks pre-typing place predictions using a transparent scoring formula:
     * score = savedBonus + recencyScore + frequencyScore + timeOfDayScore + distanceScore
     */
    fun predictPlaces(
        savedPlaces: List<SavedPlace>,
        recentSearches: List<RecentSearch>,
        userLocation: GeoPoint?,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 5
    ): List<PredictedPlace> {
        val candidates = mutableListOf<PredictedPlace>()
        val seenKeys = mutableSetOf<String>()

        savedPlaces.forEach { saved ->
            val key = saved.name.trim().lowercase(Locale.US)
            if (!seenKeys.add(key)) return@forEach

            val ageHours = max(0.0, (nowMillis - saved.savedAtMillis) / 3_600_000.0)
            val recency = 1.5 / (1.0 + ageHours / 72.0)
            val timeAffinity = timeOfDayScore(saved.category + " " + saved.name, hourOfDay)
            val distanceScore = distanceAffinityScore(userLocation, saved.point)
            val distNote = userLocation?.let {
                " • ${NavigationMath.formatDistance(NavigationMath.haversineMeters(it, saved.point))}"
            }.orEmpty()
            val score = 3.2 + recency + timeAffinity + distanceScore

            candidates.add(
                PredictedPlace(
                    id = "saved_${saved.id}",
                    title = saved.name,
                    subtitle = saved.address.ifBlank { saved.category.replaceFirstChar { c -> c.uppercase() } } + distNote,
                    point = saved.point,
                    category = saved.category,
                    reason = "Saved",
                    score = score,
                    isSaved = true
                )
            )
        }

        recentSearches.forEach { recent ->
            val key = (recent.displayName.ifBlank { recent.query }).trim().lowercase(Locale.US)
            if (!seenKeys.add(key)) return@forEach

            val ageHours = max(0.0, (nowMillis - recent.timestampMillis) / 3_600_000.0)
            val recency = 2.6 / (1.0 + ageHours / 12.0)
            val frequency = min(2.0, recent.count * 0.4)
            val timeAffinity = timeOfDayScore(recent.category + " " + recent.query, hourOfDay)
            val distanceScore = recent.point?.let { distanceAffinityScore(userLocation, it) } ?: 0.2
            val reason = if (recent.count >= 2) "Frequent" else "Recent"

            candidates.add(
                PredictedPlace(
                    id = "recent_$key",
                    title = recent.displayName.ifBlank { recent.query },
                    subtitle = "$reason search • ${recent.count}x",
                    point = recent.point,
                    category = recent.category,
                    reason = reason,
                    score = recency + frequency + timeAffinity + distanceScore,
                    isSaved = false
                )
            )
        }

        // Add contextual time-of-day suggestions so the list stays helpful even on a fresh install
        contextualSuggestions(hourOfDay).forEach { (title, category, hint) ->
            val key = title.lowercase(Locale.US)
            if (seenKeys.add(key)) {
                candidates.add(
                    PredictedPlace(
                        id = "ctx_$key",
                        title = title,
                        subtitle = hint,
                        point = null,
                        category = category,
                        reason = timeBucketLabel(hourOfDay),
                        score = 0.8 + timeOfDayScore(category, hourOfDay),
                        isSaved = false
                    )
                )
            }
        }

        return candidates.sortedByDescending { it.score }.take(limit)
    }

    private fun timeOfDayScore(text: String, hourOfDay: Int): Double {
        val lower = text.lowercase(Locale.US)
        return when (hourOfDay) {
            in 5..10 -> when {
                lower.contains("cafe") || lower.contains("coffee") || lower.contains("bakery") -> 1.6
                lower.contains("park") || lower.contains("garden") -> 1.0
                else -> 0.1
            }
            in 11..14 -> when {
                lower.contains("restaurant") || lower.contains("food") || lower.contains("lunch") -> 1.6
                lower.contains("cafe") -> 0.9
                else -> 0.1
            }
            in 15..19 -> when {
                lower.contains("park") || lower.contains("lake") || lower.contains("viewpoint") ||
                    lower.contains("picnic") || lower.contains("beach") -> 1.5
                lower.contains("cafe") || lower.contains("fuel") -> 1.0
                else -> 0.1
            }
            else -> when {
                lower.contains("hotel") || lower.contains("pharmacy") || lower.contains("hospital") ||
                    lower.contains("fuel") -> 1.4
                lower.contains("restaurant") -> 1.0
                else -> 0.1
            }
        }
    }

    private fun distanceAffinityScore(userLocation: GeoPoint?, target: GeoPoint): Double {
        if (userLocation == null) return 0.3
        val km = NavigationMath.haversineMeters(userLocation, target) / 1000.0
        return 1.8 / (1.0 + km / 5.0)
    }

    private fun timeBucketLabel(hour: Int): String = when (hour) {
        in 5..10 -> "Morning"
        in 11..14 -> "Lunch"
        in 15..19 -> "Evening"
        else -> "Open late"
    }

    private fun contextualSuggestions(hour: Int): List<Triple<String, String, String>> = when (hour) {
        in 5..10 -> listOf(
            Triple("Cafes in Bhubaneswar open now", "cafe", "Morning coffee in Odisha"),
            Triple("Nandankanan Zoological Park", "zoo", "Morning nature & zoo outing"),
            Triple("Dhauli Shanti Stupa", "temple", "Peaceful morning hilltop view")
        )
        in 11..14 -> listOf(
            Triple("Restaurants in Bhubaneswar open now", "restaurant", "Lunch spots in Odisha"),
            Triple("Chilika Lake (Barkul)", "lake", "Odisha lake boating & picnic"),
            Triple("Fuel station along route", "fuel", "Quick Odisha highway pit stop")
        )
        in 15..19 -> listOf(
            Triple("Puri Beach", "beach", "Sunset sea beach in Odisha"),
            Triple("Konark Sun Temple", "temple", "Odisha coastal heritage spot"),
            Triple("Daringbadi Hill Station", "viewpoint", "Cool Odisha mountain picnic")
        )
        else -> listOf(
            Triple("Pharmacies open now within 3 km", "pharmacy", "Late-hour Odisha essentials"),
            Triple("Bhubaneswar", "city", "Odisha capital center")
        )
    }
}
