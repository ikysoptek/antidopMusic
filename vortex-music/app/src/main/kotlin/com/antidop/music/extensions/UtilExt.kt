/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.extensions

fun <T> tryOrNull(block: () -> T): T? =
    try {
        block()
    } catch (e: Exception) {
        null
    }
