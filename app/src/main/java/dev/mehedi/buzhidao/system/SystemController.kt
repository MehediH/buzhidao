package dev.mehedi.buzhidao.system

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.annotation.DrawableRes
import dev.mehedi.buzhidao.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToInt

data class BatteryStatus(
    val percent: Int = 100,
    val isCharging: Boolean = false,
)

data class WifiStatus(
    val enabled: Boolean = false,
    val connected: Boolean = false,
    val ssid: String = "Not Connected",
    val linkSpeedMbps: Int = 0,
    val rssi: Int = -100,
)

data class BluetoothDeviceInfo(
    val name: String,
    val address: String,
    val isConnected: Boolean,
)

data class BluetoothStatus(
    val enabled: Boolean = false,
    val connectedName: String? = null,
    val pairedDevices: List<BluetoothDeviceInfo> = emptyList(),
)

data class VolumeStatus(
    val current: Int = 5,
    val max: Int = 15,
) {
    val fraction: Float get() = if (max > 0) current.toFloat() / max.toFloat() else 0f
}

enum class WheelSensitivity(val label: String, val degreesPerTick: Float) {
    LOW("Low", 28f),
    MEDIUM("Medium", 20f),
    HIGH("High", 14f),
}

enum class ChassisFinish(val label: String) {
    SILVER("Classic Silver"),
    COSMIC_ORANGE("Cosmic Orange"),
    HOT_PINK("Hot Pink"),
    LIME_GREEN("Lime Green"),
    ELECTRIC_BLUE("Electric Blue"),
    PRODUCT_RED("Product Red"),
    LAVENDER("Lavender"),
    CHAMPAGNE_GOLD("Champagne Gold"),
    BLACK("Space Black"),
}

enum class StickerKind(
    val label: String,
    val shortLabel: String,
    val defaultSizeDp: Float,
    @DrawableRes val drawableRes: Int,
) {
    CD_R("Burned CD-R", "CD-R", 54f, R.drawable.sticker_cd),
    MIX_TAPE("Clear Mix Tape", "Tape", 56f, R.drawable.sticker_tape),
    FLIP_PHONE("Silver Flip Phone", "Flip", 56f, R.drawable.sticker_flip_phone),
    CHERRY_CHARM("Chrome Cherries", "Cherry", 52f, R.drawable.sticker_cherry_charm),
    STAR_CHARM("Chrome Star", "Star", 48f, R.drawable.sticker_star_charm),
    ANGEL_PIN("Y2K Safety Pin", "Pin", 58f, R.drawable.sticker_angel_pin),
    GLITTER_STARS("Glitter Patches", "Stars", 54f, R.drawable.sticker_glitter_stars),
    RETRO_CAMERA("Retro Camera", "Cam", 54f, R.drawable.sticker_camera),
    KAOMOJI("(★´ω｀★)", "Kaomoji", 56f, R.drawable.sticker_kaomoji),
    POP_BUBBLES("★!! Pop Bubbles", "Pop!!", 48f, R.drawable.sticker_bubbles),
    STAR_NOTE("You're My Star", "Note", 52f, R.drawable.sticker_star_note),
    PINK_BOW("Pink Gingham Bow", "PinkBow", 50f, R.drawable.sticker_pink_bow),
    BLUE_BOW("Blue Ribbon Bow", "BlueBow", 48f, R.drawable.sticker_blue_bow),
    HEART_BTN("Heart Button", "Heart", 44f, R.drawable.sticker_heart_btn),
    STAR_BTN("Mint Star Button", "Mint", 44f, R.drawable.sticker_star_btn),
    CLOUD_BTN("Cloud Button", "Cloud", 46f, R.drawable.sticker_cloud_btn),
    FOIL_HEART("1999 Foil Heart", "Foil", 44f, R.drawable.sticker_foil_heart),
    SATURN("Scanned Saturn", "Saturn", 54f, R.drawable.sticker_saturn),
}

enum class StickerPreset(val label: String) {
    NONE("None (Clean)"),
    Y2K_RAW("Y2K Raw Pack"),
    MIXTAPE_CHROME("Mixtape & Chrome"),
    COQUETTE_CUTE("Ribbons & Buttons"),
}

data class PlacedSticker(
    val id: String,
    val kind: StickerKind,
    val xFraction: Float,
    val yFraction: Float,
    val rotationDeg: Float = 0f,
    val scale: Float = 1f,
)

data class UserSettings(
    val hapticsEnabled: Boolean = true,
    val clickerSoundEnabled: Boolean = true,
    val wheelSensitivity: WheelSensitivity = WheelSensitivity.MEDIUM,
    val chassisFinish: ChassisFinish = ChassisFinish.SILVER,
    val notchBlackMask: Boolean = false,
    val kioskLockEnabled: Boolean = true,
    val stickers: List<PlacedSticker> = emptyList(),
    val brightnessPercent: Int = 55,
)

class SystemController(private val context: Context) {
    private val prefs = context.getSharedPreferences("buzhidao_prefs", Context.MODE_PRIVATE)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _battery = MutableStateFlow(BatteryStatus())
    val battery: StateFlow<BatteryStatus> = _battery.asStateFlow()

    private val _wifi = MutableStateFlow(WifiStatus())
    val wifi: StateFlow<WifiStatus> = _wifi.asStateFlow()

    private val _bluetooth = MutableStateFlow(BluetoothStatus())
    val bluetooth: StateFlow<BluetoothStatus> = _bluetooth.asStateFlow()

    private val _volume = MutableStateFlow(readVolume())
    val volume: StateFlow<VolumeStatus> = _volume.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private var receiversRegistered = false

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> parseBattery(intent)
                WifiManager.WIFI_STATE_CHANGED_ACTION,
                WifiManager.NETWORK_STATE_CHANGED_ACTION -> refreshWifi()
                BluetoothAdapter.ACTION_STATE_CHANGED,
                BluetoothDevice.ACTION_ACL_CONNECTED,
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> refreshBluetooth()
                "android.media.VOLUME_CHANGED_ACTION" -> _volume.value = readVolume()
            }
        }
    }

    fun start() {
        if (!receiversRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
                addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction("android.media.VOLUME_CHANGED_ACTION")
            }
            context.registerReceiver(systemReceiver, filter)
            receiversRegistered = true
        }
        refreshAll()
    }

    fun stop() {
        if (receiversRegistered) {
            runCatching { context.unregisterReceiver(systemReceiver) }
            receiversRegistered = false
        }
    }

    fun refreshAll() {
        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (batIntent != null) parseBattery(batIntent)
        refreshWifi()
        refreshBluetooth()
        _volume.value = readVolume()
        _settings.value = _settings.value.copy(brightnessPercent = readBrightnessPercent())
    }

    private fun parseBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 100)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        _battery.value = BatteryStatus(
            percent = ((level * 100f) / scale).roundToInt().coerceIn(0, 100),
            isCharging = charging,
        )
    }

    @Suppress("DEPRECATION")
    fun refreshWifi() {
        val enabled = runCatching { wifiManager.isWifiEnabled }.getOrDefault(false)
        val info = runCatching { wifiManager.connectionInfo }.getOrNull()
        val rawSsid = info?.ssid.orEmpty().removePrefix("\"").removeSuffix("\"")
        val connected = enabled && info != null && info.networkId != -1 &&
            rawSsid.isNotBlank() && rawSsid != "<unknown ssid>"
        _wifi.value = WifiStatus(
            enabled = enabled,
            connected = connected,
            ssid = if (connected) rawSsid else if (enabled) "Not Connected" else "Off",
            linkSpeedMbps = if (connected) info.linkSpeed else 0,
            rssi = if (connected) info.rssi else -100,
        )
    }

    fun toggleWifi() {
        val target = !_wifi.value.enabled
        val cmd = if (target) "svc wifi enable" else "svc wifi disable"
        val suOk = runRootCommand(cmd)
        if (!suOk) {
            openWifiSettings()
        } else {
            _wifi.value = _wifi.value.copy(enabled = target)
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshBluetooth() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _bluetooth.value = BluetoothStatus(enabled = false)
            return
        }
        val enabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!enabled) {
            _bluetooth.value = BluetoothStatus(enabled = false)
            return
        }
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val a2dpConnected = runCatching {
            adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
        }.getOrDefault(false)

        val devices = bonded.map { dev ->
            val connected = isDeviceConnected(dev)
            BluetoothDeviceInfo(
                name = runCatching { dev.name }.getOrNull().orEmpty().ifBlank { dev.address },
                address = dev.address,
                isConnected = connected,
            )
        }.sortedByDescending { it.isConnected }

        val activeName = devices.firstOrNull { it.isConnected }?.name
            ?: if (a2dpConnected) "Audio Connected" else null

        _bluetooth.value = BluetoothStatus(
            enabled = true,
            connectedName = activeName,
            pairedDevices = devices,
        )
    }

    private fun isDeviceConnected(device: BluetoothDevice): Boolean {
        return runCatching {
            val m = device.javaClass.getMethod("isConnected")
            (m.invoke(device) as? Boolean) == true
        }.getOrDefault(false)
    }

    fun toggleBluetooth() {
        val target = !_bluetooth.value.enabled
        val cmd = if (target) "svc bluetooth enable" else "svc bluetooth disable"
        val suOk = runRootCommand(cmd)
        if (!suOk) {
            openBluetoothSettings()
        } else {
            _bluetooth.value = _bluetooth.value.copy(enabled = target)
        }
    }

    fun stepVolume(delta: Int): VolumeStatus {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val next = (current + delta).coerceIn(0, max)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        val updated = VolumeStatus(next, max)
        _volume.value = updated
        return updated
    }

    private fun readVolume(): VolumeStatus {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return VolumeStatus(current, max)
    }

    fun stepBrightness(deltaPercent: Int) {
        val next = (_settings.value.brightnessPercent + deltaPercent).coerceIn(5, 100)
        setBrightnessPercent(next)
    }

    fun setBrightnessPercent(percent: Int) {
        val clamped = percent.coerceIn(5, 100)
        val raw = ((clamped / 100f) * 255f).roundToInt().coerceIn(10, 255)
        val wrote = runCatching {
            if (Settings.System.canWrite(context)) {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                )
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    raw,
                )
                true
            } else {
                false
            }
        }.getOrDefault(false)

        if (!wrote) {
            runRootCommand("settings put system screen_brightness_mode 0 && settings put system screen_brightness $raw")
        }
        _settings.value = _settings.value.copy(brightnessPercent = clamped)
    }

    private fun readBrightnessPercent(): Int {
        val raw = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140)
        return ((raw / 255f) * 100f).roundToInt().coerceIn(5, 100)
    }

    fun toggleHaptics() {
        val next = !_settings.value.hapticsEnabled
        prefs.edit().putBoolean("haptics", next).apply()
        _settings.value = _settings.value.copy(hapticsEnabled = next)
    }

    fun toggleClickerSound() {
        val next = !_settings.value.clickerSoundEnabled
        prefs.edit().putBoolean("clicker", next).apply()
        _settings.value = _settings.value.copy(clickerSoundEnabled = next)
    }

    fun cycleSensitivity() {
        val values = WheelSensitivity.entries
        val next = values[(values.indexOf(_settings.value.wheelSensitivity) + 1) % values.size]
        prefs.edit().putString("sensitivity", next.name).apply()
        _settings.value = _settings.value.copy(wheelSensitivity = next)
    }

    fun cycleChassisFinish() {
        val values = ChassisFinish.entries
        val next = values[(values.indexOf(_settings.value.chassisFinish) + 1) % values.size]
        setChassisFinish(next)
    }

    fun setChassisFinish(finish: ChassisFinish) {
        prefs.edit().putString("chassis", finish.name).apply()
        _settings.value = _settings.value.copy(chassisFinish = finish)
    }

    fun applyStickerPreset(preset: StickerPreset) {
        val list = when (preset) {
            StickerPreset.NONE -> emptyList()
            StickerPreset.Y2K_RAW -> listOf(
                PlacedSticker("y1", StickerKind.CD_R, 0.14f, 0.56f, -14f, 1.05f),
                PlacedSticker("y2", StickerKind.GLITTER_STARS, 0.86f, 0.56f, 10f, 1.05f),
                PlacedSticker("y3", StickerKind.FOIL_HEART, 0.30f, 0.53f, -10f, 0.85f),
                PlacedSticker("y4", StickerKind.STAR_CHARM, 0.72f, 0.53f, 12f, 0.86f),
                PlacedSticker("y5", StickerKind.FLIP_PHONE, 0.12f, 0.89f, -12f, 1.05f),
                PlacedSticker("y6", StickerKind.KAOMOJI, 0.44f, 0.92f, -4f, 1.05f),
                PlacedSticker("y7", StickerKind.CHERRY_CHARM, 0.87f, 0.88f, 12f, 1.05f),
                PlacedSticker("y8", StickerKind.PINK_BOW, 0.11f, 0.65f, -20f, 0.82f),
                PlacedSticker("y9", StickerKind.POP_BUBBLES, 0.89f, 0.64f, 12f, 0.85f),
                PlacedSticker("y10", StickerKind.STAR_BTN, 0.68f, 0.92f, 8f, 0.82f),
            )
            StickerPreset.MIXTAPE_CHROME -> listOf(
                PlacedSticker("m1", StickerKind.MIX_TAPE, 0.17f, 0.55f, -10f, 1.05f),
                PlacedSticker("m2", StickerKind.RETRO_CAMERA, 0.84f, 0.55f, 9f, 1.02f),
                PlacedSticker("m3", StickerKind.ANGEL_PIN, 0.16f, 0.90f, -14f, 1.08f),
                PlacedSticker("m4", StickerKind.CD_R, 0.85f, 0.89f, 12f, 1.05f),
                PlacedSticker("m5", StickerKind.SATURN, 0.50f, 0.93f, -6f, 0.98f),
                PlacedSticker("m6", StickerKind.STAR_CHARM, 0.10f, 0.64f, -16f, 0.82f),
                PlacedSticker("m7", StickerKind.CHERRY_CHARM, 0.89f, 0.65f, 14f, 0.90f),
            )
            StickerPreset.COQUETTE_CUTE -> listOf(
                PlacedSticker("c1", StickerKind.PINK_BOW, 0.15f, 0.55f, -14f, 1.02f),
                PlacedSticker("c2", StickerKind.STAR_NOTE, 0.85f, 0.56f, 10f, 1.0f),
                PlacedSticker("c3", StickerKind.CLOUD_BTN, 0.31f, 0.53f, -8f, 0.82f),
                PlacedSticker("c4", StickerKind.HEART_BTN, 0.14f, 0.89f, -12f, 0.95f),
                PlacedSticker("c5", StickerKind.BLUE_BOW, 0.46f, 0.92f, 4f, 0.95f),
                PlacedSticker("c6", StickerKind.GLITTER_STARS, 0.85f, 0.89f, 12f, 1.02f),
                PlacedSticker("c7", StickerKind.FOIL_HEART, 0.89f, 0.64f, 14f, 0.85f),
            )
        }
        saveStickers(list)
    }

    fun addSticker(kind: StickerKind): String {
        val current = _settings.value.stickers
        // Place new stickers in open spots around the Click Wheel
        val slots = listOf(
            0.15f to 0.55f,
            0.85f to 0.55f,
            0.15f to 0.90f,
            0.85f to 0.90f,
            0.50f to 0.92f,
            0.12f to 0.72f,
            0.88f to 0.72f,
            0.34f to 0.53f,
            0.66f to 0.53f,
        )
        val (x, y) = slots[current.size % slots.size]
        val rot = listOf(-12f, 10f, -8f, 12f, -5f, 8f)[current.size % 6]
        val id = UUID.randomUUID().toString().take(8)
        val updated = current + PlacedSticker(id, kind, x, y, rot, 1f)
        saveStickers(updated)
        return id
    }

    fun moveSticker(id: String, xFraction: Float, yFraction: Float) {
        val updated = _settings.value.stickers.map {
            if (it.id == id) it.copy(xFraction = xFraction, yFraction = yFraction) else it
        }
        saveStickers(updated)
    }

    fun rotateSticker(id: String, deltaDeg: Float) {
        val updated = _settings.value.stickers.map {
            if (it.id == id) it.copy(rotationDeg = (it.rotationDeg + deltaDeg) % 360f) else it
        }
        saveStickers(updated)
    }

    fun scaleSticker(id: String, delta: Float) {
        val updated = _settings.value.stickers.map {
            if (it.id == id) it.copy(scale = (it.scale + delta).coerceIn(0.6f, 1.55f)) else it
        }
        saveStickers(updated)
    }

    fun removeSticker(id: String) {
        saveStickers(_settings.value.stickers.filterNot { it.id == id })
    }

    fun clearStickers() {
        saveStickers(emptyList())
    }

    private fun saveStickers(stickers: List<PlacedSticker>) {
        val arr = JSONArray()
        stickers.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("kind", s.kind.name)
                    put("x", s.xFraction.toDouble())
                    put("y", s.yFraction.toDouble())
                    put("r", s.rotationDeg.toDouble())
                    put("s", s.scale.toDouble())
                }
            )
        }
        prefs.edit().putString("stickers_json", arr.toString()).apply()
        _settings.value = _settings.value.copy(stickers = stickers)
    }

    private fun loadStickers(): List<PlacedSticker> {
        val raw = prefs.getString("stickers_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val kind = StickerKind.entries.firstOrNull { it.name == obj.optString("kind") }
                        ?: continue
                    add(
                        PlacedSticker(
                            id = obj.optString("id", "st$i"),
                            kind = kind,
                            xFraction = obj.optDouble("x", 0.15).toFloat(),
                            yFraction = obj.optDouble("y", 0.55).toFloat(),
                            rotationDeg = obj.optDouble("r", 0.0).toFloat(),
                            scale = obj.optDouble("s", 1.0).toFloat(),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toggleNotchBlackMask() {
        val next = !_settings.value.notchBlackMask
        prefs.edit().putBoolean("notch_mask", next).apply()
        _settings.value = _settings.value.copy(notchBlackMask = next)
    }

    fun toggleKioskLock() {
        val next = !_settings.value.kioskLockEnabled
        prefs.edit().putBoolean("kiosk_lock", next).apply()
        _settings.value = _settings.value.copy(kioskLockEnabled = next)
    }

    fun storageSummary(): String {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val freeGb = (stat.availableBytes.toDouble() / (1024.0 * 1024.0 * 1024.0))
            val totalGb = (stat.totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0))
            String.format("%.1f GB free / %.1f GB", freeGb, totalGb)
        }.getOrDefault("Unknown")
    }

    fun openWifiSettings() {
        startSettingsIntent(Settings.ACTION_WIFI_SETTINGS)
    }

    fun openBluetoothSettings() {
        startSettingsIntent(Settings.ACTION_BLUETOOTH_SETTINGS)
    }

    fun openAndroidSettings() {
        startSettingsIntent(Settings.ACTION_SETTINGS)
    }

    fun openNotificationListenerSettings() {
        startSettingsIntent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }

    private fun startSettingsIntent(action: String) {
        runCatching {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun loadSettings(): UserSettings {
        val sensName = prefs.getString("sensitivity", WheelSensitivity.MEDIUM.name)
        val sens = WheelSensitivity.entries.firstOrNull { it.name == sensName } ?: WheelSensitivity.MEDIUM
        val finName = prefs.getString("chassis", ChassisFinish.SILVER.name)
        val fin = ChassisFinish.entries.firstOrNull { it.name == finName } ?: ChassisFinish.SILVER
        return UserSettings(
            hapticsEnabled = prefs.getBoolean("haptics", true),
            clickerSoundEnabled = prefs.getBoolean("clicker", true),
            wheelSensitivity = sens,
            chassisFinish = fin,
            notchBlackMask = prefs.getBoolean("notch_mask", false),
            kioskLockEnabled = prefs.getBoolean("kiosk_lock", true),
            stickers = loadStickers(),
            brightnessPercent = readBrightnessPercent(),
        )
    }

    private fun runRootCommand(command: String): Boolean {
        return runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            proc.waitFor() == 0
        }.getOrDefault(false)
    }
}
