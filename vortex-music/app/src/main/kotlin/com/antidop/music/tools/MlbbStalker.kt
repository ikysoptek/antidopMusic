/**
 * Antidop Musik Project (C) 2026
 *
 * Native Kotlin port of mlbb_stalk_scraper.mjs for Android:
 * - SDP binary codec (decodeSdp, encodeSdp, setSdp) & GAME_TEMPLATES
 * - TCP SocketLink (java.net.Socket + Zstandard via zstd-jni)
 * - Game auth & session (gameAuth, guestLogin, profile, stats, history)
 * - GMS Hero Map (basev4 + HMAC-SHA1)
 * - MobaPay & SmileOne top-up / nickname verification
 * - Play Store metadata & stat enrichment (rankOf, enrichStats)
 */
package com.antidop.music.tools

import android.util.Base64
import com.github.luben.zstd.Zstd
import com.github.luben.zstd.ZstdInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

class MlbbError(
    message: String,
    val code: String? = null,
    val status: Int? = null,
    val url: String? = null,
    val body: String? = null,
    cause: Throwable? = null,
) : Exception(message, cause)

object MlbbStalker {

    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.mobile.legends&hl=en&gl=id"
    const val GAME_PROTOCOL_AVAILABLE = true

    private const val GMS_BASE = "https://api.gms.moontontech.com"
    private const val GMS_APP_ID = 2669606
    private const val GMS_ACT_ID = 2669607
    private const val GMS_HERO_SOURCE = 2756564
    private const val GMS_HERO_OBJECT = 2667538
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val GAME_AUTH_HOST = "login.ml.youngjoygame.com"
    private const val GAME_AUTH_PORT = 30021
    private const val DEFAULT_TIMEOUT_MS = 12_000

    private const val GAME_OP_AUTH_SC = 0x70000201
    private const val GAME_OP_UPGRADE = 0x70000501
    private const val GAME_OP_UPGRADE_SC = 0x70000601
    private const val GAME_OP_CONNECT = 0x7000914e
    private const val GAME_OP_CONNECT_SC = 0x7000924e
    private const val GAME_OP_ROLE = 0x7000f54e
    private const val GAME_OP_ROLE_SC = 0x7000f64e
    private const val GAME_OP_PROFILE = 0x70009f4f
    private const val GAME_OP_PROFILE_SC = 0x7000a04f
    private const val GAME_OP_STATS = 0x7000d694
    private const val GAME_OP_STATS_SC = 0x7000d794
    private const val GAME_OP_HISTORY = 0x7000d895
    private const val GAME_OP_HISTORY_SC = 0x7000d995

    private object GameTemplates {
        const val loginInner =
            "cAABAQFFrwhwQFhhbmRfY2Q5ZTQ1OWVhNzA4YTk0OGQ1YzJmNWE2Y2E4ODM4Y2ZhODM0NTZhZWI3ZTg5OTIyMTQ2ZDU1YWQtZTVkMi00MDYyLTgwZmYtOTAwMTEwZmI0YzQ1QXtncHNfYWRpZD0xNDZkNTVhZC1lNWQyLTQwNjItODBmZi05MDAxMTBmYjRjNDUmYW5kcm9pZF9pZD1hODM0NTZhZWI3ZTg5OTIyJmRldmljZV91bmlxdWVfaWQ9Y2Q5ZTQ1OWVhNzA4YTk0OGQ1YzJmNWE2Y2E4ODM4Y2ZCDTIuMi4xNi4xMjMyLjFDB2FuZF91c2FEAmVuBQJJAlVTTREyMDE5LTIuMDEuMDA1Ni4wOE6IAWdwc19hZGlkPTE0NmQ1NWFkLWU1ZDItNDA2Mi04MGZmLTkwMDExMGZiNGM0NSZhbmRyb2lkX2lkPWE4MzQ1NmFlYjdlODk5MjImaWRmYT0maWRmdj0mb3NfdmVyc2lvbj0xMyZkZXZpY2VfbmFtZT0yMTA4MTExMVJHJmlzc2ltdWxhdG9yPTBvDwFABGlkZmFAJDE0NmQ1NWFkLWU1ZDItNDA2Mi04MGZmLTkwMDExMGZiNGM0NX8QEAFBPWJ1aWxkX2JyYW5kPVJlZG1pJmJ1aWxkX2RldmljZT1tZXJsaW54JmxvZ2luc3ZpcD0mY291bnRyaWVzPTSAfxNAB2FuZHJvaWRDJDE0NmQ1NWFkLWU1ZDItNDA2Mi04MGZmLTkwMDExMGZiNGM0NUQQYTgzNDU2YWViN2U4OTkyMkUkNjA1N2QxMmYtNTM4NC0xMmEyLTNmN2YtMWU1ZmQzMTA2YWQ1RiA3OTdjNTIzM2I5MTg4NTUwNmE4M2YwMzUwM2Y4YTE5OYBPFFhhbmRfY2Q5ZTQ1OWVhNzA4YTk0OGQ1YzJmNWE2Y2E4ODM4Y2ZhODM0NTZhZWI3ZTg5OTIyMTQ2ZDU1YWQtZTVkMi00MDYyLTgwZmYtOTAwMTEwZmI0YzQ1TxUgY2Q5ZTQ1OWVhNzA4YTk0OGQ1YzJmNWE2Y2E4ODM4Y2ZPFgxhb3NwX21lcmxpbnhPFwJlbg8YZQ8ZAU8afGNIQUJBVU1CTUVRQk1JQkJKUWkyVlVvNzVMMHY4bllFYnJTeTJudWhET0RvZ0RmcG9YZ2xRRG5xNGVMUUFmZ3d4UVJDS0dJMlkyUTBZbU5sT0daaU5UTm1ZV1psT0RjMU1HUmtORGRsWTJNNE9ESmlNbUV4Wm1NeE56ZUFPGyA3Yjc2ODllOWIzZDhmMDM5ZTUwMzQ1YjZkMGVhN2NiYQ8ctgEPHQVPJCQyZWE5YWVmMi0zZGRlLTRlNWMtYTY5MS0wOTM3ZDVhY2RmY2JPJQMxODIPJlpPKiBlZTliZjhhNDE2YWYzMjJhMTJkZDlmZjllNTAzNjc0NQ8sAoCA"
        const val checkUpgrade =
            "cADRoq6eAUFES1o5eU5mbCtlazZkNC9FemdtdExldU11eVNyUHJ0OW5XeSt5K1kwRkQzKzNrQis4VnVmUGwrbTlrcE9HSkYxN0FnPT1CDTIuMi4xNi4xMjMyLjEFgkhGB2FuZF91c2FKDjE1OC4xNDAuMTcwLjgxC9Oo/N8FDAFNAlVTDw9ZDxECTxICSURfExRAKTQ0X3Jlc291cmNlbWFuYWdlP3siZ3JvdXBfdGFnIjoiY29udHJvbCJ9QCk0MjJfY3BsdXNkb3dubG9hZD97Imdyb3VwX3RhZyI6ImNvbnRyb2wifUAhNzBfcHJvZF9tbGJicmVjX29ic2VydmVfMjAyNjAzMjU/QC03MF9wcm9kX21sYmJyZWNfYnV5X2ZpbHRlcl9zdHJhdGVneV8yMDI2MDMyNj9AMTcwX3Byb2RfbWxiYnJlY19taW5pYnV5X2ZpbHRlcl9zdHJhdGVneV8yMDI2MDMyNj9AFDYwX1NlYXNvbkhlcm9Qb29sXzI/QBNkaXNwYXRjaGVyXzg4Ml9vbGQ/QB44OF9lbnRlcl9iYXR0bGVfY29yeV8yP2NvbnRyb2xAGjg4Ml9haV9yZWNvbW1hbmRhdGlvbl9wcm8/QBc4OF9lbnRlcl9iYXR0bGVfY29yeV80P0ANMTZfbW9sYV9vbGQxP0AcMTZfcHNzX3ZlcnNpb24xX2hvdXlhbmd5YW5nP0ArMTZfYWlfcmVjb21tYW5kYXRpb25fb25seW0yX29sZHBsYXllcj90ZXN0MUASMTZfU2Vhc29uSGVyb1Bvb2w/QBwxNl9Mb3dSZXNPcmRlcl9uZXcwOTI4P3Rlc3QyQAwxNl9yZWRkb3RzMT9AFTE2X2VudGVyX2JhdHRsZV9jb3J5P0AVMTZfTG9naW5UaW1lT3B0aW1pemU/QBcxNl9Mb3dSZXNPcmRlcl9uZXcxMDIwP0AXMTZfTG93UmVzT3JkZXJfbmV3MTExMj9PFCBkZGUzN2ViNzQxNzg0YmEyYmVmYjY5NGY4YjE2NDhkNw8VtgEPFloPFwIPGAGAgA=="
        const val netConnect =
            "cADRoq6eAUFEQi80MnVFakcrMUI0YnFFRjhiQnovRzVKNnNTODE0YzNpR2wwSHdFRWxpTWZaOUc1Mno5ZGhqUTdLT0NUR3ZpaEFnPT0CgkhEDTIuMi4xNi4xMjM1LjEGAkcOMTU4LjE0MC4xNzAuODFICTIxMTgxMjMyMkkCSURKEGUwNzQ3NDZkN2E4MjU0NTVLDTIuMi4yMy4xMjM1LjFNB2FuZF91c2FOF1hpYW9taSAyMTA4MTExMVJHLUFSTTY0Tw9YYW5kX2NkOWU0NTllYTcwOGE5NDhkNWMyZjVhNmNhODgzOGNmYTgzNDU2YWViN2U4OTkyMjE0NmQ1NWFkLWU1ZDItNDA2Mi04MGZmLTkwMDExMGZiNGM0NU8RDTIuMi4xNi4xMjMyLjFPEgBPExBhODM0NTZhZWI3ZTg5OTIyfxRAB2FuZHJvaWRBAEIAQyQxNDZkNTVhZC1lNWQyLTQwNjItODBmZi05MDAxMTBmYjRjNDVEEGE4MzQ1NmFlYjdlODk5MjJFJDYwNTdkMTJmLTUzODQtMTJhMi0zZjdmLTFlNWZkMzEwNmFkNUYgNzk3YzUyMzNiOTE4ODU1MDZhODNmMDM1MDNmOGExOTlHAEgAgA8XtwFPGABPGSQyZWE5YWVmMi0zZGRlLTRlNWMtYTY5MS0wOTM3ZDVhY2RmY2JPGgMxODOAgA=="
        const val roleInit =
            "cABlQQdhbmRfdXNhAgJDF1hpYW9taSAyMTA4MTExMVJHLUFSTTY0RAJlbgWAiXoGnR1HAklESFhhbmRfY2Q5ZTQ1OWVhNzA4YTk0OGQ1YzJmNWE2Y2E4ODM4Y2ZhODM0NTZhZWI3ZTg5OTIyMTQ2ZDU1YWQtZTVkMi00MDYyLTgwZmYtOTAwMTEwZmI0YzQ1SQgxODcyLDg2NEoQYTgzNDU2YWViN2U4OTkyMksATABNJDE0NmQ1NWFkLWU1ZDItNDA2Mi04MGZmLTkwMDExMGZiNGM0NU8PIEFuZHJvaWQgT1MgMTM7VFEzQS4yNTAxMDYuMDAzLlMzTxARMjAxOS0yLjAxLjAwNTYuMDhPERRQVC4gRWthIE1hcyBSZXB1Ymxpa08SAE8TAA8UBA8VAg8WAU8XAE8YBDIwMTl/GUARWGlhb21pIDIxMDgxMTExUkdBEkhhcmR3YXJlCTogTVQ2NzY5WkIITWFsaS1HNTIDnR0EAYBPGlpwNWFRWTdGYzY2VngzNmxEZTlJaG1HTmxsMDdKcmpRWSszRzc0d3lwYkQvQmYzN2RiN2J5ZkR4TGI2Rzl4SW80M0VCeHliRjVRK051Z1pjbUx4SzVkcWJpNTdPGw0yLjIuMTYuMTIzNS4xTxwNMi4yLjIzLjEyMzUuMU8dEGE4MzQ1NmFlYjdlODk5MjJPHiBjZDllNDU5ZWE3MDhhOTQ4ZDVjMmY1YTZjYTg4MzhjZk8fIDc5N2M1MjMzYjkxODg1NTA2YTgzZjAzNTAzZjhhMTk5DyABfyFAB2FuZHJvaWRBAEIAQyQxNDZkNTVhZC1lNWQyLTQwNjItODBmZi05MDAxMTBmYjRjNDVEEGE4MzQ1NmFlYjdlODk5MjJFJDYwNTdkMTJmLTUzODQtMTJhMi0zZjdmLTFlNWZkMzEwNmFkNUYgNzk3YzUyMzNiOTE4ODU1MDZhODNmMDM1MDNmOGExOTlHAEgAgE8iEmNvbS5tb2JpbGUubGVnZW5kc38kgA8lAU8mIDEyNWZjMDZiOGU1YmJhZDE2YzA3ZWQ0NzAzMTczNDVkDyfKstDXBg8otwFPKgBPKyQyZWE5YWVmMi0zZGRlLTRlNWMtYTY5MS0wOTM3ZDVhY2RmY2JPLAMxODNfMQJAE1N5c3RlbV9TdXJwcmlzZUNhcmRAGFN5c3RlbV9NYWluSW50ZXJmYWNlMjAyNA8yAg8z0QVPNCBhYTZhN2UwNzA5MmM3Y2VjMmUwOTcxMjljMjQwNTliY082AA86Ak87AE88AE8+AA8/AYCA"
        const val battleData = "cADRoq6eAQGCSEwAgIA="
        const val history = "cACCSAHRoq6eAYCA"
    }

    private val pvpModeNames = mapOf(
        1 to "classic",
        2 to "ranked",
        4 to "brawl",
        9 to "custom",
        12 to "arcade",
        17 to "vs_ai",
        21 to "survival",
        39 to "chess",
        47 to "magic_chess",
        88 to "mcl",
        89 to "tournament",
        164 to "rising",
    )

    private val collectionQualityNames = mapOf(
        1 to "common",
        2 to "exceptional",
        3 to "deluxe",
        4 to "exquisite",
        5 to "grand",
        6 to "legend",
    )

    private data class RankGroup(val name: String, val start: Int, val end: Int, val divisions: Int)

    private val rankGroups = listOf(
        RankGroup("Warrior", 1, 10, 3),
        RankGroup("Elite", 11, 25, 3),
        RankGroup("Master", 26, 45, 4),
        RankGroup("Grandmaster", 46, 75, 5),
        RankGroup("Epic", 76, 105, 5),
        RankGroup("Legend", 106, 135, 5),
        RankGroup("Mythic", 136, 160, 0),
        RankGroup("Mythical Honor", 161, 185, 0),
        RankGroup("Mythical Glory", 186, 235, 0),
        RankGroup("Glorious Mythic", 236, 9999, 0),
    )

    private val divisionLabels = mapOf(
        3 to listOf("III", "II", "I"),
        4 to listOf("IV", "III", "II", "I"),
        5 to listOf("V", "IV", "III", "II", "I"),
    )

    // -----------------------------------------------------------------------------------------
    // Public Data Models
    // -----------------------------------------------------------------------------------------

    data class TargetId(val roleId: Long, val zoneId: Int)

    data class RankInfo(
        val level: Int,
        val name: String,
        val division: String?,
        val fullName: String,
    )

    data class HeroMeta(
        val heroId: Int,
        val name: String,
        val roles: List<String>,
        val lanes: List<String>,
        val icon: String?,
    )

    data class FirstTopupBonus(
        val title: String,
        val sku: String,
        val available: Boolean,
    )

    data class ProviderStatus(
        val ok: Boolean,
        val code: Int? = null,
        val info: String? = null,
    )

    data class TopupStatus(
        val verified: Boolean,
        val nickname: String?,
        val smileZone: String?,
        val smilePriceMultiplier: String?,
        val firstTopup2x: List<FirstTopupBonus>,
        val mobapay: ProviderStatus,
        val smileone: ProviderStatus,
    )

    data class PlayStoreInfo(
        val appId: String,
        val url: String,
        val title: String?,
        val developer: String?,
        val version: String?,
        val updated: String?,
        val installs: String?,
        val score: Double?,
        val scoreText: String?,
        val ratingsCount: Long?,
        val icon: String?,
    )

    data class NameDisplay(val title: String?, val tag: String?)

    data class MclInfo(val weekly: Any?, val season: Any?)

    data class CollectionInfo(
        val level: Int,
        val points: Int,
        val nextLevelPoints: Int,
        val qualities: Map<String, Int>,
        val maxedQualities: Int,
        val season: Int,
    )

    data class AffinityEntry(
        val roleId: String,
        val zoneId: Int,
        val name: String?,
        val level: Int,
        val relation: String,
        val value: Int,
    )

    data class VisitorEntry(
        val roleId: String,
        val zoneId: Int,
        val facePath: String?,
        val level: Int,
        val faceId: Int,
    )

    data class PlayerProfile(
        val roleId: Long,
        val zoneId: Int,
        val name: String?,
        val level: Int,
        val faceId: Int,
        val nationality: Int,
        val rankLevel: Int,
        val rank: RankInfo?,
        val rankPoints: Int,
        val highestRankPoints: Int,
        val lastLogin: Long,
        val lastLoginAt: String?,
        val facePath: String?,
        val signature: String?,
        val creditScore: Int,
        val gender: Int,
        val status: Int,
        val certified: Boolean,
        val nameDisplay: NameDisplay,
        val achievementScore: Int,
        val totalMatches: Int,
        val battleLikes: Int,
        val following: Int,
        val followers: Int,
        val likes: Int,
        val watcherNum: Int,
        val heroCount: Int,
        val skinCount: Int,
        val pvpRank: Int,
        val clientVersion: String?,
        val teamId: String,
        val title: Any?,
        val mcl: MclInfo,
        val location: List<String>,
        val countryCode: String?,
        val skins: List<Int>,
        val collection: CollectionInfo?,
        val emblem: Any?,
        val visitors: List<VisitorEntry>,
        val affinity: List<AffinityEntry>,
        val tags: Map<Int, Any?> = emptyMap(),
        val raw: List<SdpNode> = emptyList(),
    )

    data class HeroStat(
        val heroId: Int,
        val matches: Int,
        val wins: Int,
        val skinId: Int,
        val skinSource: Int,
        val heroName: String = "Hero #$heroId",
        val roles: List<String> = emptyList(),
        val icon: String? = null,
        val winRate: Double = calcWinRate(wins, matches),
    )

    data class MatchDetail(
        val camp: Int,
        val position: Int,
        val heroId: Int,
        val equipment: List<Int>,
        val kills: Int,
        val deaths: Int,
        val assists: Int,
        val money: Int,
        val maxKillNoDeath: Int,
        val monsters: Int,
        val heroDamage: Int,
        val towerDamage: Int,
        val heroName: String = "Hero #$heroId",
        val heroIcon: String? = null,
    )

    data class BattleRecord(
        val battleId: String,
        val duration: Int,
        val time: Long,
        val winCamp: Int,
        val pvpType: Int,
        val valid: Boolean,
        val detail: MatchDetail?,
        val playedAt: String? = isoFromSeconds(time),
        val won: Boolean? = detail?.let { it.camp == winCamp },
    )

    data class KillCounts(
        val doubleKills: Int,
        val tripleKills: Int,
        val quadraKills: Int,
        val pentaKills: Int,
        val overFive: Int,
    )

    data class AvgMetrics(
        val kda: Double,
        val join: Double,
        val money: Int,
        val damage: Int,
        val taken: Int,
        val tower: Int,
    )

    data class ModeStats(
        val typeId: Int,
        val matches: Int,
        val wins: Int,
        val mvp: Int,
        val avg: AvgMetrics,
        val heroes: List<HeroStat>,
        val winRate: Double = calcWinRate(wins, matches),
    )

    data class GameStats(
        val roleId: Long,
        val zoneId: Int,
        val name: String?,
        val totalMatches: Int,
        val wins: Int,
        val losses: Int,
        val winRate: Double,
        val weekMatches: Int,
        val weekScore: Int,
        val reputation: Int,
        val mvp: Int,
        val loseMvp: Int,
        val kills: KillCounts,
        val avg: AvgMetrics,
        val seasonMaxRankId: Int,
        val displayAchieveId: Int,
        val beSupport: Int,
        val profile: PlayerProfile,
        val heroes: List<HeroStat>,
        val topHeroes: List<HeroStat> = emptyList(),
        val matches: List<BattleRecord>,
        val byType: Map<String, ModeStats>,
        val byMode: Map<String, ModeStats> = emptyMap(),
        val raw: List<SdpNode> = emptyList(),
    )

    data class GameAuth(
        val account: Long,
        val sessionKey: String,
        val ip: String?,
        val zoneId: Int?,
        val serverVersion: String?,
        val host: String,
        val port: Int,
    )

    data class GameOptions(
        val authHost: String = GAME_AUTH_HOST,
        val authPort: Int = GAME_AUTH_PORT,
        val zoneId: Int? = null,
        val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
        val roleDelayMs: Long = 350L,
    )

    data class FullStatsResult(
        val profile: PlayerProfile,
        val stats: GameStats,
        val history: List<String>,
    )

    data class StalkResult(
        val roleId: Long,
        val zoneId: Int,
        val profile: PlayerProfile?,
        val stats: GameStats?,
        val history: List<String>?,
        val topup: TopupStatus?,
        val errors: Map<String, String>,
    )

    // -----------------------------------------------------------------------------------------
    // Target Parsing & Rank Calculation
    // -----------------------------------------------------------------------------------------

    private fun parsePositiveLong(value: String, label: String): Long {
        val number = value.trim().toLongOrNull()
        if (number == null || number <= 0L) throw MlbbError("$label harus berupa angka bulat positif")
        return number
    }

    private fun parsePositiveInt(value: String, label: String): Int {
        val number = value.trim().toIntOrNull()
        if (number == null || number <= 0) throw MlbbError("$label harus berupa angka bulat positif")
        return number
    }

    fun parseTarget(roleIdInput: String, zoneIdInput: String? = null): TargetId {
        val roleText = roleIdInput.trim()
        val zoneText = zoneIdInput?.trim().orEmpty()
        if (zoneText.isNotEmpty()) {
            return TargetId(
                roleId = parsePositiveLong(roleText, "roleId"),
                zoneId = parsePositiveInt(zoneText, "zoneId"),
            )
        }
        val match = Regex("""^(\d{3,})\s*(?:[\(\[]\s*(\d{2,})\s*[\)\]]|[,/|:\-\s]\s*(\d{2,}))$""").find(roleText)
            ?: throw MlbbError("Masukkan roleId dan zoneId, atau format seperti \"12345678 (1234)\"")
        val rId = match.groupValues[1]
        val zId = match.groupValues[2].ifEmpty { match.groupValues[3] }
        return TargetId(
            roleId = parsePositiveLong(rId, "roleId"),
            zoneId = parsePositiveInt(zId, "zoneId"),
        )
    }

    fun rankOf(value: Int): RankInfo? {
        if (value <= 0) return null
        val group = rankGroups.firstOrNull { value in it.start..it.end }
            ?: return RankInfo(value, "Unranked", null, "Unranked")
        if (group.divisions == 0) {
            return RankInfo(value, group.name, null, group.name)
        }
        val span = (group.end - group.start + 1).toDouble() / group.divisions.toDouble()
        val index = min(group.divisions - 1, floor((value - group.start).toDouble() / span).toInt())
        val division = divisionLabels[group.divisions]?.getOrNull(index)
        val fullName = if (division != null) "${group.name} $division" else group.name
        return RankInfo(value, group.name, division, fullName)
    }

    private fun calcWinRate(wins: Int, matches: Int): Double {
        if (matches <= 0) return 0.0
        val pct = (wins.toDouble() / matches.toDouble()) * 100.0
        return (pct * 100.0).roundToLong() / 100.0
    }

    private fun isoFromSeconds(seconds: Long): String? {
        if (seconds <= 0L) return null
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(seconds * 1000L))
    }

    // -----------------------------------------------------------------------------------------
    // Hero Map (GMS basev4 + HMAC-SHA1)
    // -----------------------------------------------------------------------------------------

    private val heroCacheLock = Any()
    @Volatile
    private var heroMapCache: Map<Int, HeroMeta>? = null
    @Volatile
    private var heroMapLang: String? = null

    suspend fun fetchHeroMap(lang: String = "id", force: Boolean = false, timeoutMs: Int = DEFAULT_TIMEOUT_MS): Map<Int, HeroMeta> {
        synchronized(heroCacheLock) {
            val cached = heroMapCache
            if (!force && cached != null && heroMapLang == lang) return cached
        }

        val commonHeaders = mapOf(
            "User-Agent" to DEFAULT_UA,
            "X-AppId" to GMS_APP_ID.toString(),
            "X-ActId" to GMS_ACT_ID.toString(),
            "X-Lang" to Net.enc(lang),
            "Origin" to "https://www.mobilelegends.com",
            "Referer" to "https://www.mobilelegends.com/",
        )

        val baseRes = Net.get("$GMS_BASE/api/act/basev4", commonHeaders, timeoutMs)
        if (!baseRes.ok) throw MlbbError("GMS basev4 HTTP ${baseRes.code}", status = baseRes.code)
        val baseJson = runCatching { JSONObject(baseRes.text) }.getOrNull()
            ?: throw MlbbError("GMS basev4 invalid JSON")
        val enigma = baseJson.optJSONObject("data")?.optJSONObject("server")?.optString("enigma").orEmpty()
        if (enigma.isBlank()) throw MlbbError("GMS basev4 missing enigma key")

        val pathname = "/api/gms/source/$GMS_APP_ID/$GMS_HERO_SOURCE"
        val body = JSONObject().apply {
            put("pageSize", 200)
            put("pageIndex", 1)
            put("filters", JSONArray())
            put(
                "sorts",
                JSONArray().put(
                    JSONObject().apply {
                        put(
                            "data",
                            JSONObject().apply {
                                put("field", "hero_id")
                                put("order", "asc")
                            },
                        )
                        put("type", "sequence")
                    },
                ),
            )
            put(
                "fields",
                JSONArray(
                    listOf(
                        "hero_id",
                        "hero.data.name",
                        "hero.data.smallmap",
                        "hero.data.head",
                        "hero.data.sortlabel",
                        "hero.data.roadsortlabel",
                    ),
                ),
            )
            put("object", JSONArray().put(GMS_HERO_OBJECT))
        }.toString()

        val signPayload = listOf("POST", pathname, "", body).joinToString("\n")
        val mac = Mac.getInstance("HmacSHA1").apply {
            init(SecretKeySpec(enigma.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        }
        val signature = Base64.encodeToString(mac.doFinal(signPayload.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)

        val heroHeaders = commonHeaders + mapOf(
            "Content-Type" to "application/json;charset=UTF-8",
            "Accept" to "application/json, text/plain, */*",
            "Authorization" to signature,
        )

        val res = Net.request(
            url = "$GMS_BASE$pathname",
            method = "POST",
            headers = heroHeaders,
            body = body.toByteArray(Charsets.UTF_8),
            timeoutMs = timeoutMs,
        )
        if (!res.ok) throw MlbbError("GMS hero list HTTP ${res.code}", status = res.code)
        val json = runCatching { JSONObject(res.text) }.getOrNull()
            ?: throw MlbbError("GMS hero list invalid JSON")

        val records = json.optJSONObject("data")?.optJSONArray("records") ?: JSONArray()
        val map = LinkedHashMap<Int, HeroMeta>(records.length())
        for (i in 0 until records.length()) {
            val rec = records.optJSONObject(i) ?: continue
            val d = rec.optJSONObject("data") ?: continue
            val h = d.optJSONObject("hero")?.optJSONObject("data") ?: JSONObject()
            val heroId = d.optInt("hero_id", 0)
            if (heroId > 0) {
                val roles = jsonStringList(h.optJSONArray("sortlabel"))
                val lanes = jsonStringList(h.optJSONArray("roadsortlabel"))
                val icon = h.optString("smallmap").ifBlank { h.optString("head") }.ifBlank { null }
                val name = h.optString("name").ifBlank { "Hero #$heroId" }
                map[heroId] = HeroMeta(heroId, name, roles, lanes, icon)
            }
        }

        synchronized(heroCacheLock) {
            heroMapCache = map
            heroMapLang = lang
        }
        return map
    }

    private fun jsonStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty() && s != "null") out.add(s)
        }
        return out
    }

    // -----------------------------------------------------------------------------------------
    // Top-Up & Nickname Verification (MobaPay + SmileOne)
    // -----------------------------------------------------------------------------------------

    suspend fun fetchTopupStatus(
        roleId: Long,
        zoneId: Int,
        country: String = "ID",
        lang: String = "id",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    ): TopupStatus = coroutineScope {
        val uid = roleId.toString()
        val zid = zoneId.toString()

        val mobapayUrl =
            "https://api.mobapay.com/api/app_shop?app_id=100000" +
                "&game_user_key=${Net.enc(uid)}" +
                "&game_server_key=${Net.enc(zid)}" +
                "&country=${Net.enc(country)}" +
                "&language=${Net.enc(if (lang == "en") "en" else "id")}" +
                "&network=&net=&coupon_id=&shop_id="

        val smileBody = listOf(
            "user_id" to uid,
            "zone_id" to zid,
            "pid" to "25",
            "checkrole" to "1",
            "pay_methond" to "",
        ).joinToString("&") { (k, v) -> "${Net.enc(k)}=${Net.enc(v)}" }

        val mpDeferred = async(Dispatchers.IO) {
            runCatching {
                val r = Net.get(
                    mobapayUrl,
                    mapOf(
                        "User-Agent" to DEFAULT_UA,
                        "Accept" to "application/json",
                        "Origin" to "https://www.mobapay.com",
                        "Referer" to "https://www.mobapay.com/",
                    ),
                    timeoutMs,
                )
                JSONObject(r.text.trim())
            }.getOrNull()
        }

        val smDeferred = async(Dispatchers.IO) {
            runCatching {
                val r = Net.request(
                    url = "https://www.smile.one/merchant/mobilelegends/checkrole",
                    method = "POST",
                    headers = mapOf(
                        "User-Agent" to DEFAULT_UA,
                        "Content-Type" to "application/x-www-form-urlencoded; charset=UTF-8",
                        "X-Requested-With" to "XMLHttpRequest",
                        "Origin" to "https://www.smile.one",
                        "Referer" to "https://www.smile.one/merchant/mobilelegends",
                    ),
                    body = smileBody.toByteArray(Charsets.UTF_8),
                    timeoutMs = timeoutMs,
                )
                JSONObject(r.text.trim())
            }.getOrNull()
        }

        val mp = mpDeferred.await()
        val sm = smDeferred.await()

        val mpUser = mp?.optJSONObject("data")?.optJSONObject("user_info")
        val mpUserCode = if (mpUser != null && mpUser.has("code") && !mpUser.isNull("code")) mpUser.optInt("code", -1) else null
        val mpUserName = mpUser?.optString("user_name")?.trim().orEmpty()
        val mpFound = mpUserCode == 0 && mpUserName.isNotEmpty()

        val smCode = if (sm != null && sm.has("code") && !sm.isNull("code")) sm.optInt("code", -1) else null
        val smUserName = sm?.optString("username")?.trim().orEmpty()
        val smFound = smCode == 200 && smUserName.isNotEmpty()

        val nickname = when {
            mpFound -> mpUserName
            smFound -> smUserName
            else -> null
        }
        val verified = nickname != null

        val firstTopup2x = mutableListOf<FirstTopupBonus>()
        if (verified && mp != null) {
            val shelves = mp.optJSONObject("data")?.optJSONObject("shop_info")?.optJSONArray("shelf_location")
            val bonusRegex = Regex("""\d+\+\d+""")
            var matchedGoods: JSONArray? = null
            if (shelves != null) {
                for (i in 0 until shelves.length()) {
                    val shelf = shelves.optJSONObject(i) ?: continue
                    val goods = shelf.optJSONArray("goods") ?: continue
                    var has2x = false
                    for (j in 0 until goods.length()) {
                        val title = goods.optJSONObject(j)?.optString("title").orEmpty()
                        if (bonusRegex.containsMatchIn(title)) {
                            has2x = true
                            break
                        }
                    }
                    if (has2x) {
                        matchedGoods = goods
                        break
                    }
                }
            }
            if (matchedGoods != null) {
                for (i in 0 until matchedGoods.length()) {
                    val g = matchedGoods.optJSONObject(i) ?: continue
                    val reached = g.optJSONObject("goods_limit")?.optBoolean("reached_limit", false) == true
                    firstTopup2x += FirstTopupBonus(
                        title = g.optString("title").trim(),
                        sku = g.optString("sku").trim(),
                        available = !reached,
                    )
                }
            }
        }

        val mpStatusCode = mpUserCode ?: mp?.let { if (it.has("code") && !it.isNull("code")) it.optInt("code", -1) else null }
        val smInfo = sm?.optString("info")?.takeIf { it.isNotBlank() && it != "null" }

        TopupStatus(
            verified = verified,
            nickname = nickname,
            smileZone = if (smFound && sm != null && !sm.isNull("zone")) sm.opt("zone")?.toString() else null,
            smilePriceMultiplier = if (smFound && sm != null && !sm.isNull("change_price")) sm.opt("change_price")?.toString() else null,
            firstTopup2x = firstTopup2x,
            mobapay = ProviderStatus(ok = mpFound, code = mpStatusCode),
            smileone = ProviderStatus(ok = smFound, code = smCode, info = smInfo),
        )
    }

    // -----------------------------------------------------------------------------------------
    // Play Store Info Scraper
    // -----------------------------------------------------------------------------------------

    suspend fun fetchPlayStoreInfo(
        appId: String = "com.mobile.legends",
        hl: String = "en",
        gl: String = "id",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    ): PlayStoreInfo {
        val url = "https://play.google.com/store/apps/details?id=${Net.enc(appId)}&hl=${Net.enc(hl)}&gl=${Net.enc(gl)}"
        val res = Net.get(
            url,
            mapOf(
                "User-Agent" to DEFAULT_UA,
                "Accept-Language" to "en-US,en;q=0.9",
            ),
            timeoutMs,
        )
        if (!res.ok) throw MlbbError("Play Store HTTP ${res.code}", status = res.code, url = url)
        val html = res.text

        val callbacks = HashMap<String, JSONArray>()
        val re = Regex("""AF_initDataCallback\(\{key:\s*'([^']+)'[\s\S]*?data:(\[[\s\S]*?\])\s*,\s*sideChannel:""")
        for (m in re.findAll(html)) {
            runCatching {
                callbacks[m.groupValues[1]] = JSONArray(m.groupValues[2])
            }
        }

        fun meta(prop: String): String? {
            val r = Regex("""<meta[^>]+(?:property|name)=["']${Regex.escape(prop)}["'][^>]+content=["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            return r.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
        }

        fun arrAt(arr: JSONArray?, vararg idx: Int): Any? {
            var cur: Any? = arr
            for (i in idx) {
                cur = (cur as? JSONArray)?.opt(i) ?: return null
            }
            return if (cur == JSONObject.NULL) null else cur
        }

        val ds5 = arrAt(callbacks["ds:5"], 1, 2) as? JSONArray
        return PlayStoreInfo(
            appId = appId,
            url = url,
            title = (arrAt(ds5, 0, 0) as? String) ?: meta("og:title"),
            developer = arrAt(ds5, 68, 0) as? String,
            version = arrAt(ds5, 140, 0, 0, 0) as? String,
            updated = arrAt(ds5, 145, 0, 0) as? String,
            installs = arrAt(ds5, 13, 0) as? String,
            score = (arrAt(ds5, 51, 0, 1) as? Number)?.toDouble(),
            scoreText = arrAt(ds5, 51, 0, 0) as? String,
            ratingsCount = (arrAt(ds5, 51, 2, 1) as? Number)?.toLong(),
            icon = (arrAt(ds5, 95, 0, 3, 2) as? String) ?: meta("og:image"),
        )
    }

    // -----------------------------------------------------------------------------------------
    // Stats Enrichment
    // -----------------------------------------------------------------------------------------

    fun enrichStats(stats: GameStats, heroMap: Map<Int, HeroMeta>?): GameStats {
        fun resolveHero(id: Int): HeroMeta? = heroMap?.get(id)

        val enrichedHeroes = stats.heroes.map { h ->
            val meta = resolveHero(h.heroId)
            h.copy(
                heroName = meta?.name ?: "Hero #${h.heroId}",
                roles = meta?.roles ?: emptyList(),
                icon = meta?.icon,
                winRate = calcWinRate(h.wins, h.matches),
            )
        }

        val topHeroes = enrichedHeroes
            .sortedWith(compareByDescending<HeroStat> { it.matches }.thenByDescending { it.wins })
            .take(10)

        val enrichedMatches = stats.matches.map { m ->
            val meta = m.detail?.let { resolveHero(it.heroId) }
            val won = m.detail?.let { it.camp == m.winCamp }
            m.copy(
                playedAt = isoFromSeconds(m.time),
                won = won,
                detail = m.detail?.copy(
                    heroName = meta?.name ?: "Hero #${m.detail.heroId}",
                    heroIcon = meta?.icon,
                ),
            )
        }

        val namedModes = LinkedHashMap<String, ModeStats>()
        for ((k, v) in stats.byType) {
            val typeId = k.toIntOrNull() ?: v.typeId
            val modeName = pvpModeNames[typeId] ?: "mode_$k"
            val enrichedModeHeroes = v.heroes.map { h ->
                val meta = resolveHero(h.heroId)
                h.copy(
                    heroName = meta?.name ?: "Hero #${h.heroId}",
                    roles = meta?.roles ?: emptyList(),
                    icon = meta?.icon,
                    winRate = calcWinRate(h.wins, h.matches),
                )
            }
            namedModes[modeName] = v.copy(
                typeId = typeId,
                heroes = enrichedModeHeroes,
                winRate = calcWinRate(v.wins, v.matches),
            )
        }

        return stats.copy(
            heroes = enrichedHeroes,
            topHeroes = topHeroes,
            matches = enrichedMatches,
            byMode = namedModes,
        )
    }

    // -----------------------------------------------------------------------------------------
    // SDP Binary Codec
    // -----------------------------------------------------------------------------------------

    const val SDP_INT = 0
    const val SDP_NEG = 1
    const val SDP_FLOAT = 2
    const val SDP_DOUBLE = 3
    const val SDP_STRING = 4
    const val SDP_LIST = 5
    const val SDP_MAP = 6
    const val SDP_STRUCT = 7
    const val SDP_END = 8

    class SdpNode(
        val tag: Int,
        var type: Int,
        var intVal: BigInteger? = null,
        var floatVal: Double? = null,
        var raw: ByteArray? = null,
        var items: MutableList<SdpNode>? = null,
        var entries: MutableList<Pair<SdpNode, SdpNode>>? = null,
        var fields: MutableList<SdpNode>? = null,
    )

    private data class VarResult(val value: BigInteger, val next: Int)
    private data class SdpHead(val type: Int, val tag: Int, val next: Int)

    private fun readVar(buffer: ByteArray, position: Int): VarResult {
        var value = BigInteger.ZERO
        var shift = 0
        var index = position
        while (true) {
            if (index >= buffer.size) throw MlbbError("truncated varint")
            val b = buffer[index++].toInt() and 0xFF
            value = value.or(BigInteger.valueOf((b and 0x7F).toLong()).shiftLeft(shift))
            if ((b and 0x80) == 0) break
            shift += 7
            if (shift > 70) throw MlbbError("varint too long")
        }
        return VarResult(value, index)
    }

    private fun writeVar(value: BigInteger): ByteArray {
        var rest = if (value < BigInteger.ZERO) value.abs() else value
        val out = ByteArrayOutputStream(10)
        do {
            var b = rest.and(BigInteger.valueOf(0x7FL)).toInt()
            rest = rest.shiftRight(7)
            if (rest != BigInteger.ZERO) b = b or 0x80
            out.write(b)
        } while (rest != BigInteger.ZERO)
        return out.toByteArray()
    }

    private fun writeVar(value: Int): ByteArray = writeVar(BigInteger.valueOf(max(0, value).toLong()))

    private fun readSdpHead(buffer: ByteArray, position: Int): SdpHead {
        if (position >= buffer.size) throw MlbbError("truncated SDP head")
        var idx = position
        val b = buffer[idx++].toInt() and 0xFF
        val type = b ushr 4
        var tag = b and 0x0F
        if (tag == 15) {
            val extended = readVar(buffer, idx)
            tag = extended.value.toInt()
            idx = extended.next
        }
        return SdpHead(type, tag, idx)
    }

    private fun writeSdpHead(tag: Int, type: Int): ByteArray {
        if (tag < 15) return byteArrayOf(((type shl 4) or tag).toByte())
        val out = ByteArrayOutputStream()
        out.write((type shl 4) or 15)
        out.write(writeVar(tag))
        return out.toByteArray()
    }

    private fun decodeSdpNode(buffer: ByteArray, position: Int): Pair<SdpNode, Int> {
        val head = readSdpHead(buffer, position)
        val index = head.next
        return when (head.type) {
            SDP_INT -> {
                val v = readVar(buffer, index)
                SdpNode(head.tag, SDP_INT, intVal = v.value) to v.next
            }
            SDP_NEG -> {
                val v = readVar(buffer, index)
                SdpNode(head.tag, SDP_NEG, intVal = v.value.negate()) to v.next
            }
            SDP_FLOAT -> {
                if (index + 4 > buffer.size) throw MlbbError("truncated SDP float")
                val f = ByteBuffer.wrap(buffer, index, 4).order(ByteOrder.LITTLE_ENDIAN).float.toDouble()
                SdpNode(head.tag, SDP_FLOAT, floatVal = f) to (index + 4)
            }
            SDP_DOUBLE -> {
                if (index + 8 > buffer.size) throw MlbbError("truncated SDP double")
                val d = ByteBuffer.wrap(buffer, index, 8).order(ByteOrder.LITTLE_ENDIAN).double
                SdpNode(head.tag, SDP_DOUBLE, floatVal = d) to (index + 8)
            }
            SDP_STRING -> {
                val len = readVar(buffer, index)
                val size = len.value.toInt()
                if (size < 0 || len.next + size > buffer.size) throw MlbbError("truncated SDP string")
                val raw = buffer.copyOfRange(len.next, len.next + size)
                SdpNode(head.tag, SDP_STRING, raw = raw) to (len.next + size)
            }
            SDP_LIST -> {
                val count = readVar(buffer, index)
                val n = count.value.toInt()
                val items = ArrayList<SdpNode>(max(0, min(n, 1024)))
                var cursor = count.next
                repeat(n) {
                    val (node, next) = decodeSdpNode(buffer, cursor)
                    items.add(node)
                    cursor = next
                }
                SdpNode(head.tag, SDP_LIST, items = items) to cursor
            }
            SDP_MAP -> {
                val count = readVar(buffer, index)
                val n = count.value.toInt()
                val entries = ArrayList<Pair<SdpNode, SdpNode>>(max(0, min(n, 1024)))
                var cursor = count.next
                repeat(n) {
                    val (k, kNext) = decodeSdpNode(buffer, cursor)
                    val (v, vNext) = decodeSdpNode(buffer, kNext)
                    entries.add(k to v)
                    cursor = vNext
                }
                SdpNode(head.tag, SDP_MAP, entries = entries) to cursor
            }
            SDP_STRUCT -> {
                val fields = ArrayList<SdpNode>()
                var cursor = index
                while (true) {
                    if (cursor >= buffer.size) throw MlbbError("unclosed struct")
                    if (((buffer[cursor].toInt() and 0xFF) ushr 4) == SDP_END) {
                        val closing = readSdpHead(buffer, cursor)
                        cursor = closing.next
                        break
                    }
                    val (node, next) = decodeSdpNode(buffer, cursor)
                    fields.add(node)
                    cursor = next
                }
                SdpNode(head.tag, SDP_STRUCT, fields = fields) to cursor
            }
            SDP_END -> SdpNode(head.tag, SDP_END) to index
            else -> throw MlbbError("unknown SDP type ${head.type}")
        }
    }

    fun decodeSdp(buffer: ByteArray): MutableList<SdpNode> {
        val nodes = ArrayList<SdpNode>()
        var cursor = 0
        while (cursor < buffer.size) {
            val (node, next) = decodeSdpNode(buffer, cursor)
            nodes.add(node)
            cursor = next
        }
        return nodes
    }

    private fun encodeSdpNodeTo(node: SdpNode, out: ByteArrayOutputStream) {
        out.write(writeSdpHead(node.tag, node.type))
        when (node.type) {
            SDP_INT, SDP_NEG -> {
                val mag = (node.intVal ?: BigInteger.ZERO).abs()
                out.write(writeVar(mag))
            }
            SDP_FLOAT -> {
                val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                buf.putFloat((node.floatVal ?: 0.0).toFloat())
                out.write(buf.array())
            }
            SDP_DOUBLE -> {
                val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
                buf.putDouble(node.floatVal ?: 0.0)
                out.write(buf.array())
            }
            SDP_STRING -> {
                val raw = node.raw ?: ByteArray(0)
                out.write(writeVar(raw.size))
                out.write(raw)
            }
            SDP_LIST -> {
                val items = node.items ?: emptyList()
                out.write(writeVar(items.size))
                for (item in items) encodeSdpNodeTo(item, out)
            }
            SDP_MAP -> {
                val entries = node.entries ?: emptyList()
                out.write(writeVar(entries.size))
                for ((k, v) in entries) {
                    encodeSdpNodeTo(k, out)
                    encodeSdpNodeTo(v, out)
                }
            }
            SDP_STRUCT -> {
                val fields = node.fields ?: emptyList()
                for (f in fields) encodeSdpNodeTo(f, out)
                out.write(writeSdpHead(0, SDP_END))
            }
            SDP_END -> Unit
            else -> throw MlbbError("unknown SDP type ${node.type}")
        }
    }

    fun encodeSdp(nodes: List<SdpNode>): ByteArray {
        val out = ByteArrayOutputStream()
        for (node in nodes) encodeSdpNodeTo(node, out)
        return out.toByteArray()
    }

    fun sdpTag(nodes: List<SdpNode>?, tag: Int): SdpNode? = nodes?.firstOrNull { it.tag == tag }

    fun sdpInt(nodes: List<SdpNode>?, tag: Int, fallback: Int = 0): Int {
        val field = sdpTag(nodes, tag) ?: return fallback
        if (field.type != SDP_INT && field.type != SDP_NEG) return fallback
        return field.intVal?.toInt() ?: fallback
    }

    fun sdpLong(nodes: List<SdpNode>?, tag: Int, fallback: Long = 0L): Long {
        val field = sdpTag(nodes, tag) ?: return fallback
        if (field.type != SDP_INT && field.type != SDP_NEG) return fallback
        return field.intVal?.toLong() ?: fallback
    }

    fun sdpBig(nodes: List<SdpNode>?, tag: Int, fallback: String = "0"): String {
        val field = sdpTag(nodes, tag) ?: return fallback
        if (field.type != SDP_INT && field.type != SDP_NEG) return fallback
        return field.intVal?.toString() ?: fallback
    }

    fun sdpText(nodes: List<SdpNode>?, tag: Int): String? {
        val field = sdpTag(nodes, tag) ?: return null
        if (field.type != SDP_STRING) return null
        return field.raw?.toString(Charsets.UTF_8)
    }

    fun setSdp(nodes: MutableList<SdpNode>?, tag: Int, value: Any): MutableList<SdpNode> {
        val list = nodes ?: throw MlbbError("template fields list is missing")
        val field = sdpTag(list, tag) ?: throw MlbbError("template field $tag is missing")
        when (value) {
            is String -> {
                field.type = SDP_STRING
                field.raw = value.toByteArray(Charsets.UTF_8)
                field.intVal = null
            }
            is BigInteger -> {
                field.type = if (value < BigInteger.ZERO) SDP_NEG else SDP_INT
                field.intVal = value
                field.raw = null
            }
            is Number -> {
                val big = BigInteger.valueOf(value.toLong())
                field.type = if (big < BigInteger.ZERO) SDP_NEG else SDP_INT
                field.intVal = big
                field.raw = null
            }
            else -> throw MlbbError("unsupported SDP value type: ${value.javaClass.simpleName}")
        }
        field.floatVal = null
        field.items = null
        field.entries = null
        field.fields = null
        return list
    }

    private fun fieldsOf(node: SdpNode?): List<SdpNode> =
        if (node != null && node.type == SDP_STRUCT) node.fields ?: emptyList() else emptyList()

    private fun sdpPlain(node: SdpNode?): Any? {
        if (node == null) return null
        return when (node.type) {
            SDP_INT, SDP_NEG -> node.intVal?.toString() ?: "0"
            SDP_FLOAT, SDP_DOUBLE -> node.floatVal ?: 0.0
            SDP_STRING -> node.raw?.toString(Charsets.UTF_8).orEmpty()
            SDP_LIST -> (node.items ?: emptyList()).map { sdpPlain(it) }
            SDP_MAP -> (node.entries ?: emptyList()).map { (k, v) -> listOf(sdpPlain(k), sdpPlain(v)) }
            SDP_STRUCT -> {
                val out = LinkedHashMap<Int, Any?>()
                for (f in node.fields ?: emptyList()) out[f.tag] = sdpPlain(f)
                out
            }
            else -> null
        }
    }

    private fun sdpTagMap(nodes: List<SdpNode>?): Map<Int, Any?> {
        val out = LinkedHashMap<Int, Any?>()
        for (node in nodes ?: emptyList()) out[node.tag] = sdpPlain(node)
        return out
    }

    private fun sdpTextList(node: SdpNode?): List<String> =
        (node?.items ?: emptyList()).map { item ->
            if (item.type == SDP_STRING) item.raw?.toString(Charsets.UTF_8).orEmpty()
            else sdpPlain(item)?.toString().orEmpty()
        }

    // -----------------------------------------------------------------------------------------
    // Zstandard & Game Protocol Framing
    // -----------------------------------------------------------------------------------------

    private fun zstdCompress(data: ByteArray): ByteArray = Zstd.compress(data)

    private fun zstdDecompress(data: ByteArray): ByteArray =
        ZstdInputStream(ByteArrayInputStream(data)).use { it.readBytes() }

    private fun readUInt16BE(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 8) or (buf[offset + 1].toInt() and 0xFF)

    private fun readInt32BE(buf: ByteArray, offset: Int): Int =
        ((buf[offset].toInt() and 0xFF) shl 24) or
            ((buf[offset + 1].toInt() and 0xFF) shl 16) or
            ((buf[offset + 2].toInt() and 0xFF) shl 8) or
            (buf[offset + 3].toInt() and 0xFF)

    private fun readUInt32BE(buf: ByteArray, offset: Int): Long =
        readInt32BE(buf, offset).toLong() and 0xFFFFFFFFL

    private fun writeUInt16BE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 1] = (value and 0xFF).toByte()
    }

    private fun writeInt32BE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = ((value ushr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }

    private fun authWrap(inner: ByteArray): ByteArray {
        val payload = zstdCompress(inner)
        val out = ByteArray(4 + payload.size)
        writeUInt16BE(out, 0, 0x1000)
        writeUInt16BE(out, 2, payload.size + 4)
        System.arraycopy(payload, 0, out, 4, payload.size)
        return out
    }

    private fun innerFrame(opcode: Int, seq: Int, body: ByteArray): ByteArray {
        val head = ByteArray(6)
        writeInt32BE(head, 0, opcode)
        head[4] = (seq and 0xFF).toByte()
        head[5] = 0x45.toByte()
        val lenBytes = writeVar(max(0, body.size - 1))
        val out = ByteArray(head.size + lenBytes.size + body.size)
        System.arraycopy(head, 0, out, 0, head.size)
        System.arraycopy(lenBytes, 0, out, head.size, lenBytes.size)
        System.arraycopy(body, 0, out, head.size + lenBytes.size, body.size)
        return out
    }

    internal class GameFrame(val opcode: Int, val body: ByteArray)
    private class ZoneFrame(val length: Int, val opcode: Int, val body: ByteArray)
    private class InnerFrame(val opcode: Int, val body: ByteArray, val consumed: Int)

    private fun readZoneFrame(buffer: ByteArray): ZoneFrame? {
        if (buffer.size < 9) return null
        val length = readUInt32BE(buffer, 0)
        if (length < 9L || length > buffer.size.toLong()) return null
        val lenInt = length.toInt()
        val opcode = readInt32BE(buffer, 4)
        var position = 8
        repeat(3) {
            position = try {
                readVar(buffer, position).next
            } catch (_: Exception) {
                return null
            }
            if (position < lenInt) {
                val marker = buffer[position].toInt() and 0xFF
                if (marker == 0x45 || marker == 0x46) {
                    val declared = try {
                        readVar(buffer, position + 1)
                    } catch (_: Exception) {
                        return@repeat
                    }
                    val declLen = declared.value.toLong()
                    if (declLen >= 0L && declared.next.toLong() + declLen + 1L == length) {
                        return ZoneFrame(lenInt, opcode, buffer.copyOfRange(declared.next, lenInt))
                    }
                }
            }
        }
        return ZoneFrame(lenInt, opcode, buffer.copyOfRange(9, lenInt))
    }

    private fun parseInner(raw: ByteArray): InnerFrame {
        val opcode = readInt32BE(raw, 0)
        val limit = min(raw.size - 1, 24)
        for (index in 4 until limit) {
            val marker = raw[index].toInt() and 0xFF
            if (marker != 0x45 && marker != 0x46) continue
            val declared = try {
                readVar(raw, index + 1)
            } catch (_: Exception) {
                continue
            }
            val declLen = declared.value.toLong()
            if (declLen < 0L || declLen > raw.size.toLong()) continue
            val end = declared.next + declLen.toInt() + 1
            if (end <= raw.size) {
                return InnerFrame(opcode, raw.copyOfRange(declared.next, end), end)
            }
        }
        throw MlbbError("cannot parse game auth frame")
    }

    private fun pushInnerFrames(raw: ByteArray, push: (GameFrame) -> Unit) {
        var rest = raw
        while (rest.size >= 7) {
            val frame = try {
                parseInner(rest)
            } catch (_: Exception) {
                null
            }
            if (frame == null) {
                val zf = readZoneFrame(rest) ?: return
                push(GameFrame(zf.opcode, zf.body))
                rest = rest.copyOfRange(zf.length, rest.size)
                continue
            }
            push(GameFrame(frame.opcode, frame.body))
            rest = rest.copyOfRange(frame.consumed, rest.size)
        }
    }

    private fun zoneFrame(opcode: Int, seq: Int, msgId: Int, body: ByteArray, flag: Int = 0): ByteArray {
        val payloadOut = ByteArrayOutputStream(body.size + 16)
        payloadOut.write(seq and 0xFF)
        if (flag != 0) payloadOut.write(flag and 0xFF)
        payloadOut.write(writeVar(msgId))
        payloadOut.write(0x45)
        payloadOut.write(writeVar(max(0, body.size - 1)))
        payloadOut.write(body)
        val payload = payloadOut.toByteArray()

        val out = ByteArray(8 + payload.size)
        writeInt32BE(out, 0, payload.size + 8)
        writeInt32BE(out, 4, opcode)
        System.arraycopy(payload, 0, out, 8, payload.size)
        return out
    }

    // -----------------------------------------------------------------------------------------
    // TCP SocketLink (Dispatchers.IO, java.net.Socket)
    // -----------------------------------------------------------------------------------------

    internal class SocketLink(
        private val host: String,
        private val port: Int,
        private val timeoutMs: Int,
        private val label: String,
    ) {
        private var socket: Socket? = null
        private var buffer: ByteArray = ByteArray(0)
        private val frames = ArrayDeque<GameFrame>()
        private val readBuf = ByteArray(8192)

        suspend fun open() = withContext(Dispatchers.IO) {
            val s = Socket()
            try {
                s.tcpNoDelay = true
                s.soTimeout = timeoutMs
                s.connect(InetSocketAddress(host, port), timeoutMs)
                socket = s
            } catch (e: Exception) {
                runCatching { s.close() }
                throw MlbbError("$label gagal terhubung ke $host:$port (${e.message ?: e.javaClass.simpleName})", status = 408, cause = e)
            }
        }

        private fun drainBuffer() {
            while (true) {
                if (buffer.size >= 4 && readUInt16BE(buffer, 0) == 0x1000) {
                    val total = readUInt16BE(buffer, 2)
                    if (total < 4 || buffer.size < total) return
                    val raw = zstdDecompress(buffer.copyOfRange(4, total))
                    buffer = buffer.copyOfRange(total, buffer.size)
                    pushInnerFrames(raw) { frame -> frames.addLast(frame) }
                    continue
                }
                val frame = readZoneFrame(buffer) ?: return
                buffer = buffer.copyOfRange(frame.length, buffer.size)
                frames.addLast(GameFrame(frame.opcode, frame.body))
            }
        }

        suspend fun read(timeout: Int = timeoutMs): GameFrame = withContext(Dispatchers.IO) {
            if (frames.isNotEmpty()) return@withContext frames.removeFirst()
            val s = socket ?: throw MlbbError("$label socket not open")
            val input = s.getInputStream()
            val deadline = System.currentTimeMillis() + timeout.toLong()

            while (frames.isEmpty()) {
                currentCoroutineContext().ensureActive()
                val left = (deadline - System.currentTimeMillis()).toInt()
                if (left <= 0) {
                    throw MlbbError("$label server did not respond", status = 408)
                }
                s.soTimeout = left
                val n = try {
                    input.read(readBuf)
                } catch (e: SocketTimeoutException) {
                    throw MlbbError("$label server did not respond", status = 408, cause = e)
                } catch (e: Exception) {
                    throw MlbbError("$label connection closed (${e.message ?: e.javaClass.simpleName})", cause = e)
                }
                if (n < 0) {
                    throw MlbbError("$label connection closed")
                }
                if (n > 0) {
                    val merged = ByteArray(buffer.size + n)
                    System.arraycopy(buffer, 0, merged, 0, buffer.size)
                    System.arraycopy(readBuf, 0, merged, buffer.size, n)
                    buffer = merged
                    drainBuffer()
                }
            }
            frames.removeFirst()
        }

        suspend fun expect(opcode: Int, timeout: Int = timeoutMs): GameFrame {
            val deadline = System.currentTimeMillis() + timeout.toLong()
            while (true) {
                currentCoroutineContext().ensureActive()
                val left = (deadline - System.currentTimeMillis()).toInt()
                if (left <= 0) {
                    val hex = (opcode.toLong() and 0xFFFFFFFFL).toString(16)
                    throw MlbbError("$label server did not answer opcode 0x$hex", status = 408)
                }
                val frame = read(left)
                if (frame.opcode == opcode) return frame
            }
        }

        suspend fun writeRaw(data: ByteArray) = withContext(Dispatchers.IO) {
            val s = socket ?: throw MlbbError("$label socket not open")
            val out = s.getOutputStream()
            out.write(data)
            out.flush()
        }

        fun close() {
            val s = socket
            socket = null
            if (s != null) runCatching { s.close() }
        }
    }

    private fun parseServerAddress(value: String?): Pair<String, Int> {
        val text = value.orEmpty().trim()
        val parts = text.split(':')
        val port = parts.getOrNull(1)?.toIntOrNull()
        val host = parts.firstOrNull().orEmpty().ifEmpty { text }
        return host to (if (port != null && port > 0) port else 30103)
    }

    private fun decodeTemplate(base64: String): MutableList<SdpNode> =
        decodeSdp(Base64.decode(base64, Base64.DEFAULT))

    // -----------------------------------------------------------------------------------------
    // SDP Domain Decoders
    // -----------------------------------------------------------------------------------------

    private fun decodeCollection(node: SdpNode?): CollectionInfo? {
        if (node == null || node.type != SDP_STRUCT) return null
        val fields = node.fields ?: emptyList()
        val qualities = LinkedHashMap<String, Int>()
        val qualEntries = sdpTag(fields, 4)?.entries ?: emptyList()
        for ((k, v) in qualEntries) {
            val name = collectionQualityNames[sdpInt(listOf(k), 0)]
            if (name != null) qualities[name] = sdpInt(listOf(v), 0)
        }
        return CollectionInfo(
            level = sdpInt(fields, 0),
            points = sdpInt(fields, 1),
            nextLevelPoints = sdpInt(fields, 10),
            qualities = qualities,
            maxedQualities = sdpInt(fields, 8),
            season = sdpInt(fields, 9),
        )
    }

    private fun decodeAffinity(node: SdpNode?): List<AffinityEntry> =
        (node?.items ?: emptyList()).map { item ->
            val fields = fieldsOf(item)
            AffinityEntry(
                roleId = sdpBig(fields, 0),
                zoneId = sdpInt(fields, 1),
                name = sdpText(fields, 2),
                level = sdpInt(fields, 3),
                relation = if (sdpInt(fields, 6) == 1) "partner" else "sibling",
                value = sdpInt(fields, 7),
            )
        }

    private fun decodeVisitors(node: SdpNode?): List<VisitorEntry> =
        (node?.items ?: emptyList()).map { item ->
            val fields = fieldsOf(item)
            VisitorEntry(
                roleId = sdpBig(fields, 0),
                zoneId = sdpInt(fields, 1),
                facePath = sdpText(fields, 2),
                level = sdpInt(fields, 3),
                faceId = sdpInt(fields, 4),
            )
        }

    private fun decodePlayerBase(
        fields: List<SdpNode>,
        fallbackRoleId: Long = 0L,
        fallbackZoneId: Int = 0,
        rawNodes: List<SdpNode> = emptyList(),
    ): PlayerProfile {
        val rankLevel = sdpInt(fields, 6)
        val lastLogin = sdpLong(fields, 21)
        val parsedRoleId = sdpLong(fields, 0)
        val parsedZoneId = sdpInt(fields, 1)
        return PlayerProfile(
            roleId = if (parsedRoleId != 0L) parsedRoleId else fallbackRoleId,
            zoneId = if (parsedZoneId != 0) parsedZoneId else fallbackZoneId,
            name = sdpText(fields, 2),
            level = sdpInt(fields, 3),
            faceId = sdpInt(fields, 4),
            nationality = sdpInt(fields, 5),
            rankLevel = rankLevel,
            rank = rankOf(rankLevel),
            rankPoints = rankLevel,
            highestRankPoints = sdpInt(fields, 148),
            lastLogin = lastLogin,
            lastLoginAt = isoFromSeconds(lastLogin),
            facePath = sdpText(fields, 14),
            signature = sdpText(fields, 19),
            creditScore = sdpInt(fields, 20),
            gender = sdpInt(fields, 13),
            status = sdpInt(fields, 15),
            certified = sdpInt(fields, 16) == 1,
            nameDisplay = NameDisplay(
                title = sdpText(fields, 17),
                tag = sdpText(fields, 18),
            ),
            achievementScore = sdpInt(fields, 8),
            totalMatches = sdpInt(fields, 22),
            battleLikes = sdpInt(fields, 24),
            following = sdpInt(fields, 25),
            followers = sdpInt(fields, 149),
            likes = sdpInt(fields, 77),
            watcherNum = sdpInt(fields, 75),
            heroCount = sdpInt(fields, 9),
            skinCount = sdpInt(fields, 10),
            pvpRank = sdpInt(fields, 11),
            clientVersion = sdpText(fields, 12),
            teamId = sdpBig(fields, 34),
            title = sdpPlain(sdpTag(fields, 40)),
            mcl = MclInfo(
                weekly = sdpPlain(sdpTag(fields, 28)),
                season = sdpPlain(sdpTag(fields, 29)),
            ),
            location = sdpTextList(sdpTag(fields, 74)),
            countryCode = sdpText(fields, 136),
            skins = (sdpTag(fields, 92)?.items ?: emptyList()).map { sdpInt(fieldsOf(it), 0) },
            collection = decodeCollection(sdpTag(fields, 118)),
            emblem = sdpPlain(sdpTag(fields, 134)),
            visitors = decodeVisitors(sdpTag(fields, 27)),
            affinity = decodeAffinity(sdpTag(fields, 82)),
            tags = sdpTagMap(fields),
            raw = rawNodes,
        )
    }

    private fun decodeHeroDatas(nodes: List<SdpNode>?): List<HeroStat> =
        (nodes ?: emptyList()).map { item ->
            val fields = fieldsOf(item)
            HeroStat(
                heroId = sdpInt(fields, 0),
                matches = sdpInt(fields, 1),
                wins = sdpInt(fields, 2),
                skinId = sdpInt(fields, 3),
                skinSource = sdpInt(fields, 4),
            )
        }

    private fun decodeRecordDetail(fields: List<SdpNode>): MatchDetail = MatchDetail(
        camp = sdpInt(fields, 1),
        position = sdpInt(fields, 2),
        heroId = sdpInt(fields, 3),
        equipment = (sdpTag(fields, 4)?.items ?: emptyList()).map { sdpInt(fieldsOf(it), 0) },
        kills = sdpInt(fields, 5),
        deaths = sdpInt(fields, 6),
        assists = sdpInt(fields, 7),
        money = sdpInt(fields, 8),
        maxKillNoDeath = sdpInt(fields, 9),
        monsters = sdpInt(fields, 11),
        heroDamage = sdpInt(fields, 12),
        towerDamage = sdpInt(fields, 13),
    )

    private fun decodeBattleRecord(nodes: List<SdpNode>?): List<BattleRecord> =
        (nodes ?: emptyList()).map { item ->
            val fields = fieldsOf(item)
            val detailFields = fieldsOf(sdpTag(fields, 7))
            val detail = if (detailFields.isNotEmpty()) decodeRecordDetail(detailFields) else null
            val time = sdpLong(fields, 2)
            val winCamp = sdpInt(fields, 3)
            BattleRecord(
                battleId = sdpBig(fields, 0),
                duration = sdpInt(fields, 1),
                time = time,
                winCamp = winCamp,
                pvpType = sdpInt(fields, 4),
                valid = sdpInt(fields, 6) == 1,
                detail = detail,
                playedAt = isoFromSeconds(time),
                won = detail?.let { it.camp == winCamp },
            )
        }

    private fun decodeStatsByType(field: SdpNode?): Map<String, ModeStats> {
        val out = LinkedHashMap<String, ModeStats>()
        for ((key, value) in field?.entries ?: emptyList()) {
            val typeId = sdpInt(listOf(key), 0)
            val vf = fieldsOf(value)
            val matches = sdpInt(vf, 0)
            val wins = sdpInt(vf, 1)
            out[typeId.toString()] = ModeStats(
                typeId = typeId,
                matches = matches,
                wins = wins,
                mvp = sdpInt(vf, 2),
                avg = AvgMetrics(
                    kda = sdpInt(vf, 8) / 100.0,
                    join = sdpInt(vf, 9) / 100.0,
                    money = sdpInt(vf, 10),
                    damage = sdpInt(vf, 11),
                    taken = sdpInt(vf, 12),
                    tower = sdpInt(vf, 13),
                ),
                heroes = decodeHeroDatas(sdpTag(vf, 66)?.items),
                winRate = calcWinRate(wins, matches),
            )
        }
        return out
    }

    private fun decodeGameStats(body: ByteArray, roleId: Long, zoneId: Int): GameStats {
        val nodes = decodeSdp(body)
        val fields = fieldsOf(sdpTag(nodes, 0))
        val baseFields = fieldsOf(sdpTag(fields, 19))
        val total = sdpInt(fields, 0)
        val wins = sdpInt(fields, 1)
        val parsedRoleId = sdpLong(fields, 17)
        val parsedZoneId = sdpInt(fields, 18)
        val heroes = decodeHeroDatas(sdpTag(fields, 30)?.items)
        val byType = decodeStatsByType(sdpTag(fields, 32))
        return GameStats(
            roleId = if (parsedRoleId != 0L) parsedRoleId else roleId,
            zoneId = if (parsedZoneId != 0) parsedZoneId else zoneId,
            name = sdpText(baseFields, 2),
            totalMatches = total,
            wins = wins,
            losses = max(0, total - wins),
            winRate = calcWinRate(wins, total),
            weekMatches = sdpInt(fields, 2),
            weekScore = sdpInt(fields, 3),
            reputation = sdpInt(fields, 4),
            mvp = sdpInt(fields, 5),
            loseMvp = sdpInt(fields, 23),
            kills = KillCounts(
                doubleKills = sdpInt(fields, 6),
                tripleKills = sdpInt(fields, 7),
                quadraKills = sdpInt(fields, 8),
                pentaKills = sdpInt(fields, 9),
                overFive = sdpInt(fields, 10),
            ),
            avg = AvgMetrics(
                kda = sdpInt(fields, 11) / 100.0,
                join = sdpInt(fields, 12) / 100.0,
                money = sdpInt(fields, 13),
                damage = sdpInt(fields, 14),
                taken = sdpInt(fields, 15),
                tower = sdpInt(fields, 16),
            ),
            seasonMaxRankId = sdpInt(fields, 24),
            displayAchieveId = sdpInt(fields, 20),
            beSupport = sdpInt(fields, 25),
            profile = decodePlayerBase(baseFields, roleId, zoneId),
            heroes = heroes,
            matches = decodeBattleRecord(sdpTag(fields, 31)?.items),
            byType = byType,
            raw = nodes,
        )
    }

    // -----------------------------------------------------------------------------------------
    // Game Auth & Session
    // -----------------------------------------------------------------------------------------

    class GameSession internal constructor(
        private val link: SocketLink,
        val auth: GameAuth,
        private val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    ) : AutoCloseable {
        private var msgId = 0
        private var seq = 0

        internal suspend fun request(
            opcode: Int,
            expectOpcode: Int,
            body: ByteArray,
            flag: Int = 0,
            retries: Int = 1,
        ): GameFrame {
            var lastError: Throwable? = null
            for (attempt in 0..retries) {
                try {
                    msgId += 1
                    seq = (seq % 250) + 1
                    val frame = zoneFrame(opcode, if (flag != 0) 1 else seq, msgId, body, flag)
                    link.writeRaw(frame)
                    return link.expect(expectOpcode, timeoutMs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    lastError = e
                    if (attempt < retries) delay(700L)
                }
            }
            throw (lastError ?: MlbbError("game request failed"))
        }

        suspend fun profile(roleId: Long, zoneId: Int): PlayerProfile {
            val nodes = decodeTemplate(GameTemplates.battleData)
            setSdp(nodes.firstOrNull()?.fields, 0, roleId)
            setSdp(nodes.firstOrNull()?.fields, 1, zoneId)
            val frame = request(GAME_OP_PROFILE, GAME_OP_PROFILE_SC, encodeSdp(nodes))
            val decoded = decodeSdp(frame.body)
            val baseFields = fieldsOf(sdpTag(decoded, 0))
            return decodePlayerBase(baseFields, roleId, zoneId, decoded)
        }

        suspend fun stats(roleId: Long, zoneId: Int): GameStats {
            val nodes = decodeTemplate(GameTemplates.battleData)
            setSdp(nodes.firstOrNull()?.fields, 0, roleId)
            setSdp(nodes.firstOrNull()?.fields, 1, zoneId)
            val frame = request(GAME_OP_STATS, GAME_OP_STATS_SC, encodeSdp(nodes), flag = 1, retries = 2)
            return decodeGameStats(frame.body, roleId, zoneId)
        }

        suspend fun history(roleId: Long, zoneId: Int): List<String> {
            val nodes = decodeTemplate(GameTemplates.history)
            setSdp(nodes.firstOrNull()?.fields, 0, zoneId)
            setSdp(nodes.firstOrNull()?.fields, 1, roleId)
            val frame = request(GAME_OP_HISTORY, GAME_OP_HISTORY_SC, encodeSdp(nodes), flag = 1, retries = 1)
            val decoded = decodeSdp(frame.body)
            val rootFields = fieldsOf(sdpTag(decoded, 0))
            val listNode = sdpTag(rootFields, 2)
            if (listNode == null || listNode.type != SDP_LIST) return emptyList()
            return (listNode.items ?: emptyList()).map { sdpBig(fieldsOf(it), 0) }
        }

        override fun close() {
            link.close()
        }
    }

    suspend fun gameAuth(options: GameOptions = GameOptions()): GameAuth {
        val link = SocketLink(options.authHost, options.authPort, options.timeoutMs, "auth")
        link.open()
        try {
            link.writeRaw(authWrap(Base64.decode(GameTemplates.loginInner, Base64.DEFAULT)))
            val authFrame = link.expect(GAME_OP_AUTH_SC, options.timeoutMs)
            val authNodes = fieldsOf(sdpTag(decodeSdp(authFrame.body), 0))
            val account = sdpLong(authNodes, 0)
            val sessionKey = sdpText(authNodes, 1)
            val ip = sdpText(authNodes, 7)
            val zoneField = sdpTag(authNodes, 2)
            val zoneId = zoneField?.fields?.let { sdpInt(it, 0) }?.takeIf { it > 0 } ?: options.zoneId
            if (account == 0L || sessionKey.isNullOrEmpty()) {
                throw MlbbError("game auth did not return an account")
            }

            val upgrade = decodeTemplate(GameTemplates.checkUpgrade)
            val upFields = upgrade.firstOrNull()?.fields
            setSdp(upFields, 0, account)
            setSdp(upFields, 1, sessionKey)
            if (zoneId != null && zoneId > 0) setSdp(upFields, 5, zoneId)
            if (ip != null) setSdp(upFields, 10, ip)

            link.writeRaw(authWrap(innerFrame(GAME_OP_UPGRADE, 1, encodeSdp(upgrade))))
            val upgradeFrame = link.expect(GAME_OP_UPGRADE_SC, options.timeoutMs)
            val upgradeNodes = fieldsOf(sdpTag(decodeSdp(upgradeFrame.body), 0))
            val server = sdpText(upgradeNodes, 1)
            val serverVersion = sdpText(upgradeNodes, 2)
            if (server.isNullOrBlank()) throw MlbbError("game auth did not return a zone address")

            val (host, port) = parseServerAddress(server)
            return GameAuth(account, sessionKey, ip, zoneId, serverVersion, host, port)
        } finally {
            link.close()
        }
    }

    suspend fun guestLogin(options: GameOptions = GameOptions()): GameSession {
        val auth = gameAuth(options)
        val link = SocketLink(auth.host, auth.port, options.timeoutMs, "game")
        link.open()
        val session = GameSession(link, auth, options.timeoutMs)
        try {
            val connect = decodeTemplate(GameTemplates.netConnect)
            val connFields = connect.firstOrNull()?.fields
            setSdp(connFields, 0, auth.account)
            setSdp(connFields, 1, auth.sessionKey)
            if (auth.zoneId != null) setSdp(connFields, 2, auth.zoneId)
            if (auth.ip != null) setSdp(connFields, 7, auth.ip)
            if (!auth.serverVersion.isNullOrEmpty()) {
                setSdp(connFields, 4, auth.serverVersion)
                setSdp(connFields, 11, auth.serverVersion)
                setSdp(connFields, 17, auth.serverVersion)
            }
            session.request(GAME_OP_CONNECT, GAME_OP_CONNECT_SC, encodeSdp(connect))
            delay(options.roleDelayMs)

            val role = decodeTemplate(GameTemplates.roleInit)
            val roleFields = role.firstOrNull()?.fields
            if (!auth.serverVersion.isNullOrEmpty()) {
                setSdp(roleFields, 27, auth.serverVersion)
                setSdp(roleFields, 28, auth.serverVersion)
            }
            session.request(GAME_OP_ROLE, GAME_OP_ROLE_SC, encodeSdp(role), flag = 0, retries = 2)
            return session
        } catch (e: Throwable) {
            link.close()
            throw e
        }
    }

    fun closeSession(session: GameSession?) {
        session?.close()
    }

    suspend fun playerStats(
        roleId: String,
        zoneId: String? = null,
        options: GameOptions = GameOptions(),
    ): GameStats {
        val ids = parseTarget(roleId, zoneId)
        val session = guestLogin(options)
        return try {
            session.stats(ids.roleId, ids.zoneId)
        } finally {
            session.close()
        }
    }

    suspend fun fullStats(
        roleId: String,
        zoneId: String? = null,
        options: GameOptions = GameOptions(),
    ): FullStatsResult {
        val ids = parseTarget(roleId, zoneId)
        val session = guestLogin(options)
        return try {
            val profile = session.profile(ids.roleId, ids.zoneId)
            val stats = session.stats(ids.roleId, ids.zoneId)
            val history = session.history(ids.roleId, ids.zoneId)
            FullStatsResult(profile, stats, history)
        } finally {
            session.close()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Full Stalk Orchestrator
    // -----------------------------------------------------------------------------------------

    suspend fun stalk(
        roleIdInput: String,
        zoneIdInput: String? = null,
        lang: String = "id",
        country: String = "ID",
        includeTopup: Boolean = true,
        resolveHeroes: Boolean = true,
        options: GameOptions = GameOptions(),
    ): StalkResult = coroutineScope {
        val ids = parseTarget(roleIdInput, zoneIdInput)
        val errors = LinkedHashMap<String, String>()

        val heroMapDeferred = if (resolveHeroes) {
            async(Dispatchers.IO) {
                try {
                    fetchHeroMap(lang = lang, timeoutMs = options.timeoutMs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    synchronized(errors) { errors["heroMap"] = e.message ?: e.javaClass.simpleName }
                    null
                }
            }
        } else null

        val topupDeferred = if (includeTopup) {
            async(Dispatchers.IO) {
                try {
                    fetchTopupStatus(
                        roleId = ids.roleId,
                        zoneId = ids.zoneId,
                        country = country,
                        lang = lang,
                        timeoutMs = options.timeoutMs,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    synchronized(errors) { errors["topup"] = e.message ?: e.javaClass.simpleName }
                    null
                }
            }
        } else null

        var profile: PlayerProfile? = null
        var stats: GameStats? = null
        var history: List<String>? = null

        var session: GameSession? = null
        try {
            session = guestLogin(options)
            profile = try {
                session.profile(ids.roleId, ids.zoneId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                synchronized(errors) { errors["profile"] = e.message ?: e.javaClass.simpleName }
                null
            }
            stats = try {
                session.stats(ids.roleId, ids.zoneId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                synchronized(errors) { errors["stats"] = e.message ?: e.javaClass.simpleName }
                null
            }
            history = try {
                session.history(ids.roleId, ids.zoneId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                synchronized(errors) { errors["history"] = e.message ?: e.javaClass.simpleName }
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val msg = e.message ?: e.javaClass.simpleName
            synchronized(errors) {
                for (key in listOf("profile", "stats", "history")) {
                    if (!errors.containsKey(key)) errors[key] = msg
                }
            }
        } finally {
            session?.close()
        }

        val heroMap = heroMapDeferred?.await()
        val topup = topupDeferred?.await()

        val finalStats = stats?.let { enrichStats(it, heroMap) }

        StalkResult(
            roleId = ids.roleId,
            zoneId = ids.zoneId,
            profile = profile,
            stats = finalStats,
            history = history,
            topup = topup,
            errors = errors.toMap(),
        )
    }

    // -----------------------------------------------------------------------------------------
    // UI Block Formatter (Block.Heading, Block.Para, Block.Mono)
    // -----------------------------------------------------------------------------------------

    fun formatBlocks(res: StalkResult): List<Block> {
        val blocks = mutableListOf<Block>()
        val p = res.profile
        val s = res.stats
        val t = res.topup

        val name = p?.name?.takeIf { it.isNotBlank() }
            ?: s?.name?.takeIf { it.isNotBlank() }
            ?: t?.nickname?.takeIf { it.isNotBlank() }
            ?: "(tidak diketahui)"

        blocks += Block.Heading("$name — ${res.roleId} (${res.zoneId})")

        if (p != null) {
            val squad = if (!p.nameDisplay.title.isNullOrBlank()) {
                val tag = p.nameDisplay.tag.orEmpty()
                if (tag.isNotBlank()) "[$tag] ${p.nameDisplay.title}" else p.nameDisplay.title
            } else {
                "-"
            }
            val highestRankName = rankOf(p.highestRankPoints)?.fullName
            val highestRankText = if (highestRankName != null && p.highestRankPoints > 0) {
                "$highestRankName (lvl ${p.highestRankPoints})"
            } else {
                "lvl ${p.highestRankPoints}"
            }
            val currentRankText = "${p.rank?.fullName ?: "-"} (lvl ${p.rankLevel})"
            val country = p.countryCode?.uppercase(Locale.US)?.ifBlank { "-" } ?: "-"
            val bio = p.signature?.trim().orEmpty().ifBlank { "-" }
            val collLv = p.collection?.level?.toString() ?: "-"
            val collPts = p.collection?.points ?: 0

            blocks += Block.Heading("Profil Akun")
            blocks += Block.Para(
                listOf(
                    "Nickname: $name",
                    "ID (Zone): ${res.roleId} (${res.zoneId})",
                    "Level: ${p.level} • Negara: $country • Credit Score: ${p.creditScore}",
                    "Rank: $currentRankText",
                    "Highest Rank: $highestRankText",
                    "Squad: $squad",
                    "Bio: $bio",
                    "Collection: Lv.$collLv ($collPts pts) • Hero: ${p.heroCount} • Skin: ${p.skinCount}",
                    "Sosial: ${p.followers} followers • ${p.following} following • ${p.likes} likes",
                ).joinToString("\n"),
            )
        } else if (t != null) {
            blocks += Block.Heading("Verifikasi Akun (MobaPay / SmileOne)")
            blocks += Block.Para(
                listOf(
                    "Nickname: ${t.nickname ?: "(tidak ditemukan)"}",
                    "ID (Zone): ${res.roleId} (${res.zoneId})",
                    "Status Verifikasi: ${if (t.verified) "Terverifikasi" else "Tidak ditemukan"}",
                ).joinToString("\n"),
            )
        }

        if (s != null) {
            blocks += Block.Heading("Statistik Pertandingan")
            val statLines = mutableListOf(
                "Overall: ${s.totalMatches} match • ${s.wins}W / ${s.losses}L (${s.winRate}% WR)",
                "MVP: ${s.mvp} (Lose MVP: ${s.loseMvp}) • Avg KDA: ${s.avg.kda}",
                "Kills: Double ${s.kills.doubleKills} • Triple ${s.kills.tripleKills} • Maniac ${s.kills.quadraKills} • Savage ${s.kills.pentaKills}" +
                    if (s.kills.overFive > 0) " • >5 ${s.kills.overFive}" else "",
            )
            s.byMode["ranked"]?.let { r ->
                statLines += "Ranked: ${r.matches} match • ${r.wins}W (${r.winRate}% WR) • MVP ${r.mvp} • KDA ${r.avg.kda}"
            }
            s.byMode["classic"]?.let { c ->
                statLines += "Classic: ${c.matches} match • ${c.wins}W (${c.winRate}% WR) • MVP ${c.mvp} • KDA ${c.avg.kda}"
            }
            blocks += Block.Para(statLines.joinToString("\n"))

            val top5 = s.topHeroes.take(5)
            if (top5.isNotEmpty()) {
                blocks += Block.Heading("Top 5 Heroes")
                val heroTable = buildString {
                    top5.forEachIndexed { idx, h ->
                        val hName = h.heroName.take(15).padEnd(15)
                        val matchStr = h.matches.toString().padStart(4)
                        val wrStr = String.format(Locale.US, "%5.1f%%", h.winRate)
                        append("${idx + 1}. $hName $matchStr match | $wrStr WR (${h.wins}W)")
                        if (idx < top5.lastIndex) append('\n')
                    }
                }
                blocks += Block.Mono(heroTable)
            }

            val recent5 = s.matches.take(5)
            if (recent5.isNotEmpty()) {
                blocks += Block.Heading("5 Recent Matches")
                val matchTable = buildString {
                    recent5.forEachIndexed { idx, m ->
                        val d = m.detail
                        val wl = when (m.won) {
                            true -> "WIN "
                            false -> "LOSE"
                            null -> "----"
                        }
                        val hName = (d?.heroName ?: "Hero#${d?.heroId ?: 0}").take(14).padEnd(14)
                        val kda = if (d != null) "${d.kills}/${d.deaths}/${d.assists}".padEnd(8) else "-/-/-   "
                        val gold = d?.money ?: 0
                        val dmg = d?.heroDamage ?: 0
                        append("[$wl] $hName $kda | G:$gold | Dmg:$dmg")
                        if (idx < recent5.lastIndex) append('\n')
                    }
                }
                blocks += Block.Mono(matchTable)
            }
        }

        if (t != null && (t.verified || t.firstTopup2x.isNotEmpty() || t.smileZone != null)) {
            blocks += Block.Heading("Status First Top-Up 2x")
            if (t.firstTopup2x.isNotEmpty()) {
                val topupText = t.firstTopup2x.joinToString("\n") { bonus ->
                    val status = if (bonus.available) "Tersedia" else "Terpakai"
                    "${bonus.title.padEnd(14)} : $status"
                }
                blocks += Block.Mono(topupText)
            } else {
                blocks += Block.Para("Data bonus First Top-Up 2x tidak tersedia untuk akun ini.")
            }
            if (t.smileZone != null || t.smilePriceMultiplier != null) {
                val smileInfo = listOfNotNull(
                    t.smileZone?.let { "Zone: $it" },
                    t.smilePriceMultiplier?.let { "Price Multiplier: $it" },
                ).joinToString(" • ")
                if (smileInfo.isNotBlank()) blocks += Block.Para("SmileOne ($smileInfo)")
            }
        }

        val tcpErrors = listOfNotNull(
            res.errors["profile"]?.let { "Profil: $it" },
            res.errors["stats"]?.takeIf { it != res.errors["profile"] }?.let { "Statistik: $it" },
            res.errors["history"]?.takeIf { it != res.errors["profile"] && it != res.errors["stats"] }?.let { "Riwayat: $it" },
        )
        val otherErrors = listOfNotNull(
            res.errors["heroMap"]?.let { "Hero Map: $it" },
            res.errors["topup"]?.let { "Top-Up: $it" },
        )
        val allErrs = tcpErrors + otherErrors
        if (allErrs.isNotEmpty()) {
            val prefix = if (p == null && s == null) {
                "Catatan: Server game TCP tidak merespons / gagal terhubung"
            } else {
                "Catatan (sebagian data gagal dimuat)"
            }
            blocks += Block.Para("$prefix:\n" + allErrs.joinToString("\n") { "• $it" })
        }

        return blocks
    }
}
