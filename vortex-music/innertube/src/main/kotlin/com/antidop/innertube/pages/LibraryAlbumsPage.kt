package com.antidop.innertube.pages

import com.antidop.innertube.models.Album
import com.antidop.innertube.models.AlbumItem
import com.antidop.innertube.models.Artist
import com.antidop.innertube.models.ArtistItem
import com.antidop.innertube.models.MusicResponsiveListItemRenderer
import com.antidop.innertube.models.MusicTwoRowItemRenderer
import com.antidop.innertube.models.PlaylistItem
import com.antidop.innertube.models.SongItem
import com.antidop.innertube.models.YTItem
import com.antidop.innertube.models.oddElements
import com.antidop.innertube.utils.parseTime

data class LibraryAlbumsPage(
    val albums: List<AlbumItem>,
    val continuation: String?,
) {
    companion object {
        fun fromMusicTwoRowItemRenderer(renderer: MusicTwoRowItemRenderer): AlbumItem? {
            val browseId = renderer.navigationEndpoint.browseEndpoint?.browseId ?: return null
            return AlbumItem(
                browseId = browseId,
                playlistId = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                    ?.musicPlayButtonRenderer?.playNavigationEndpoint
                    ?.anyWatchEndpoint?.playlistId ?: browseId,
                title = renderer.title.runs?.firstOrNull()?.text ?: return null,
                artists = null,
                year = renderer.subtitle?.runs?.lastOrNull()?.text?.toIntOrNull(),
                thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                explicit = renderer.subtitleBadges?.find {
                    it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                } != null
            )
        }
    }
}
