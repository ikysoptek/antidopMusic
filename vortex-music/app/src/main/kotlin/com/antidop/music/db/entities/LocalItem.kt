/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.db.entities

sealed class LocalItem {
    abstract val id: String
    abstract val title: String
    abstract val thumbnailUrl: String?
}
