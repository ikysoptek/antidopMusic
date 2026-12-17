/**
 * Antidop Musik Project (C) 2026
 *
 * Level-differentiated Daily Mission engine and persistence manager.
 * Each of the 10 listener levels defines a distinct daily mission set whose
 * completion automatically awards EXP toward the user's listener level.
 */

package com.antidop.music.streak

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.antidop.music.constants.ProfileDailyMissionsJsonKey
import com.antidop.music.utils.AppLocaleManager
import com.antidop.music.utils.dataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean

enum class DailyMissionMetric {
    PLAY_SONGS,
    LISTEN_MINUTES,
    DISTINCT_SONGS_TODAY,
    DISTINCT_ARTISTS_TODAY,
    LIKE_SONG,
    OPEN_LYRICS,
    SEARCH_MUSIC,
    VISIT_PLAYLIST,
    ADD_TO_PLAYLIST,
    VISIT_ARTIST,
    DOWNLOAD_SONG,
}

data class DailyMissionSpec(
    val id: String,
    val level: Int,
    val metric: DailyMissionMetric,
    val target: Int,
    val rewardXp: Int,
    val titleEn: String,
    val titleId: String,
    val descEn: String,
    val descId: String,
) {
    val title: String
        get() = AppLocaleManager.localized(titleEn, titleId)

    val description: String
        get() = AppLocaleManager.localized(descEn, descId)
}

data class DailyMissionProgressItem(
    val spec: DailyMissionSpec,
    val currentProgress: Int,
    val isCompleted: Boolean,
    val xpAwarded: Boolean,
) {
    val clampedProgress: Int
        get() = currentProgress.coerceIn(0, spec.target)

    val progressFraction: Float
        get() = if (spec.target <= 0) 1f else (clampedProgress.toFloat() / spec.target.toFloat()).coerceIn(0f, 1f)
}

data class DailyMissionRecord(
    val epochDay: Long = LocalDate.now().toEpochDay(),
    val activeLevel: Int = 1,
    val songsPlayedCount: Int = 0,
    val distinctSongKeys: Set<String> = emptySet(),
    val distinctArtistKeys: Set<String> = emptySet(),
    val listeningSeconds: Long = 0L,
    val likedSongKeys: Set<String> = emptySet(),
    val lyricsSongKeys: Set<String> = emptySet(),
    val searchQueries: Set<String> = emptySet(),
    val visitedPlaylistKeys: Set<String> = emptySet(),
    val addedToPlaylistKeys: Set<String> = emptySet(),
    val visitedArtistKeys: Set<String> = emptySet(),
    val downloadedSongKeys: Set<String> = emptySet(),
    val claimedMissionIds: Set<String> = emptySet(),
    val claimedAllClearLevels: Set<Int> = emptySet(),
    val xpEarnedTodayFromMissions: Int = 0,
)

data class DailyMissionRewardEvent(
    val missionId: String,
    val level: Int,
    val titleEn: String,
    val titleId: String,
    val xpGained: Int,
    val isAllClearBonus: Boolean = false,
) {
    val localizedTitle: String
        get() = AppLocaleManager.localized(titleEn, titleId)
}

data class DailyMissionUiState(
    val epochDay: Long = LocalDate.now().toEpochDay(),
    val activeLevel: Int = 1,
    val items: List<DailyMissionProgressItem> = DailyMissionCatalog.missionsForLevel(1).map {
        DailyMissionProgressItem(spec = it, currentProgress = 0, isCompleted = false, xpAwarded = false)
    },
    val completedCount: Int = 0,
    val totalCount: Int = 4,
    val allClearBonusXp: Int = DailyMissionCatalog.allClearBonusForLevel(1),
    val allClearBonusClaimed: Boolean = false,
    val xpEarnedTodayFromMissions: Int = 0,
)

/**
 * Distinct Daily Missions tailored for each of Levels 1..10.
 * Higher levels require richer exploration & stamina and grant proportionally larger EXP rewards.
 */
object DailyMissionCatalog {
    fun allClearBonusForLevel(level: Int): Int = when (level.coerceIn(1, 10)) {
        1 -> 60
        2 -> 70
        3 -> 85
        4 -> 100
        5 -> 120
        6 -> 140
        7 -> 180
        8 -> 220
        9 -> 300
        else -> 350
    }

    fun missionsForLevel(level: Int): List<DailyMissionSpec> = when (level.coerceIn(1, 10)) {
        1 -> listOf(
            DailyMissionSpec(
                id = "l1_play_3",
                level = 1,
                metric = DailyMissionMetric.PLAY_SONGS,
                target = 3,
                rewardXp = 75,
                titleEn = "First Spin",
                titleId = "Putar 3 Lagu",
                descEn = "Play 3 tracks today (min. 30s each)",
                descId = "Putar 3 lagu hari ini (min. 30 detik/lagu)",
            ),
            DailyMissionSpec(
                id = "l1_listen_5m",
                level = 1,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 5,
                rewardXp = 75,
                titleEn = "Warm Up Ears",
                titleId = "Dengar 5 Menit",
                descEn = "Listen to music for 5 minutes today",
                descId = "Dengarkan musik selama 5 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l1_lyrics_1",
                level = 1,
                metric = DailyMissionMetric.OPEN_LYRICS,
                target = 1,
                rewardXp = 80,
                titleEn = "Sing Along Starter",
                titleId = "Baca 1 Lirik Lagu",
                descEn = "Open lyrics while playing any track",
                descId = "Buka tampilan lirik saat memutar lagu",
            ),
            DailyMissionSpec(
                id = "l1_like_1",
                level = 1,
                metric = DailyMissionMetric.LIKE_SONG,
                target = 1,
                rewardXp = 90,
                titleEn = "First Favorite",
                titleId = "Favoritkan 1 Lagu",
                descEn = "Like 1 song to start your taste profile",
                descId = "Sukai 1 lagu kesukaanmu hari ini",
            ),
        )

        2 -> listOf(
            DailyMissionSpec(
                id = "l2_play_5",
                level = 2,
                metric = DailyMissionMetric.PLAY_SONGS,
                target = 5,
                rewardXp = 90,
                titleEn = "Rhythm Builder",
                titleId = "Putar 5 Lagu",
                descEn = "Play 5 tracks today",
                descId = "Putar 5 lagu hari ini",
            ),
            DailyMissionSpec(
                id = "l2_listen_10m",
                level = 2,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 10,
                rewardXp = 90,
                titleEn = "Ten-Minute Groove",
                titleId = "Sesi 10 Menit",
                descEn = "Accumulate 10 minutes of playback today",
                descId = "Dengarkan musik selama 10 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l2_search_1",
                level = 2,
                metric = DailyMissionMetric.SEARCH_MUSIC,
                target = 1,
                rewardXp = 85,
                titleEn = "Crate Digger",
                titleId = "Cari Lagu Baru",
                descEn = "Perform 1 music search",
                descId = "Lakukan 1 kali pencarian musik",
            ),
            DailyMissionSpec(
                id = "l2_playlist_open",
                level = 2,
                metric = DailyMissionMetric.VISIT_PLAYLIST,
                target = 1,
                rewardXp = 95,
                titleEn = "Playlist Explorer",
                titleId = "Buka 1 Playlist",
                descEn = "Open any playlist page today",
                descId = "Kunjungi 1 halaman playlist hari ini",
            ),
        )

        3 -> listOf(
            DailyMissionSpec(
                id = "l3_distinct_songs_6",
                level = 3,
                metric = DailyMissionMetric.DISTINCT_SONGS_TODAY,
                target = 6,
                rewardXp = 110,
                titleEn = "Fresh Queue",
                titleId = "6 Lagu Berbeda",
                descEn = "Play 6 distinct songs today",
                descId = "Putar 6 lagu berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l3_listen_15m",
                level = 3,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 15,
                rewardXp = 115,
                titleEn = "Daily Companion",
                titleId = "Dengar 15 Menit",
                descEn = "Listen for 15 minutes today",
                descId = "Dengarkan musik selama 15 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l3_artists_2",
                level = 3,
                metric = DailyMissionMetric.DISTINCT_ARTISTS_TODAY,
                target = 2,
                rewardXp = 105,
                titleEn = "Dual Voices",
                titleId = "2 Artis Berbeda",
                descEn = "Listen to 2 different artists today",
                descId = "Dengarkan karya dari 2 artis berbeda",
            ),
            DailyMissionSpec(
                id = "l3_add_playlist_1",
                level = 3,
                metric = DailyMissionMetric.ADD_TO_PLAYLIST,
                target = 1,
                rewardXp = 110,
                titleEn = "Keeper Track",
                titleId = "Simpan ke Playlist",
                descEn = "Add 1 song to any playlist",
                descId = "Tambahkan 1 lagu ke playlist milikmu",
            ),
        )

        4 -> listOf(
            DailyMissionSpec(
                id = "l4_play_8",
                level = 4,
                metric = DailyMissionMetric.PLAY_SONGS,
                target = 8,
                rewardXp = 125,
                titleEn = "Steady Flow",
                titleId = "Putar 8 Lagu",
                descEn = "Play 8 songs today",
                descId = "Putar 8 lagu hari ini",
            ),
            DailyMissionSpec(
                id = "l4_listen_20m",
                level = 4,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 20,
                rewardXp = 130,
                titleEn = "Melody Immersion",
                titleId = "Sesi 20 Menit",
                descEn = "Listen for 20 minutes today",
                descId = "Dengarkan musik selama 20 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l4_like_2",
                level = 4,
                metric = DailyMissionMetric.LIKE_SONG,
                target = 2,
                rewardXp = 120,
                titleEn = "Heart Curator",
                titleId = "Sukai 2 Lagu",
                descEn = "Favorite 2 distinct songs today",
                descId = "Favoritkan 2 lagu berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l4_visit_artist_1",
                level = 4,
                metric = DailyMissionMetric.VISIT_ARTIST,
                target = 1,
                rewardXp = 125,
                titleEn = "Backstage Tour",
                titleId = "Kunjungi 1 Artis",
                descEn = "Explore an artist profile page",
                descId = "Buka 1 halaman profil artis",
            ),
        )

        5 -> listOf(
            DailyMissionSpec(
                id = "l5_distinct_songs_10",
                level = 5,
                metric = DailyMissionMetric.DISTINCT_SONGS_TODAY,
                target = 10,
                rewardXp = 150,
                titleEn = "Ten-Track Anthology",
                titleId = "10 Lagu Berbeda",
                descEn = "Listen to 10 distinct tracks today",
                descId = "Putar 10 lagu unik hari ini",
            ),
            DailyMissionSpec(
                id = "l5_listen_25m",
                level = 5,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 25,
                rewardXp = 150,
                titleEn = "Loyal Spin",
                titleId = "Dengar 25 Menit",
                descEn = "Listen for 25 minutes today",
                descId = "Dengarkan musik selama 25 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l5_lyrics_3",
                level = 5,
                metric = DailyMissionMetric.OPEN_LYRICS,
                target = 3,
                rewardXp = 140,
                titleEn = "Lyric Devotee",
                titleId = "Baca 3 Lirik",
                descEn = "Read lyrics on 3 different songs",
                descId = "Buka lirik pada 3 lagu berbeda",
            ),
            DailyMissionSpec(
                id = "l5_artists_3",
                level = 5,
                metric = DailyMissionMetric.DISTINCT_ARTISTS_TODAY,
                target = 3,
                rewardXp = 140,
                titleEn = "Triple Spotlight",
                titleId = "3 Artis Berbeda",
                descEn = "Listen to 3 different artists today",
                descId = "Dengarkan musik dari 3 artis berbeda",
            ),
        )

        6 -> listOf(
            DailyMissionSpec(
                id = "l6_play_12",
                level = 6,
                metric = DailyMissionMetric.PLAY_SONGS,
                target = 12,
                rewardXp = 175,
                titleEn = "Acoustic Drive",
                titleId = "Putar 12 Lagu",
                descEn = "Complete 12 track plays today",
                descId = "Putar 12 lagu hari ini",
            ),
            DailyMissionSpec(
                id = "l6_listen_35m",
                level = 6,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 35,
                rewardXp = 180,
                titleEn = "Deep Focus",
                titleId = "Sesi 35 Menit",
                descEn = "Listen for 35 minutes today",
                descId = "Dengarkan musik selama 35 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l6_search_2",
                level = 6,
                metric = DailyMissionMetric.SEARCH_MUSIC,
                target = 2,
                rewardXp = 160,
                titleEn = "Sound Scout",
                titleId = "2 Kali Pencarian",
                descEn = "Run 2 distinct searches today",
                descId = "Cari musik dengan 2 kueri berbeda",
            ),
            DailyMissionSpec(
                id = "l6_add_playlist_2",
                level = 6,
                metric = DailyMissionMetric.ADD_TO_PLAYLIST,
                target = 2,
                rewardXp = 165,
                titleEn = "Collector's Mix",
                titleId = "Kurasi 2 Lagu",
                descEn = "Add 2 tracks into playlists today",
                descId = "Simpan 2 lagu ke dalam playlist",
            ),
        )

        7 -> listOf(
            DailyMissionSpec(
                id = "l7_distinct_songs_15",
                level = 7,
                metric = DailyMissionMetric.DISTINCT_SONGS_TODAY,
                target = 15,
                rewardXp = 210,
                titleEn = "Fifteen Gems",
                titleId = "15 Lagu Unik",
                descEn = "Play 15 distinct songs today",
                descId = "Putar 15 lagu berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l7_listen_45m",
                level = 7,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 45,
                rewardXp = 220,
                titleEn = "Concert Half-Hour+",
                titleId = "Sesi 45 Menit",
                descEn = "Listen for 45 minutes today",
                descId = "Dengarkan musik selama 45 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l7_artists_5",
                level = 7,
                metric = DailyMissionMetric.DISTINCT_ARTISTS_TODAY,
                target = 5,
                rewardXp = 200,
                titleEn = "Genre Hopper",
                titleId = "5 Artis Berbeda",
                descEn = "Listen to 5 different artists today",
                descId = "Dengarkan lagu dari 5 artis berbeda",
            ),
            DailyMissionSpec(
                id = "l7_visit_artist_2",
                level = 7,
                metric = DailyMissionMetric.VISIT_ARTIST,
                target = 2,
                rewardXp = 190,
                titleEn = "Festival Lineup",
                titleId = "Jelajahi 2 Artis",
                descEn = "Visit 2 artist detail pages",
                descId = "Kunjungi 2 halaman profil artis berbeda",
            ),
        )

        8 -> listOf(
            DailyMissionSpec(
                id = "l8_play_20",
                level = 8,
                metric = DailyMissionMetric.PLAY_SONGS,
                target = 20,
                rewardXp = 250,
                titleEn = "Vinyl Marathon",
                titleId = "Putar 20 Lagu",
                descEn = "Play 20 tracks today",
                descId = "Putar 20 lagu hari ini",
            ),
            DailyMissionSpec(
                id = "l8_listen_60m",
                level = 8,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 60,
                rewardXp = 260,
                titleEn = "Golden Hour",
                titleId = "Maraton 60 Menit",
                descEn = "Listen for a full 60 minutes today",
                descId = "Dengarkan musik selama 60 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l8_like_3",
                level = 8,
                metric = DailyMissionMetric.LIKE_SONG,
                target = 3,
                rewardXp = 225,
                titleEn = "Master Selector",
                titleId = "Favoritkan 3 Lagu",
                descEn = "Favorite 3 distinct tracks today",
                descId = "Sukai 3 lagu berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l8_download_1",
                level = 8,
                metric = DailyMissionMetric.DOWNLOAD_SONG,
                target = 1,
                rewardXp = 225,
                titleEn = "Offline Archive",
                titleId = "Unduh 1 Lagu Offline",
                descEn = "Download 1 song for offline playback",
                descId = "Unduh 1 lagu hingga selesai hari ini",
            ),
        )

        9 -> listOf(
            DailyMissionSpec(
                id = "l9_distinct_songs_24",
                level = 9,
                metric = DailyMissionMetric.DISTINCT_SONGS_TODAY,
                target = 24,
                rewardXp = 320,
                titleEn = "Legend's Discography",
                titleId = "24 Lagu Unik",
                descEn = "Play 24 distinct tracks today",
                descId = "Putar 24 lagu berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l9_listen_75m",
                level = 9,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 75,
                rewardXp = 330,
                titleEn = "Endurance Encore",
                titleId = "Maraton 75 Menit",
                descEn = "Listen for 75 minutes today",
                descId = "Dengarkan musik selama 75 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l9_artists_7",
                level = 9,
                metric = DailyMissionMetric.DISTINCT_ARTISTS_TODAY,
                target = 7,
                rewardXp = 280,
                titleEn = "World Tour",
                titleId = "7 Artis Berbeda",
                descEn = "Enjoy 7 different artists today",
                descId = "Dengarkan 7 artis berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l9_lyrics_5",
                level = 9,
                metric = DailyMissionMetric.OPEN_LYRICS,
                target = 5,
                rewardXp = 270,
                titleEn = "Poet of Sound",
                titleId = "Baca 5 Lirik Lagu",
                descEn = "Read lyrics on 5 different tracks",
                descId = "Buka lirik pada 5 lagu berbeda",
            ),
        )

        else -> listOf(
            DailyMissionSpec(
                id = "l10_play_30",
                level = 10,
                metric = DailyMissionMetric.PLAY_SONGS,
                target = 30,
                rewardXp = 380,
                titleEn = "Iconic Encore",
                titleId = "Putar 30 Lagu",
                descEn = "Play 30 tracks today",
                descId = "Putar 30 lagu hari ini",
            ),
            DailyMissionSpec(
                id = "l10_listen_90m",
                level = 10,
                metric = DailyMissionMetric.LISTEN_MINUTES,
                target = 90,
                rewardXp = 400,
                titleEn = "True Icon Session",
                titleId = "Maraton 90 Menit",
                descEn = "Listen for 90 minutes today",
                descId = "Dengarkan musik selama 90 menit hari ini",
            ),
            DailyMissionSpec(
                id = "l10_artists_8",
                level = 10,
                metric = DailyMissionMetric.DISTINCT_ARTISTS_TODAY,
                target = 8,
                rewardXp = 310,
                titleEn = "Hall of Sound",
                titleId = "8 Artis Berbeda",
                descEn = "Explore 8 different artists while listening",
                descId = "Dengarkan 8 artis berbeda hari ini",
            ),
            DailyMissionSpec(
                id = "l10_add_playlist_3",
                level = 10,
                metric = DailyMissionMetric.ADD_TO_PLAYLIST,
                target = 3,
                rewardXp = 310,
                titleEn = "Signature Curator",
                titleId = "Kurasi 3 Lagu",
                descEn = "Add 3 songs into playlists today",
                descId = "Tambahkan 3 lagu ke playlist hari ini",
            ),
        )
    }

    val allLevelsMissions: Map<Int, List<DailyMissionSpec>> by lazy {
        (1..10).associateWith { missionsForLevel(it) }
    }
}

/**
 * Stateless, unit-testable evaluation core for daily mission progress,
 * midnight rollover, idempotent EXP rewards, and JSON persistence.
 */
object DailyMissionEngine {
    fun progressForMetric(record: DailyMissionRecord, metric: DailyMissionMetric): Int = when (metric) {
        DailyMissionMetric.PLAY_SONGS -> record.songsPlayedCount
        DailyMissionMetric.LISTEN_MINUTES -> (record.listeningSeconds / 60L).toInt()
        DailyMissionMetric.DISTINCT_SONGS_TODAY -> record.distinctSongKeys.size
        DailyMissionMetric.DISTINCT_ARTISTS_TODAY -> record.distinctArtistKeys.size
        DailyMissionMetric.LIKE_SONG -> record.likedSongKeys.size
        DailyMissionMetric.OPEN_LYRICS -> record.lyricsSongKeys.size
        DailyMissionMetric.SEARCH_MUSIC -> record.searchQueries.size
        DailyMissionMetric.VISIT_PLAYLIST -> record.visitedPlaylistKeys.size
        DailyMissionMetric.ADD_TO_PLAYLIST -> record.addedToPlaylistKeys.size
        DailyMissionMetric.VISIT_ARTIST -> record.visitedArtistKeys.size
        DailyMissionMetric.DOWNLOAD_SONG -> record.downloadedSongKeys.size
    }

    fun rolloverIfNeeded(
        record: DailyMissionRecord,
        currentEpochDay: Long,
        currentLevel: Int,
    ): DailyMissionRecord {
        val clampedLevel = currentLevel.coerceIn(1, 10)
        if (record.epochDay != currentEpochDay) {
            return DailyMissionRecord(
                epochDay = currentEpochDay,
                activeLevel = clampedLevel,
            )
        }
        return if (record.activeLevel != clampedLevel) {
            record.copy(activeLevel = clampedLevel)
        } else {
            record
        }
    }

    data class EvaluationResult(
        val updatedRecord: DailyMissionRecord,
        val grantedXpTotal: Int,
        val rewardEvents: List<DailyMissionRewardEvent>,
    )

    /**
     * Checks whether any newly completed missions (for [level]) earn EXP rewards.
     * Already-claimed mission IDs are never double-awarded on the same [epochDay].
     */
    fun evaluateRewards(
        record: DailyMissionRecord,
        level: Int,
    ): EvaluationResult {
        val clampedLevel = level.coerceIn(1, 10)
        val specs = DailyMissionCatalog.missionsForLevel(clampedLevel)
        val claimedIds = record.claimedMissionIds.toMutableSet()
        val claimedAllClear = record.claimedAllClearLevels.toMutableSet()
        val events = mutableListOf<DailyMissionRewardEvent>()
        var xpSum = 0

        for (spec in specs) {
            val currentVal = progressForMetric(record, spec.metric)
            if (currentVal >= spec.target && spec.id !in claimedIds) {
                claimedIds.add(spec.id)
                xpSum += spec.rewardXp
                events.add(
                    DailyMissionRewardEvent(
                        missionId = spec.id,
                        level = clampedLevel,
                        titleEn = spec.titleEn,
                        titleId = spec.titleId,
                        xpGained = spec.rewardXp,
                        isAllClearBonus = false,
                    )
                )
            }
        }

        val allSpecsDone = specs.isNotEmpty() && specs.all { spec ->
            progressForMetric(record, spec.metric) >= spec.target || spec.id in claimedIds
        }
        if (allSpecsDone && clampedLevel !in claimedAllClear) {
            claimedAllClear.add(clampedLevel)
            val bonusXp = DailyMissionCatalog.allClearBonusForLevel(clampedLevel)
            xpSum += bonusXp
            events.add(
                DailyMissionRewardEvent(
                    missionId = "all_clear_l$clampedLevel",
                    level = clampedLevel,
                    titleEn = "All Level $clampedLevel Missions Clear!",
                    titleId = "Semua Misi Level $clampedLevel Selesai!",
                    xpGained = bonusXp,
                    isAllClearBonus = true,
                )
            )
        }

        val finalRecord = record.copy(
            activeLevel = clampedLevel,
            claimedMissionIds = claimedIds,
            claimedAllClearLevels = claimedAllClear,
            xpEarnedTodayFromMissions = record.xpEarnedTodayFromMissions + xpSum,
        )
        return EvaluationResult(
            updatedRecord = finalRecord,
            grantedXpTotal = xpSum,
            rewardEvents = events,
        )
    }

    fun toUiState(record: DailyMissionRecord, levelOverride: Int? = null): DailyMissionUiState {
        val lvl = (levelOverride ?: record.activeLevel).coerceIn(1, 10)
        val specs = DailyMissionCatalog.missionsForLevel(lvl)
        val items = specs.map { spec ->
            val progress = progressForMetric(record, spec.metric)
            val completed = progress >= spec.target || spec.id in record.claimedMissionIds
            DailyMissionProgressItem(
                spec = spec,
                currentProgress = progress,
                isCompleted = completed,
                xpAwarded = spec.id in record.claimedMissionIds,
            )
        }
        return DailyMissionUiState(
            epochDay = record.epochDay,
            activeLevel = lvl,
            items = items,
            completedCount = items.count { it.isCompleted },
            totalCount = items.size,
            allClearBonusXp = DailyMissionCatalog.allClearBonusForLevel(lvl),
            allClearBonusClaimed = lvl in record.claimedAllClearLevels,
            xpEarnedTodayFromMissions = record.xpEarnedTodayFromMissions,
        )
    }

    fun toJsonString(record: DailyMissionRecord): String {
        return JSONObject().apply {
            put("version", 1)
            put("epochDay", record.epochDay)
            put("activeLevel", record.activeLevel)
            put("songsPlayedCount", record.songsPlayedCount)
            put("distinctSongKeys", JSONArray(record.distinctSongKeys.sorted()))
            put("distinctArtistKeys", JSONArray(record.distinctArtistKeys.sorted()))
            put("listeningSeconds", record.listeningSeconds)
            put("likedSongKeys", JSONArray(record.likedSongKeys.sorted()))
            put("lyricsSongKeys", JSONArray(record.lyricsSongKeys.sorted()))
            put("searchQueries", JSONArray(record.searchQueries.sorted()))
            put("visitedPlaylistKeys", JSONArray(record.visitedPlaylistKeys.sorted()))
            put("addedToPlaylistKeys", JSONArray(record.addedToPlaylistKeys.sorted()))
            put("visitedArtistKeys", JSONArray(record.visitedArtistKeys.sorted()))
            put("downloadedSongKeys", JSONArray(record.downloadedSongKeys.sorted()))
            put("claimedMissionIds", JSONArray(record.claimedMissionIds.sorted()))
            put("claimedAllClearLevels", JSONArray(record.claimedAllClearLevels.sorted()))
            put("xpEarnedTodayFromMissions", record.xpEarnedTodayFromMissions)
        }.toString(2)
    }

    fun parseJson(raw: String): DailyMissionRecord? = runCatching {
        val obj = JSONObject(raw)
        DailyMissionRecord(
            epochDay = obj.optLong("epochDay", LocalDate.now().toEpochDay()),
            activeLevel = obj.optInt("activeLevel", 1).coerceIn(1, 10),
            songsPlayedCount = obj.optInt("songsPlayedCount", 0).coerceAtLeast(0),
            distinctSongKeys = obj.optStringSet("distinctSongKeys"),
            distinctArtistKeys = obj.optStringSet("distinctArtistKeys"),
            listeningSeconds = obj.optLong("listeningSeconds", 0L).coerceAtLeast(0L),
            likedSongKeys = obj.optStringSet("likedSongKeys"),
            lyricsSongKeys = obj.optStringSet("lyricsSongKeys"),
            searchQueries = obj.optStringSet("searchQueries"),
            visitedPlaylistKeys = obj.optStringSet("visitedPlaylistKeys"),
            addedToPlaylistKeys = obj.optStringSet("addedToPlaylistKeys"),
            visitedArtistKeys = obj.optStringSet("visitedArtistKeys"),
            downloadedSongKeys = obj.optStringSet("downloadedSongKeys"),
            claimedMissionIds = obj.optStringSet("claimedMissionIds"),
            claimedAllClearLevels = obj.optIntSet("claimedAllClearLevels"),
            xpEarnedTodayFromMissions = obj.optInt("xpEarnedTodayFromMissions", 0).coerceAtLeast(0),
        )
    }.getOrNull()

    private fun JSONObject.optStringSet(key: String): Set<String> {
        val arr = optJSONArray(key) ?: return emptySet()
        val result = LinkedHashSet<String>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optString(i, "").trim()
            if (v.isNotEmpty()) result.add(v)
        }
        return result
    }

    private fun JSONObject.optIntSet(key: String): Set<Int> {
        val arr = optJSONArray(key) ?: return emptySet()
        val result = LinkedHashSet<Int>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optInt(i, -1)
            if (v > 0) result.add(v)
        }
        return result
    }
}

object DailyMissionManager {
    const val MISSIONS_FILENAME = "daily_missions_v1.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val initialized = AtomicBoolean(false)

    @Volatile
    private var cachedAppContext: Context? = null

    private var record: DailyMissionRecord = DailyMissionRecord()

    private val _state = MutableStateFlow(DailyMissionUiState())
    val state: StateFlow<DailyMissionUiState> = _state.asStateFlow()

    private val _missionCompletedEvent = MutableSharedFlow<DailyMissionRewardEvent>(extraBufferCapacity = 16)
    val missionCompletedEvent: SharedFlow<DailyMissionRewardEvent> = _missionCompletedEvent.asSharedFlow()

    fun ensureInitialized(context: Context, currentLevel: Int = 1) {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        if (initialized.compareAndSet(false, true)) {
            scope.launch {
                mutex.withLock {
                    loadLocked(appContext, currentLevel)
                }
            }
        }
    }

    suspend fun loadState(context: Context, currentLevel: Int = 1): DailyMissionUiState = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        mutex.withLock {
            loadLocked(appContext, currentLevel)
        }
    }

    private suspend fun loadLocked(appContext: Context, currentLevel: Int): DailyMissionUiState {
        val prefs = appContext.dataStore.data.first()
        val rawJson = prefs[ProfileDailyMissionsJsonKey]
        val file = File(appContext.filesDir, MISSIONS_FILENAME)
        val parsed = when {
            !rawJson.isNullOrBlank() -> DailyMissionEngine.parseJson(rawJson)
            file.exists() -> runCatching { DailyMissionEngine.parseJson(file.readText()) }.getOrNull()
            else -> null
        } ?: DailyMissionRecord()

        val rolled = DailyMissionEngine.rolloverIfNeeded(
            record = parsed,
            currentEpochDay = LocalDate.now().toEpochDay(),
            currentLevel = currentLevel,
        )
        record = rolled
        val ui = DailyMissionEngine.toUiState(rolled)
        _state.value = ui
        persistLocked(appContext, rolled)
        initialized.set(true)
        return ui
    }

    private suspend fun ensureLoadedLocked(appContext: Context, currentLevel: Int) {
        if (!initialized.get()) {
            loadLocked(appContext, currentLevel)
        }
    }

    fun syncActiveLevel(context: Context, newLevel: Int) {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        scope.launch {
            mutex.withLock {
                ensureLoadedLocked(appContext, newLevel)
                val today = LocalDate.now().toEpochDay()
                val rolled = DailyMissionEngine.rolloverIfNeeded(record, today, newLevel)
                if (rolled != record) {
                    record = rolled
                    _state.value = DailyMissionEngine.toUiState(rolled)
                    persistLocked(appContext, rolled)
                }
            }
        }
    }

    fun resetAll(context: Context, activeLevel: Int = 1) {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        scope.launch {
            mutex.withLock {
                val fresh = DailyMissionRecord(
                    epochDay = LocalDate.now().toEpochDay(),
                    activeLevel = activeLevel.coerceIn(1, 10),
                )
                record = fresh
                _state.value = DailyMissionEngine.toUiState(fresh)
                persistLocked(appContext, fresh)
                initialized.set(true)
            }
        }
    }

    fun onSongCompleted(context: Context, songId: String, artistName: String) {
        mutateAndEvaluate(context) { cur ->
            val updatedSongs = cur.songsPlayedCount + 1
            val songKeys = if (songId.isNotBlank()) cur.distinctSongKeys + songId else cur.distinctSongKeys
            val artistKey = normalizeArtistKey(artistName)
            val artistKeys = if (artistKey.isNotEmpty()) cur.distinctArtistKeys + artistKey else cur.distinctArtistKeys
            cur.copy(
                songsPlayedCount = updatedSongs,
                distinctSongKeys = songKeys,
                distinctArtistKeys = artistKeys,
            )
        }
    }

    fun onListeningSecondsTick(context: Context, deltaSeconds: Long, artistName: String? = null) {
        if (deltaSeconds <= 0L) return
        mutateAndEvaluate(context) { cur ->
            val artistKey = normalizeArtistKey(artistName)
            val artistKeys = if (artistKey.isNotEmpty()) cur.distinctArtistKeys + artistKey else cur.distinctArtistKeys
            cur.copy(
                listeningSeconds = cur.listeningSeconds + deltaSeconds,
                distinctArtistKeys = artistKeys,
            )
        }
    }

    fun onSongLiked(context: Context, songId: String) {
        val cleanId = songId.trim()
        if (cleanId.isEmpty()) return
        mutateAndEvaluate(context) { cur ->
            if (cleanId in cur.likedSongKeys) return@mutateAndEvaluate cur
            cur.copy(likedSongKeys = cur.likedSongKeys + cleanId)
        }
    }

    fun onLyricsOpened(context: Context, songId: String) {
        val cleanId = songId.trim()
        if (cleanId.isEmpty()) return
        mutateAndEvaluate(context) { cur ->
            if (cleanId in cur.lyricsSongKeys) return@mutateAndEvaluate cur
            cur.copy(lyricsSongKeys = cur.lyricsSongKeys + cleanId)
        }
    }

    fun onSearchPerformed(context: Context, query: String) {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return
        mutateAndEvaluate(context) { cur ->
            if (normalized in cur.searchQueries) return@mutateAndEvaluate cur
            cur.copy(searchQueries = cur.searchQueries + normalized)
        }
    }

    fun onPlaylistVisited(context: Context, playlistKey: String) {
        val cleanKey = playlistKey.trim()
        if (cleanKey.isEmpty()) return
        mutateAndEvaluate(context) { cur ->
            if (cleanKey in cur.visitedPlaylistKeys) return@mutateAndEvaluate cur
            cur.copy(visitedPlaylistKeys = cur.visitedPlaylistKeys + cleanKey)
        }
    }

    fun onSongAddedToPlaylist(playlistId: String, songIds: List<String>, context: Context? = null) {
        val resolvedContext = context?.applicationContext ?: cachedAppContext ?: return
        if (songIds.isEmpty()) return
        mutateAndEvaluate(resolvedContext) { cur ->
            val entries = songIds.mapNotNull { sid ->
                val clean = sid.trim()
                if (clean.isNotEmpty()) "${playlistId.trim()}:$clean" else null
            }
            if (entries.isEmpty()) return@mutateAndEvaluate cur
            val merged = cur.addedToPlaylistKeys + entries
            if (merged.size == cur.addedToPlaylistKeys.size) cur else cur.copy(addedToPlaylistKeys = merged)
        }
    }

    fun onArtistVisited(context: Context, artistKey: String) {
        val cleanKey = artistKey.trim()
        if (cleanKey.isEmpty()) return
        mutateAndEvaluate(context) { cur ->
            if (cleanKey in cur.visitedArtistKeys) return@mutateAndEvaluate cur
            cur.copy(visitedArtistKeys = cur.visitedArtistKeys + cleanKey)
        }
    }

    fun onSongDownloaded(context: Context, songId: String) {
        val cleanId = songId.trim()
        if (cleanId.isEmpty()) return
        mutateAndEvaluate(context) { cur ->
            if (cleanId in cur.downloadedSongKeys) return@mutateAndEvaluate cur
            cur.copy(downloadedSongKeys = cur.downloadedSongKeys + cleanId)
        }
    }

    private fun mutateAndEvaluate(
        context: Context,
        transform: (DailyMissionRecord) -> DailyMissionRecord,
    ) {
        val appContext = context.applicationContext
        cachedAppContext = appContext
        scope.launch {
            var xpToGrant = 0
            var rewardEvents: List<DailyMissionRewardEvent> = emptyList()

            mutex.withLock {
                val activeLevel = MusicJourneyManager.state.value.levelSpec.level
                ensureLoadedLocked(appContext, activeLevel)
                val today = LocalDate.now().toEpochDay()
                val rolled = DailyMissionEngine.rolloverIfNeeded(record, today, activeLevel)
                val mutated = transform(rolled)
                val evaluated = DailyMissionEngine.evaluateRewards(mutated, mutated.activeLevel)

                record = evaluated.updatedRecord
                _state.value = DailyMissionEngine.toUiState(evaluated.updatedRecord)
                persistLocked(appContext, evaluated.updatedRecord)
                xpToGrant = evaluated.grantedXpTotal
                rewardEvents = evaluated.rewardEvents
            }

            if (xpToGrant > 0) {
                MusicJourneyManager.grantMissionXp(appContext, xpToGrant)
                rewardEvents.forEach { ev ->
                    _missionCompletedEvent.tryEmit(ev)
                }
            }
        }
    }

    private suspend fun persistLocked(appContext: Context, rec: DailyMissionRecord) {
        val json = DailyMissionEngine.toJsonString(rec)
        runCatching {
            appContext.dataStore.edit { prefs ->
                prefs[ProfileDailyMissionsJsonKey] = json
            }
        }
        runCatching {
            File(appContext.filesDir, MISSIONS_FILENAME).writeText(json)
        }
    }

    fun writeBackupFileSync(context: Context): File {
        val file = File(context.filesDir, MISSIONS_FILENAME)
        runCatching {
            file.writeText(DailyMissionEngine.toJsonString(record))
        }
        return file
    }

    fun restoreFromBackupJsonSync(context: Context, rawJson: String): Boolean {
        val parsed = DailyMissionEngine.parseJson(rawJson) ?: return false
        val appContext = context.applicationContext
        cachedAppContext = appContext
        val currentLevel = MusicJourneyManager.state.value.levelSpec.level
        val rolled = DailyMissionEngine.rolloverIfNeeded(
            record = parsed,
            currentEpochDay = LocalDate.now().toEpochDay(),
            currentLevel = currentLevel,
        )
        record = rolled
        _state.value = DailyMissionEngine.toUiState(rolled)
        runCatching {
            File(appContext.filesDir, MISSIONS_FILENAME).writeText(DailyMissionEngine.toJsonString(rolled))
        }
        scope.launch {
            mutex.withLock {
                persistLocked(appContext, rolled)
                initialized.set(true)
            }
        }
        return true
    }

    private fun normalizeArtistKey(rawArtist: String?): String {
        val firstArtist = rawArtist?.split(",")?.firstOrNull()?.trim().orEmpty().lowercase()
        if (firstArtist.isEmpty() || firstArtist == "artis" || firstArtist == "unknown") return ""
        return firstArtist
    }
}
