package com.spofy.app.core.queue

import com.spofy.app.data.db.TrackEntity
import kotlin.random.Random

enum class QueueLocale {
    INDONESIAN,
    NON_INDONESIAN
}

/**
 * Pure Kotlin locale-aware smart radio & Up-Next queue recommendation engine.
 * Keeps Indonesian listening sessions matched with Indonesian tracks and non-Indonesian
 * sessions matched with international tracks, while avoiding repeats and artist flooding.
 */
object AutoQueueRecommender {
    const val TARGET_UPCOMING_COUNT = 16
    const val REFILL_THRESHOLD_COUNT = 8
    private const val MAX_PER_ARTIST_PER_BATCH = 2

    private val NON_LATIN_SCRIPT_REGEX = Regex("""[\p{IsHangul}\p{IsHiragana}\p{IsKatakana}\p{IsHan}\p{IsThai}\p{IsCyrillic}\p{IsArabic}\p{IsDevanagari}]""")
    private val WORD_SPLIT_REGEX = Regex("""[^\p{L}']+""")
    private val PRIMARY_ARTIST_SPLIT_REGEX = Regex(""",|\bfeat\.|\bft\.| x """, RegexOption.IGNORE_CASE)
    private val AMPERSAND_SPLIT_REGEX = Regex("""\s+&\s+""")
    private val KNOWN_AMPERSAND_BANDS = setOf("yovie & nuno", "maliq & d'essentials", "mumford & sons", "florence & the machine", "hall & oates", "simon & garfunkel", "brooks & dunn", "earth, wind & fire", "above & beyond", "tame impala")

    private fun splitArtistsPreservingBands(raw: String): List<String> {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(java.util.Locale.ROOT)
        if (KNOWN_AMPERSAND_BANDS.any { lower == it || lower.startsWith("$it,") }) {
            return trimmed.split(PRIMARY_ARTIST_SPLIT_REGEX).map { it.trim() }.filter { it.isNotBlank() }
        }
        return trimmed.split(PRIMARY_ARTIST_SPLIT_REGEX)
            .flatMap { part ->
                val pLower = part.trim().lowercase(java.util.Locale.ROOT)
                if (pLower in KNOWN_AMPERSAND_BANDS) listOf(part.trim()) else part.split(AMPERSAND_SPLIT_REGEX)
            }
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private val INDONESIAN_WORDS = setOf(
        "yang", "dan", "aku", "kamu", "kau", "tak", "tidak", "bukan", "hati", "cinta", "rindu",
        "untuk", "dengan", "dari", "kita", "bisa", "jadi", "semua", "jika", "saat", "dalam",
        "karena", "luka", "pulang", "pergilah", "menunggu", "tentang", "hanya", "lebih", "masih",
        "sampai", "selalu", "sendiri", "terlalu", "dunia", "malam", "pagi", "siapa", "apa",
        "mengapa", "kenapa", "sepi", "pergi", "tinggal", "berdua", "bersama", "kenangan", "pilu",
        "seisi", "seisinya", "kubenci", "benci", "hujan", "langit", "mata", "waktu", "asa", "jiwa",
        "rasa", "nanti", "sudah", "belum", "lagi", "saja", "ingin", "mau", "harus", "jangan",
        "akan", "kalau", "bila", "pun", "abadi", "ini", "itu", "dia", "nya", "lalu", "tetap",
        "baik", "sakit", "perih", "bahagia", "sedih", "senja", "mimpi", "lagu", "cukup", "hilang",
        "kembali", "bertahan", "berakhir", "akhirnya", "mengerti", "maaf", "terima", "kasih",
        "sayang", "kekasih", "peluk", "terbaik", "terindah", "cahaya", "bintang", "langkah",
        "cerita", "kisah", "abadi", "negoro", "angin", "hijau", "kidul", "laut", "jakarta",
        "jogja", "bandung", "indah", "tenang", "damai", "tulus", "palsu", "salah", "benar",
        "jalan", "tangan", "tanpa", "tanpamu", "bersamamu", "darimu", "untukmu", "kepada"
    )

    private val INDONESIAN_EXACT_ARTISTS = setOf(
        "for revenge", "tulus", "denny caknan", "raim laode", "perunggu", "hindia", "bernadya",
        "sheila on 7", "dewa 19", "dewa", "peterpan", "noah", "mahalini", "tiara andini", "lyodra",
        "nadin amizah", "sal priadi", ".feast", "feast", "pamungkas", "fiersa besari", "juicy luicy",
        "fourtwnty", "payung teduh", "efek rumah kaca", "reality club", "barasuara",
        "lomba sihir", "last child", "d'masiv", "dmasiv", "ungu", "slank", "wali", "armada",
        "virgoun", "rizky febian", "yura yunita", "isyana sarasvati", "raisa", "afgan", "rossa",
        "judika", "budi doremi", "andmesh", "kangen band", "st12", "padi", "padi reborn", "gigi",
        "kahitna", "yovie & nuno", "maliq & d'essentials", "ran", "hivi!", "hivi", "adhitia sofyan",
        "dere", "feby putri", "idgitaf", "ghea indrawari", "ziva magnolya", "keisya levronka",
        "anggi marito", "nyoman paul", "salma salsabil", "happy asmara", "guyon waton",
        "ndarboy genk", "aftershine", "ndx aka", "vierratale", "kerispatih", "nidji", "geisha",
        "samsons", "letto", "ada band", "kotak", "soegi bornean", "batas senja", "fatin",
        "arash buana", "jaz", "kunto aji", "rendy pandugo", "ardhito pramono", "teddy adhitya",
        "glenn fredly", "chrisye", "iwan fals", "ebiet g ade", "nike ardilla", "naff", "repvblik",
        "type-x", "shaggydog", "masdddho", "gilga sahid", "shepin misa",
        "lala widy", "difarina indra", "om adella", "nadhif basalamah", "enau", "dudy oris",
        "fabio asher", "risty tagor", "angie carvalho", "tenxi", "naykilla", "jemsii",
        "suara kayu", "gellen martadinata", "batavia collective", "the adams", "morfem",
        "jason ranti", "danilla", "sisitipsi", "nosstress", "dialogs dini hari", "baskara putra"
    )

    private val INDONESIAN_MULTIWORD_ARTIST_HINTS = INDONESIAN_EXACT_ARTISTS
        .filter { it.contains(' ') && it.length >= 8 }
        .toSet()

    private val NON_INDONESIAN_ARTIST_HINTS = setOf(
        "alex crichton", "bruno mars", "cigarettes after sex", "martin garrix", "bebe rexha",
        "lord huron", "jaymes young", "the light the heat", "loving caliber", "qing madi",
        "girl in red", "lana del rey", "ed sheeran", "frank ocean", "gigi perez", "noah kahan",
        "mariah carey", "taylor swift", "the weeknd", "billie eilish", "ariana grande",
        "olivia rodrigo", "dualipa", "dua lipa", "justin bieber", "charlie puth", "shawn mendes",
        "coldplay", "imagine dragons", "maroon 5", "one direction", "harry styles", "sza",
        "kendrick lamar", "drake", "travis scott", "kanye west", "jungkook", "bts", "blackpink",
        "newjeans", "aespa", "ive", "twice", "stray kids", "sabrina carpenter", "chappell roan",
        "gracie abrams", "sombr", "djo", "benson boone", "teddy swims", "hozier", "arctic monkeys",
        "the neighbourhood", "tame impala", "frank sinatra", "adele", "sam smith", "lewis capaldi",
        "james arthur", "calum scott", "dean lewis", "stephen sanchez", "laufey", "keshi",
        "niki", "rich brian", "joji", "beabadoobee", "clairo", "men i trust", "mac demarco",
        "wave to earth", "yoasobi", "kenshi yonezu", "fujii kaze", "radwimps", "ado"
    )

    private val ENGLISH_WORDS = setOf(
        "the", "you", "your", "me", "my", "mine", "we", "our", "love", "heart", "night", "baby",
        "girl", "boy", "with", "without", "when", "what", "why", "where", "who", "this", "that",
        "from", "into", "never", "always", "forever", "back", "away", "down", "feel", "know",
        "want", "need", "miss", "gone", "stay", "call", "like", "just", "in", "of", "on", "to",
        "is", "are", "was", "were", "it's", "don't", "can't", "won't", "i'm", "you're", "we're",
        "if", "all", "one", "out", "up", "she", "he", "her", "his", "they", "them", "world",
        "time", "life", "eyes", "dream", "dreams", "tears", "alone", "tonight", "today", "good",
        "bad", "better", "still", "home", "heartbreak", "shape", "again", "see", "christmas",
        "sunset", "cry", "apocalypse", "heaven", "hell", "fire", "rain", "sky", "stars", "lost",
        "found", "hold", "break", "falling", "fall", "waiting", "wait", "about", "after", "before",
        "sweet", "dark", "light", "mind", "soul", "sorry", "goodbye", "hello", "dance", "beautiful"
    )

    fun primaryArtist(rawArtist: String): String =
        splitArtistsPreservingBands(rawArtist).firstOrNull().orEmpty()
            .ifBlank { rawArtist.trim() }

    fun normalizedTrackKey(track: TrackEntity): String {
        val stripped = track.title.lowercase(java.util.Locale.ROOT)
            .replace(Regex("""\s*[\[(](?:official|lyrics|lyric|audio|mv|video|hd|remaster|live|feat|ft).*?[\])]"""), "")
            .replace(Regex("""[^\p{L}\p{N}]"""), "")
        val cleanTitle = stripped.ifBlank {
            track.title.lowercase(java.util.Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]"""), "")
        }
        val cleanArtist = primaryArtist(track.artist).lowercase(java.util.Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]"""), "")
        return "$cleanTitle|$cleanArtist"
    }

    private fun hasSignificantNonLatinScript(text: String): Boolean {
        val matches = NON_LATIN_SCRIPT_REGEX.findAll(text).take(4).count()
        val letters = text.count { it.isLetter() }
        return matches >= 2 || (letters in 1..3 && matches >= 1)
    }

    fun inferLocaleOrNull(
        track: TrackEntity,
        lyricsText: String? = null
    ): QueueLocale? {
        val titleLower = track.title.lowercase()
        val artistLower = track.artist.lowercase()
        val primaryLower = primaryArtist(track.artist).lowercase()
        val albumLower = track.album.lowercase()

        var idScore = 0
        var nonIdScore = 0

        if (hasSignificantNonLatinScript("${track.title} ${track.artist}")) {
            nonIdScore += 8
        }

        val artistSegments = splitArtistsPreservingBands(artistLower)
        val isKnownIdArtist = primaryLower in INDONESIAN_EXACT_ARTISTS ||
            artistSegments.any { it in INDONESIAN_EXACT_ARTISTS } ||
            INDONESIAN_MULTIWORD_ARTIST_HINTS.any { artistLower.contains(it) }
        val isKnownNonIdArtist = primaryLower in NON_INDONESIAN_ARTIST_HINTS ||
            artistSegments.any { it in NON_INDONESIAN_ARTIST_HINTS }
        if (isKnownIdArtist && !isKnownNonIdArtist) {
            idScore += 6
        } else if (isKnownNonIdArtist && !isKnownIdArtist) {
            nonIdScore += 6
        }

        if (Regex("""\b(indonesia|indo|koplo|dangdut|pop jawa|galau|senja|lagu)\b""").containsMatchIn("$titleLower $albumLower")) {
            idScore += 4
        }

        val metaWords = "$titleLower $albumLower".split(WORD_SPLIT_REGEX).filter { it.isNotBlank() }
        for (w in metaWords) {
            if (w in INDONESIAN_WORDS) idScore += 2
            if (w in ENGLISH_WORDS) nonIdScore += 2
        }

        if (!lyricsText.isNullOrBlank()) {
            val lyrWords = lyricsText.lowercase().split(WORD_SPLIT_REGEX).filter { it.length >= 2 }.take(140)
            var lyrId = 0
            var lyrEn = 0
            for (w in lyrWords) {
                if (w in INDONESIAN_WORDS) lyrId++
                if (w in ENGLISH_WORDS) lyrEn++
            }
            if (hasSignificantNonLatinScript(lyricsText)) lyrEn += 12
            if (lyrId >= lyrEn + 3) idScore += 6
            else if (lyrEn >= lyrId + 3) nonIdScore += 6
            else {
                idScore += lyrId.coerceAtMost(4)
                nonIdScore += lyrEn.coerceAtMost(4)
            }
        }

        return when {
            idScore > nonIdScore -> QueueLocale.INDONESIAN
            nonIdScore > idScore -> QueueLocale.NON_INDONESIAN
            else -> null
        }
    }

    fun inferLocale(
        track: TrackEntity,
        lyricsText: String? = null,
        fallbackLocale: QueueLocale? = null
    ): QueueLocale = inferLocaleOrNull(track, lyricsText) ?: fallbackLocale ?: QueueLocale.INDONESIAN

    fun buildFallbackSearchQueries(seed: TrackEntity, locale: QueueLocale): List<String> {
        val artist = primaryArtist(seed.artist)
            .takeIf { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
        return when (locale) {
            QueueLocale.INDONESIAN -> listOfNotNull(
                artist?.let { "lagu mirip $it" },
                "lagu pop rock indie indonesia terbaik",
                "lagu indonesia populer terbaru"
            )
            QueueLocale.NON_INDONESIAN -> listOfNotNull(
                artist?.let { "songs like $it" },
                "international pop hits playlist",
                "top global english songs"
            )
        }
    }

    fun rankAndFilterRecommendations(
        seed: TrackEntity,
        targetLocale: QueueLocale,
        candidates: List<TrackEntity>,
        existingIds: Set<String>,
        existingKeys: Set<String>,
        recentlyPlayedIds: Set<String>,
        preferredArtists: Set<String>,
        allowAmbiguous: Boolean = false,
        preserveInputOrder: Boolean = false,
        limit: Int = TARGET_UPCOMING_COUNT,
        randomSeed: Long = System.nanoTime()
    ): List<TrackEntity> {
        if (limit <= 0 || candidates.isEmpty()) return emptyList()
        val seedArtistLower = primaryArtist(seed.artist).lowercase()
        val seedHasNonLatin = hasSignificantNonLatinScript("${seed.title} ${seed.artist}")
        val prefLower = preferredArtists.map { primaryArtist(it).lowercase(java.util.Locale.ROOT) }.toSet()
        val rng = Random(randomSeed)

        val seenIds = existingIds.toMutableSet().apply { add(seed.id) }
        val seenKeys = existingKeys.toMutableSet().apply { add(normalizedTrackKey(seed)) }
        val artistCounts = mutableMapOf<String, Int>()

        val filtered = candidates
            .asSequence()
            .filter { it.id !in seenIds && it.id !in recentlyPlayedIds }
            .filter { it.title.isNotBlank() }
            .filter { candidate ->
                val candNonLatin = hasSignificantNonLatinScript("${candidate.title} ${candidate.artist}")
                if (!seedHasNonLatin && candNonLatin) {
                    return@filter false
                }
                val detected = inferLocaleOrNull(candidate)
                detected == targetLocale || (allowAmbiguous && detected == null)
            }
            .distinctBy { it.id }

        val matching = if (preserveInputOrder) {
            filtered.toList()
        } else {
            filtered
                .map { track ->
                    val aLower = primaryArtist(track.artist).lowercase()
                    val score = when {
                        aLower.isNotBlank() && aLower == seedArtistLower -> 2
                        aLower.isNotBlank() && aLower in prefLower -> 1
                        else -> 0
                    } + rng.nextInt(0, 3)
                    track to score
                }
                .sortedByDescending { it.second }
                .map { it.first }
                .toList()
        }

        val result = mutableListOf<TrackEntity>()
        for (track in matching) {
            if (result.size >= limit) break
            val key = normalizedTrackKey(track)
            if (key in seenKeys) continue
            val aLower = primaryArtist(track.artist).lowercase()
            val curCount = artistCounts[aLower] ?: 0
            if (aLower.isNotBlank() && curCount >= MAX_PER_ARTIST_PER_BATCH) continue
            seenIds.add(track.id)
            seenKeys.add(key)
            if (aLower.isNotBlank()) artistCounts[aLower] = curCount + 1
            result.add(track)
        }
        return result
    }
}
