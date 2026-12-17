package com.antidop.innertube.pages

import com.antidop.innertube.MixesPage
import com.antidop.innertube.PodcastsPage
import com.antidop.innertube.models.AlbumItem

data class ExplorePage(
    val newReleaseAlbums: List<AlbumItem>,
    val moodAndGenres: List<MoodAndGenres.Item>,
    val podcasts: List<PodcastsPage.PodcastSection> = emptyList(),
    val mixes: List<MixesPage.MixSection> = emptyList(),
)
