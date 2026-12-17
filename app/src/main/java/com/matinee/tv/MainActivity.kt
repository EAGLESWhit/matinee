package com.matinee.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matinee.tv.data.model.EasynewsSearchTarget
import com.matinee.tv.data.model.EasynewsStream
import com.matinee.tv.data.model.MediaType
import com.matinee.tv.ui.browse.BrowseScreen
import com.matinee.tv.ui.browse.BrowseViewModel
import com.matinee.tv.ui.components.AppUpdateDialog
import com.matinee.tv.ui.components.MatineeTopBar
import com.matinee.tv.ui.components.NavTab
import com.matinee.tv.ui.detail.MovieDetailScreen
import com.matinee.tv.ui.detail.MovieDetailViewModel
import com.matinee.tv.ui.detail.TvDetailScreen
import com.matinee.tv.ui.detail.TvDetailViewModel
import com.matinee.tv.ui.home.HomeScreen
import com.matinee.tv.ui.home.HomeViewModel
import com.matinee.tv.ui.mylist.MyListScreen
import com.matinee.tv.ui.mylist.MyListViewModel
import com.matinee.tv.ui.player.PlayerLaunchRequest
import com.matinee.tv.ui.player.VideoPlayerScreen
import com.matinee.tv.ui.player.VideoPlayerViewModel
import com.matinee.tv.ui.search.SearchScreen
import com.matinee.tv.ui.search.SearchViewModel
import com.matinee.tv.ui.settings.OnboardingSettingsScreen
import com.matinee.tv.ui.settings.SettingsViewModel
import com.matinee.tv.ui.theme.MatineeColors
import com.matinee.tv.ui.theme.MatineeTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface DetailDestination {
    data class Movie(val tmdbId: Int) : DetailDestination
    data class Tv(val tmdbId: Int) : DetailDestination
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appContainer = (application as MatineeApp).container

        setContent {
            MatineeTheme {
                MatineeRoot(appContainer = appContainer)
            }
        }
    }
}

@Composable
private fun MatineeRoot(appContainer: AppContainer) {
    var initialRouteResolved by remember { mutableStateOf(false) }
    var inOnboarding by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(NavTab.HOME) }
    val detailStack = remember { mutableStateListOf<DetailDestination>() }
    var activePlayback by remember { mutableStateOf<PlayerLaunchRequest?>(null) }
    var playbackKeyNonce by remember { mutableIntStateOf(0) }

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(appContainer)
    )
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val updateDialogState by appContainer.appUpdater.dialogState.collectAsStateWithLifecycle()
    val activityContext = LocalContext.current
    val updateScope = rememberCoroutineScope()
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        val hasEasynews = appContainer.credentialManager.hasEasynewsCredentialsFlow.first()
        inOnboarding = !hasEasynews
        initialRouteResolved = true
    }

    LaunchedEffect(Unit) {
        appContainer.appUpdater.checkForUpdateOnLaunch()
    }

    if (activePlayback == null) {
        AppUpdateDialog(
            state = updateDialogState,
            onUpdateNow = { manifest ->
                updateDownloadJob?.cancel()
                updateDownloadJob = updateScope.launch {
                    appContainer.appUpdater.downloadAndInstall(activityContext, manifest)
                }
            },
            onCancelDownload = {
                updateDownloadJob?.cancel()
                updateDownloadJob = null
                appContainer.appUpdater.dismissDialog()
            },
            onDismiss = {
                appContainer.appUpdater.dismissDialog()
            }
        )
    }

    if (!initialRouteResolved) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MatineeColors.ObsidianBackground),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.matinee_logo_full),
                contentDescription = "Matinee",
                modifier = Modifier.size(180.dp),
                contentScale = ContentScale.Fit
            )
        }
        return
    }

    if (inOnboarding || !settingsState.isEasynewsConnected) {
        OnboardingSettingsScreen(
            uiState = settingsState,
            isOnboardingMode = true,
            onTestAndSaveEasynews = { user, pass ->
                settingsViewModel.testAndSaveEasynews(user, pass)
            },
            onFinishOnboarding = {
                inOnboarding = false
                selectedTab = NavTab.HOME
            },
            onDisconnectEasynews = settingsViewModel::disconnectEasynews,
            onStartTraktFlow = settingsViewModel::startTraktDeviceFlow,
            onCancelTraktFlow = settingsViewModel::cancelTraktDeviceFlow,
            onDisconnectTrakt = settingsViewModel::disconnectTrakt,
            onToggleAutoEnglishAudio = settingsViewModel::setAutoSelectEnglishAudio,
            onToggleSubtitlesOff = settingsViewModel::setSubtitlesOffByDefault,
            onSaveTmdbApiKey = settingsViewModel::saveTmdbApiKey,
            onClearTmdbApiKey = settingsViewModel::clearTmdbApiKey,
            onSaveTraktApiKeys = settingsViewModel::saveTraktApiKeys,
            onClearTraktApiKeys = settingsViewModel::clearTraktApiKeys,
            onSaveMdbListApiKey = settingsViewModel::saveMdbListApiKey,
            onClearMdbListApiKey = settingsViewModel::clearMdbListApiKey,
            onCheckForUpdates = settingsViewModel::checkForUpdates
        )
        return
    }

    // Background Letterboxd RSS + Trakt sync on launch and resume
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coroutineScope.launch {
                    appContainer.letterboxdRepository.refreshIfStale()
                }
                coroutineScope.launch {
                    appContainer.traktSyncRepository.syncFromTraktIfConnected()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val openMedia: (MediaType, Int) -> Unit = { mediaType, tmdbId ->
        val dest = when (mediaType) {
            MediaType.MOVIE -> DetailDestination.Movie(tmdbId)
            MediaType.TV -> DetailDestination.Tv(tmdbId)
        }
        detailStack.add(dest)
    }

    val startPlayback: (EasynewsSearchTarget, EasynewsStream) -> Unit = { target, stream ->
        playbackKeyNonce++
        activePlayback = PlayerLaunchRequest(target = target, stream = stream)
    }

    activePlayback?.let { request ->
        val playerViewModel: VideoPlayerViewModel = viewModel(
            key = "player_$playbackKeyNonce",
            factory = VideoPlayerViewModel.Factory(request, appContainer)
        )
        VideoPlayerScreen(
            viewModel = playerViewModel,
            onExit = { activePlayback = null }
        )
        return
    }

    BackHandler(enabled = detailStack.isNotEmpty() || selectedTab != NavTab.HOME) {
        if (detailStack.isNotEmpty()) {
            detailStack.removeAt(detailStack.lastIndex)
        } else if (selectedTab != NavTab.HOME) {
            selectedTab = NavTab.HOME
        }
    }

    val currentDetail = detailStack.lastOrNull()
    if (currentDetail != null) {
        when (currentDetail) {
            is DetailDestination.Movie -> {
                val vm: MovieDetailViewModel = viewModel(
                    key = "movie_${currentDetail.tmdbId}",
                    factory = MovieDetailViewModel.Factory(currentDetail.tmdbId, appContainer)
                )
                val state by vm.uiState.collectAsStateWithLifecycle()
                val streamSearchState by vm.streamSearchState.collectAsStateWithLifecycle()
                MovieDetailScreen(
                    uiState = state,
                    streamSearchState = streamSearchState,
                    onBack = { detailStack.removeAt(detailStack.lastIndex) },
                    onRetry = vm::load,
                    onToggleWatchlist = vm::toggleWatchlist,
                    onSaveRating = vm::setUserRating,
                    onClearRating = vm::clearUserRating,
                    onPlayClick = vm::playBestStream,
                    onChooseSourceClick = vm::openChooseSource,
                    onSelectStream = vm::selectStream,
                    onStartPlayback = startPlayback,
                    onRetryStreamSearch = vm::retryStreamSearch,
                    onDismissStreamSearch = vm::dismissStreamSearch
                )
            }
            is DetailDestination.Tv -> {
                val vm: TvDetailViewModel = viewModel(
                    key = "tv_${currentDetail.tmdbId}",
                    factory = TvDetailViewModel.Factory(currentDetail.tmdbId, appContainer)
                )
                val state by vm.uiState.collectAsStateWithLifecycle()
                val streamSearchState by vm.streamSearchState.collectAsStateWithLifecycle()
                TvDetailScreen(
                    uiState = state,
                    streamSearchState = streamSearchState,
                    onBack = { detailStack.removeAt(detailStack.lastIndex) },
                    onRetry = vm::load,
                    onSelectSeason = vm::selectSeason,
                    onToggleWatchlist = vm::toggleWatchlist,
                    onSaveRating = vm::setUserRating,
                    onClearRating = vm::clearUserRating,
                    onPlayEpisodeClick = vm::playEpisodeBestStream,
                    onChooseEpisodeSourceClick = vm::openEpisodeChooseSource,
                    onSelectStream = vm::selectStream,
                    onStartPlayback = startPlayback,
                    onRetryStreamSearch = vm::retryStreamSearch,
                    onDismissStreamSearch = vm::dismissStreamSearch
                )
            }
        }
        return
    }

    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory(appContainer))
    val moviesBrowseViewModel: BrowseViewModel = viewModel(
        key = "browse_movies",
        factory = BrowseViewModel.Factory(MediaType.MOVIE, appContainer)
    )
    val tvBrowseViewModel: BrowseViewModel = viewModel(
        key = "browse_tv",
        factory = BrowseViewModel.Factory(MediaType.TV, appContainer)
    )
    val myListViewModel: MyListViewModel = viewModel(factory = MyListViewModel.Factory(appContainer))
    val searchViewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory(appContainer))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MatineeColors.ObsidianBackground)
    ) {
        MatineeTopBar(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it }
        )

        when (selectedTab) {
            NavTab.HOME -> {
                val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                val streamSearchState by homeViewModel.streamSearchState.collectAsStateWithLifecycle()
                HomeScreen(
                    uiState = homeState,
                    streamSearchState = streamSearchState,
                    onRetry = homeViewModel::loadHome,
                    onToggleHeroWatchlist = homeViewModel::toggleHeroWatchlist,
                    onPlayHeroClick = homeViewModel::playHeroBestStream,
                    onChooseHeroSourceClick = homeViewModel::openHeroChooseSource,
                    onSelectStream = homeViewModel::selectStream,
                    onStartPlayback = startPlayback,
                    onRetryStreamSearch = homeViewModel::retryStreamSearch,
                    onDismissStreamSearch = homeViewModel::dismissStreamSearch,
                    onOpenMedia = openMedia,
                    modifier = Modifier.weight(1f)
                )
            }

            NavTab.MOVIES -> {
                val state by moviesBrowseViewModel.uiState.collectAsStateWithLifecycle()
                BrowseScreen(
                    uiState = state,
                    onSelectGenre = moviesBrowseViewModel::selectGenre,
                    onLoadMore = moviesBrowseViewModel::loadMore,
                    onOpenMedia = openMedia,
                    modifier = Modifier.weight(1f)
                )
            }

            NavTab.TV_SHOWS -> {
                val state by tvBrowseViewModel.uiState.collectAsStateWithLifecycle()
                BrowseScreen(
                    uiState = state,
                    onSelectGenre = tvBrowseViewModel::selectGenre,
                    onLoadMore = tvBrowseViewModel::loadMore,
                    onOpenMedia = openMedia,
                    modifier = Modifier.weight(1f)
                )
            }

            NavTab.MY_LIST -> {
                val state by myListViewModel.uiState.collectAsStateWithLifecycle()
                MyListScreen(
                    uiState = state,
                    onSelectFilter = myListViewModel::selectFilter,
                    onOpenMedia = openMedia,
                    modifier = Modifier.weight(1f)
                )
            }

            NavTab.SEARCH -> {
                val state by searchViewModel.uiState.collectAsStateWithLifecycle()
                SearchScreen(
                    uiState = state,
                    onQueryChange = searchViewModel::onQueryChanged,
                    onSubmitSearch = searchViewModel::submitSearchNow,
                    onOpenMedia = openMedia,
                    modifier = Modifier.weight(1f)
                )
            }

            NavTab.SETTINGS -> {
                OnboardingSettingsScreen(
                    uiState = settingsState,
                    isOnboardingMode = false,
                    onTestAndSaveEasynews = { user, pass ->
                        settingsViewModel.testAndSaveEasynews(user, pass)
                    },
                    onDisconnectEasynews = settingsViewModel::disconnectEasynews,
                    onStartTraktFlow = settingsViewModel::startTraktDeviceFlow,
                    onCancelTraktFlow = settingsViewModel::cancelTraktDeviceFlow,
                    onDisconnectTrakt = settingsViewModel::disconnectTrakt,
                    onToggleAutoEnglishAudio = settingsViewModel::setAutoSelectEnglishAudio,
                    onToggleSubtitlesOff = settingsViewModel::setSubtitlesOffByDefault,
                    onSaveTmdbApiKey = settingsViewModel::saveTmdbApiKey,
                    onClearTmdbApiKey = settingsViewModel::clearTmdbApiKey,
                    onSaveTraktApiKeys = settingsViewModel::saveTraktApiKeys,
                    onClearTraktApiKeys = settingsViewModel::clearTraktApiKeys,
                    onSaveMdbListApiKey = settingsViewModel::saveMdbListApiKey,
                    onClearMdbListApiKey = settingsViewModel::clearMdbListApiKey,
                    onCheckForUpdates = settingsViewModel::checkForUpdates,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
