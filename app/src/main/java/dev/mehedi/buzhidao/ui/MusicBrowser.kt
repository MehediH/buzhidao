package dev.mehedi.buzhidao.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mehedi.buzhidao.media.ArtworkCache

data class LibraryRowItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String? = null,
    val imageUrl: String? = null,
    val hasChevron: Boolean = true,
)

@Composable
fun AsyncThumbnail(
    imageUrl: String?,
    sizeDp: Int = 28,
    placeholderGlyph: String = "♫",
) {
    var bmp by remember(imageUrl) { mutableStateOf<Bitmap?>(ArtworkCache.getCached(imageUrl)) }
    LaunchedEffect(imageUrl) {
        if (bmp == null && !imageUrl.isNullOrBlank()) {
            bmp = ArtworkCache.load(imageUrl)
        }
    }
    val img = remember(bmp) { bmp?.asImageBitmap() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF232834))
            .border(0.5.dp, Color.Black.copy(alpha = 0.15f), RoundedCornerShape(3.dp))
    ) {
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = placeholderGlyph,
                color = Color(0xFF7FAEF8),
                fontSize = (sizeDp * 0.48f).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun LibraryListScreen(
    items: List<LibraryRowItem>,
    selectedIndex: Int,
    isLoading: Boolean,
    errorMessage: String?,
    emptyMessage: String,
    onItemTap: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    when {
        isLoading && items.isEmpty() -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(IpodColors.LcdBackground)
                    .padding(16.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Loading Spotify…",
                        color = IpodColors.PrimaryText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Fetching your library",
                        color = IpodColors.SecondaryText,
                        fontSize = 11.sp,
                    )
                }
            }
        }

        errorMessage != null && items.isEmpty() -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(IpodColors.LcdBackground)
                    .padding(16.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Spotify Not Connected",
                        color = IpodColors.PrimaryText,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = errorMessage,
                        color = IpodColors.SecondaryText,
                        fontSize = 10.5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF287DF0))
                            .clickable { onRetry() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Retry",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        items.isEmpty() -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(IpodColors.LcdBackground)
                    .padding(16.dp),
            ) {
                Text(
                    text = emptyMessage,
                    color = IpodColors.SecondaryText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        else -> {
            val listState = rememberLazyListState()
            LaunchedEffect(selectedIndex, items.size) {
                if (selectedIndex in items.indices) {
                    listState.animateScrollToItem((selectedIndex - 2).coerceAtLeast(0))
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(IpodColors.LcdBackground),
            ) {
                itemsIndexed(items, key = { idx, it -> "${it.id}_$idx" }) { index, item ->
                    val selected = index == selectedIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (item.subtitle.isNotBlank()) 40.dp else 33.dp)
                            .then(
                                if (selected) Modifier.background(IpodColors.HighlightBrush)
                                else Modifier.background(IpodColors.LcdBackground)
                            )
                            .clickable { onItemTap(index) }
                            .padding(horizontal = 8.dp),
                    ) {
                        if (item.imageUrl != null) {
                            AsyncThumbnail(imageUrl = item.imageUrl, sizeDp = 28)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = if (selected) Color.White else IpodColors.PrimaryText,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.subtitle.isNotBlank()) {
                                Text(
                                    text = item.subtitle,
                                    color = if (selected) Color.White.copy(alpha = 0.88f) else IpodColors.SecondaryText,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (item.badge != null) {
                            Text(
                                text = item.badge,
                                color = if (selected) Color.White.copy(alpha = 0.9f) else Color(0xFF838C9A),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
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
                                .background(IpodColors.Divider.copy(alpha = 0.65f))
                        )
                    }
                }
            }
        }
    }
}

val IPOD_SEARCH_KEYS = listOf(
    "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M",
    "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z",
    "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
    "␣", "⌫", "CLR",
)

enum class SearchFocusMode {
    LETTERS,
    RESULTS,
}

/**
 * Classic iPod Search screen:
 *  - Spin Click Wheel over the horizontal rotary letter strip & press Center to type
 *  - Or tap the search bar to type directly with the touch keyboard
 *  - Switch focus between Letters & Results (tap pill or press ▶▶/◀◀ or tap any result)
 */
@Composable
fun IpodSearchScreen(
    query: String,
    focusMode: SearchFocusMode,
    letterIndex: Int,
    resultItems: List<LibraryRowItem>,
    selectedResultIndex: Int,
    isSearching: Boolean,
    errorMessage: String?,
    onQueryChange: (String) -> Unit,
    onLetterTap: (Int) -> Unit,
    onFocusModeChange: (SearchFocusMode) -> Unit,
    onResultTap: (Int) -> Unit,
) {
    val letterListState = rememberLazyListState()
    LaunchedEffect(letterIndex) {
        if (letterIndex in IPOD_SEARCH_KEYS.indices) {
            letterListState.animateScrollToItem((letterIndex - 3).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IpodColors.LcdBackground)
    ) {
        // Top Search Input Bar + Mode Toggle Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF3F5F9))
                .padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White)
                    .border(
                        1.dp,
                        if (focusMode == SearchFocusMode.LETTERS) Color(0xFF287DF0) else Color(0xFFC5CCD6),
                        RoundedCornerShape(5.dp),
                    )
                    .padding(horizontal = 7.dp),
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = IpodColors.PrimaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    cursorBrush = SolidColor(Color(0xFF287DF0)),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = "Scroll wheel or tap to search…",
                                color = Color(0xFF9BA3B0),
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                        inner()
                    },
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        if (focusMode == SearchFocusMode.RESULTS) Color(0xFF287DF0) else Color(0xFFDDE3EC)
                    )
                    .clickable {
                        onFocusModeChange(
                            if (focusMode == SearchFocusMode.LETTERS) SearchFocusMode.RESULTS
                            else SearchFocusMode.LETTERS
                        )
                    }
                    .padding(horizontal = 8.dp),
            ) {
                Text(
                    text = if (focusMode == SearchFocusMode.LETTERS) "Results (${resultItems.size})" else "A–Z",
                    color = if (focusMode == SearchFocusMode.RESULTS) Color.White else IpodColors.PrimaryText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Authentic iPod Classic Rotary Letter Bar
        LazyRow(
            state = letterListState,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFE7EBF2))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            itemsIndexed(IPOD_SEARCH_KEYS) { idx, key ->
                val active = focusMode == SearchFocusMode.LETTERS && idx == letterIndex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .then(
                            if (active) Modifier.background(IpodColors.HighlightBrush)
                            else Modifier.background(Color.White)
                        )
                        .border(
                            0.5.dp,
                            if (active) Color(0xFF185EC9) else Color(0xFFC7CED9),
                            RoundedCornerShape(4.dp),
                        )
                        .clickable { onLetterTap(idx) }
                        .padding(horizontal = if (key.length > 1) 7.dp else 8.dp),
                ) {
                    Text(
                        text = key,
                        color = if (active) Color.White else IpodColors.PrimaryText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(IpodColors.Divider)
        )

        // Live Results List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LibraryListScreen(
                items = resultItems,
                selectedIndex = if (focusMode == SearchFocusMode.RESULTS) selectedResultIndex else -1,
                isLoading = isSearching,
                errorMessage = errorMessage,
                emptyMessage = if (query.isBlank()) {
                    "Spin wheel + ● to spell a song, artist, or album\n(or tap the search bar to type)"
                } else {
                    "No results for \"$query\""
                },
                onItemTap = onResultTap,
                onRetry = { onQueryChange(query) },
            )
        }
    }
}
