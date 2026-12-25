package com.example.data.map

import java.util.Locale

data class OdishaPlace(
    val id: String,
    val name: String,
    val district: String,
    val category: String,
    val point: GeoPoint,
    val keywords: List<String> = emptyList(),
    val isFeaturedQuickChip: Boolean = false
) {
    val formattedDisplayName: String
        get() = "$name, $district, Odisha, India"

    fun toSuggestion(): PlaceSuggestion = PlaceSuggestion(
        displayName = formattedDisplayName,
        point = point
    )
}

/**
 * Curated offline-ready Odisha destination directory & strict Odisha geographic/state validator.
 * Powers instant autocomplete, typo-tolerant search, quick picnic chips, and Odisha-only enforcement.
 */
object OdishaPlacesDirectory {

    private val NON_ODISHA_STATES = listOf(
        "west bengal",
        "jharkhand",
        "chhattisgarh",
        "andhra pradesh",
        "telangana",
        "bihar",
        "madhya pradesh",
        "uttar pradesh",
        "maharashtra",
        "karnataka",
        "tamil nadu",
        "kerala",
        "delhi",
        "new delhi",
        "gujarat",
        "rajasthan",
        "punjab",
        "haryana",
        "assam",
        "goa"
    )

    val allPlaces: List<OdishaPlace> = listOf(
        OdishaPlace(
            id = "bhubaneswar",
            name = "Bhubaneswar",
            district = "Khordha",
            category = "city",
            point = GeoPoint(20.2961, 85.8245),
            keywords = listOf("bbsr", "capital", "temple city", "ekamra", "khordha")
        ),
        OdishaPlace(
            id = "cuttack",
            name = "Cuttack",
            district = "Cuttack",
            category = "city",
            point = GeoPoint(20.4625, 85.8830),
            keywords = listOf("silver city", "barabati", "mahanadi")
        ),
        OdishaPlace(
            id = "puri_beach",
            name = "Puri Beach",
            district = "Puri",
            category = "beach",
            point = GeoPoint(19.7983, 85.8249),
            keywords = listOf("puri", "sea beach", "golden beach", "swargadwar", "ocean"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "puri_temple",
            name = "Shree Jagannath Temple Puri",
            district = "Puri",
            category = "temple",
            point = GeoPoint(19.8049, 85.8179),
            keywords = listOf("puri", "jagannath", "temple", "dham")
        ),
        OdishaPlace(
            id = "konark",
            name = "Konark Sun Temple",
            district = "Puri",
            category = "temple",
            point = GeoPoint(19.8876, 86.0945),
            keywords = listOf("konark", "sun temple", "chandrabhaga", "beach", "marine drive"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "chilika_barkul",
            name = "Chilika Lake (Barkul)",
            district = "Khordha",
            category = "lake",
            point = GeoPoint(19.7267, 85.1765),
            keywords = listOf("chilika", "chilka", "lake", "boating", "kalijai", "barkul", "picnic"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "chilika_satapada",
            name = "Satapada Chilika Dolphin Point",
            district = "Puri",
            category = "lake",
            point = GeoPoint(19.6736, 85.4397),
            keywords = listOf("satapada", "chilika", "dolphin", "lake", "boating")
        ),
        OdishaPlace(
            id = "nandankanan",
            name = "Nandankanan Zoological Park",
            district = "Khordha",
            category = "zoo",
            point = GeoPoint(20.3958, 85.8260),
            keywords = listOf("nandankanan", "zoo", "safari", "kanjia lake", "park", "picnic"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "daringbadi",
            name = "Daringbadi Hill Station",
            district = "Kandhamal",
            category = "viewpoint",
            point = GeoPoint(19.9044, 84.1292),
            keywords = listOf("daringbadi", "kashmir of odisha", "hill station", "pine forest", "coffee garden", "picnic"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "similipal",
            name = "Similipal National Park",
            district = "Mayurbhanj",
            category = "forest",
            point = GeoPoint(21.7500, 86.3333),
            keywords = listOf("similipal", "simlipal", "tiger reserve", "forest", "joranda", "picnic"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "satkosia",
            name = "Satkosia Gorge & Eco Retreat",
            district = "Angul",
            category = "forest",
            point = GeoPoint(20.5333, 84.8333),
            keywords = listOf("satkosia", "tikarpada", "gorge", "mahanadi", "river", "picnic"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "hirakud",
            name = "Hirakud Dam",
            district = "Sambalpur",
            category = "lake",
            point = GeoPoint(21.5700, 83.8700),
            keywords = listOf("hirakud", "dam", "gandhi minar", "reservoir", "picnic", "lake"),
            isFeaturedQuickChip = true
        ),
        OdishaPlace(
            id = "gopalpur",
            name = "Gopalpur-on-Sea Beach",
            district = "Ganjam",
            category = "beach",
            point = GeoPoint(19.2586, 84.9061),
            keywords = listOf("gopalpur", "beach", "lighthouse", "sea", "ganjam")
        ),
        OdishaPlace(
            id = "chandipur",
            name = "Chandipur Sea Beach",
            district = "Balasore",
            category = "beach",
            point = GeoPoint(21.4417, 87.0226),
            keywords = listOf("chandipur", "vanishing sea", "beach", "balasore")
        ),
        OdishaPlace(
            id = "bhitarkanika",
            name = "Bhitarkanika National Park",
            district = "Kendrapara",
            category = "forest",
            point = GeoPoint(20.7136, 86.8672),
            keywords = listOf("bhitarkanika", "mangrove", "crocodile", "dangmal", "forest")
        ),
        OdishaPlace(
            id = "deomali",
            name = "Deomali Peak",
            district = "Koraput",
            category = "viewpoint",
            point = GeoPoint(18.6742, 82.9822),
            keywords = listOf("deomali", "highest peak", "hilltop", "koraput", "viewpoint")
        ),
        OdishaPlace(
            id = "dhauli",
            name = "Dhauli Shanti Stupa",
            district = "Khordha",
            category = "temple",
            point = GeoPoint(20.1924, 85.8396),
            keywords = listOf("dhauli", "peace pagoda", "stupa", "daya river", "viewpoint")
        ),
        OdishaPlace(
            id = "khandagiri",
            name = "Khandagiri & Udayagiri Caves",
            district = "Khordha",
            category = "park",
            point = GeoPoint(20.2569, 85.7792),
            keywords = listOf("khandagiri", "udayagiri", "caves", "heritage", "bhubaneswar")
        ),
        OdishaPlace(
            id = "deras_dam",
            name = "Deras Dam & Picnic Spot",
            district = "Khordha",
            category = "lake",
            point = GeoPoint(20.3046, 85.7024),
            keywords = listOf("deras", "dam", "chandaka", "picnic", "lake")
        ),
        OdishaPlace(
            id = "ansupa",
            name = "Ansupa Lake",
            district = "Cuttack",
            category = "lake",
            point = GeoPoint(20.4494, 85.6033),
            keywords = listOf("ansupa", "saranda hill", "lake", "boating", "picnic")
        ),
        OdishaPlace(
            id = "taptapani",
            name = "Taptapani Hot Springs",
            district = "Ganjam",
            category = "park",
            point = GeoPoint(19.4775, 84.4044),
            keywords = listOf("taptapani", "hot spring", "hills", "picnic")
        ),
        OdishaPlace(
            id = "tampara",
            name = "Tampara Lake",
            district = "Ganjam",
            category = "lake",
            point = GeoPoint(19.3547, 84.9708),
            keywords = listOf("tampara", "chhatrapur", "lake", "water sports", "picnic")
        ),
        OdishaPlace(
            id = "duduma",
            name = "Duduma Waterfall",
            district = "Koraput",
            category = "waterfall",
            point = GeoPoint(18.5327, 82.4561),
            keywords = listOf("duduma", "waterfall", "machkund", "koraput", "picnic")
        ),
        OdishaPlace(
            id = "barehipani",
            name = "Barehipani Waterfall",
            district = "Mayurbhanj",
            category = "waterfall",
            point = GeoPoint(21.9333, 86.3803),
            keywords = listOf("barehipani", "waterfall", "similipal", "mayurbhanj")
        ),
        OdishaPlace(
            id = "rourkela",
            name = "Rourkela",
            district = "Sundargarh",
            category = "city",
            point = GeoPoint(22.2604, 84.8536),
            keywords = listOf("rourkela", "steel city", "sundargarh", "hanuman vatika")
        ),
        OdishaPlace(
            id = "sambalpur",
            name = "Sambalpur",
            district = "Sambalpur",
            category = "city",
            point = GeoPoint(21.4669, 83.9812),
            keywords = listOf("sambalpur", "samaleswari", "western odisha")
        ),
        OdishaPlace(
            id = "berhampur",
            name = "Berhampur (Brahmapur)",
            district = "Ganjam",
            category = "city",
            point = GeoPoint(19.3150, 84.7941),
            keywords = listOf("berhampur", "brahmapur", "silk city", "ganjam")
        ),
        OdishaPlace(
            id = "paradeep",
            name = "Paradeep Sea Beach & Port",
            district = "Jagatsinghpur",
            category = "beach",
            point = GeoPoint(20.3166, 86.6114),
            keywords = listOf("paradeep", "paradip", "beach", "port", "jagatsinghpur")
        ),
        OdishaPlace(
            id = "jharsuguda",
            name = "Jharsuguda",
            district = "Jharsuguda",
            category = "city",
            point = GeoPoint(21.8554, 84.0062),
            keywords = listOf("jharsuguda", "koilighughar", "airport")
        ),
        OdishaPlace(
            id = "baripada",
            name = "Baripada",
            district = "Mayurbhanj",
            category = "city",
            point = GeoPoint(21.9347, 86.7337),
            keywords = listOf("baripada", "mayurbhanj", "chhau")
        ),
        OdishaPlace(
            id = "koraput",
            name = "Koraput",
            district = "Koraput",
            category = "city",
            point = GeoPoint(18.8135, 82.7123),
            keywords = listOf("koraput", "sabar srikhetra", "gupteswar", "hills")
        ),
        OdishaPlace(
            id = "balasore",
            name = "Balasore (Baleswar)",
            district = "Balasore",
            category = "city",
            point = GeoPoint(21.4934, 86.9135),
            keywords = listOf("balasore", "baleswar", "panchalingeswar")
        ),
        OdishaPlace(
            id = "keonjhar",
            name = "Keonjhar (Sanaghagara)",
            district = "Kendujhar",
            category = "waterfall",
            point = GeoPoint(21.6289, 85.5817),
            keywords = listOf("keonjhar", "kendujhar", "sanaghagara", "badaghagara", "waterfall")
        ),
        OdishaPlace(
            id = "angul",
            name = "Angul",
            district = "Angul",
            category = "city",
            point = GeoPoint(20.8409, 85.1012),
            keywords = listOf("angul", "talcher", "deulajhari")
        )
    )

    val featuredQuickSpots: List<OdishaPlace> = allPlaces.filter { it.isFeaturedQuickChip }

    val vocabularyWords: List<String> by lazy {
        buildList {
            add("odisha")
            add("orissa")
            allPlaces.forEach { place ->
                addAll(place.name.lowercase(Locale.US).split(Regex("[^a-z0-9]+")))
                addAll(place.district.lowercase(Locale.US).split(Regex("[^a-z0-9]+")))
                place.keywords.forEach { kw ->
                    addAll(kw.lowercase(Locale.US).split(Regex("[^a-z0-9]+")))
                }
            }
        }.filter { it.length >= 4 }.distinct()
    }

    /**
     * Strict Odisha boundary & state check.
     * - Rejects anything outside Odisha's lat/lon envelope.
     * - When [state] is present (from Nominatim addressdetails=1), requires Odisha / Orissa.
     * - When [state] is blank, rejects if [displayName] mentions another Indian state.
     */
    fun isOdishaLocation(
        lat: Double,
        lon: Double,
        state: String? = null,
        displayName: String? = null
    ): Boolean {
        if (!NavigationMath.isPointInOdishaBounds(GeoPoint(lat, lon))) {
            return false
        }
        val cleanState = state.orEmpty().trim().lowercase(Locale.US)
        if (cleanState.isNotEmpty()) {
            return cleanState == "odisha" || cleanState == "orissa" ||
                cleanState.contains("odisha") || cleanState.contains("orissa")
        }
        val cleanDisplay = displayName.orEmpty().trim().lowercase(Locale.US)
        if (cleanDisplay.isNotEmpty()) {
            if (NON_ODISHA_STATES.any { cleanDisplay.contains(it) }) {
                return false
            }
        }
        return true
    }

    /**
     * Instant local search over verified Odisha places & picnic destinations.
     */
    fun searchLocal(
        query: String,
        category: String? = null,
        nearPoint: GeoPoint? = null,
        radiusMeters: Double? = null,
        limit: Int = 5
    ): List<PlaceSuggestion> {
        val clean = query.trim().lowercase(Locale.US)
        if (clean.length < 2 && category.isNullOrBlank()) return emptyList()

        val scored = allPlaces.mapNotNull { place ->
            val haystack = buildString {
                append(place.name)
                append(' ')
                append(place.district)
                append(' ')
                append(place.category)
                append(' ')
                append(place.keywords.joinToString(" "))
            }.lowercase(Locale.US)

            if (radiusMeters != null && nearPoint != null) {
                if (NavigationMath.haversineMeters(nearPoint, place.point) > radiusMeters) {
                    return@mapNotNull null
                }
            }

            var score = 0.0
            val nameLower = place.name.lowercase(Locale.US)
            if (clean.isNotEmpty()) {
                when {
                    nameLower == clean -> score += 2.5
                    nameLower.startsWith(clean) -> score += 2.0
                    nameLower.contains(clean) -> score += 1.4
                    place.district.equals(clean, ignoreCase = true) -> score += 1.25
                    place.keywords.any { it.startsWith(clean) } -> score += 1.2
                    else -> {
                        val fuzzy = SmartMapSearchEngine.fuzzyMatchScore(clean, haystack)
                        if (fuzzy >= 0.62) score += fuzzy
                    }
                }
            }
            if (!category.isNullOrBlank() &&
                (place.category.equals(category, ignoreCase = true) ||
                    place.keywords.any { it.contains(category, ignoreCase = true) })
            ) {
                score += if (clean.isEmpty()) 1.5 else 0.75
            }

            if (score < 0.62) return@mapNotNull null

            if (nearPoint != null) {
                val km = NavigationMath.haversineMeters(nearPoint, place.point) / 1000.0
                score += 0.35 / (1.0 + km / 60.0)
            }
            place to score
        }

        return scored
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first.toSuggestion() }
    }
}
