/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.models

import com.antidop.innertube.models.YTItem
import com.antidop.music.db.entities.LocalItem

data class SimilarRecommendation(
    val title: LocalItem,
    val items: List<YTItem>,
)
