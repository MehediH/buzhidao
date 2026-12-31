package dev.mehedi.buzhidao.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mehedi.buzhidao.media.NowPlayingState
import dev.mehedi.buzhidao.system.BatteryStatus
import dev.mehedi.buzhidao.system.BluetoothStatus
import dev.mehedi.buzhidao.system.UserSettings
import dev.mehedi.buzhidao.system.VolumeStatus
import dev.mehedi.buzhidao.system.WifiStatus

enum class IpodRoute {
    HOME,
    MUSIC,
    PLAYLISTS,
    PLAYLIST_TRACKS,
    LIKED_SONGS,
    ALBUMS,
    ALBUM_TRACKS,
    ARTISTS,
    ARTIST_TRACKS,
    RECENTLY_PLAYED,
    SEARCH,
    NOW_PLAYING,
    PLAYBACK,
    BLUETOOTH,
    WIFI,
    SETTINGS,
    CHASSIS_COLORS,
    STICKERS,
    STICKER_EDITOR,
    BRIGHTNESS,
    ABOUT,
}

data class MenuRowItem(
    val id: String,
    val title: String,
    val value: String? = null,
    val hasChevron: Boolean = true,
    val swatchColor: Color? = null,
)

enum class NowPlayingOverlayMode {
    TIMELINE,
    VOLUME,
    SCRUB,
}

@Composable
fun IpodLcdFrame(
    palette: ChassisPalette,
    title: String,
    isPlaying: Boolean,
    battery: BatteryStatus,
    wifi: WifiStatus,
    bluetooth: BluetoothStatus,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.bezelOuter)
            .padding(6.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.bezelInner)
            .padding(1.5.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(IpodColors.LcdBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            IpodTitleBar(
                title = title,
                isPlaying = isPlaying,
                battery = battery,
                wifi = wifi,
                bluetooth = bluetooth,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun IpodTitleBar(
    title: String,
    isPlaying: Boolean,
    battery: BatteryStatus,
    wifi: WifiStatus,
    bluetooth: BluetoothStatus,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(IpodColors.TitleBarBrush)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(27.dp)
                .padding(horizontal = 8.dp),
        ) {
            // Left play/pause status
            Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) {
                if (isPlaying) {
                    Text(
                        text = "▶",
                        color = Color(0xFF1E6CE0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Center Title
            Text(
                text = title,
                color = IpodColors.TitleText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )

            // Right Status Icons (Wi-Fi, BT, Battery)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (bluetooth.enabled) {
                    Text(
                        text = "B",
                        color = if (bluetooth.connectedName != null) Color(0xFF1E6CE0) else Color(0xFF6B7380),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                if (wifi.connected) {
                    Text(
                        text = "W",
                        color = Color(0xFF1E6CE0),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                BatteryIcon(battery = battery)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(IpodColors.TitleBarBorder)
        )
    }
}

@Composable
private fun BatteryIcon(battery: BatteryStatus) {
    val fillBrush = if (battery.percent <= 20 && !battery.isCharging) {
        Brush.verticalGradient(listOf(IpodColors.BatteryLowTop, IpodColors.BatteryLowBottom))
    } else {
        Brush.verticalGradient(listOf(IpodColors.BatteryGreenTop, IpodColors.BatteryGreenBottom))
    }

    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(width = 24.dp, height = 12.dp)) {
            val bodyW = size.width - 3.dp.toPx()
            val bodyH = size.height
            // Outer battery frame
            drawRoundRect(
                color = Color(0xFF4A505C),
                topLeft = Offset.Zero,
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            )
            // Inner white cavity
            val pad = 1.2.dp.toPx()
            drawRoundRect(
                color = Color(0xFFF3F5F8),
                topLeft = Offset(pad, pad),
                size = Size(bodyW - pad * 2, bodyH - pad * 2),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
            // Fill bar
            val innerW = (bodyW - pad * 2 - 1.dp.toPx()).coerceAtLeast(0f)
            val fillW = innerW * (battery.percent / 100f).coerceIn(0f, 1f)
            if (fillW > 0f) {
                drawRect(
                    brush = fillBrush,
                    topLeft = Offset(pad + 0.5.dp.toPx(), pad + 0.5.dp.toPx()),
                    size = Size(fillW, bodyH - pad * 2 - 1.dp.toPx()),
                )
            }
            // Positive terminal nub
            drawRoundRect(
                color = Color(0xFF4A505C),
                topLeft = Offset(bodyW, bodyH * 0.28f),
                size = Size(2.5.dp.toPx(), bodyH * 0.44f),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
        }
        if (battery.isCharging) {
            Text(
                text = "⚡",
                fontSize = 8.sp,
                color = Color(0xFF14171F),
                modifier = Modifier.padding(end = 2.dp),
            )
        }
    }
}

@Composable
fun SplitHomeMenuScreen(
    items: List<MenuRowItem>,
    selectedIndex: Int,
    nowPlaying: NowPlayingState,
    wifi: WifiStatus,
    bluetooth: BluetoothStatus,
    battery: BatteryStatus,
    settings: UserSettings,
    onItemTap: (Int) -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        // Left: Classic iPod menu pane
        MenuListPane(
            items = items,
            selectedIndex = selectedIndex,
            onItemTap = onItemTap,
            compact = true,
            modifier = Modifier
                .weight(0.54f)
                .fillMaxHeight(),
        )

        // Vertical hairline divider
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(IpodColors.Divider)
        )

        // Right: Classic Colour iPod Preview Pane
        val selectedId = items.getOrNull(selectedIndex)?.id.orEmpty()
        HomePreviewPane(
            selectedId = selectedId,
            nowPlaying = nowPlaying,
            wifi = wifi,
            bluetooth = bluetooth,
            battery = battery,
            settings = settings,
            modifier = Modifier
                .weight(0.46f)
                .fillMaxHeight(),
        )
    }
}

@Composable
fun MenuListPane(
    items: List<MenuRowItem>,
    selectedIndex: Int,
    onItemTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedIndex, items.size) {
        if (selectedIndex in items.indices) {
            listState.animateScrollToItem(
                index = (selectedIndex - 2).coerceAtLeast(0)
            )
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.background(IpodColors.LcdBackground),
    ) {
        itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
            val selected = index == selectedIndex
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 31.dp else 33.dp)
                    .then(
                        if (selected) Modifier.background(IpodColors.HighlightBrush)
                        else Modifier.background(IpodColors.LcdBackground)
                    )
                    .clickable { onItemTap(index) }
                    .padding(horizontal = if (compact) 8.dp else 10.dp),
            ) {
                if (item.swatchColor != null) {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(item.swatchColor)
                            .border(
                                1.dp,
                                if (selected) Color.White else Color.Black.copy(alpha = 0.25f),
                                CircleShape,
                            )
                    )
                }
                Text(
                    text = item.title,
                    color = if (selected) Color.White else IpodColors.PrimaryText,
                    fontSize = if (compact) 13.sp else 13.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.value != null) {
                    Text(
                        text = item.value,
                        color = if (selected) Color.White.copy(alpha = 0.92f) else IpodColors.SecondaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                if (item.hasChevron) {
                    Text(
                        text = "›",
                        color = if (selected) Color.White else Color(0xFFA0A7B4),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            if (!selected) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(IpodColors.Divider.copy(alpha = 0.6f))
                )
            }
        }
    }
}

@Composable
private fun HomePreviewPane(
    selectedId: String,
    nowPlaying: NowPlayingState,
    wifi: WifiStatus,
    bluetooth: BluetoothStatus,
    battery: BatteryStatus,
    settings: UserSettings,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    listOf(IpodColors.PreviewBgTop, IpodColors.PreviewBgBottom)
                )
            )
            .padding(10.dp),
    ) {
        when (selectedId) {
            "bluetooth" -> PreviewStatusCard(
                badge = if (bluetooth.enabled) "BLUETOOTH ON" else "BLUETOOTH OFF",
                accent = if (bluetooth.enabled) Color(0xFF4EA2FF) else Color(0xFF7B8394),
                headline = bluetooth.connectedName
                    ?: if (bluetooth.enabled) "Ready to Pair" else "Disabled",
                subline = "${bluetooth.pairedDevices.size} paired",
            )

            "wifi" -> PreviewStatusCard(
                badge = if (wifi.connected) "WI-FI CONNECTED" else if (wifi.enabled) "WI-FI ON" else "WI-FI OFF",
                accent = if (wifi.connected) Color(0xFF56D47A) else Color(0xFF7B8394),
                headline = wifi.ssid,
                subline = if (wifi.connected) "${wifi.linkSpeedMbps} Mbps" else "Tap to connect",
            )

            "settings" -> PreviewStatusCard(
                badge = "IPOD CLASSIC",
                accent = Color(0xFF7CB4FF),
                headline = "${battery.percent}% Battery",
                subline = "Brightness ${settings.brightnessPercent}%\n${settings.chassisFinish.label}",
            )

            else -> {
                // Now Playing / Spotify / Playback live artwork preview!
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AlbumArtCard(
                        nowPlaying = nowPlaying,
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .aspectRatio(1f),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = nowPlaying.title,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    if (nowPlaying.artist.isNotBlank()) {
                        Text(
                            text = nowPlaying.artist,
                            color = Color(0xFFB5BDCB),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewStatusCard(
    badge: String,
    accent: Color,
    headline: String,
    subline: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = badge,
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = headline,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subline,
            color = Color(0xFFA6AFBF),
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp,
        )
    }
}

@Composable
fun AlbumArtCard(
    nowPlaying: NowPlayingState,
    modifier: Modifier = Modifier,
) {
    val bmp = nowPlaying.artwork
    val imageBitmap = remember(bmp) { bmp?.asImageBitmap() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF283244), Color(0xFF151A24))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "Album art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "♫",
                    color = Color(0xFF6EA9FF),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (nowPlaying.hasSession) "SPOTIFY" else "iPod",
                    color = Color(0xFF9AA5B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}

@Composable
fun NowPlayingScreen(
    nowPlaying: NowPlayingState,
    volume: VolumeStatus,
    overlayMode: NowPlayingOverlayMode,
    bluetooth: BluetoothStatus,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IpodColors.LcdBackground)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Upper section: Album Art with classic reflection + Track Info
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // Left: Album art + subtle mirrored reflection
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(122.dp),
            ) {
                AlbumArtCard(
                    nowPlaying = nowPlaying,
                    modifier = Modifier
                        .size(116.dp)
                        .graphicsLayer {
                            rotationY = 10f
                            cameraDistance = 12f * density
                        },
                )
                // Glossy downward reflection strip
                val bmp = nowPlaying.artwork
                val img = remember(bmp) { bmp?.asImageBitmap() }
                if (img != null) {
                    Box(
                        modifier = Modifier
                            .size(width = 116.dp, height = 18.dp)
                            .graphicsLayer {
                                scaleY = -1f
                                rotationY = 10f
                                alpha = 0.24f
                                cameraDistance = 12f * density
                            }
                            .clip(RoundedCornerShape(2.dp))
                    ) {
                        Image(
                            bitmap = img,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.White, Color.Transparent)
                                    )
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Right: Track metadata
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = nowPlaying.title,
                    color = IpodColors.PrimaryText,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = nowPlaying.artist.ifBlank { "Unknown Artist" },
                    color = IpodColors.SecondaryText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 15.sp,
                )
                if (nowPlaying.album.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = nowPlaying.album,
                        color = Color(0xFF838B99),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                val outputLabel = bluetooth.connectedName?.let { "BT: $it" } ?: "Speaker"
                Text(
                    text = outputLabel,
                    color = Color(0xFF287DF0),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Bottom section: Timeline / Volume / Scrub bar
        Column(modifier = Modifier.fillMaxWidth()) {
            when (overlayMode) {
                NowPlayingOverlayMode.VOLUME -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "🔈", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        GlossyBar(
                            fraction = volume.fraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(13.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "🔊", fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Volume ${((volume.fraction * 100f).toInt())}%",
                        color = IpodColors.SecondaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                NowPlayingOverlayMode.TIMELINE, NowPlayingOverlayMode.SCRUB -> {
                    val fraction = if (nowPlaying.durationMs > 0L) {
                        (nowPlaying.positionMs.toFloat() / nowPlaying.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val remainingMs = (nowPlaying.durationMs - nowPlaying.positionMs).coerceAtLeast(0L)

                    GlossyBar(
                        fraction = fraction,
                        showDiamondThumb = overlayMode == NowPlayingOverlayMode.SCRUB,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(13.dp),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = formatTime(nowPlaying.positionMs),
                            color = IpodColors.PrimaryText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (overlayMode == NowPlayingOverlayMode.SCRUB) "SCRUB MODE" else "Wheel: Vol • ● Scrub",
                            color = if (overlayMode == NowPlayingOverlayMode.SCRUB) Color(0xFF1E6CE0) else Color(0xFF8C94A2),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (nowPlaying.durationMs > 0L) "-${formatTime(remainingMs)}" else "0:00",
                            color = IpodColors.PrimaryText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BrightnessScreen(brightnessPercent: Int) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(IpodColors.LcdBackground)
            .padding(horizontal = 20.dp),
    ) {
        Text(
            text = "☀",
            color = Color(0xFF287DF0),
            fontSize = 36.sp,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Backlight Brightness",
            color = IpodColors.PrimaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(14.dp))
        GlossyBar(
            fraction = brightnessPercent / 100f,
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "$brightnessPercent%",
            color = IpodColors.PrimaryText,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Scroll wheel to adjust • MENU to go back",
            color = IpodColors.SecondaryText,
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun AboutScreen(
    storageSummary: String,
    battery: BatteryStatus,
    wifi: WifiStatus,
    bluetooth: BluetoothStatus,
) {
    val rows = listOf(
        "Name" to "Buzhidao iPod",
        "OS" to "Clean AOSP 12.1",
        "Display" to "396×880 @ 180 dpi",
        "Storage" to storageSummary,
        "Battery" to "${battery.percent}%" + if (battery.isCharging) " (Charging)" else "",
        "Wi-Fi" to wifi.ssid,
        "Bluetooth" to (bluetooth.connectedName ?: if (bluetooth.enabled) "On" else "Off"),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IpodColors.LcdBackground)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        rows.forEach { (k, v) ->
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = k,
                    color = IpodColors.SecondaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = v,
                    color = IpodColors.PrimaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(IpodColors.Divider)
            )
        }
    }
}

@Composable
fun GlossyBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    showDiamondThumb: Boolean = false,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(IpodColors.ProgressTrackBrush)
            .border(1.dp, Color(0xFFB5BDC9), RoundedCornerShape(3.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fillW = size.width * clamped
            if (fillW > 0f) {
                drawRect(
                    brush = IpodColors.ProgressFillBrush,
                    topLeft = Offset.Zero,
                    size = Size(fillW, size.height),
                )
            }
            if (showDiamondThumb) {
                val cx = fillW.coerceIn(6f, size.width - 6f)
                val cy = size.height / 2f
                drawCircle(
                    color = Color.White,
                    radius = size.height * 0.42f,
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color(0xFF185EC9),
                    radius = size.height * 0.25f,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%d:%02d", min, sec)
}
