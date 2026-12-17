/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.models

import com.antidop.innertube.models.YTItem

data class ItemsPage(
    val items: List<YTItem>,
    val continuation: String?,
)
