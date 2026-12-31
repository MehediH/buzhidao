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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    BLACK("Space Black"),
}

data class UserSettings(
    val hapticsEnabled: Boolean = true,
    val clickerSoundEnabled: Boolean = true,
    val wheelSensitivity: WheelSensitivity = WheelSensitivity.MEDIUM,
    val chassisFinish: ChassisFinish = ChassisFinish.SILVER,
    val notchBlackMask: Boolean = false,
    val kioskLockEnabled: Boolean = true,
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
        prefs.edit().putString("chassis", next.name).apply()
        _settings.value = _settings.value.copy(chassisFinish = next)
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
