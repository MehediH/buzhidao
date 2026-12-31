package dev.mehedi.buzhidao.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import dev.mehedi.buzhidao.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SpotifyTrackItem(
    val id: String,
    val uri: String,
    val name: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val imageUrl: String?,
)

data class SpotifyPlaylistItem(
    val id: String,
    val uri: String,
    val name: String,
    val owner: String,
    val trackCount: Int,
    val imageUrl: String?,
)

data class SpotifyAlbumItem(
    val id: String,
    val uri: String,
    val name: String,
    val artist: String,
    val year: String,
    val trackCount: Int,
    val imageUrl: String?,
)

data class SpotifyArtistItem(
    val id: String,
    val uri: String,
    val name: String,
    val followers: String,
    val imageUrl: String?,
)

data class SpotifySearchResult(
    val tracks: List<SpotifyTrackItem> = emptyList(),
    val albums: List<SpotifyAlbumItem> = emptyList(),
    val artists: List<SpotifyArtistItem> = emptyList(),
    val playlists: List<SpotifyPlaylistItem> = emptyList(),
)

data class SpotifyAuthState(
    val isConfigured: Boolean = false,
    val isSignedIn: Boolean = false,
    val displayName: String = "",
    val error: String? = null,
)

class SpotifyWebApi(private val context: Context) {
    companion object {
        private const val PREFS_NAME = "buzhidao_spotify_auth"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_EXPIRES_AT = "expires_at_ms"
        private const val KEY_DISPLAY_NAME = "display_name"

        const val SCOPES = "user-read-private user-library-read playlist-read-private " +
            "playlist-read-collaborative user-read-recently-played user-top-read " +
            "user-follow-read user-read-playback-state user-modify-playback-state " +
            "user-read-currently-playing"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val clientId: String get() = BuildConfig.SPOTIFY_CLIENT_ID
    private val clientSecret: String get() = BuildConfig.SPOTIFY_CLIENT_SECRET
    private val redirectUri: String get() = BuildConfig.SPOTIFY_REDIRECT_URI

    private val _authState = MutableStateFlow(readAuthState())
    val authState: StateFlow<SpotifyAuthState> = _authState.asStateFlow()

    // In-memory cache for snappy iPod scrolling
    private var cachedPlaylists: List<SpotifyPlaylistItem>? = null
    private var cachedLiked: List<SpotifyTrackItem>? = null
    private var cachedAlbums: List<SpotifyAlbumItem>? = null
    private var cachedArtists: List<SpotifyArtistItem>? = null
    private var cachedRecent: List<SpotifyTrackItem>? = null
    private val cachedPlaylistTracks = mutableMapOf<String, List<SpotifyTrackItem>>()
    private val cachedAlbumTracks = mutableMapOf<String, List<SpotifyTrackItem>>()
    private val cachedArtistTopTracks = mutableMapOf<String, List<SpotifyTrackItem>>()

    fun reloadAuthState() {
        _authState.value = readAuthState()
    }

    private fun readAuthState(): SpotifyAuthState {
        val refresh = prefs.getString(KEY_REFRESH_TOKEN, "").orEmpty()
        val access = prefs.getString(KEY_ACCESS_TOKEN, "").orEmpty()
        val name = prefs.getString(KEY_DISPLAY_NAME, "").orEmpty()
        return SpotifyAuthState(
            isConfigured = clientId.isNotBlank(),
            isSignedIn = refresh.isNotBlank() || access.isNotBlank(),
            displayName = name.ifBlank { if (refresh.isNotBlank()) "Connected" else "" },
        )
    }

    fun saveTokens(accessToken: String, refreshToken: String, expiresInSec: Long, displayName: String? = null) {
        val expiresAt = System.currentTimeMillis() + (expiresInSec.coerceAtLeast(60L) - 60L) * 1000L
        prefs.edit().apply {
            putString(KEY_ACCESS_TOKEN, accessToken)
            if (refreshToken.isNotBlank()) putString(KEY_REFRESH_TOKEN, refreshToken)
            putLong(KEY_EXPIRES_AT, expiresAt)
            if (!displayName.isNullOrBlank()) putString(KEY_DISPLAY_NAME, displayName)
            apply()
        }
        _authState.value = readAuthState()
    }

    fun signOut() {
        prefs.edit().clear().apply()
        clearCaches()
        _authState.value = readAuthState()
    }

    fun clearCaches() {
        cachedPlaylists = null
        cachedLiked = null
        cachedAlbums = null
        cachedArtists = null
        cachedRecent = null
        cachedPlaylistTracks.clear()
        cachedAlbumTracks.clear()
        cachedArtistTopTracks.clear()
    }

    fun buildAuthorizeUrl(customRedirectUri: String = redirectUri): String {
        val encRedirect = URLEncoder.encode(customRedirectUri, "UTF-8")
        val encScope = URLEncoder.encode(SCOPES, "UTF-8")
        return "https://accounts.spotify.com/authorize" +
            "?client_id=$clientId" +
            "&response_type=code" +
            "&redirect_uri=$encRedirect" +
            "&scope=$encScope" +
            "&show_dialog=false"
    }

    suspend fun exchangeAuthorizationCode(code: String, usedRedirectUri: String = redirectUri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val form = "grant_type=authorization_code" +
                    "&code=${URLEncoder.encode(code, "UTF-8")}" +
                    "&redirect_uri=${URLEncoder.encode(usedRedirectUri, "UTF-8")}"
                val json = postTokenForm(form)
                val access = json.getString("access_token")
                val refresh = json.optString("refresh_token", "")
                val expiresIn = json.optLong("expires_in", 3600L)
                saveTokens(access, refresh, expiresIn)
                val me = runCatching { fetchDisplayName(access) }.getOrNull()
                if (!me.isNullOrBlank()) {
                    prefs.edit().putString(KEY_DISPLAY_NAME, me).apply()
                    _authState.value = readAuthState()
                }
            }.onFailure { err ->
                _authState.value = _authState.value.copy(error = err.message)
            }
        }

    private suspend fun getValidAccessToken(): String = withContext(Dispatchers.IO) {
        val access = prefs.getString(KEY_ACCESS_TOKEN, "").orEmpty()
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        if (access.isNotBlank() && System.currentTimeMillis() < expiresAt) {
            return@withContext access
        }
        val refresh = prefs.getString(KEY_REFRESH_TOKEN, "").orEmpty()
        if (refresh.isBlank()) {
            throw IllegalStateException("Spotify account not linked yet")
        }
        val form = "grant_type=refresh_token&refresh_token=${URLEncoder.encode(refresh, "UTF-8")}"
        val json = postTokenForm(form)
        val newAccess = json.getString("access_token")
        val newRefresh = json.optString("refresh_token", refresh)
        val expiresIn = json.optLong("expires_in", 3600L)
        saveTokens(newAccess, newRefresh, expiresIn)
        if (prefs.getString(KEY_DISPLAY_NAME, "").isNullOrBlank()) {
            runCatching { fetchDisplayName(newAccess) }.getOrNull()?.let { name ->
                prefs.edit().putString(KEY_DISPLAY_NAME, name).apply()
                _authState.value = readAuthState()
            }
        }
        newAccess
    }

    private fun postTokenForm(formBody: String): JSONObject {
        val conn = (URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val basic = Base64.encodeToString("$clientId:$clientSecret".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            setRequestProperty("Authorization", "Basic $basic")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(formBody) }
        val code = conn.responseCode
        val body = readResponseBody(conn)
        conn.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("Spotify auth error ($code): $body")
        }
        return JSONObject(body)
    }

    private fun fetchDisplayName(accessToken: String): String {
        val json = apiGetRaw("https://api.spotify.com/v1/me", accessToken)
        return json.optString("display_name", "").ifBlank { json.optString("id", "Spotify User") }
    }

    suspend fun getPlaylists(forceRefresh: Boolean = false): Result<List<SpotifyPlaylistItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedPlaylists?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw("https://api.spotify.com/v1/me/playlists?limit=50", token)
                val items = json.optJSONArray("items") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val tracksObj = obj.optJSONObject("tracks") ?: obj.optJSONObject("items")
                        add(
                            SpotifyPlaylistItem(
                                id = obj.optString("id"),
                                uri = obj.optString("uri"),
                                name = obj.optString("name", "Untitled"),
                                owner = obj.optJSONObject("owner")?.optString("display_name", "").orEmpty(),
                                trackCount = tracksObj?.optInt("total", 0) ?: 0,
                                imageUrl = pickImageUrl(obj.optJSONArray("images")),
                            )
                        )
                    }
                }
                cachedPlaylists = list
                list
            }
        }

    suspend fun getPlaylistTracks(playlistId: String, forceRefresh: Boolean = false): Result<List<SpotifyTrackItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedPlaylistTracks[playlistId]?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw(
                    "https://api.spotify.com/v1/playlists/$playlistId/tracks?limit=50&fields=items(track(id,uri,name,duration_ms,artists(name),album(name,images)))",
                    token,
                )
                val items = json.optJSONArray("items") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val t = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                        parseTrack(t)?.let { add(it) }
                    }
                }
                cachedPlaylistTracks[playlistId] = list
                list
            }
        }

    suspend fun getLikedSongs(forceRefresh: Boolean = false): Result<List<SpotifyTrackItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedLiked?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw("https://api.spotify.com/v1/me/tracks?limit=50", token)
                val items = json.optJSONArray("items") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val t = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                        parseTrack(t)?.let { add(it) }
                    }
                }
                cachedLiked = list
                list
            }
        }

    suspend fun getSavedAlbums(forceRefresh: Boolean = false): Result<List<SpotifyAlbumItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedAlbums?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw("https://api.spotify.com/v1/me/albums?limit=50", token)
                val items = json.optJSONArray("items") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val a = items.optJSONObject(i)?.optJSONObject("album") ?: continue
                        parseAlbum(a)?.let { add(it) }
                    }
                }
                cachedAlbums = list
                list
            }
        }

    suspend fun getAlbumTracks(album: SpotifyAlbumItem, forceRefresh: Boolean = false): Result<List<SpotifyTrackItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedAlbumTracks[album.id]?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw("https://api.spotify.com/v1/albums/${album.id}/tracks?limit=50", token)
                val items = json.optJSONArray("items") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val t = items.optJSONObject(i) ?: continue
                        val id = t.optString("id")
                        val uri = t.optString("uri")
                        if (uri.isBlank()) continue
                        add(
                            SpotifyTrackItem(
                                id = id,
                                uri = uri,
                                name = t.optString("name", "Unknown Track"),
                                artist = joinArtists(t.optJSONArray("artists")).ifBlank { album.artist },
                                album = album.name,
                                durationMs = t.optLong("duration_ms", 0L),
                                imageUrl = album.imageUrl,
                            )
                        )
                    }
                }
                cachedAlbumTracks[album.id] = list
                list
            }
        }

    suspend fun getArtists(forceRefresh: Boolean = false): Result<List<SpotifyArtistItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedArtists?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val seen = LinkedHashMap<String, SpotifyArtistItem>()
                // Followed artists first
                runCatching {
                    val json = apiGetRaw("https://api.spotify.com/v1/me/following?type=artist&limit=50", token)
                    val items = json.optJSONObject("artists")?.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        parseArtist(items.optJSONObject(i))?.let { seen[it.id] = it }
                    }
                }
                // Supplement with top artists
                runCatching {
                    val json = apiGetRaw("https://api.spotify.com/v1/me/top/artists?limit=30&time_range=medium_term", token)
                    val items = json.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        parseArtist(items.optJSONObject(i))?.let { seen.putIfAbsent(it.id, it) }
                    }
                }
                val list = seen.values.toList()
                cachedArtists = list
                list
            }
        }

    suspend fun getArtistTopTracks(artistId: String, forceRefresh: Boolean = false): Result<List<SpotifyTrackItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedArtistTopTracks[artistId]?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw("https://api.spotify.com/v1/artists/$artistId/top-tracks", token)
                val items = json.optJSONArray("tracks") ?: JSONArray()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        parseTrack(items.optJSONObject(i))?.let { add(it) }
                    }
                }
                cachedArtistTopTracks[artistId] = list
                list
            }
        }

    suspend fun getRecentlyPlayed(forceRefresh: Boolean = false): Result<List<SpotifyTrackItem>> =
        withContext(Dispatchers.IO) {
            if (!forceRefresh) cachedRecent?.let { return@withContext Result.success(it) }
            runCatching {
                val token = getValidAccessToken()
                val json = apiGetRaw("https://api.spotify.com/v1/me/player/recently-played?limit=40", token)
                val items = json.optJSONArray("items") ?: JSONArray()
                val seenUris = HashSet<String>()
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val t = items.optJSONObject(i)?.optJSONObject("track") ?: continue
                        val parsed = parseTrack(t) ?: continue
                        if (seenUris.add(parsed.uri)) add(parsed)
                    }
                }
                cachedRecent = list
                list
            }
        }

    suspend fun search(query: String): Result<SpotifySearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(SpotifySearchResult())
        runCatching {
            val token = getValidAccessToken()
            val q = URLEncoder.encode(trimmed, "UTF-8")
            val json = apiGetRaw(
                "https://api.spotify.com/v1/search?q=$q&type=track,album,artist,playlist&limit=10",
                token,
            )
            val tracks = buildList {
                val arr = json.optJSONObject("tracks")?.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) parseTrack(arr.optJSONObject(i))?.let { add(it) }
            }
            val albums = buildList {
                val arr = json.optJSONObject("albums")?.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) parseAlbum(arr.optJSONObject(i))?.let { add(it) }
            }
            val artists = buildList {
                val arr = json.optJSONObject("artists")?.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) parseArtist(arr.optJSONObject(i))?.let { add(it) }
            }
            val playlists = buildList {
                val arr = json.optJSONObject("playlists")?.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val tracksObj = obj.optJSONObject("tracks") ?: obj.optJSONObject("items")
                    add(
                        SpotifyPlaylistItem(
                            id = obj.optString("id"),
                            uri = obj.optString("uri"),
                            name = obj.optString("name", "Playlist"),
                            owner = obj.optJSONObject("owner")?.optString("display_name", "").orEmpty(),
                            trackCount = tracksObj?.optInt("total", 0) ?: 0,
                            imageUrl = pickImageUrl(obj.optJSONArray("images")),
                        )
                    )
                }
            }
            SpotifySearchResult(tracks, albums, artists, playlists)
        }
    }

    /**
     * Plays either a context (playlist/album/artist) optionally starting at a specific track URI,
     * or a list of track URIs directly on this phone's Spotify Connect device.
     */
    suspend fun play(
        contextUri: String? = null,
        uris: List<String>? = null,
        offsetUri: String? = null,
        shuffle: Boolean? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getValidAccessToken()
            val deviceId = findPreferredDeviceId(token)

            if (shuffle != null) {
                val shufUrl = buildString {
                    append("https://api.spotify.com/v1/me/player/shuffle?state=$shuffle")
                    if (deviceId != null) append("&device_id=$deviceId")
                }
                runCatching { apiPutRaw(shufUrl, token, "") }
            }

            val payload = JSONObject().apply {
                if (!contextUri.isNullOrBlank()) {
                    put("context_uri", contextUri)
                    if (!offsetUri.isNullOrBlank()) {
                        put("offset", JSONObject().put("uri", offsetUri))
                    }
                } else if (!uris.isNullOrEmpty()) {
                    put("uris", JSONArray(uris))
                }
            }.toString()

            val playUrl = buildString {
                append("https://api.spotify.com/v1/me/player/play")
                if (deviceId != null) append("?device_id=$deviceId")
            }

            val code = apiPutRaw(playUrl, token, payload)
            if (code == 404) {
                // Spotify app on phone is asleep: open URI via Spotify intent fallback!
                val fallbackUri = offsetUri ?: uris?.firstOrNull() ?: contextUri
                if (!fallbackUri.isNullOrBlank()) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUri)).apply {
                        setPackage(SpotifyMediaBridge.SPOTIFY_PACKAGE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } else {
                    throw IllegalStateException("No active Spotify device — open Spotify once to wake it")
                }
            } else if (code !in 200..299) {
                throw IllegalStateException("Spotify playback error ($code)")
            }
        }
    }

    private fun findPreferredDeviceId(token: String): String? {
        return runCatching {
            val json = apiGetRaw("https://api.spotify.com/v1/me/player/devices", token)
            val devices = json.optJSONArray("devices") ?: return null
            var activeId: String? = null
            var phoneId: String? = null
            var firstId: String? = null
            for (i in 0 until devices.length()) {
                val d = devices.optJSONObject(i) ?: continue
                val id = d.optString("id")
                if (id.isBlank()) continue
                if (firstId == null) firstId = id
                if (d.optBoolean("is_active")) activeId = id
                if (d.optString("type").equals("Smartphone", ignoreCase = true)) phoneId = id
            }
            phoneId ?: activeId ?: firstId
        }.getOrNull()
    }

    private fun apiGetRaw(urlStr: String, accessToken: String): JSONObject {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        val code = conn.responseCode
        val body = readResponseBody(conn)
        conn.disconnect()
        if (code !in 200..299) {
            throw IllegalStateException("Spotify API error ($code): ${body.take(160)}")
        }
        return if (body.isBlank()) JSONObject() else JSONObject(body)
    }

    private fun apiPutRaw(urlStr: String, accessToken: String, jsonBody: String): Int {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "application/json")
        }
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(jsonBody) }
        val code = conn.responseCode
        readResponseBody(conn)
        conn.disconnect()
        return code
    }

    private fun readResponseBody(conn: HttpURLConnection): String {
        val stream = runCatching {
            if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        }.getOrNull() ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseTrack(t: JSONObject?): SpotifyTrackItem? {
        if (t == null) return null
        val uri = t.optString("uri")
        if (uri.isBlank() || uri.startsWith("spotify:local:")) return null
        val albumObj = t.optJSONObject("album")
        return SpotifyTrackItem(
            id = t.optString("id"),
            uri = uri,
            name = t.optString("name", "Unknown Track"),
            artist = joinArtists(t.optJSONArray("artists")),
            album = albumObj?.optString("name", "").orEmpty(),
            durationMs = t.optLong("duration_ms", 0L),
            imageUrl = pickImageUrl(albumObj?.optJSONArray("images")),
        )
    }

    private fun parseAlbum(a: JSONObject?): SpotifyAlbumItem? {
        if (a == null) return null
        val id = a.optString("id")
        val uri = a.optString("uri")
        if (id.isBlank() || uri.isBlank()) return null
        val releaseDate = a.optString("release_date", "")
        return SpotifyAlbumItem(
            id = id,
            uri = uri,
            name = a.optString("name", "Untitled Album"),
            artist = joinArtists(a.optJSONArray("artists")),
            year = releaseDate.take(4),
            trackCount = a.optInt("total_tracks", 0),
            imageUrl = pickImageUrl(a.optJSONArray("images")),
        )
    }

    private fun parseArtist(a: JSONObject?): SpotifyArtistItem? {
        if (a == null) return null
        val id = a.optString("id")
        val uri = a.optString("uri")
        if (id.isBlank() || uri.isBlank()) return null
        val count = a.optJSONObject("followers")?.optLong("total", 0L) ?: 0L
        val fmt = when {
            count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
            count >= 1_000 -> String.format("%.0fK", count / 1_000.0)
            count > 0 -> count.toString()
            else -> ""
        }
        return SpotifyArtistItem(
            id = id,
            uri = uri,
            name = a.optString("name", "Unknown Artist"),
            followers = fmt,
            imageUrl = pickImageUrl(a.optJSONArray("images")),
        )
    }

    private fun joinArtists(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        return buildList {
            for (i in 0 until arr.length()) {
                val n = arr.optJSONObject(i)?.optString("name").orEmpty()
                if (n.isNotBlank()) add(n)
            }
        }.joinToString(", ")
    }

    private fun pickImageUrl(arr: JSONArray?): String? {
        if (arr == null || arr.length() == 0) return null
        // Prefer medium ~300px image for fast loading and crisp rendering on 180 dpi LCD
        var best: String? = null
        var bestDiff = Int.MAX_VALUE
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url")
            if (url.isBlank()) continue
            val w = obj.optInt("width", 300)
            val diff = kotlin.math.abs(w - 300)
            if (diff < bestDiff) {
                bestDiff = diff
                best = url
            }
        }
        return best
    }
}
