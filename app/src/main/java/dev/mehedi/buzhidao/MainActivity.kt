package dev.mehedi.buzhidao

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.mehedi.buzhidao.media.SpotifyAlbumItem
import dev.mehedi.buzhidao.media.SpotifyArtistItem
import dev.mehedi.buzhidao.media.SpotifyMediaBridge
import dev.mehedi.buzhidao.media.SpotifyPlaylistItem
import dev.mehedi.buzhidao.media.SpotifySearchResult
import dev.mehedi.buzhidao.media.SpotifyTrackItem
import dev.mehedi.buzhidao.media.SpotifyWebApi
import dev.mehedi.buzhidao.system.BuzhidaoDeviceAdminReceiver
import dev.mehedi.buzhidao.system.ChassisFinish
import dev.mehedi.buzhidao.system.ClickFeedback
import dev.mehedi.buzhidao.system.StickerPreset
import dev.mehedi.buzhidao.system.SystemController
import dev.mehedi.buzhidao.ui.AboutScreen
import dev.mehedi.buzhidao.ui.BrightnessScreen
import dev.mehedi.buzhidao.ui.ClickWheel
import dev.mehedi.buzhidao.ui.IPOD_SEARCH_KEYS
import dev.mehedi.buzhidao.ui.IpodColors
import dev.mehedi.buzhidao.ui.IpodLcdFrame
import dev.mehedi.buzhidao.ui.IpodRoute
import dev.mehedi.buzhidao.ui.IpodSearchScreen
import dev.mehedi.buzhidao.ui.LibraryListScreen
import dev.mehedi.buzhidao.ui.LibraryRowItem
import dev.mehedi.buzhidao.ui.MenuListPane
import dev.mehedi.buzhidao.ui.MenuRowItem
import dev.mehedi.buzhidao.ui.NowPlayingOverlayMode
import dev.mehedi.buzhidao.ui.NowPlayingScreen
import dev.mehedi.buzhidao.ui.SearchFocusMode
import dev.mehedi.buzhidao.ui.SplitHomeMenuScreen
import dev.mehedi.buzhidao.ui.StickerEditorLcdScreen
import dev.mehedi.buzhidao.ui.StickerOverlayLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var mediaBridge: SpotifyMediaBridge
    private lateinit var spotifyApi: SpotifyWebApi
    private lateinit var systemController: SystemController
    private lateinit var clickFeedback: ClickFeedback
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName

    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val hardwareVolumeEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()

        mediaBridge = SpotifyMediaBridge(this)
        spotifyApi = SpotifyWebApi(this)
        systemController = SystemController(this)
        clickFeedback = ClickFeedback(this)
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, BuzhidaoDeviceAdminReceiver::class.java)
        configureDeviceOwnerLockTask()
        handleOAuthIntent(intent)

        setContent {
            BuzhidaoApp(
                mediaBridge = mediaBridge,
                spotifyApi = spotifyApi,
                systemController = systemController,
                clickFeedback = clickFeedback,
                hardwareVolumeEvents = hardwareVolumeEvents,
                onLaunchExternalApp = { launchAction ->
                    exitLockTaskIfActive()
                    launchAction()
                },
                onKioskSettingChanged = { enabled ->
                    if (enabled) enterLockTaskIfAllowed() else exitLockTaskIfActive()
                },
                onStartSpotifySignIn = {
                    val url = spotifyApi.buildAuthorizeUrl()
                    exitLockTaskIfActive()
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "buzhidao" && data.host == "callback") {
            val code = data.getQueryParameter("code")
            if (!code.isNullOrBlank()) {
                activityScope.launch {
                    spotifyApi.exchangeAuthorizationCode(code, "buzhidao://callback")
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        mediaBridge.start()
        spotifyApi.reloadAuthState()
        systemController.start()
        if (systemController.settings.value.kioskLockEnabled) {
            enterLockTaskIfAllowed()
        }
    }

    private fun configureDeviceOwnerLockTask() {
        if (!dpm.isDeviceOwnerApp(packageName)) return
        runCatching {
            dpm.setLockTaskPackages(adminComponent, arrayOf(packageName))
            dpm.setLockTaskFeatures(adminComponent, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            dpm.setStatusBarDisabled(adminComponent, true)
        }
    }

    private fun enterLockTaskIfAllowed() {
        if (!dpm.isLockTaskPermitted(packageName)) return
        if (dpm.isDeviceOwnerApp(packageName)) {
            runCatching { dpm.setStatusBarDisabled(adminComponent, true) }
        }
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE) {
            runCatching { startLockTask() }
        }
    }

    private fun exitLockTaskIfActive() {
        if (dpm.isDeviceOwnerApp(packageName)) {
            runCatching { dpm.setStatusBarDisabled(adminComponent, false) }
        }
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            runCatching { stopLockTask() }
        }
    }

    override fun onPause() {
        super.onPause()
        mediaBridge.stop()
        systemController.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        activityScope.cancel()
        clickFeedback.release()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveFullscreen()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                systemController.stepVolume(1)
                hardwareVolumeEvents.tryEmit(1)
                true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                systemController.stepVolume(-1)
                hardwareVolumeEvents.tryEmit(-1)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

private data class NavEntry(
    val route: IpodRoute,
    val selectedIndex: Int = 0,
    val titleOverride: String? = null,
)

private sealed class SearchHit {
    data class Track(val item: SpotifyTrackItem) : SearchHit()
    data class Album(val item: SpotifyAlbumItem) : SearchHit()
    data class Artist(val item: SpotifyArtistItem) : SearchHit()
    data class Playlist(val item: SpotifyPlaylistItem) : SearchHit()
}

@Composable
private fun BuzhidaoApp(
    mediaBridge: SpotifyMediaBridge,
    spotifyApi: SpotifyWebApi,
    systemController: SystemController,
    clickFeedback: ClickFeedback,
    hardwareVolumeEvents: MutableSharedFlow<Int>,
    onLaunchExternalApp: (() -> Unit) -> Unit,
    onKioskSettingChanged: (Boolean) -> Unit,
    onStartSpotifySignIn: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val nowPlaying by mediaBridge.state.collectAsState()
    val spotifyAuth by spotifyApi.authState.collectAsState()
    val battery by systemController.battery.collectAsState()
    val wifi by systemController.wifi.collectAsState()
    val bluetooth by systemController.bluetooth.collectAsState()
    val volume by systemController.volume.collectAsState()
    val settings by systemController.settings.collectAsState()

    val palette = IpodColors.paletteFor(settings.chassisFinish)

    val navStack = remember { mutableStateListOf(NavEntry(IpodRoute.HOME, 0)) }
    val currentEntry = navStack.last()
    val currentRoute = currentEntry.route

    var overlayMode by remember { mutableStateOf(NowPlayingOverlayMode.TIMELINE) }
    var volumeOverlayNonce by remember { mutableIntStateOf(0) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }

    // Spotify Library state
    var playlists by remember { mutableStateOf<List<SpotifyPlaylistItem>>(emptyList()) }
    var selectedPlaylist by remember { mutableStateOf<SpotifyPlaylistItem?>(null) }
    var playlistTracks by remember { mutableStateOf<List<SpotifyTrackItem>>(emptyList()) }
    var likedSongs by remember { mutableStateOf<List<SpotifyTrackItem>>(emptyList()) }
    var savedAlbums by remember { mutableStateOf<List<SpotifyAlbumItem>>(emptyList()) }
    var selectedAlbum by remember { mutableStateOf<SpotifyAlbumItem?>(null) }
    var albumTracks by remember { mutableStateOf<List<SpotifyTrackItem>>(emptyList()) }
    var artists by remember { mutableStateOf<List<SpotifyArtistItem>>(emptyList()) }
    var selectedArtist by remember { mutableStateOf<SpotifyArtistItem?>(null) }
    var artistTracks by remember { mutableStateOf<List<SpotifyTrackItem>>(emptyList()) }
    var recentTracks by remember { mutableStateOf<List<SpotifyTrackItem>>(emptyList()) }

    var isLibraryLoading by remember { mutableStateOf(false) }
    var libraryError by remember { mutableStateOf<String?>(null) }

    // Search state
    var searchQuery by remember { mutableStateOf("") }
    var searchFocus by remember { mutableStateOf(SearchFocusMode.LETTERS) }
    var searchLetterIndex by remember { mutableIntStateOf(0) }
    var searchResult by remember { mutableStateOf(SpotifySearchResult()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    val flattenedSearchHits: List<SearchHit> = remember(searchResult) {
        buildList {
            searchResult.tracks.forEach { add(SearchHit.Track(it)) }
            searchResult.artists.forEach { add(SearchHit.Artist(it)) }
            searchResult.albums.forEach { add(SearchHit.Album(it)) }
            searchResult.playlists.forEach { add(SearchHit.Playlist(it)) }
        }
    }

    val searchRowItems: List<LibraryRowItem> = remember(flattenedSearchHits) {
        flattenedSearchHits.map { hit ->
            when (hit) {
                is SearchHit.Track -> LibraryRowItem(
                    id = "tr:${hit.item.id}",
                    title = hit.item.name,
                    subtitle = hit.item.artist,
                    badge = "Song",
                    imageUrl = hit.item.imageUrl,
                    hasChevron = false,
                )
                is SearchHit.Artist -> LibraryRowItem(
                    id = "ar:${hit.item.id}",
                    title = hit.item.name,
                    subtitle = if (hit.item.followers.isNotBlank()) "${hit.item.followers} followers" else "Artist",
                    badge = "Artist",
                    imageUrl = hit.item.imageUrl,
                    hasChevron = true,
                )
                is SearchHit.Album -> LibraryRowItem(
                    id = "al:${hit.item.id}",
                    title = hit.item.name,
                    subtitle = hit.item.artist,
                    badge = "Album",
                    imageUrl = hit.item.imageUrl,
                    hasChevron = true,
                )
                is SearchHit.Playlist -> LibraryRowItem(
                    id = "pl:${hit.item.id}",
                    title = hit.item.name,
                    subtitle = hit.item.owner.ifBlank { "${hit.item.trackCount} songs" },
                    badge = "List",
                    imageUrl = hit.item.imageUrl,
                    hasChevron = true,
                )
            }
        }
    }

    // Debounced live Spotify search
    LaunchedEffect(searchQuery, currentRoute) {
        if (currentRoute != IpodRoute.SEARCH) return@LaunchedEffect
        val q = searchQuery.trim()
        if (q.isBlank()) {
            searchResult = SpotifySearchResult()
            searchError = null
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        searchError = null
        delay(350L)
        spotifyApi.search(q)
            .onSuccess { res ->
                searchResult = res
                isSearching = false
            }
            .onFailure { err ->
                searchError = err.message ?: "Search failed"
                isSearching = false
            }
    }

    // Auto-load library data whenever entering a library route
    fun loadCurrentLibrary(forceRefresh: Boolean = false) {
        libraryError = null
        when (currentRoute) {
            IpodRoute.PLAYLISTS -> scope.launch {
                isLibraryLoading = true
                spotifyApi.getPlaylists(forceRefresh)
                    .onSuccess { playlists = it }
                    .onFailure { libraryError = it.message }
                isLibraryLoading = false
            }
            IpodRoute.PLAYLIST_TRACKS -> {
                val pl = selectedPlaylist ?: return
                scope.launch {
                    isLibraryLoading = true
                    spotifyApi.getPlaylistTracks(pl.id, forceRefresh)
                        .onSuccess { playlistTracks = it }
                        .onFailure { libraryError = it.message }
                    isLibraryLoading = false
                }
            }
            IpodRoute.LIKED_SONGS -> scope.launch {
                isLibraryLoading = true
                spotifyApi.getLikedSongs(forceRefresh)
                    .onSuccess { likedSongs = it }
                    .onFailure { libraryError = it.message }
                isLibraryLoading = false
            }
            IpodRoute.ALBUMS -> scope.launch {
                isLibraryLoading = true
                spotifyApi.getSavedAlbums(forceRefresh)
                    .onSuccess { savedAlbums = it }
                    .onFailure { libraryError = it.message }
                isLibraryLoading = false
            }
            IpodRoute.ALBUM_TRACKS -> {
                val al = selectedAlbum ?: return
                scope.launch {
                    isLibraryLoading = true
                    spotifyApi.getAlbumTracks(al, forceRefresh)
                        .onSuccess { albumTracks = it }
                        .onFailure { libraryError = it.message }
                    isLibraryLoading = false
                }
            }
            IpodRoute.ARTISTS -> scope.launch {
                isLibraryLoading = true
                spotifyApi.getArtists(forceRefresh)
                    .onSuccess { artists = it }
                    .onFailure { libraryError = it.message }
                isLibraryLoading = false
            }
            IpodRoute.ARTIST_TRACKS -> {
                val ar = selectedArtist ?: return
                scope.launch {
                    isLibraryLoading = true
                    spotifyApi.getArtistTopTracks(ar.id, forceRefresh)
                        .onSuccess { artistTracks = it }
                        .onFailure { libraryError = it.message }
                    isLibraryLoading = false
                }
            }
            IpodRoute.RECENTLY_PLAYED -> scope.launch {
                isLibraryLoading = true
                spotifyApi.getRecentlyPlayed(forceRefresh)
                    .onSuccess { recentTracks = it }
                    .onFailure { libraryError = it.message }
                isLibraryLoading = false
            }
            else -> Unit
        }
    }

    LaunchedEffect(currentRoute, selectedPlaylist?.id, selectedAlbum?.id, selectedArtist?.id) {
        loadCurrentLibrary(forceRefresh = false)
    }

    // Auto-dismiss volume overlay back to timeline after 2.2s
    LaunchedEffect(volumeOverlayNonce) {
        if (volumeOverlayNonce > 0 && overlayMode == NowPlayingOverlayMode.VOLUME) {
            delay(2200L)
            if (overlayMode == NowPlayingOverlayMode.VOLUME) {
                overlayMode = NowPlayingOverlayMode.TIMELINE
            }
        }
    }

    // Reflect physical volume buttons in Now Playing overlay
    LaunchedEffect(Unit) {
        hardwareVolumeEvents.collect {
            if (currentRoute == IpodRoute.NOW_PLAYING) {
                overlayMode = NowPlayingOverlayMode.VOLUME
                volumeOverlayNonce++
            }
        }
    }

    fun pushRoute(route: IpodRoute, initialIndex: Int = 0, titleOverride: String? = null) {
        overlayMode = NowPlayingOverlayMode.TIMELINE
        if (route != IpodRoute.STICKER_EDITOR) selectedStickerId = null
        navStack.add(NavEntry(route, initialIndex, titleOverride))
    }

    fun popRoute() {
        if (navStack.size > 1) {
            overlayMode = NowPlayingOverlayMode.TIMELINE
            selectedStickerId = null
            navStack.removeAt(navStack.lastIndex)
        }
    }

    fun popToHome() {
        overlayMode = NowPlayingOverlayMode.TIMELINE
        selectedStickerId = null
        while (navStack.size > 1) {
            navStack.removeAt(navStack.lastIndex)
        }
    }

    fun setSelected(index: Int) {
        navStack[navStack.lastIndex] = currentEntry.copy(selectedIndex = index)
    }

    fun playAndShowNowPlaying(
        contextUri: String? = null,
        uris: List<String>? = null,
        offsetUri: String? = null,
        shuffle: Boolean? = null,
    ) {
        scope.launch {
            spotifyApi.play(contextUri = contextUri, uris = uris, offsetUri = offsetUri, shuffle = shuffle)
        }
        pushRoute(IpodRoute.NOW_PLAYING)
    }

    BackHandler(enabled = navStack.size > 1) {
        popRoute()
    }

    val homeItems = remember(nowPlaying.hasSession, nowPlaying.isPlaying, bluetooth.enabled, wifi.connected) {
        listOf(
            MenuRowItem("music", "Music"),
            MenuRowItem("now_playing", "Now Playing"),
            MenuRowItem("search", "Search"),
            MenuRowItem("bluetooth", "Bluetooth"),
            MenuRowItem("wifi", "Wi-Fi"),
            MenuRowItem("settings", "Settings"),
        )
    }

    val musicMenuItems = remember {
        listOf(
            MenuRowItem("playlists", "Playlists"),
            MenuRowItem("liked_songs", "Liked Songs"),
            MenuRowItem("albums", "Albums"),
            MenuRowItem("artists", "Artists"),
            MenuRowItem("recent", "Recently Played"),
            MenuRowItem("search", "Search"),
            MenuRowItem("playback", "Playback Controls"),
            MenuRowItem("spotify", "Open Spotify App"),
        )
    }

    val playbackItems = remember(nowPlaying) {
        buildList {
            add(MenuRowItem("play_pause", if (nowPlaying.isPlaying) "Pause" else "Play", hasChevron = false))
            add(MenuRowItem("next_track", "Next Track", hasChevron = false))
            add(MenuRowItem("prev_track", "Previous Track", hasChevron = false))
            nowPlaying.customActions.forEach { act ->
                add(MenuRowItem("custom:${act.action}", act.name, hasChevron = false))
            }
            add(MenuRowItem("open_spotify", "Open Spotify App", hasChevron = true))
        }
    }

    val bluetoothItems = remember(bluetooth) {
        buildList {
            add(
                MenuRowItem(
                    id = "bt_toggle",
                    title = "Bluetooth",
                    value = if (bluetooth.enabled) "On" else "Off",
                    hasChevron = false,
                )
            )
            add(MenuRowItem("bt_pair", "Pair / Manage Devices", hasChevron = true))
            bluetooth.pairedDevices.forEach { dev ->
                add(
                    MenuRowItem(
                        id = "bt_dev:${dev.address}",
                        title = dev.name,
                        value = if (dev.isConnected) "Connected" else "Paired",
                        hasChevron = false,
                    )
                )
            }
        }
    }

    val wifiItems = remember(wifi) {
        listOf(
            MenuRowItem("wifi_toggle", "Wi-Fi", value = if (wifi.enabled) "On" else "Off", hasChevron = false),
            MenuRowItem("wifi_net", "Network", value = wifi.ssid, hasChevron = false),
            MenuRowItem(
                "wifi_speed",
                "Link Speed",
                value = if (wifi.connected) "${wifi.linkSpeedMbps} Mbps" else "—",
                hasChevron = false,
            ),
            MenuRowItem("wifi_pick", "Choose Wi-Fi Network", hasChevron = true),
        )
    }

    val settingsItems = remember(settings, nowPlaying.listenerPermissionGranted, spotifyAuth) {
        listOf(
            MenuRowItem(
                "chassis_colors",
                "Chassis Color",
                value = settings.chassisFinish.label,
                swatchColor = IpodColors.paletteFor(settings.chassisFinish).bodyMid,
            ),
            MenuRowItem(
                "stickers_menu",
                "Stickers",
                value = if (settings.stickers.isEmpty()) "None" else "${settings.stickers.size} placed",
            ),
            MenuRowItem(
                "spotify_account",
                "Spotify Library",
                value = if (spotifyAuth.isSignedIn) spotifyAuth.displayName.ifBlank { "Linked" } else "Sign In",
                hasChevron = !spotifyAuth.isSignedIn,
            ),
            MenuRowItem("brightness", "Brightness", value = "${settings.brightnessPercent}%"),
            MenuRowItem("notch_mask", "Notch Mask", value = if (settings.notchBlackMask) "Black" else "Chassis", hasChevron = false),
            MenuRowItem("kiosk_lock", "Hide Android UI", value = if (settings.kioskLockEnabled) "Locked" else "Off", hasChevron = false),
            MenuRowItem("haptics", "Wheel Haptics", value = if (settings.hapticsEnabled) "On" else "Off", hasChevron = false),
            MenuRowItem("clicker", "Clicker Sound", value = if (settings.clickerSoundEnabled) "On" else "Off", hasChevron = false),
            MenuRowItem("sensitivity", "Wheel Speed", value = settings.wheelSensitivity.label, hasChevron = false),
            MenuRowItem(
                "media_bridge",
                "Spotify Bridge",
                value = if (nowPlaying.listenerPermissionGranted) "Active" else "Enable",
                hasChevron = !nowPlaying.listenerPermissionGranted,
            ),
            MenuRowItem("about", "About iPod"),
            MenuRowItem("android_settings", "Android Settings"),
        )
    }

    val chassisColorItems = remember(settings.chassisFinish) {
        ChassisFinish.entries.map { finish ->
            MenuRowItem(
                id = "finish:${finish.name}",
                title = finish.label,
                value = if (finish == settings.chassisFinish) "✓" else null,
                hasChevron = false,
                swatchColor = IpodColors.paletteFor(finish).bodyMid,
            )
        }
    }

    val stickerMenuItems = remember(settings.stickers.size) {
        buildList {
            add(MenuRowItem("sticker_edit", "Edit / Add Stickers", value = "${settings.stickers.size}", hasChevron = true))
            StickerPreset.entries.forEach { preset ->
                add(MenuRowItem("preset:${preset.name}", preset.label, hasChevron = false))
            }
        }
    }

    // Build LibraryRowItems for library routes
    val libraryRowItems: List<LibraryRowItem> = when (currentRoute) {
        IpodRoute.PLAYLISTS -> playlists.map { pl ->
            LibraryRowItem(
                id = pl.id,
                title = pl.name,
                subtitle = "${pl.trackCount} songs" + if (pl.owner.isNotBlank()) " • ${pl.owner}" else "",
                imageUrl = pl.imageUrl,
                hasChevron = true,
            )
        }
        IpodRoute.PLAYLIST_TRACKS -> buildList {
            if (selectedPlaylist != null && playlistTracks.isNotEmpty()) {
                add(LibraryRowItem("shuffle_all", "Shuffle Playlist", subtitle = "${playlistTracks.size} songs", hasChevron = false))
            }
            playlistTracks.forEach { tr ->
                add(LibraryRowItem(tr.id, tr.name, subtitle = tr.artist, imageUrl = tr.imageUrl, hasChevron = false))
            }
        }
        IpodRoute.LIKED_SONGS -> buildList {
            if (likedSongs.isNotEmpty()) {
                add(LibraryRowItem("shuffle_liked", "Shuffle Liked Songs", subtitle = "${likedSongs.size} songs", hasChevron = false))
            }
            likedSongs.forEach { tr ->
                add(LibraryRowItem(tr.id, tr.name, subtitle = tr.artist, imageUrl = tr.imageUrl, hasChevron = false))
            }
        }
        IpodRoute.ALBUMS -> savedAlbums.map { al ->
            LibraryRowItem(
                id = al.id,
                title = al.name,
                subtitle = al.artist + if (al.year.isNotBlank()) " • ${al.year}" else "",
                imageUrl = al.imageUrl,
                hasChevron = true,
            )
        }
        IpodRoute.ALBUM_TRACKS -> buildList {
            if (selectedAlbum != null && albumTracks.isNotEmpty()) {
                add(LibraryRowItem("play_album", "Play Album", subtitle = "${albumTracks.size} tracks", hasChevron = false))
            }
            albumTracks.forEachIndexed { i, tr ->
                add(LibraryRowItem(tr.id, "${i + 1}. ${tr.name}", subtitle = tr.artist, hasChevron = false))
            }
        }
        IpodRoute.ARTISTS -> artists.map { ar ->
            LibraryRowItem(
                id = ar.id,
                title = ar.name,
                subtitle = if (ar.followers.isNotBlank()) "${ar.followers} followers" else "Artist",
                imageUrl = ar.imageUrl,
                hasChevron = true,
            )
        }
        IpodRoute.ARTIST_TRACKS -> artistTracks.map { tr ->
            LibraryRowItem(
                id = tr.id,
                title = tr.name,
                subtitle = tr.album,
                imageUrl = tr.imageUrl,
                hasChevron = false,
            )
        }
        IpodRoute.RECENTLY_PLAYED -> recentTracks.map { tr ->
            LibraryRowItem(
                id = tr.id,
                title = tr.name,
                subtitle = tr.artist,
                imageUrl = tr.imageUrl,
                hasChevron = false,
            )
        }
        else -> emptyList()
    }

    val activeMenuList: List<MenuRowItem> = when (currentRoute) {
        IpodRoute.HOME -> homeItems
        IpodRoute.MUSIC -> musicMenuItems
        IpodRoute.PLAYBACK -> playbackItems
        IpodRoute.BLUETOOTH -> bluetoothItems
        IpodRoute.WIFI -> wifiItems
        IpodRoute.SETTINGS -> settingsItems
        IpodRoute.CHASSIS_COLORS -> chassisColorItems
        IpodRoute.STICKERS -> stickerMenuItems
        else -> emptyList()
    }

    val isLibraryRoute = currentRoute in setOf(
        IpodRoute.PLAYLISTS,
        IpodRoute.PLAYLIST_TRACKS,
        IpodRoute.LIKED_SONGS,
        IpodRoute.ALBUMS,
        IpodRoute.ALBUM_TRACKS,
        IpodRoute.ARTISTS,
        IpodRoute.ARTIST_TRACKS,
        IpodRoute.RECENTLY_PLAYED,
    )

    val listSize = when {
        currentRoute == IpodRoute.SEARCH -> searchRowItems.size
        isLibraryRoute -> libraryRowItems.size
        else -> activeMenuList.size
    }

    val safeIndex = if (listSize > 0) currentEntry.selectedIndex.coerceIn(0, listSize - 1) else 0

    fun executeLibrarySelection(index: Int) {
        when (currentRoute) {
            IpodRoute.PLAYLISTS -> {
                val pl = playlists.getOrNull(index) ?: return
                selectedPlaylist = pl
                playlistTracks = emptyList()
                pushRoute(IpodRoute.PLAYLIST_TRACKS, 0, pl.name)
            }
            IpodRoute.PLAYLIST_TRACKS -> {
                val pl = selectedPlaylist ?: return
                if (index == 0) {
                    playAndShowNowPlaying(contextUri = pl.uri, shuffle = true)
                } else {
                    val tr = playlistTracks.getOrNull(index - 1) ?: return
                    playAndShowNowPlaying(contextUri = pl.uri, offsetUri = tr.uri, shuffle = false)
                }
            }
            IpodRoute.LIKED_SONGS -> {
                if (likedSongs.isEmpty()) return
                if (index == 0) {
                    playAndShowNowPlaying(uris = likedSongs.shuffled().map { it.uri }, shuffle = false)
                } else {
                    val startIdx = (index - 1).coerceIn(0, likedSongs.lastIndex)
                    val queue = likedSongs.drop(startIdx).map { it.uri }
                    playAndShowNowPlaying(uris = queue, shuffle = false)
                }
            }
            IpodRoute.ALBUMS -> {
                val al = savedAlbums.getOrNull(index) ?: return
                selectedAlbum = al
                albumTracks = emptyList()
                pushRoute(IpodRoute.ALBUM_TRACKS, 0, al.name)
            }
            IpodRoute.ALBUM_TRACKS -> {
                val al = selectedAlbum ?: return
                if (index == 0) {
                    playAndShowNowPlaying(contextUri = al.uri, shuffle = false)
                } else {
                    val tr = albumTracks.getOrNull(index - 1) ?: return
                    playAndShowNowPlaying(contextUri = al.uri, offsetUri = tr.uri, shuffle = false)
                }
            }
            IpodRoute.ARTISTS -> {
                val ar = artists.getOrNull(index) ?: return
                selectedArtist = ar
                artistTracks = emptyList()
                pushRoute(IpodRoute.ARTIST_TRACKS, 0, ar.name)
            }
            IpodRoute.ARTIST_TRACKS -> {
                val startIdx = index.coerceIn(0, artistTracks.lastIndex)
                val queue = artistTracks.drop(startIdx).map { it.uri }
                playAndShowNowPlaying(uris = queue, shuffle = false)
            }
            IpodRoute.RECENTLY_PLAYED -> {
                val startIdx = index.coerceIn(0, recentTracks.lastIndex)
                val queue = recentTracks.drop(startIdx).map { it.uri }
                playAndShowNowPlaying(uris = queue, shuffle = false)
            }
            else -> Unit
        }
    }

    fun executeSearchSelection(index: Int) {
        val hit = flattenedSearchHits.getOrNull(index) ?: return
        when (hit) {
            is SearchHit.Track -> playAndShowNowPlaying(uris = listOf(hit.item.uri))
            is SearchHit.Album -> {
                selectedAlbum = hit.item
                albumTracks = emptyList()
                pushRoute(IpodRoute.ALBUM_TRACKS, 0, hit.item.name)
            }
            is SearchHit.Artist -> {
                selectedArtist = hit.item
                artistTracks = emptyList()
                pushRoute(IpodRoute.ARTIST_TRACKS, 0, hit.item.name)
            }
            is SearchHit.Playlist -> {
                selectedPlaylist = hit.item
                playlistTracks = emptyList()
                pushRoute(IpodRoute.PLAYLIST_TRACKS, 0, hit.item.name)
            }
        }
    }

    fun applySearchKey(keyIdx: Int) {
        val key = IPOD_SEARCH_KEYS.getOrNull(keyIdx) ?: return
        when (key) {
            "␣" -> searchQuery += " "
            "⌫" -> if (searchQuery.isNotEmpty()) searchQuery = searchQuery.dropLast(1)
            "CLR" -> searchQuery = ""
            else -> searchQuery += key.lowercase()
        }
    }

    fun executeMenuItem(item: MenuRowItem) {
        when (item.id) {
            "music" -> pushRoute(IpodRoute.MUSIC)
            "playlists" -> pushRoute(IpodRoute.PLAYLISTS)
            "liked_songs" -> pushRoute(IpodRoute.LIKED_SONGS)
            "albums" -> pushRoute(IpodRoute.ALBUMS)
            "artists" -> pushRoute(IpodRoute.ARTISTS)
            "recent" -> pushRoute(IpodRoute.RECENTLY_PLAYED)
            "search" -> {
                searchFocus = SearchFocusMode.LETTERS
                pushRoute(IpodRoute.SEARCH)
            }
            "now_playing" -> pushRoute(IpodRoute.NOW_PLAYING)
            "spotify", "open_spotify" -> onLaunchExternalApp { mediaBridge.openSpotify() }
            "playback" -> pushRoute(IpodRoute.PLAYBACK)
            "bluetooth" -> {
                systemController.refreshBluetooth()
                pushRoute(IpodRoute.BLUETOOTH)
            }
            "wifi" -> {
                systemController.refreshWifi()
                pushRoute(IpodRoute.WIFI)
            }
            "settings" -> pushRoute(IpodRoute.SETTINGS)

            "play_pause" -> mediaBridge.playPause()
            "next_track" -> mediaBridge.next()
            "prev_track" -> mediaBridge.previous()

            "bt_toggle" -> systemController.toggleBluetooth()
            "bt_pair" -> onLaunchExternalApp { systemController.openBluetoothSettings() }

            "wifi_toggle" -> systemController.toggleWifi()
            "wifi_pick" -> onLaunchExternalApp { systemController.openWifiSettings() }

            "chassis_colors" -> {
                val curIdx = ChassisFinish.entries.indexOf(settings.chassisFinish).coerceAtLeast(0)
                pushRoute(IpodRoute.CHASSIS_COLORS, curIdx)
            }
            "stickers_menu" -> pushRoute(IpodRoute.STICKERS)
            "sticker_edit" -> {
                selectedStickerId = settings.stickers.lastOrNull()?.id
                pushRoute(IpodRoute.STICKER_EDITOR)
            }
            "spotify_account" -> {
                if (spotifyAuth.isSignedIn) {
                    spotifyApi.clearCaches()
                } else {
                    onStartSpotifySignIn()
                }
            }
            "brightness" -> pushRoute(IpodRoute.BRIGHTNESS)
            "notch_mask" -> systemController.toggleNotchBlackMask()
            "kiosk_lock" -> {
                systemController.toggleKioskLock()
                onKioskSettingChanged(systemController.settings.value.kioskLockEnabled)
            }
            "haptics" -> systemController.toggleHaptics()
            "clicker" -> systemController.toggleClickerSound()
            "sensitivity" -> systemController.cycleSensitivity()
            "media_bridge" -> {
                if (!nowPlaying.listenerPermissionGranted) {
                    onLaunchExternalApp { systemController.openNotificationListenerSettings() }
                } else {
                    mediaBridge.refreshSessions()
                }
            }
            "about" -> pushRoute(IpodRoute.ABOUT)
            "android_settings" -> onLaunchExternalApp { systemController.openAndroidSettings() }

            else -> {
                when {
                    item.id.startsWith("finish:") -> {
                        val finish = ChassisFinish.entries.firstOrNull {
                            it.name == item.id.removePrefix("finish:")
                        }
                        if (finish != null) {
                            systemController.setChassisFinish(finish)
                            popRoute()
                        }
                    }
                    item.id.startsWith("preset:") -> {
                        val preset = StickerPreset.entries.firstOrNull {
                            it.name == item.id.removePrefix("preset:")
                        }
                        if (preset != null) {
                            systemController.applyStickerPreset(preset)
                        }
                    }
                    item.id.startsWith("custom:") -> {
                        mediaBridge.triggerCustomAction(item.id.removePrefix("custom:"))
                    }
                    item.id.startsWith("bt_dev:") -> {
                        onLaunchExternalApp { systemController.openBluetoothSettings() }
                    }
                }
            }
        }
    }

    val screenTitle = currentEntry.titleOverride ?: when (currentRoute) {
        IpodRoute.HOME -> "iPod"
        IpodRoute.MUSIC -> "Music"
        IpodRoute.PLAYLISTS -> "Playlists"
        IpodRoute.PLAYLIST_TRACKS -> "Playlist"
        IpodRoute.LIKED_SONGS -> "Liked Songs"
        IpodRoute.ALBUMS -> "Albums"
        IpodRoute.ALBUM_TRACKS -> "Album"
        IpodRoute.ARTISTS -> "Artists"
        IpodRoute.ARTIST_TRACKS -> "Artist"
        IpodRoute.RECENTLY_PLAYED -> "Recently Played"
        IpodRoute.SEARCH -> "Search"
        IpodRoute.NOW_PLAYING -> "Now Playing"
        IpodRoute.PLAYBACK -> "Playback"
        IpodRoute.BLUETOOTH -> "Bluetooth"
        IpodRoute.WIFI -> "Wi-Fi"
        IpodRoute.SETTINGS -> "Settings"
        IpodRoute.CHASSIS_COLORS -> "Chassis Color"
        IpodRoute.STICKERS -> "Stickers"
        IpodRoute.STICKER_EDITOR -> "Edit Stickers"
        IpodRoute.BRIGHTNESS -> "Brightness"
        IpodRoute.ABOUT -> "About"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bodyHorizontalBrush)
            .background(palette.bodyVerticalSheenBrush)
    ) {
        if (settings.notchBlackMask) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Color.Black)
                    .align(Alignment.TopCenter)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 14.dp, top = 62.dp, bottom = 14.dp),
        ) {
            // Top Half: Recessed iPod Classic Colour LCD
            IpodLcdFrame(
                palette = palette,
                title = screenTitle,
                isPlaying = nowPlaying.isPlaying,
                battery = battery,
                wifi = wifi,
                bluetooth = bluetooth,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.47f),
            ) {
                when {
                    currentRoute == IpodRoute.HOME -> SplitHomeMenuScreen(
                        items = homeItems,
                        selectedIndex = safeIndex,
                        nowPlaying = nowPlaying,
                        wifi = wifi,
                        bluetooth = bluetooth,
                        battery = battery,
                        settings = settings,
                        onItemTap = { idx ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            if (idx == safeIndex) {
                                executeMenuItem(homeItems[idx])
                            } else {
                                setSelected(idx)
                            }
                        },
                    )

                    currentRoute == IpodRoute.NOW_PLAYING -> NowPlayingScreen(
                        nowPlaying = nowPlaying,
                        volume = volume,
                        overlayMode = overlayMode,
                        bluetooth = bluetooth,
                    )

                    currentRoute == IpodRoute.SEARCH -> IpodSearchScreen(
                        query = searchQuery,
                        focusMode = searchFocus,
                        letterIndex = searchLetterIndex,
                        resultItems = searchRowItems,
                        selectedResultIndex = safeIndex,
                        isSearching = isSearching,
                        errorMessage = searchError,
                        onQueryChange = { q ->
                            searchQuery = q
                            setSelected(0)
                        },
                        onLetterTap = { idx ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            searchFocus = SearchFocusMode.LETTERS
                            searchLetterIndex = idx
                            applySearchKey(idx)
                        },
                        onFocusModeChange = { mode ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            searchFocus = mode
                        },
                        onResultTap = { idx ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            searchFocus = SearchFocusMode.RESULTS
                            if (idx == safeIndex) {
                                executeSearchSelection(idx)
                            } else {
                                setSelected(idx)
                            }
                        },
                    )

                    isLibraryRoute -> LibraryListScreen(
                        items = libraryRowItems,
                        selectedIndex = safeIndex,
                        isLoading = isLibraryLoading,
                        errorMessage = libraryError,
                        emptyMessage = "No items found in Spotify",
                        onItemTap = { idx ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            if (idx == safeIndex) {
                                executeLibrarySelection(idx)
                            } else {
                                setSelected(idx)
                            }
                        },
                        onRetry = { loadCurrentLibrary(forceRefresh = true) },
                    )

                    currentRoute == IpodRoute.STICKER_EDITOR -> StickerEditorLcdScreen(
                        stickers = settings.stickers,
                        selectedStickerId = selectedStickerId,
                        onAddSticker = { kind ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            selectedStickerId = systemController.addSticker(kind)
                        },
                        onRotateSelected = { delta ->
                            selectedStickerId?.let { id ->
                                clickFeedback.wheelTick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                                systemController.rotateSticker(id, delta)
                            }
                        },
                        onScaleSelected = { delta ->
                            selectedStickerId?.let { id ->
                                clickFeedback.wheelTick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                                systemController.scaleSticker(id, delta)
                            }
                        },
                        onDeleteSelected = {
                            selectedStickerId?.let { id ->
                                clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                                systemController.removeSticker(id)
                                selectedStickerId = systemController.settings.value.stickers.lastOrNull()?.id
                            }
                        },
                        onClearAll = {
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            systemController.clearStickers()
                            selectedStickerId = null
                        },
                        onDone = {
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            popRoute()
                        },
                    )

                    currentRoute == IpodRoute.BRIGHTNESS -> BrightnessScreen(
                        brightnessPercent = settings.brightnessPercent,
                    )

                    currentRoute == IpodRoute.ABOUT -> AboutScreen(
                        storageSummary = systemController.storageSummary(),
                        battery = battery,
                        wifi = wifi,
                        bluetooth = bluetooth,
                    )

                    else -> MenuListPane(
                        items = activeMenuList,
                        selectedIndex = safeIndex,
                        onItemTap = { idx ->
                            clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                            if (idx == safeIndex) {
                                executeMenuItem(activeMenuList[idx])
                            } else {
                                setSelected(idx)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Bottom Half: Brushed Aluminum Chassis + Circular Click Wheel
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.53f)
                    .systemGestureExclusion(),
            ) {
                ClickWheel(
                    palette = palette,
                    degreesPerTick = settings.wheelSensitivity.degreesPerTick,
                    onScrollStep = { dir ->
                        clickFeedback.wheelTick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        when (currentRoute) {
                            IpodRoute.NOW_PLAYING -> {
                                if (overlayMode == NowPlayingOverlayMode.SCRUB) {
                                    mediaBridge.seekBy(dir * 5000L)
                                } else {
                                    systemController.stepVolume(dir)
                                    overlayMode = NowPlayingOverlayMode.VOLUME
                                    volumeOverlayNonce++
                                }
                            }

                            IpodRoute.BRIGHTNESS -> {
                                systemController.stepBrightness(dir * 5)
                            }

                            IpodRoute.STICKER_EDITOR -> {
                                selectedStickerId?.let { id ->
                                    systemController.rotateSticker(id, dir * 10f)
                                }
                            }

                            IpodRoute.SEARCH -> {
                                if (searchFocus == SearchFocusMode.LETTERS) {
                                    searchLetterIndex = (searchLetterIndex + dir + IPOD_SEARCH_KEYS.size) % IPOD_SEARCH_KEYS.size
                                } else if (searchRowItems.isNotEmpty()) {
                                    val next = (safeIndex + dir).coerceIn(0, searchRowItems.lastIndex)
                                    if (next != safeIndex) setSelected(next)
                                }
                            }

                            else -> {
                                if (listSize > 0) {
                                    val next = (safeIndex + dir).coerceIn(0, listSize - 1)
                                    if (next != safeIndex) {
                                        setSelected(next)
                                        if (currentRoute == IpodRoute.CHASSIS_COLORS) {
                                            ChassisFinish.entries.getOrNull(next)?.let {
                                                systemController.setChassisFinish(it)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onCenterClick = {
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        when {
                            currentRoute == IpodRoute.NOW_PLAYING -> {
                                overlayMode = if (overlayMode == NowPlayingOverlayMode.SCRUB) {
                                    NowPlayingOverlayMode.TIMELINE
                                } else {
                                    NowPlayingOverlayMode.SCRUB
                                }
                            }

                            currentRoute == IpodRoute.SEARCH -> {
                                if (searchFocus == SearchFocusMode.LETTERS) {
                                    applySearchKey(searchLetterIndex)
                                } else {
                                    executeSearchSelection(safeIndex)
                                }
                            }

                            isLibraryRoute -> executeLibrarySelection(safeIndex)

                            currentRoute == IpodRoute.BRIGHTNESS || currentRoute == IpodRoute.ABOUT -> popRoute()

                            else -> activeMenuList.getOrNull(safeIndex)?.let { executeMenuItem(it) }
                        }
                    },
                    onMenuClick = {
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        if (currentRoute == IpodRoute.SEARCH && searchFocus == SearchFocusMode.RESULTS) {
                            searchFocus = SearchFocusMode.LETTERS
                        } else {
                            popRoute()
                        }
                    },
                    onMenuLongPress = {
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        popToHome()
                    },
                    onNextClick = {
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        when (currentRoute) {
                            IpodRoute.STICKER_EDITOR -> selectedStickerId?.let { systemController.scaleSticker(it, 0.12f) }
                            IpodRoute.SEARCH -> {
                                if (searchRowItems.isNotEmpty()) {
                                    searchFocus = SearchFocusMode.RESULTS
                                }
                            }
                            else -> mediaBridge.next()
                        }
                    },
                    onPrevClick = {
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        when (currentRoute) {
                            IpodRoute.STICKER_EDITOR -> selectedStickerId?.let { systemController.scaleSticker(it, -0.12f) }
                            IpodRoute.SEARCH -> {
                                if (searchFocus == SearchFocusMode.RESULTS) {
                                    searchFocus = SearchFocusMode.LETTERS
                                } else if (searchQuery.isNotEmpty()) {
                                    searchQuery = searchQuery.dropLast(1)
                                }
                            }
                            else -> mediaBridge.previous()
                        }
                    },
                    onPlayPauseClick = {
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        if (currentRoute == IpodRoute.STICKER_EDITOR) {
                            selectedStickerId?.let { id ->
                                systemController.removeSticker(id)
                                selectedStickerId = systemController.settings.value.stickers.lastOrNull()?.id
                            }
                        } else {
                            mediaBridge.playPause()
                        }
                    },
                    diameter = 248.dp,
                )
            }
        }

        // Cute real physical Y2K stickers overlay on the chassis
        StickerOverlayLayer(
            stickers = settings.stickers,
            editMode = currentRoute == IpodRoute.STICKER_EDITOR,
            selectedStickerId = selectedStickerId,
            onSelectSticker = { id -> selectedStickerId = id },
            onMoveSticker = { id, x, y -> systemController.moveSticker(id, x, y) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
