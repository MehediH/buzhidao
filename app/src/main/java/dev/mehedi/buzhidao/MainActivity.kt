package dev.mehedi.buzhidao

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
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
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.mehedi.buzhidao.media.NowPlayingState
import dev.mehedi.buzhidao.media.SpotifyMediaBridge
import dev.mehedi.buzhidao.system.BuzhidaoDeviceAdminReceiver
import dev.mehedi.buzhidao.system.ChassisFinish
import dev.mehedi.buzhidao.system.ClickFeedback
import dev.mehedi.buzhidao.system.StickerPreset
import dev.mehedi.buzhidao.system.SystemController
import dev.mehedi.buzhidao.ui.AboutScreen
import dev.mehedi.buzhidao.ui.BrightnessScreen
import dev.mehedi.buzhidao.ui.ClickWheel
import dev.mehedi.buzhidao.ui.IpodColors
import dev.mehedi.buzhidao.ui.IpodLcdFrame
import dev.mehedi.buzhidao.ui.IpodRoute
import dev.mehedi.buzhidao.ui.MenuListPane
import dev.mehedi.buzhidao.ui.MenuRowItem
import dev.mehedi.buzhidao.ui.NowPlayingOverlayMode
import dev.mehedi.buzhidao.ui.NowPlayingScreen
import dev.mehedi.buzhidao.ui.SplitHomeMenuScreen
import dev.mehedi.buzhidao.ui.StickerEditorLcdScreen
import dev.mehedi.buzhidao.ui.StickerOverlayLayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
    private lateinit var mediaBridge: SpotifyMediaBridge
    private lateinit var systemController: SystemController
    private lateinit var clickFeedback: ClickFeedback
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName

    private val hardwareVolumeEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveFullscreen()

        mediaBridge = SpotifyMediaBridge(this)
        systemController = SystemController(this)
        clickFeedback = ClickFeedback(this)
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, BuzhidaoDeviceAdminReceiver::class.java)
        configureDeviceOwnerLockTask()

        setContent {
            BuzhidaoApp(
                mediaBridge = mediaBridge,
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
            )
        }
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveFullscreen()
        mediaBridge.start()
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
)

@Composable
private fun BuzhidaoApp(
    mediaBridge: SpotifyMediaBridge,
    systemController: SystemController,
    clickFeedback: ClickFeedback,
    hardwareVolumeEvents: MutableSharedFlow<Int>,
    onLaunchExternalApp: (() -> Unit) -> Unit,
    onKioskSettingChanged: (Boolean) -> Unit,
) {
    val nowPlaying by mediaBridge.state.collectAsState()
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

    fun pushRoute(route: IpodRoute, initialIndex: Int = 0) {
        overlayMode = NowPlayingOverlayMode.TIMELINE
        if (route != IpodRoute.STICKER_EDITOR) selectedStickerId = null
        navStack.add(NavEntry(route, initialIndex))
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

    BackHandler(enabled = navStack.size > 1) {
        popRoute()
    }

    val homeItems = remember(nowPlaying.hasSession, nowPlaying.isPlaying, bluetooth.enabled, wifi.connected) {
        listOf(
            MenuRowItem("now_playing", "Now Playing"),
            MenuRowItem("spotify", "Spotify"),
            MenuRowItem("playback", "Playback"),
            MenuRowItem("bluetooth", "Bluetooth"),
            MenuRowItem("wifi", "Wi-Fi"),
            MenuRowItem("settings", "Settings"),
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

    val settingsItems = remember(settings, nowPlaying.listenerPermissionGranted) {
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

    val activeList: List<MenuRowItem> = when (currentRoute) {
        IpodRoute.HOME -> homeItems
        IpodRoute.PLAYBACK -> playbackItems
        IpodRoute.BLUETOOTH -> bluetoothItems
        IpodRoute.WIFI -> wifiItems
        IpodRoute.SETTINGS -> settingsItems
        IpodRoute.CHASSIS_COLORS -> chassisColorItems
        IpodRoute.STICKERS -> stickerMenuItems
        else -> emptyList()
    }

    val safeIndex = if (activeList.isNotEmpty()) {
        currentEntry.selectedIndex.coerceIn(0, activeList.lastIndex)
    } else 0

    fun executeItem(item: MenuRowItem) {
        when (item.id) {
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

    val screenTitle = when (currentRoute) {
        IpodRoute.HOME -> "iPod"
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
        // Optional solid black forehead bar to blend the pill camera cutout into the top bezel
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
            // Top Half: Recessed iPod Classic Colour LCD (starts cleanly below the pill cutout)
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
            when (currentRoute) {
                IpodRoute.HOME -> SplitHomeMenuScreen(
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
                            executeItem(homeItems[idx])
                        } else {
                            setSelected(idx)
                        }
                    },
                )

                IpodRoute.NOW_PLAYING -> NowPlayingScreen(
                    nowPlaying = nowPlaying,
                    volume = volume,
                    overlayMode = overlayMode,
                    bluetooth = bluetooth,
                )

                IpodRoute.STICKER_EDITOR -> StickerEditorLcdScreen(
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

                IpodRoute.BRIGHTNESS -> BrightnessScreen(
                    brightnessPercent = settings.brightnessPercent,
                )

                IpodRoute.ABOUT -> AboutScreen(
                    storageSummary = systemController.storageSummary(),
                    battery = battery,
                    wifi = wifi,
                    bluetooth = bluetooth,
                )

                else -> MenuListPane(
                    items = activeList,
                    selectedIndex = safeIndex,
                    onItemTap = { idx ->
                        clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                        if (idx == safeIndex) {
                            executeItem(activeList[idx])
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

                        else -> {
                            if (activeList.isNotEmpty()) {
                                val next = (safeIndex + dir).coerceIn(0, activeList.lastIndex)
                                if (next != safeIndex) {
                                    setSelected(next)
                                    // Live-preview anodized chassis colors as you scroll!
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
                    when (currentRoute) {
                        IpodRoute.NOW_PLAYING -> {
                            overlayMode = if (overlayMode == NowPlayingOverlayMode.SCRUB) {
                                NowPlayingOverlayMode.TIMELINE
                            } else {
                                NowPlayingOverlayMode.SCRUB
                            }
                        }

                        IpodRoute.BRIGHTNESS, IpodRoute.ABOUT -> popRoute()

                        else -> {
                            activeList.getOrNull(safeIndex)?.let { executeItem(it) }
                        }
                    }
                },
                onMenuClick = {
                    clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                    popRoute()
                },
                onMenuLongPress = {
                    clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                    popToHome()
                },
                onNextClick = {
                    clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                    if (currentRoute == IpodRoute.STICKER_EDITOR) {
                        selectedStickerId?.let { systemController.scaleSticker(it, 0.12f) }
                    } else {
                        mediaBridge.next()
                    }
                },
                onPrevClick = {
                    clickFeedback.buttonClick(settings.hapticsEnabled, settings.clickerSoundEnabled)
                    if (currentRoute == IpodRoute.STICKER_EDITOR) {
                        selectedStickerId?.let { systemController.scaleSticker(it, -0.12f) }
                    } else {
                        mediaBridge.previous()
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

        // Cute glossy die-cut stickers overlay on the chassis (draggable in Sticker Editor mode!)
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
