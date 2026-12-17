/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.utils

import androidx.navigation.NavController
import com.antidop.music.ui.screens.Screens

fun NavController.backToMain() {
    val mainRoutes = Screens.MainScreens.mapNotNull { it?.route }

    while (previousBackStackEntry != null &&
        currentBackStackEntry?.destination?.route !in mainRoutes
    ) {
        popBackStack()
    }
}
