/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.streak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyMissionTest {

    @Test
    fun catalog_allTenLevelsHaveDistinctMissionsAndPositiveXp() {
        val seenIds = mutableSetOf<String>()
        val levelSignatures = mutableSetOf<List<Pair<DailyMissionMetric, Int>>>()

        for (lvl in 1..10) {
            val missions = DailyMissionCatalog.missionsForLevel(lvl)
            assertEquals("Level $lvl must have 4 daily missions", 4, missions.size)
            missions.forEach { m ->
                assertEquals(lvl, m.level)
                assertTrue("Mission ${m.id} target must be positive", m.target > 0)
                assertTrue("Mission ${m.id} rewardXp must be positive", m.rewardXp > 0)
                assertTrue("Duplicate mission id: ${m.id}", seenIds.add(m.id))
            }
            assertTrue("All clear bonus must be positive for L$lvl", DailyMissionCatalog.allClearBonusForLevel(lvl) > 0)

            val signature = missions.map { it.metric to it.target }
            assertTrue("Level $lvl signature duplicates another level!", levelSignatures.add(signature))
        }
    }

    @Test
    fun evaluateRewards_grantsMissionXpOnceAndAwardsAllClearBonus() {
        val day = 20_500L
        var record = DailyMissionRecord(epochDay = day, activeLevel = 1)

        // Complete l1_like_1 (target = 1, +90 XP)
        record = record.copy(likedSongKeys = setOf("song_a"))
        val res1 = DailyMissionEngine.evaluateRewards(record, level = 1)
        assertEquals(90, res1.grantedXpTotal)
        assertEquals(listOf("l1_like_1"), res1.rewardEvents.map { it.missionId })

        // Re-evaluating with same or extra likes must NOT double-grant l1_like_1
        val res1Dup = DailyMissionEngine.evaluateRewards(
            res1.updatedRecord.copy(likedSongKeys = setOf("song_a", "song_b")),
            level = 1,
        )
        assertEquals(0, res1Dup.grantedXpTotal)
        assertTrue(res1Dup.rewardEvents.isEmpty())

        // Complete remaining 3 Level 1 missions: play 3 songs (+75), listen 5m (+75), open lyrics (+80)
        // Plus automatic All-Clear Level 1 bonus (+60) -> total 290 XP
        record = res1Dup.updatedRecord.copy(
            songsPlayedCount = 3,
            listeningSeconds = 300L,
            lyricsSongKeys = setOf("song_a"),
        )
        val res2 = DailyMissionEngine.evaluateRewards(record, level = 1)
        assertEquals(75 + 75 + 80 + 60, res2.grantedXpTotal)
        assertEquals(4, res2.rewardEvents.size)
        assertTrue(res2.rewardEvents.any { it.isAllClearBonus && it.xpGained == 60 })

        val ui = DailyMissionEngine.toUiState(res2.updatedRecord, levelOverride = 1)
        assertEquals(4, ui.completedCount)
        assertTrue(ui.allClearBonusClaimed)
        assertEquals(90 + 75 + 75 + 80 + 60, ui.xpEarnedTodayFromMissions)
    }

    @Test
    fun rolloverIfNeeded_resetsDailyCountersOnNewEpochDay() {
        val oldDayRecord = DailyMissionRecord(
            epochDay = 20_500L,
            activeLevel = 2,
            songsPlayedCount = 5,
            listeningSeconds = 600L,
            searchQueries = setOf("antidop"),
            visitedPlaylistKeys = setOf("p1"),
            claimedMissionIds = setOf("l2_play_5", "l2_listen_10m"),
            claimedAllClearLevels = setOf(2),
            xpEarnedTodayFromMissions = 180,
        )

        val sameDay = DailyMissionEngine.rolloverIfNeeded(oldDayRecord, currentEpochDay = 20_500L, currentLevel = 2)
        assertEquals(5, sameDay.songsPlayedCount)
        assertEquals(2, sameDay.claimedMissionIds.size)

        val nextDay = DailyMissionEngine.rolloverIfNeeded(oldDayRecord, currentEpochDay = 20_501L, currentLevel = 3)
        assertEquals(20_501L, nextDay.epochDay)
        assertEquals(3, nextDay.activeLevel)
        assertEquals(0, nextDay.songsPlayedCount)
        assertEquals(0L, nextDay.listeningSeconds)
        assertTrue(nextDay.claimedMissionIds.isEmpty())
        assertTrue(nextDay.claimedAllClearLevels.isEmpty())
        assertEquals(0, nextDay.xpEarnedTodayFromMissions)
    }

    @Test
    fun jsonRoundTrip_preservesAllCountersAndClaims() {
        val original = DailyMissionRecord(
            epochDay = 20_510L,
            activeLevel = 6,
            songsPlayedCount = 8,
            distinctSongKeys = setOf("s1", "s2"),
            distinctArtistKeys = setOf("the antidop"),
            listeningSeconds = 1230L,
            likedSongKeys = setOf("s1"),
            lyricsSongKeys = setOf("s2"),
            searchQueries = setOf("hey jude"),
            visitedPlaylistKeys = setOf("online_playlist/1"),
            addedToPlaylistKeys = setOf("pl1:s1"),
            visitedArtistKeys = setOf("ar1"),
            downloadedSongKeys = setOf("s2"),
            claimedMissionIds = setOf("l6_search_2"),
            claimedAllClearLevels = emptySet(),
            xpEarnedTodayFromMissions = 160,
        )
        val raw = DailyMissionEngine.toJsonString(original)
        val parsed = DailyMissionEngine.parseJson(raw)
        assertNotNull(parsed)
        assertEquals(original, parsed)
        assertFalse(parsed!!.claimedMissionIds.isEmpty())
    }
}
