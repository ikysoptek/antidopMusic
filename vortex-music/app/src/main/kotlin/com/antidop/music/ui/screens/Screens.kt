/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.antidop.music.R

@Immutable
sealed class Screens(
    @StringRes val titleId: Int,
    @DrawableRes val iconIdInactive: Int,
    @DrawableRes val iconIdActive: Int,
    val route: String,
    val vectorInactive: ImageVector? = null,
    val vectorActive: ImageVector? = null,
) {
    object Home : Screens(
        titleId = R.string.home,
        iconIdInactive = R.drawable.home_outlined,
        iconIdActive = R.drawable.home_filled,
        route = "home"
    )

    object Search : Screens(
        titleId = R.string.search,
        iconIdInactive = R.drawable.search,
        iconIdActive = R.drawable.search,
        route = "search_input"
    )

    object Library : Screens(
        titleId = R.string.filter_library,
        iconIdInactive = R.drawable.library_music_outlined,
        iconIdActive = R.drawable.library_music_filled,
        route = "library"
    )

    object Tools : Screens(
        titleId = R.string.tools_tab,
        iconIdInactive = R.drawable.grid_view,
        iconIdActive = R.drawable.grid_view,
        route = "tools_tab"
    )

    object Profile : Screens(
        titleId = R.string.profile,
        iconIdInactive = R.drawable.ic_profile_outlined,
        iconIdActive = R.drawable.ic_profile_filled,
        route = "profile"
    )

    object StoryHome : Screens(
        titleId = R.string.tab_story_home,
        iconIdInactive = R.drawable.home_outlined,
        iconIdActive = R.drawable.home_filled,
        route = "story_home",
        vectorInactive = Icons.Outlined.AutoStories,
        vectorActive = Icons.Rounded.AutoStories,
    )

    object StorySchedule : Screens(
        titleId = R.string.tab_story_schedule,
        iconIdInactive = R.drawable.grid_view,
        iconIdActive = R.drawable.grid_view,
        route = "story_schedule",
        vectorInactive = Icons.Outlined.Explore,
        vectorActive = Icons.Rounded.Explore,
    )

    object StorySearch : Screens(
        titleId = R.string.tab_story_search,
        iconIdInactive = R.drawable.search,
        iconIdActive = R.drawable.search,
        route = "story_search",
        vectorInactive = Icons.Rounded.Search,
        vectorActive = Icons.Rounded.Search,
    )

    object StoryLibrary : Screens(
        titleId = R.string.tab_story_library,
        iconIdInactive = R.drawable.favorite_border,
        iconIdActive = R.drawable.favorite,
        route = "story_library",
        vectorInactive = Icons.Outlined.BookmarkBorder,
        vectorActive = Icons.Rounded.Bookmark,
    )

    object TemplateHome : Screens(
        titleId = R.string.tab_template_home,
        iconIdInactive = R.drawable.grid_view,
        iconIdActive = R.drawable.grid_view,
        route = "template_home",
        vectorInactive = Icons.Outlined.Movie,
        vectorActive = Icons.Rounded.Movie,
    )

    object TemplateEditor : Screens(
        titleId = R.string.tab_template_editor,
        iconIdInactive = R.drawable.search,
        iconIdActive = R.drawable.search,
        route = "template_editor",
        vectorInactive = Icons.Outlined.Edit,
        vectorActive = Icons.Rounded.Edit,
    )

    companion object {
        val TemplateScreens = listOf(TemplateHome, TemplateEditor)
        val MainScreens = listOf(Home, Search, Library, Tools, Profile)
        val StoryScreens = listOf(StoryHome, StorySchedule, StorySearch, StoryLibrary)
    }
}
