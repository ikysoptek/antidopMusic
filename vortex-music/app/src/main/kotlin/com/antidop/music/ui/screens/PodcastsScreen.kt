/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.antidop.music.R
import com.antidop.music.ui.component.YouTubeListItem
import com.antidop.innertube.YouTube
import com.antidop.innertube.pages.RelatedPage
import com.antidop.innertube.PodcastsPage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PodcastsViewModel @Inject constructor(
    @ApplicationContext val context: Context,
) : ViewModel() {
    val podcastsPage = MutableStateFlow<PodcastsPage?>(null)
    val isLoading = MutableStateFlow(true)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            loadPodcasts()
        }
    }

    private suspend fun loadPodcasts() {
        isLoading.value = true
        YouTube.podcasts().onSuccess { page ->
            podcastsPage.value = page
        }
        isLoading.value = false
    }

    fun refresh() = viewModelScope.launch(Dispatchers.IO) { loadPodcasts() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior?,
    viewModel: PodcastsViewModel = hiltViewModel()
) {
    val podcastsPage by viewModel.podcastsPage.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.podcasts)) },
            scrollBehavior = scrollBehavior
        )

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                podcastsPage?.featured?.forEach { section ->
                    item(key = section.title) {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    items(section.items) { item ->
                        YouTubeListItem(
                            item = item,
                            isActive = false,
                            isPlaying = false
                        )
                    }
                }
            }
        }
    }
}