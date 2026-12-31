package dev.mehedi.buzhidao.media

import android.service.notification.NotificationListenerService

/**
 * Required by Android's MediaSessionManager.getActiveSessions() so Buzhidao can observe
 * and control Spotify's live playback metadata, album art, position, and transport controls
 * without needing Spotify Developer API keys.
 */
class BuzhidaoNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        SpotifyMediaBridgeHolder.notifyListenerConnected()
    }
}
