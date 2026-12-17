package com.antidop.music.utils

import com.antidop.music.constants.VideoQuality
import com.antidop.auravideo.AntidopVideo
import com.antidop.auravideo.AntidopVideo.VideoStreamResult
import com.antidop.auravideo.AntidopVideo.VideoSearchResult
import com.antidop.auravideo.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

object AntidopPlayerUtils {
    private const val logTag = "AntidopPlayerUtils"

    /**
     * Set the preferred video quality before fetching video URLs
     */
    fun setPreferredVideoQuality(quality: VideoQuality) {
        // Map PreferenceKeys.VideoQuality to AntidopVideo.VideoQuality
        val auraQuality = when (quality) {
            VideoQuality.QUALITY_360P -> AntidopVideo.VideoQuality.QUALITY_360P
            VideoQuality.QUALITY_480P -> AntidopVideo.VideoQuality.QUALITY_480P
            VideoQuality.QUALITY_720P -> AntidopVideo.VideoQuality.QUALITY_720P
            VideoQuality.QUALITY_1080P -> AntidopVideo.VideoQuality.QUALITY_1080P
        }
        AntidopVideo.setPreferredVideoQuality(auraQuality)
    }

    suspend fun getVideoStreamUrl(videoId: String): Result<String> = withContext(Dispatchers.IO) {
        Timber.tag(logTag).d("AntidopPlayerUtils: Fetching video stream URL for videoId: $videoId")

        AntidopVideo.getVideoStreamUrl(videoId).map { result ->
            Timber.tag(logTag).d("AntidopPlayerUtils: Successfully obtained video URL with mimeType: ${result.mimeType}")
            "${result.url}|${result.mimeType}"
        }.also { result ->
            result.onSuccess { _ ->
                Timber.tag(logTag).d("AntidopPlayerUtils: Successfully obtained video URL")
            }.onFailure { e ->
                Timber.tag(logTag).e(e, "AntidopPlayerUtils: Failed to get video URL")
            }
        }
    }

    /**
     * Resolve a video stream as either a single muxed URL or a pair of
     * video-only + audio-only streams that the player must merge.
     *
     * For quality > 720p, a single muxed URL is physically not available from
     * YouTube — the caller MUST handle the [AntidopVideo.VideoStreamSource.Merged]
     * case to actually display 1080p video.
     */
    suspend fun getVideoStreamSource(videoId: String): Result<AntidopVideo.VideoStreamSource> =
        withContext(Dispatchers.IO) {
            Timber.tag(logTag).d("AntidopPlayerUtils: Resolving stream source for videoId: $videoId")
            AntidopVideo.getVideoStreamSource(videoId).also { result ->
                result.onSuccess { source ->
                    when (source) {
                        is AntidopVideo.VideoStreamSource.Single ->
                            Timber.tag(logTag).d("AntidopPlayerUtils: Single source (${source.mimeType})")
                        is AntidopVideo.VideoStreamSource.Merged ->
                            Timber.tag(logTag)
                                .d("AntidopPlayerUtils: Merged source ${source.height}p video + audio")
                    }
                }.onFailure { e ->
                    Timber.tag(logTag).e(e, "AntidopPlayerUtils: Failed to resolve stream source")
                }
            }
        }

    /**
     * Get video stream URL with automatic search fallback for regular songs
     * This searches for official music video if direct lookup fails
     */
    suspend fun getVideoStreamUrlWithFallback(songTitle: String, artistName: String, videoId: String, isVideoSong: Boolean = true): Result<VideoSearchResult> = withContext(Dispatchers.IO) {
        Timber.tag(logTag).d("AntidopPlayerUtils: Trying to get video with fallback for: $songTitle by $artistName (isVideoSong=$isVideoSong)")

        try {
            val result = AntidopVideo.getVideoStreamUrlWithFallback(songTitle, artistName, videoId, isVideoSong)
            result.onSuccess { searchResult ->
                Timber.tag(logTag).d("AntidopPlayerUtils: Found video via fallback: ${searchResult.videoId}")
            }
            result
        } catch (e: Exception) {
            Timber.tag(logTag).e(e, "AntidopPlayerUtils: Fallback search also failed")
            Result.failure(e)
        }
    }

    suspend fun hasVideoPlayback(videoId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            AntidopVideo.hasVideoPlayback(videoId)
        } catch (e: Exception) {
            Timber.tag(logTag).e(e, "AntidopPlayerUtils: Error checking video availability")
            false
        }
    }

    suspend fun getVideoDetails(videoId: String): Result<VideoItem> = withContext(Dispatchers.IO) {
        AntidopVideo.getVideoDetails(videoId)
    }
}

/** Maps app-level video quality constants to the library enum, used by settings UI. */
fun appVideoQualityToLibrary(quality: VideoQuality): AntidopVideo.VideoQuality = when (quality) {
    VideoQuality.QUALITY_360P -> AntidopVideo.VideoQuality.QUALITY_360P
    VideoQuality.QUALITY_480P -> AntidopVideo.VideoQuality.QUALITY_480P
    VideoQuality.QUALITY_720P -> AntidopVideo.VideoQuality.QUALITY_720P
    VideoQuality.QUALITY_1080P -> AntidopVideo.VideoQuality.QUALITY_1080P
}
