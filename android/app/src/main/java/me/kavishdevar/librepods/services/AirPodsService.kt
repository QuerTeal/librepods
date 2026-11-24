/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

@file:OptIn(ExperimentalEncodingApi::class)

package me.kavishdevar.librepods.services

//import me.kavishdevar.librepods.utils.CrossDevice
//import me.kavishdevar.librepods.utils.CrossDevicePackets
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import me.kavishdevar.librepods.bluetooth.DeferredPlaybackGate
import me.kavishdevar.librepods.bluetooth.CallGestureGuard
import me.kavishdevar.librepods.bluetooth.CallPhase
import android.os.IBinder
import android.os.Looper
import android.os.ParcelUuid
import android.os.UserHandle
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresPermission
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import me.kavishdevar.librepods.BuildConfig
import me.kavishdevar.librepods.MainActivity
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.bluetooth.AACPManager
import me.kavishdevar.librepods.bluetooth.AACPManager.Companion.StemPressType
import me.kavishdevar.librepods.bluetooth.ATTManagerv2
import me.kavishdevar.librepods.bluetooth.BLEManager
import me.kavishdevar.librepods.bluetooth.BluetoothConnectionManager
import me.kavishdevar.librepods.bluetooth.ConnectionCoordinator
import me.kavishdevar.librepods.bluetooth.PopupScreenGate
import android.app.KeyguardManager
import android.os.PowerManager
import me.kavishdevar.librepods.bluetooth.ControlConnectionPhase
import me.kavishdevar.librepods.bluetooth.SettingPhase
import me.kavishdevar.librepods.bluetooth.ControlConnectionState
import me.kavishdevar.librepods.bluetooth.MicrophoneStream
import me.kavishdevar.librepods.bluetooth.SensorDataWx
import me.kavishdevar.librepods.bluetooth.SocketDeadline
import me.kavishdevar.librepods.bluetooth.AudioTakeoverOptions
import me.kavishdevar.librepods.bluetooth.AudioTakeoverPolicy
import me.kavishdevar.librepods.utils.XposedState
import me.kavishdevar.librepods.bluetooth.CompanionRegistration
import me.kavishdevar.librepods.bluetooth.AutomaticConnectionGuard
import me.kavishdevar.librepods.bluetooth.ConnectionEvidence
import me.kavishdevar.librepods.bluetooth.ConnectionIntent
import me.kavishdevar.librepods.bluetooth.createBluetoothSocket
import me.kavishdevar.librepods.data.AirPodsInstance
import me.kavishdevar.librepods.data.AirPodsModels
import me.kavishdevar.librepods.data.AirPodsNotifications
import me.kavishdevar.librepods.data.Battery
import me.kavishdevar.librepods.data.BatteryComponent
import me.kavishdevar.librepods.data.BatteryStatus
import me.kavishdevar.librepods.data.combinedBudsBattery
import me.kavishdevar.librepods.data.Capability
import me.kavishdevar.librepods.data.CustomEq
import me.kavishdevar.librepods.data.HealthConnectHeartRate
import me.kavishdevar.librepods.data.hasReportedLevel
import me.kavishdevar.librepods.data.heldAtOptimizedLimit
import me.kavishdevar.librepods.data.isOnCharge
import me.kavishdevar.librepods.data.HeartRateMonitor
import me.kavishdevar.librepods.data.HeartRateStatus
import me.kavishdevar.librepods.data.RecordingMonitor
import me.kavishdevar.librepods.data.Recordings
import me.kavishdevar.librepods.audio.AirPodsRecorder
import me.kavishdevar.librepods.data.StemAction
import me.kavishdevar.librepods.data.XposedRemotePrefProvider
import me.kavishdevar.librepods.data.isHeadTrackingData
import me.kavishdevar.librepods.presentation.overlays.IslandType
import me.kavishdevar.librepods.presentation.overlays.IslandWindow
import me.kavishdevar.librepods.presentation.overlays.PopupWindow
import me.kavishdevar.librepods.presentation.widgets.BatteryWidget
import me.kavishdevar.librepods.presentation.widgets.NoiseControlWidget
import me.kavishdevar.librepods.utils.GestureDetector
import me.kavishdevar.librepods.utils.HeadTracking
import me.kavishdevar.librepods.utils.MediaController
import me.kavishdevar.librepods.utils.SystemApisUtils
import me.kavishdevar.librepods.utils.SystemApisUtils.DEVICE_TYPE_UNTETHERED_HEADSET
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_COMPANION_APP
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_DEVICE_TYPE
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_MAIN_ICON
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_MANUFACTURER_NAME
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_MODEL_NAME
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_BATTERY
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_CHARGING
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_ICON
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_LOW_BATTERY_THRESHOLD
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_BATTERY
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_CHARGING
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_ICON
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_LOW_BATTERY_THRESHOLD
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_BATTERY
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_CHARGING
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_ICON
import me.kavishdevar.librepods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_LOW_BATTERY_THRESHOLD
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.io.encoding.ExperimentalEncodingApi
import java.io.IOException
import java.util.concurrent.Executors
import android.os.SystemClock

private const val TAG = "AirPodsService"

object ServiceManager {
    private var service: AirPodsService? = null

    @Synchronized
    fun getService(): AirPodsService? {
        return service
    }

    @Synchronized
    fun setService(service: AirPodsService?) {
        this.service = service
    }
}

// @Suppress("unused")
class AirPodsService : Service(), SharedPreferences.OnSharedPreferenceChangeListener {
    var macAddress = ""
    var localMac = ""
    lateinit var aacpManager: AACPManager
    lateinit var attManager: ATTManagerv2
    var airpodsInstance: AirPodsInstance? = null
    var cameraActive = false
    private var cameraShutterListener: (() -> Unit)? = null
    private var cameraOwner: Any? = null
    private var disconnectedBecauseReversed = false
    private var otherDeviceTookOver = false
    private lateinit var automaticConnectionGuard: AutomaticConnectionGuard
    private val _automaticReconnectPaused = MutableStateFlow(false)
    val automaticReconnectPaused: StateFlow<Boolean> = _automaticReconnectPaused
    private var localAclConnected = false
    internal var profileConnectionRequests = 0
        private set
    internal var controlConnectionRequests = 0
        private set

    data class ServiceConfig(
        var deviceName: String = "AirPods",
        var earDetectionEnabled: Boolean = true,
        var conversationalAwarenessPauseMusic: Boolean = false,
        var showPhoneBatteryInWidget: Boolean = true,
        var relativeConversationalAwarenessVolume: Boolean = true,
        var headGestures: Boolean = true,
        var disconnectWhenNotWearing: Boolean = false,
        var conversationalAwarenessVolume: Int = 43,
        var qsClickBehavior: String = "cycle",
        var bleOnlyMode: Boolean = false,

        // AirPods state-based takeover
        var takeoverWhenDisconnected: Boolean = true,
        var takeoverWhenIdle: Boolean = true,
        var takeoverWhenMusic: Boolean = false,
        var takeoverWhenCall: Boolean = true,

        // Phone state-based takeover
        var takeoverWhenRingingCall: Boolean = true,
        var takeoverWhenMediaStart: Boolean = true,

        var leftSinglePressAction: StemAction = StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!,
        var rightSinglePressAction: StemAction = StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!,

        var leftDoublePressAction: StemAction = StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!,
        var rightDoublePressAction: StemAction = StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!,

        var leftTriplePressAction: StemAction = StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!,
        var rightTriplePressAction: StemAction = StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!,

        var leftLongPressAction: StemAction = StemAction.defaultActions[StemPressType.LONG_PRESS]!!,
        var rightLongPressAction: StemAction = StemAction.defaultActions[StemPressType.LONG_PRESS]!!,

        var cameraAction: StemPressType? = null,

        // AirPods device information
        var airpodsName: String = "",
        var airpodsModelNumber: String = "",
        var airpodsManufacturer: String = "",
        var airpodsSerialNumber: String = "",
        var airpodsLeftSerialNumber: String = "",
        var airpodsRightSerialNumber: String = "",
        var airpodsVersion1: String = "",
        var airpodsVersion2: String = "",
        var airpodsVersion3: String = "",
        var airpodsHardwareRevision: String = "",
        var airpodsUpdaterIdentifier: String = "",

        // phone's mac, needed for tipi
        var selfMacAddress: String = ""
    )

    private lateinit var config: ServiceConfig

    inner class LocalBinder : Binder() {
        fun getService(): AirPodsService = this@AirPodsService
    }

    private lateinit var sharedPreferencesLogs: SharedPreferences
    private lateinit var sharedPreferences: SharedPreferences
    private val packetLogKey = "packet_log"
    private val _packetLogsFlow = MutableStateFlow<Set<String>>(emptySet())
    val packetLogsFlow: StateFlow<Set<String>> get() = _packetLogsFlow

    private lateinit var telephonyManager: TelephonyManager
    private lateinit var phoneStateListener: TelephonyCallback
    private var phoneCallbackRegistered = false
    private val maxLogEntries = 1000
    private val inMemoryLogs = mutableSetOf<String>()

    private var handleIncomingCallOnceConnected = false

    lateinit var bleManager: BLEManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val connectionCoordinator = ConnectionCoordinator<BluetoothSocket>()
    private val socketWatchdog = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "AACP-Timeout").apply { isDaemon = true }
    }
    private val _controlConnectionState = MutableStateFlow(ControlConnectionState())
    val controlConnectionState: StateFlow<ControlConnectionState> = _controlConnectionState
    private var sessionJob: Job? = null
    private var retryJob: Job? = null
    private var initializationDeadline: SocketDeadline? = null
    private var retryAttempts = 0
    private var serviceDestroyed = false
    private val audioConnectedAddresses = mutableSetOf<String>()
    private val audioProfiles = mutableMapOf<String, MutableSet<Int>>()
    private val wearResumeGate = DeferredPlaybackGate(SystemClock::elapsedRealtime)
    private val callGestureGuard = CallGestureGuard()
    private var headTrackingForCall = false

    companion object {
        init {
            System.loadLibrary("bluetooth_socket")
        }

        private const val CONNECT_DEADLINE_MS = 2500L
        private const val FIRST_RETRY_MS = 400L
        private const val HANDSHAKE_RESEND_MS = 1200L
        private const val HANDSHAKE_RESENDS = 4
        const val CHARGE_FULLY_PENDING_KEY = "charge_fully_pending"
        private const val OPTIMIZED_LIMIT_SEEN_KEY = "optimized_charge_limit_seen"
        const val HEART_RATE_ALERT_KEY = "heart_rate_alert"
        const val HEART_RATE_ALERT_THRESHOLD_KEY = "heart_rate_alert_threshold"
        /** Measure heart rate whenever the AirPods are worn; off by default. */
        const val HEART_RATE_AUTO_KEY = "heart_rate_auto"
        /** A popup opened by the AirPods connecting shows the Optimized Charge Limit message this much later. */
        private const val LINK_POPUP_OPTIMIZED_DELAY_MS = 900L
        private const val HEART_RATE_ALERT_CHANNEL = "heart_rate_alert"
        private const val HEART_RATE_ALERT_ID = 41
        /** When the Optimized Charge Limit, turned off "until tomorrow", comes back on (epoch ms). */
        const val OPTIMIZED_LIMIT_RESUME_AT_KEY = "optimized_charge_limit_resume_at"
        /** Battery low and fully charged notifications, on by default as on iOS. */
        const val CHARGING_ALERTS_KEY = "charging_alerts"
        private const val CHARGING_ALERTS_CHANNEL = "charging_alerts"
        private const val CHARGING_ALERT_ID = 42
        /** Levels the buds in use are warned at, once each until they charge again. */
        private val LOW_BATTERY_ALERT_LEVELS = listOf(20, 10)
    }

    private val bleStatusListener = object : BLEManager.AirPodsStatusListener {
        @SuppressLint("NewApi")
        override fun onDeviceStatusChanged(
            device: BLEManager.AirPodsStatus, previousStatus: BLEManager.AirPodsStatus?
        ) {
            connectIfFree(device)
            Log.d(TAG, "Device status changed")
            publishBleBattery(device)
        }

        override fun onBroadcastFromNewAddress(device: BLEManager.AirPodsStatus) {
            // Opening the case starts a fresh advertising address, so this is usually the first
            // sign of an open lid; a status change may never follow.
            connectIfFree(device)
            publishBleBattery(device)
            Log.d(TAG, "New address detected")
        }

        override fun onLidStateChanged(
            lidOpen: Boolean,
        ) {
            if (lidOpen) {
                Log.d(TAG, "Lid opened")
                bleManager.getMostRecentStatus()?.let(::connectIfFree)
                bleManager.getMostRecentStatus()?.let(::publishBleBattery)
                val interactive = getSystemService(PowerManager::class.java).isInteractive
                if (popupScreenGate.onLidOpened(interactive, SystemClock.elapsedRealtime())) {
                    showLidPopup()
                } else {
                    Log.d(TAG, "Lid opened on a dark screen; popup waits for the user")
                }
                sendBatteryBroadcast()
            } else {
                Log.d(TAG, "Lid closed")
                // The guard needs to see the close to recognise the next opening as new.
                bleManager.getMostRecentStatus()?.let(::observeConnectionCase)
                popupScreenGate.onLidClosedOrUnknown()
                dismissPopup()
            }
        }

        override fun onLidStateUnknown() {
            // This only expires the UI; it does not disconnect audio or control.
            popupScreenGate.onLidClosedOrUnknown()
            dismissPopup()
        }

        override fun onEarStateChanged(
            device: BLEManager.AirPodsStatus, leftInEar: Boolean, rightInEar: Boolean
        ) {
            Log.d(TAG, "Ear state changed - Left: $leftInEar, Right: $rightInEar")

            // In BLE-only mode, ear detection is purely based on BLE data
            if (config.bleOnlyMode) {
                Log.d(TAG, "BLE-only mode: ear detection from BLE data")
            }
        }

        override fun onBatteryChanged(device: BLEManager.AirPodsStatus) {
            publishBleBattery(device)
        }

        override fun onDeviceDisappeared() {
            Log.d(TAG, "All disappeared")
            if (BluetoothConnectionManager.aacpSocket?.isConnected != true) updateNotificationContent(false)
        }
    }

    private fun publishBleBattery(status: BLEManager.AirPodsStatus) {
        val previous = batteryNotification.getBattery()
        if (status.isCaseAdvertisement) {
            batteryNotification.updateFromCase(
                status.leftBattery, status.isLeftCharging,
                status.rightBattery, status.isRightCharging,
                status.caseBattery, status.isCaseCharging,
                seenMillis = status.lastSeen
            )
        } else if (BluetoothConnectionManager.aacpSocket?.isConnected != true) {
            batteryNotification.setBatteryDirect(
                status.leftBattery, status.isLeftCharging,
                status.rightBattery, status.isRightCharging,
                status.caseBattery, status.isCaseCharging
            )
        } else return
        val current = batteryNotification.getBattery()
        if (current == previous) return
        Log.i(TAG, "Battery refreshed from ${if (status.isCaseAdvertisement) "case" else "pods"}: " +
            current.joinToString { "${it.getComponentName()}=${it.level}/${it.getStatusName()}" })
        updateBattery()
        restoreOptimizedChargeLimitIfDone()
    }

    fun isBluetoothSocketExempted(): Boolean {
        return try {
            BluetoothSocket::class.java.declaredConstructors // will throw if still blocked
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }


    @SuppressLint("MissingPermission", "UnspecifiedRegisterReceiverFlag", "HardwareIds")
    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "lib exempt worked: ${isBluetoothSocketExempted()}")

        sharedPreferencesLogs = getSharedPreferences("packet_logs", MODE_PRIVATE)

        // Legacy packet history could contain pairing secrets or personal metadata.
        sharedPreferencesLogs.edit { remove(packetLogKey) }
        _packetLogsFlow.value = inMemoryLogs.toSet()

        sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE)
        initializeConfig()
        automaticConnectionGuard = AutomaticConnectionGuard(sharedPreferences.getBoolean("control_handoff_paused", false))
        _automaticReconnectPaused.value = automaticConnectionGuard.paused

        aacpManager = AACPManager()
        initializeAACPManagerCallback()

        attManager = ATTManagerv2()

        sharedPreferences.registerOnSharedPreferenceChangeListener(this)

        localMac = config.selfMacAddress
        if (localMac.isEmpty()) {
            if (checkSelfPermission("android.permission.LOCAL_MAC_ADDRESS") == PackageManager.PERMISSION_GRANTED) {
                val bluetoothManager = getSystemService(BluetoothManager::class.java)
                val bluetoothAdapter = bluetoothManager.adapter
                localMac = bluetoothAdapter.address
            } else {
                localMac = try {
                    val process = Runtime.getRuntime().exec(
                        arrayOf("su", "-c", "settings get secure bluetooth_address")
                    )

                    val exitCode = process.waitFor()

                    if (exitCode == 0) {
                        process.inputStream.bufferedReader().use { it.readLine()?.trim().orEmpty() }
                    } else {
                        ""
                    }
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "Error retrieving local MAC address: ${e.message}. We probably aren't rooted."
                    )
                    ""
                }
            }
            config.selfMacAddress = localMac
            sharedPreferences.edit {
                putString("self_mac_address", localMac)
            }
        }

        ServiceManager.setService(this)
        startForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            initGestureDetector()
        } else {
            gestureDetector = null
            config.headGestures = false
            sharedPreferences.edit { putBoolean("head_gestures", false) }
            Log.d(TAG, "Head gestures disabled as device is running Android 9 or below")
        }

        bleManager = BLEManager(this)
        bleManager.setAirPodsStatusListener(bleStatusListener)

        sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE)

        with(sharedPreferences) {
            edit {
                if (!contains("conversational_awareness_pause_music")) putBoolean(
                    "conversational_awareness_pause_music", false
                )
                if (!contains("personalized_volume")) putBoolean("personalized_volume", false)
                if (!contains("automatic_ear_detection")) putBoolean(
                    "automatic_ear_detection", true
                )
                if (!contains("long_press_nc")) putBoolean("long_press_nc", true)
                if (!contains("show_phone_battery_in_widget")) putBoolean(
                    "show_phone_battery_in_widget", true
                )
                if (!contains("single_anc")) putBoolean("single_anc", true)
                if (!contains("long_press_transparency")) putBoolean(
                    "long_press_transparency", true
                )
                if (!contains("conversational_awareness")) putBoolean(
                    "conversational_awareness", true
                )
                if (!contains("relative_conversational_awareness_volume")) putBoolean(
                    "relative_conversational_awareness_volume", true
                )
                if (!contains("long_press_adaptive")) putBoolean("long_press_adaptive", true)
                if (!contains("loud_sound_reduction")) putBoolean("loud_sound_reduction", true)
                if (!contains("long_press_off")) putBoolean("long_press_off", false)
                if (!contains("volume_control")) putBoolean("volume_control", true)
                if (!contains("head_gestures")) putBoolean("head_gestures", true)
                if (!contains("disconnect_when_not_wearing")) putBoolean(
                    "disconnect_when_not_wearing", false
                )

                // AirPods state-based takeover
                if (!contains("takeover_when_disconnected")) putBoolean(
                    "takeover_when_disconnected", false
                )
                if (!contains("takeover_when_idle")) putBoolean("takeover_when_idle", false)
                if (!contains("takeover_when_music")) putBoolean("takeover_when_music", false)
                if (!contains("takeover_when_call")) putBoolean("takeover_when_call", false)

                // Phone state-based takeover
                if (!contains("takeover_when_ringing_call")) putBoolean(
                    "takeover_when_ringing_call", false
                )
                if (!contains("takeover_when_media_start")) putBoolean(
                    "takeover_when_media_start", false
                )

                if (!contains("adaptive_strength")) putInt("adaptive_strength", 51)
                if (!contains("tone_volume")) putInt("tone_volume", 75)
                if (!contains("conversational_awareness_volume")) putInt(
                    "conversational_awareness_volume", 43
                )

                if (!contains("qs_click_behavior")) putString("qs_click_behavior", "cycle")
                if (!contains("name")) putString("name", "AirPods")

                if (!contains("left_single_press_action")) putString(
                    "left_single_press_action",
                    StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!.name
                )
                if (!contains("right_single_press_action")) putString(
                    "right_single_press_action",
                    StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!.name
                )
                if (!contains("left_double_press_action")) putString(
                    "left_double_press_action",
                    StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!.name
                )
                if (!contains("right_double_press_action")) putString(
                    "right_double_press_action",
                    StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!.name
                )
                if (!contains("left_triple_press_action")) putString(
                    "left_triple_press_action",
                    StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!.name
                )
                if (!contains("right_triple_press_action")) putString(
                    "right_triple_press_action",
                    StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!.name
                )
                if (!contains("left_long_press_action")) putString(
                    "left_long_press_action",
                    StemAction.defaultActions[StemPressType.LONG_PRESS]!!.name
                )
                if (!contains("right_long_press_action")) putString(
                    "right_long_press_action",
                    StemAction.defaultActions[StemPressType.LONG_PRESS]!!.name
                )
                if (!contains("camera_action")) putString("camera_action", "SINGLE_PRESS")

            }
        }

        initializeConfig()

        externalBroadcastReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "me.kavishdevar.librepods.SET_ANC_MODE") {
                    if (intent.hasExtra("mode")) {
                        val mode = intent.getIntExtra("mode", -1)
                        if (mode in 1..4) {
                            aacpManager.sendControlCommand(
                                AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value,
                                mode
                            )
                        }
                    } else {
                        val currentMode = ancNotification.status
                        val configByte = sharedPreferences.getInt("long_press_byte", 0b0111)
                        val nextMode = getNextMode(currentMode = currentMode, configByte = configByte, isOffListeningModeAllowed())

                        aacpManager.sendControlCommand(
                            AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value,
                            nextMode
                        )
                        Log.d(
                            TAG,
                            "Cycling ANC mode from $currentMode to $nextMode"
                        )
                    }
                } else  if (intent?.action == "me.kavishdevar.librepods.CONVO_DETECT") {
                    if (intent.hasExtra("enabled")) {
                        val enabled = intent.getBooleanExtra("enabled", false)
                        aacpManager.sendControlCommand(
                            AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG.value,
                            enabled
                        )
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(externalBroadcastReceiver, externalBroadcastFilter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                externalBroadcastReceiver, externalBroadcastFilter
            )
        }
        val audioManager = this@AirPodsService.getSystemService(AUDIO_SERVICE) as AudioManager
        MediaController.initialize(
            audioManager, this@AirPodsService.getSharedPreferences(
                "settings", MODE_PRIVATE
            ),
            replayAllowed = { !serviceDestroyed && connectionCoordinator.state.phase == ControlConnectionPhase.READY &&
                earDetectionNotification.status.contains(0x00.toByte()) && !isInCall &&
                callGestureGuard.phase == CallPhase.IDLE }
        )
//        Log.d(TAG, "Initializing CrossDevice")
//        CoroutineScope(Dispatchers.IO).launch {
//            CrossDevice.init(this@AirPodsService)
//            Log.d(TAG, "CrossDevice initialized")
//        }

        sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE)
        macAddress = sharedPreferences.getString("mac_address", "") ?: ""

        telephonyManager = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        phoneStateListener = object: TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                callGestureGuard.update(when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> CallPhase.RINGING
                    TelephonyManager.CALL_STATE_OFFHOOK -> CallPhase.ACTIVE
                    else -> CallPhase.IDLE
                })
                if (state != TelephonyManager.CALL_STATE_IDLE) {
                    wearResumeGate.cancel()
                    MediaController.cancelReplay()
                }
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> {
                        val leAvailableForAudio =
                            currentTakeoverInEar() == true
//                        if ((CrossDevice.isAvailable && !isConnectedLocally && earDetectionNotification.status.contains(0x00)) || leAvailableForAudio) CoroutineScope(Dispatchers.IO).launch {
                        if (leAvailableForAudio) serviceScope.launch { takeOver("call") }
                        handleIncomingCallOnceConnected = true
                        if (config.headGestures) {
                            handleIncomingCall()
                        }
                    }

                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        val leAvailableForAudio =
                            currentTakeoverInEar() == true
//                        if ((CrossDevice.isAvailable && !isConnectedLocally && earDetectionNotification.status.contains(0x00)) || leAvailableForAudio) CoroutineScope(
                        if (leAvailableForAudio) serviceScope.launch { takeOver("call") }
                        isInCall = true
                        endCallGestureDetection()
                    }

                    TelephonyManager.CALL_STATE_IDLE -> {
                        isInCall = false
                        handleIncomingCallOnceConnected = false
                        endCallGestureDetection()
                    }
                }
            }
        }
        refreshCallStateMonitoring()

        syncPhoneBatteryReceiver(config.showPhoneBatteryInWidget)
        // Times out unanswered setting writes, and sleeps while none is waiting.
        serviceScope.launch {
            aacpManager.commandTracker.states.collectLatest { states ->
                while (states.values.any { it.phase == SettingPhase.PENDING }) {
                    delay(500)
                    aacpManager.commandTracker.expire()
                }
            }
        }
        val serviceIntentFilter = IntentFilter().apply {
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.bluetooth.device.action.BOND_STATE_CHANGED")
            addAction("android.bluetooth.device.action.NAME_CHANGED")
            addAction("android.bluetooth.adapter.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.headset.action.VENDOR_SPECIFIC_HEADSET_EVENT")
            addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.a2dp.profile.action.PLAYING_STATE_CHANGED")
            addAction("android.bluetooth.device.action.UUID")
        }

        connectionReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == AirPodsNotifications.AIRPODS_CONNECTION_DETECTED) {
                    val detected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra("device", BluetoothDevice::class.java)
                    } else {
                        intent.getParcelableExtra("device") as BluetoothDevice?
                    } ?: return
                    if (macAddress.isNotEmpty() && macAddress != detected.address) return
                    device = detected

                    if (config.deviceName == "AirPods" && device?.name != null) {
                        config.deviceName = device?.name ?: "AirPods"
                        sharedPreferences.edit { putString("name", config.deviceName) }
                    }

//                    Log.d("AirPodsCrossDevice", CrossDevice.isAvailable.toString())
//                    if (!CrossDevice.isAvailable) {
                    Log.d(TAG, "${config.deviceName} connected")
                    val bluetoothManager = getSystemService(BluetoothManager::class.java)
                    connectToSocket(bluetoothManager.adapter, detected)
                    Log.d(TAG, "Setting metadata")
                    setMetadatas(device!!)
//                    isConnectedLocally = true
                    macAddress = device!!.address
                    sharedPreferences.edit {
                        putString("mac_address", macAddress)
                    }
//                    }

                } else if (intent?.action == AirPodsNotifications.AIRPODS_DISCONNECTED) {
                    // Late broadcasts must not clear a newly connecting/connected control session.
                    if (connectionCoordinator.state.phase in listOf(ControlConnectionPhase.CONNECTING,
                            ControlConnectionPhase.INITIALIZING, ControlConnectionPhase.READY)) return
                    device = null
//                    isConnectedLocally = false
                    updateNotificationContent(false)
                }
            }
        }
        val showIslandReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "me.kavishdevar.librepods.cross_device_island") {
                    showIsland(
                        this@AirPodsService,
                        batteryNotification.getBattery().combinedBudsBattery()?.level ?: -1
                    )
                } else if (intent?.action == AirPodsNotifications.DISCONNECT_RECEIVERS) {
                    try {
                        context?.unregisterReceiver(this)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }

        val showIslandIntentFilter = IntentFilter().apply {
            addAction("me.kavishdevar.librepods.cross_device_island")
            addAction(AirPodsNotifications.DISCONNECT_RECEIVERS)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(showIslandReceiver, showIslandIntentFilter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                showIslandReceiver, showIslandIntentFilter
            )
        }

        val deviceIntentFilter = IntentFilter().apply {
            addAction(AirPodsNotifications.AIRPODS_CONNECTION_DETECTED)
            addAction(AirPodsNotifications.AIRPODS_DISCONNECTED)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(connectionReceiver, deviceIntentFilter, RECEIVER_NOT_EXPORTED)
            registerReceiver(bluetoothReceiver, serviceIntentFilter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                connectionReceiver, deviceIntentFilter
            )
            registerReceiver(bluetoothReceiver, serviceIntentFilter)
        }

        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter

        // Only the saved AirPods, or bonded devices whose cached SDP record already shows AACP, are
        // candidates. An SDP query to every bonded device pages cars and other headsets that aren't
        // connected; a device connecting later is identified by the ACL/UUID receivers instead.
        val aacpUuid = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")
        bluetoothAdapter.bondedDevices.filter { device ->
            if (macAddress.isNotEmpty()) device.address == macAddress
            else device.uuids?.contains(aacpUuid) == true
        }.forEach { device ->
            // The saved AirPods without a cached record are the one case worth a single SDP query.
            if (device.uuids == null) device.fetchUuidsWithSdp()
            for (audioProfile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
                bluetoothAdapter.getProfileProxy(
                    this, object : BluetoothProfile.ServiceListener {
                        @SuppressLint("NewApi")
                        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                            if (profile == audioProfile) {
                                val connectedDevices = proxy.connectedDevices
                                if (device in connectedDevices &&
                                    (macAddress.isEmpty() || macAddress == device.address)) {
                                    audioConnectedAddresses.add(device.address)
                                    localAclConnected = true
                                    automaticConnectionGuard.localConnectionEstablished()
                                    audioProfiles.getOrPut(device.address) { mutableSetOf() }.add(profile)
                                    if (profile == BluetoothProfile.A2DP) serviceScope.launch(Dispatchers.IO) {
                                        me.kavishdevar.librepods.data.LastConnectionLocationStore.recordConnection(
                                            this@AirPodsService, device.address)
                                    }
//                                        if (!CrossDevice.isAvailable) {
                                    serviceScope.launch {
                                        connectToSocket(bluetoothAdapter, device)
                                    }
                                    setMetadatas(device)
                                    macAddress = device.address
                                    sharedPreferences.edit {
                                        putString("mac_address", macAddress)
                                    }
//                                        }
                                }
                            }
                            bluetoothAdapter.closeProfileProxy(profile, proxy)
                        }

                        override fun onServiceDisconnected(profile: Int) {}
                    }, audioProfile
                )
            }
        }

//        if (!isConnectedLocally && !CrossDevice.isAvailable) {
//            clearPacketLogs()
//        }

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, screenFilter, RECEIVER_NOT_EXPORTED)
        bleManager.setInteractive(getSystemService(PowerManager::class.java).isInteractive)
        // While the control link is up it reports battery and wear, so the scan can idle.
        serviceScope.launch {
            controlConnectionState.collect { bleManager.setLinked(it.phase == ControlConnectionPhase.READY) }
        }
        bleManager.startScanning()
        CompanionRegistration.observeSelected(this)
    }

    @Suppress("unused")
    fun cameraOpened(owner: Any? = null, onShutter: (() -> Unit)? = null) {
        Log.d(TAG, "Camera opened, gonna handle stem presses and take action if visible")
        cameraActive = true
        cameraShutterListener = onShutter
        cameraOwner = owner
        refreshStemActions()
    }

    @Suppress("unused")
    fun cameraClosed(owner: Any? = null) {
        if (owner != null && cameraOwner !== owner) return
        if (!cameraActive && cameraShutterListener == null) return
        cameraActive = false
        cameraShutterListener = null
        cameraOwner = null
        refreshStemActions()
    }

    private fun refreshStemActions() {
        val socket = BluetoothConnectionManager.aacpSocket ?: return
        val session = connectionCoordinator.state.sessionId
        serviceScope.launch(Dispatchers.IO) {
            if (connectionCoordinator.state.sessionId == session && BluetoothConnectionManager.aacpSocket === socket)
                BluetoothConnectionManager.withSessionSocket(socket) { setupStemActions() }
        }
    }

    fun isCustomAction(
        action: StemAction?, default: StemAction?
    ): Boolean {
        return action != default
    }

    fun setupStemActions() {
        val singlePressDefault = StemAction.defaultActions[StemPressType.SINGLE_PRESS]
        val doublePressDefault = StemAction.defaultActions[StemPressType.DOUBLE_PRESS]
        val triplePressDefault = StemAction.defaultActions[StemPressType.TRIPLE_PRESS]
        val longPressDefault = StemAction.defaultActions[StemPressType.LONG_PRESS]

        val singlePressCustomized =
            isCustomAction(config.leftSinglePressAction, singlePressDefault) || isCustomAction(
                config.rightSinglePressAction, singlePressDefault
            ) || (cameraActive && config.cameraAction == StemPressType.SINGLE_PRESS)
        val doublePressCustomized =
            isCustomAction(config.leftDoublePressAction, doublePressDefault) || isCustomAction(
                config.rightDoublePressAction, doublePressDefault
            )
        val triplePressCustomized =
            isCustomAction(config.leftTriplePressAction, triplePressDefault) || isCustomAction(
                config.rightTriplePressAction, triplePressDefault
            )
        val longPressCustomized = isCustomAction(
            config.leftLongPressAction, longPressDefault
        ) || isCustomAction(
            config.rightLongPressAction, longPressDefault
        ) || (cameraActive && (cameraShutterListener != null || config.cameraAction == StemPressType.LONG_PRESS))
        Log.d(
            TAG,
            "Setting up stem actions: Single Press Customized: $singlePressCustomized, Double Press Customized: $doublePressCustomized, Triple Press Customized: $triplePressCustomized, Long Press Customized: $longPressCustomized"
        )
        aacpManager.sendStemConfigPacket(
            singlePressCustomized,
            doublePressCustomized,
            triplePressCustomized,
            longPressCustomized,
        )
    }

    @ExperimentalEncodingApi
    private fun initializeAACPManagerCallback() {
        aacpManager.setPacketCallback(object : AACPManager.PacketCallback {
            @SuppressLint("MissingPermission")
            override fun onBatteryInfoReceived(batteryInfo: ByteArray) {
                batteryNotification.setBattery(batteryInfo)
                // A worn pod may omit the case while its separate advertiser still reports it.
                // Only fill that missing component from a recent selected-case reading.
                val caseReading = batteryNotification.getBattery().find { it.component == BatteryComponent.CASE }
                if (caseReading?.status == BatteryStatus.DISCONNECTED || caseReading?.level !in 0..100) {
                    bleManager.getMostRecentCaseStatus()?.takeIf {
                        SystemClock.elapsedRealtime() - it.lastSeen < 15_000L
                    }?.let { batteryNotification.updateCaseBattery(it.caseBattery, it.isCaseCharging) }
                }
                sendBroadcast(Intent(AirPodsNotifications.BATTERY_DATA).apply {
                    putParcelableArrayListExtra("data", ArrayList(batteryNotification.getBattery()))
                    setPackage(packageName)
                })
                updateBattery()
                updateNotificationContent(
                    true,
                    this@AirPodsService.getSharedPreferences("settings", MODE_PRIVATE)
                        .getString("name", device?.name),
                    batteryNotification.getBattery()
                )
                restoreOptimizedChargeLimitIfDone()
//                CrossDevice.sendRemotePacket(batteryInfo)
//                CrossDevice.batteryBytes = batteryInfo

                for (battery in batteryNotification.getBattery()) {
                    Log.d(
                        "AirPodsParser",
                        "${battery.getComponentName()}: ${battery.getStatusName()} at ${battery.level}% "
                    )
                }

                // Battery reports are telemetry, not a request to reclaim another host's audio.
            }

            override fun onEarDetectionReceived(earDetection: ByteArray) {
                if (earDetection.size < 8) return
                processEarDetectionChange(earDetection)
                restoreOptimizedChargeLimitIfDone()
                checkHeartRateAuto()
                sendBroadcast(Intent(AirPodsNotifications.EAR_DETECTION_DATA).apply {
                    val list = earDetectionNotification.status
                    val bytes = ByteArray(2)
                    bytes[0] = list[0]
                    bytes[1] = list[1]
                    putExtra("data", bytes)
                }.apply {
                    setPackage(packageName)
                })
                Log.d(
                    "AirPodsParser",
                    "Ear Detection: ${earDetectionNotification.status[0]} ${earDetectionNotification.status[1]}"
                )
            }

            override fun onConversationAwarenessReceived(conversationAwareness: ByteArray) {
                conversationAwarenessNotification.setData(conversationAwareness)
                sendBroadcast(Intent(AirPodsNotifications.CA_DATA).apply {
                    putExtra("data", conversationAwarenessNotification.status)
                }.apply {
                    setPackage(packageName)
                })

                if (conversationAwarenessNotification.status == 1.toByte() || conversationAwarenessNotification.status == 2.toByte()) {
                    MediaController.startSpeaking()
                } else if (conversationAwarenessNotification.status == 6.toByte() ||conversationAwarenessNotification.status == 8.toByte() || conversationAwarenessNotification.status == 9.toByte()) {
                    MediaController.stopSpeaking()
                }

                Log.d(
                    "AirPodsParser",
                    "Conversation Awareness: ${conversationAwarenessNotification.status}"
                )
            }

            override fun onControlCommandReceived(controlCommand: ByteArray) {
                val command = AACPManager.ControlCommand.fromByteArray(controlCommand)
                if (command.identifier == AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value) {
                    ancNotification.setStatus(byteArrayOf(command.value.takeIf { it.isNotEmpty() }
                        ?.get(0) ?: 0x00.toByte()))
                    sendANCBroadcast()
                    updateNoiseControlWidget()
                } else if (command.identifier == AACPManager.Companion.ControlCommandIdentifiers.DYNAMIC_END_OF_CHARGE.value) {
                    // The buds report this a few seconds after connecting; keep a copy so the case popup
                    // can tell at once next time, and look again now.
                    val on = command.value.firstOrNull() == 0x01.toByte()
                    if (sharedPreferences.getBoolean(OPTIMIZED_LIMIT_SEEN_KEY, false) != on)
                        sharedPreferences.edit { putBoolean(OPTIMIZED_LIMIT_SEEN_KEY, on) }
                    popupWindow?.refreshOptimized()
                } else if (command.identifier == AACPManager.Companion.ControlCommandIdentifiers.ALLOW_OFF_OPTION.value) {
                    // Keep the saved copy in step with the AirPods' own setting, so the mode picker,
                    // quick settings tile and widget offer Off exactly when the AirPods allow it.
                    val allowed = command.value.firstOrNull() == 0x01.toByte()
                    if (!sharedPreferences.contains("off_listening_mode") || sharedPreferences.getBoolean("off_listening_mode", false) != allowed) {
                        sharedPreferences.edit { putBoolean("off_listening_mode", allowed) }
                    }
                    updateNoiseControlWidget()
                }
            }

            override fun onOwnershipChangeReceived(owns: Boolean) {
                if (!owns) {
                    pauseAutomaticReconnect("ownership_lost")
                    MediaController.recentlyLostOwnership = true
                    Handler(Looper.getMainLooper()).postDelayed({
                        MediaController.recentlyLostOwnership = false
                    }, 3000)
                    Log.d(TAG, "ownership lost")
                    MediaController.sendPause()
                    MediaController.pausedForOtherDevice = true
                    otherDeviceTookOver = true
                    disconnectAudio(
                        this@AirPodsService, device
                    )
                }
            }

            override fun onOwnershipToFalseRequest(sender: String, reasonReverseTapped: Boolean) {
                pauseAutomaticReconnect("other_host_request")
                // TODO: Show a reverse button, but that's a lot of effort -- i'd have to change the UI too, which i hate doing, and handle other device's reverses too, and disconnect audio etc... so for now, just pause the audio and show the island without asking to reverse.
                // handling reverse is a problem because we'd have to disconnect the audio, but there's no option connect audio again natively, so notification would have to be changed. I wish there was a way to just "change the audio output device".
                // (20 minutes later) i've done it nonetheless :]
                val senderName =
                    aacpManager.connectedDevices.find { it.mac == sender }?.type ?: "Other device"
                Log.d(
                    TAG,
                    "other device has hijacked the connection, reasonReverseTapped: $reasonReverseTapped"
                )
                aacpManager.sendControlCommand(
                    AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value,
                    byteArrayOf(0x00)
                )
                otherDeviceTookOver = true
                disconnectAudio(
                    this@AirPodsService, device
                )
                if (reasonReverseTapped) {
                    Log.d(TAG, "reverse tapped, disconnecting audio")
                    disconnectedBecauseReversed = true
                    disconnectAudio(this@AirPodsService, device)
                    showIsland(
                        this@AirPodsService,
                        (batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.level
                            ?: 0).coerceAtMost(
                            batteryNotification.getBattery()
                                .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                        ),
                        IslandType.MOVED_TO_OTHER_DEVICE,
                        reversed = true,
                        otherDeviceName = senderName
                    )
                }
                if (!aacpManager.owns) {
                    showIsland(
                        this@AirPodsService,
                        (batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.level
                            ?: 0).coerceAtMost(
                            batteryNotification.getBattery()
                                .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                        ),
                        IslandType.MOVED_TO_OTHER_DEVICE,
                        reversed = reasonReverseTapped,
                        otherDeviceName = senderName
                    )
                }
                MediaController.sendPause()
            }

            override fun onShowNearbyUI(sender: String) {
                val senderName =
                    aacpManager.connectedDevices.find { it.mac == sender }?.type ?: "Other device"
                showIsland(
                    this@AirPodsService,
                    (batteryNotification.getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level ?: 0).coerceAtMost(
                        batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                    ),
                    IslandType.MOVED_TO_OTHER_DEVICE,
                    reversed = false,
                    otherDeviceName = senderName
                )
            }

            override fun onDeviceInformationReceived(deviceInformation: AACPManager.Companion.AirPodsInformation) {
                Log.d(
                    "AirPodsParser",
                    "Device Information: name: ${deviceInformation.name}, modelNumber: ${deviceInformation.modelNumber}, manufacturer: ${deviceInformation.manufacturer}, serialNumber: ${deviceInformation.serialNumber}, version1: ${deviceInformation.version1}, version2: ${deviceInformation.version2}, hardwareRevision: ${deviceInformation.hardwareRevision}, updaterIdentifier: ${deviceInformation.updaterIdentifier}, leftSerialNumber: ${deviceInformation.leftSerialNumber}, rightSerialNumber: ${deviceInformation.rightSerialNumber}, version3: ${deviceInformation.version3}"
                )
                // Store in SharedPreferences
                sharedPreferences.edit {
                    putString("name", deviceInformation.name)
                    putString("airpods_model_number", deviceInformation.modelNumber)
                    putString("airpods_manufacturer", deviceInformation.manufacturer)
                    putString("airpods_serial_number", deviceInformation.serialNumber)
                    putString("airpods_left_serial_number", deviceInformation.leftSerialNumber)
                    putString("airpods_right_serial_number", deviceInformation.rightSerialNumber)
                    putString("airpods_version1", deviceInformation.version1)
                    putString("airpods_version2", deviceInformation.version2)
                    putString("airpods_version3", deviceInformation.version3)
                    putString("airpods_hardware_revision", deviceInformation.hardwareRevision)
                    putString("airpods_updater_identifier", deviceInformation.updaterIdentifier)
                }
                // Update config
                config.airpodsName = deviceInformation.name
                config.airpodsModelNumber = deviceInformation.modelNumber
                config.airpodsManufacturer = deviceInformation.manufacturer
                config.airpodsSerialNumber = deviceInformation.serialNumber
                config.airpodsLeftSerialNumber = deviceInformation.leftSerialNumber
                config.airpodsRightSerialNumber = deviceInformation.rightSerialNumber
                config.airpodsVersion1 = deviceInformation.version1
                config.airpodsVersion2 = deviceInformation.version2
                config.airpodsVersion3 = deviceInformation.version3
                config.airpodsHardwareRevision = deviceInformation.hardwareRevision
                config.airpodsUpdaterIdentifier = deviceInformation.updaterIdentifier

                val model = AirPodsModels.getModelByModelNumber(config.airpodsModelNumber)
                if (model != null) {
                    airpodsInstance = AirPodsInstance(
                        name = config.airpodsName,
                        model = model,
                        actualModelNumber = config.airpodsModelNumber,
                        serialNumber = config.airpodsSerialNumber,
                        leftSerialNumber = config.airpodsLeftSerialNumber,
                        rightSerialNumber = config.airpodsRightSerialNumber,
                        version1 = config.airpodsVersion1,
                        version2 = config.airpodsVersion2,
                        version3 = config.airpodsVersion3,
                    )
                    if (device != null) setMetadatas(device!!)
                }
                sendBroadcast(
                    Intent(AirPodsNotifications.AIRPODS_INFORMATION_UPDATED).setPackage(
                        packageName
                    )
                )
            }

            @SuppressLint("NewApi")
            override fun onHeadTrackingReceived(headTracking: ByteArray) {
                if (isHeadTrackingActive) {
                    HeadTracking.processPacket(headTracking)
                    processHeadTrackingData(headTracking)
                }
            }

            override fun onMicrophoneFrames(frames: List<ByteArray>) {
                recorder?.let { r -> frames.forEach(r::submit) }
            }

            override fun onHeartRateReceived(bpm: Int) {
                if (HeartRateMonitor.state.value.status == HeartRateStatus.OFF) {
                    // The buds keep reporting from an earlier session (the app restarted while
                    // measuring); turn the sensor off instead of showing or saving the readings.
                    if (!staleHeartRateStopped) {
                        staleHeartRateStopped = true
                        aacpManager.setHeartRateReporting(heartRateService(), false)
                    }
                    return
                }
                HeartRateMonitor.add(bpm)
                HealthConnectHeartRate.add(this@AirPodsService, bpm, airpodsInstance?.model?.name)
                checkHeartRateAlert(bpm)
            }

            override fun onProximityKeysReceived(proximityKeys: ByteArray) {
                val keys = aacpManager.parseProximityKeysResponse(proximityKeys)
                device?.address?.let { address ->
                    me.kavishdevar.librepods.data.SecureProximityKeyStore.save(this@AirPodsService, address, keys)
                }
            }

            override fun onStemPressReceived(stemPress: ByteArray) {

                val (stemPressType, bud) = aacpManager.parseStemPressResponse(stemPress)

                Log.d(
                    "AirPodsParser",
                    "Stem press received: $stemPressType on $bud, cameraActive: $cameraActive, cameraAction: ${config.cameraAction}"
                )
                if (cameraActive && cameraShutterListener != null && stemPressType == StemPressType.LONG_PRESS) {
                    cameraShutterListener?.invoke()
                } else if (cameraActive && config.cameraAction != null && stemPressType == config.cameraAction) {
                        Runtime.getRuntime().exec(arrayOf("su", "-c", "input keyevent 27"))
                } else {
                    val action = getActionFor(bud, stemPressType)
                    Log.d("AirPodsParser", "$bud $stemPressType action: $action")
                    action?.let { executeStemAction(it) }
                }
            }

            override fun onAudioSourceReceived(audioSource: ByteArray) {
                Log.d(
                    "AirPodsParser",
                    "Audio source changed mac: ${aacpManager.audioSource?.mac}, type: ${aacpManager.audioSource?.type?.name}"
                )
                val source = aacpManager.audioSource ?: return
                if (localMac.isNotBlank() && source.mac.isNotBlank() &&
                    source.type != AACPManager.Companion.AudioSourceType.NONE && source.mac != localMac) {
                    pauseAutomaticReconnect("other_host_audio")
                    Log.d(
                        "AirPodsParser",
                        "Audio source is another device, better to give up aacp control"
                    )
                    aacpManager.sendControlCommand(
                        AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value,
                        byteArrayOf(0x00)
                    )
                    // this also means that the other device has start playing the audio, and if that's true, we can again start listening for audio config changes
//                    Log.d(TAG, "Another device started playing audio, listening for audio config changes again")
//                    MediaController.pausedForOtherDevice = false
// future me: what the heck is this? this just means it will not be taking over again if audio source doesn't change???
                }
            }

            override fun onConnectedDevicesReceived(connectedDevices: List<AACPManager.Companion.ConnectedDevice>) {
                // Without root this phone can't read its own Bluetooth address, but the AirPods list
                // it: while connected here, a list of one is this phone. Learning it lets the checks
                // for another device's audio and connection work.
                if (localMac.isBlank() && connectedDevices.size == 1 &&
                    connectionCoordinator.state.phase in setOf(ControlConnectionPhase.INITIALIZING, ControlConnectionPhase.READY)) {
                    localMac = connectedDevices[0].mac
                    sharedPreferences.edit { putString("self_mac_address", localMac) }
                    Log.i(TAG, "Learned this phone's Bluetooth address from the AirPods")
                }
                val others = if (localMac.isNotBlank()) connectedDevices.filterNot { it.mac.equals(localMac, ignoreCase = true) }
                    else if (connectedDevices.size > 1) connectedDevices else emptyList()
                if (others.isNotEmpty()) {
                    otherHostOnAirPodsMillis = SystemClock.elapsedRealtime()
                    // This phone only reached for them because their case had closed on it; another
                    // device has them now, so step back instead of pulling them away.
                    if (sessionIntent == ConnectionIntent.CASE_REOPEN) {
                        Log.i(TAG, "Another device has the AirPods; leaving them to it")
                        pauseAutomaticReconnect("other_host_on_reopen")
                        stopControlConnection()
                        try {
                            if (Build.VERSION.SDK_INT >= 37) device?.disconnect()
                        } catch (e: Exception) {
                            Log.w(TAG, "device.disconnect() failed, $e")
                        }
                        return
                    }
                }
                for (device in connectedDevices) {
                    Log.d(
                        "AirPodsParser",
                        "Connected device: ${device.mac}, info1: ${device.info1}, info2: ${device.info2})"
                    )
                }
                val newDevices = connectedDevices.filter { newDevice ->
                    val notInOld =
                        aacpManager.oldConnectedDevices.none { oldDevice -> oldDevice.mac == newDevice.mac }
                    val notLocal = newDevice.mac != localMac
                    notInOld && notLocal
                }

                for (device in newDevices) {
                    Log.d(
                        "AirPodsParser",
                        "New connected device: ${device.mac}, info1: ${device.info1}, info2: ${device.info2})"
                    )
                    Log.d(
                        TAG,
                        "Sending new Tipi packet for device ${device.mac}, and sending media info to the device"
                    )
                    aacpManager.sendMediaInformationNewDevice(
                        selfMacAddress = localMac, targetMacAddress = device.mac
                    )
                    aacpManager.sendAddTiPiDevice(
                        selfMacAddress = localMac, targetMacAddress = device.mac
                    )
                }
            }

            override fun onHeadphoneAccommodationReceived(eqData: FloatArray) {
                sendBroadcast(
                    Intent(AirPodsNotifications.EQ_DATA).putExtra("eqData", eqData).apply {
                        setPackage(packageName)
                    })
            }

            override fun onCustomEqReceived(customEq: CustomEq) {
                // TODO
            }

            override fun onCapabilitiesReceived(capabilities: List<Capability>) {
                // TODO
            }

            override fun onUnknownPacketReceived(packet: ByteArray) {
                Log.d(
                    "AACPManager",
                    "Unknown packet received: ${packet.joinToString(" ") { "%02X".format(it) }}"
                )
            }
        })
    }

    private fun getActionFor(
        bud: AACPManager.Companion.StemPressBudType, type: StemPressType
    ): StemAction? {
        return when (type) {
            StemPressType.SINGLE_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftSinglePressAction else config.rightSinglePressAction
            StemPressType.DOUBLE_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftDoublePressAction else config.rightDoublePressAction
            StemPressType.TRIPLE_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftTriplePressAction else config.rightTriplePressAction
            StemPressType.LONG_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftLongPressAction else config.rightLongPressAction
        }
    }

    private fun executeStemAction(action: StemAction) {
        when (action) {
            StemAction.defaultActions[StemPressType.SINGLE_PRESS] -> {
                Log.d(
                    "AirPodsParser", "Default single press action: Play/Pause, not taking action."
                )
            }

            StemAction.PLAY_PAUSE -> MediaController.sendPlayPause()
            StemAction.PREVIOUS_TRACK -> MediaController.sendPreviousTrack()
            StemAction.NEXT_TRACK -> MediaController.sendNextTrack()
            StemAction.DIGITAL_ASSISTANT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val intent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                } else {
                    Log.w(
                        "AirPodsParser",
                        "Digital Assistant action is not supported on this Android version."
                    )
                }
            }

            StemAction.CYCLE_NOISE_CONTROL_MODES -> {
                Log.d("AirPodsParser", "Cycling noise control modes")
                sendBroadcast(Intent("me.kavishdevar.librepods.SET_ANC_MODE").apply {
                    setPackage(packageName)
                })
            }
        }
    }

    private fun processEarDetectionChange(earDetection: ByteArray) {
        if (earDetection.size < 8) return
        var inEar: Boolean
        val inEarData = listOf(
            earDetectionNotification.status[0] == 0x00.toByte(),
            earDetectionNotification.status[1] == 0x00.toByte()
        )
        var justEnabledA2dp = false
        earDetectionNotification.setStatus(earDetection)
        earStatusSession = connectionCoordinator.state.sessionId
        budsSeatedInCase = earDetectionNotification.status.take(2).let { it.size == 2 && it.all { s -> s == 0x02.toByte() } }
        // The AirPods drop the link when their lid closes, so connecting with both buds in the case
        // means the lid is open. Their lid-open advertisement often never arrives, so this is what
        // brings up the case popup then.
        if (firstEarStatusOfSession) {
            firstEarStatusOfSession = false
            if (budsSeatedInCase) {
                Log.i(TAG, "Lid open: AirPods connected with both buds in the case")
                if (popupScreenGate.onLidOpened(getSystemService(PowerManager::class.java).isInteractive, SystemClock.elapsedRealtime()))
                    showLidPopup(revealOptimizedAfterMs = LINK_POPUP_OPTIMIZED_DELAY_MS)
            }
        }
        if (automaticConnectionGuard.paused) {
            wearResumeGate.cancel()
            return
        }
        if (config.earDetectionEnabled) {
            val data = earDetection.copyOfRange(earDetection.size - 2, earDetection.size)
            inEar = data[0] == 0x00.toByte() && data[1] == 0x00.toByte()

            val newInEarData = listOf(
                data[0] == 0x00.toByte(), data[1] == 0x00.toByte()
            )

            if (inEarData.sorted() == listOf(false, false) && newInEarData.sorted() != listOf(
                    false, false
                ) && islandWindow?.isVisible != true
            ) {
                showIsland(
                    this@AirPodsService,
                    (batteryNotification.getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level ?: 0).coerceAtMost(
                        batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                    )
                )
            }

            if (newInEarData == listOf(false, false) && islandWindow?.isVisible == true) {
                islandWindow?.close()
            }

            if (newInEarData.contains(true) && inEarData == listOf(false, false)) {
                connectAudio(this@AirPodsService, device, ConnectionIntent.WEAR)
                justEnabledA2dp = true
                awaitA2dpForWearResume()
                if (MediaController.getMusicActive()) {
                    MediaController.userPlayedTheMedia = true
                }
            } else if (newInEarData == listOf(false, false)) {
                wearResumeGate.cancel()
                MediaController.cancelReplay()
                MediaController.sendPause(force = true)
                if (config.disconnectWhenNotWearing) {
                    disconnectAudio(this@AirPodsService, device)
                }
            }
            val wasNone = inEarData == listOf(false, false)
            val nowSingle = newInEarData.count { it } == 1

            if (wasNone && nowSingle) {
                return
            }

            if (inEarData.contains(false) && newInEarData == listOf(true, true)) {
                Log.d("AirPodsParser", "User put in both AirPods from just one.")
                MediaController.userPlayedTheMedia = false
            }

            if (newInEarData.contains(false) && inEarData == listOf(true, true)) {
                Log.d("AirPodsParser", "User took one of two out.")
                MediaController.userPlayedTheMedia = false
            }

            Log.d(
                "AirPodsParser",
                "inEarData: ${inEarData.sorted()}, newInEarData: ${newInEarData.sorted()}"
            )

            if (newInEarData.sorted() != inEarData.sorted()) {
                if (inEar) {
                    if (!justEnabledA2dp && callGestureGuard.phase == CallPhase.IDLE &&
                        audioProfiles[macAddress]?.contains(BluetoothProfile.A2DP) == true) {
                        MediaController.sendPlay()
                        MediaController.iPausedTheMedia = false
                    }
                } else {
                    MediaController.sendPause()
                }
            }
        }
    }

    private fun awaitA2dpForWearResume() {
        if (automaticConnectionGuard.paused) return
        val session = connectionCoordinator.state
        if (session.phase != ControlConnectionPhase.READY || callGestureGuard.phase != CallPhase.IDLE) return
        if (audioProfiles[macAddress]?.contains(BluetoothProfile.A2DP) == true) {
            if (earDetectionNotification.status.contains(0x00.toByte())) MediaController.sendPlay()
        } else wearResumeGate.arm(session.sessionId, macAddress)
    }
    private fun initializeConfig() {
        config = ServiceConfig(
            deviceName = sharedPreferences.getString("name", "AirPods") ?: "AirPods",
            earDetectionEnabled = sharedPreferences.getBoolean("automatic_ear_detection", true),
            conversationalAwarenessPauseMusic = sharedPreferences.getBoolean(
                "conversational_awareness_pause_music", false
            ),
            showPhoneBatteryInWidget = sharedPreferences.getBoolean(
                "show_phone_battery_in_widget", true
            ),
            relativeConversationalAwarenessVolume = sharedPreferences.getBoolean(
                "relative_conversational_awareness_volume", true
            ),
            headGestures = sharedPreferences.getBoolean("head_gestures", true),
            disconnectWhenNotWearing = sharedPreferences.getBoolean(
                "disconnect_when_not_wearing", false
            ),
            conversationalAwarenessVolume = sharedPreferences.getInt(
                "conversational_awareness_volume", 43
            ),
            qsClickBehavior = sharedPreferences.getString("qs_click_behavior", "cycle") ?: "cycle",

            // AirPods state-based takeover
            takeoverWhenDisconnected = sharedPreferences.getBoolean(
                "takeover_when_disconnected", false
            ),
            takeoverWhenIdle = sharedPreferences.getBoolean("takeover_when_idle", false),
            takeoverWhenMusic = sharedPreferences.getBoolean("takeover_when_music", false),
            takeoverWhenCall = sharedPreferences.getBoolean("takeover_when_call", false),

            // Phone state-based takeover
            takeoverWhenRingingCall = sharedPreferences.getBoolean(
                "takeover_when_ringing_call", false
            ),
            takeoverWhenMediaStart = sharedPreferences.getBoolean(
                "takeover_when_media_start", false
            ),

            // Stem actions
            leftSinglePressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "left_single_press_action", "PLAY_PAUSE"
                ) ?: "PLAY_PAUSE"
            )!!,
            rightSinglePressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "right_single_press_action", "PLAY_PAUSE"
                ) ?: "PLAY_PAUSE"
            )!!,

            leftDoublePressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "left_double_press_action", "PREVIOUS_TRACK"
                ) ?: "NEXT_TRACK"
            )!!,
            rightDoublePressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "right_double_press_action", "NEXT_TRACK"
                ) ?: "NEXT_TRACK"
            )!!,

            leftTriplePressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "left_triple_press_action", "PREVIOUS_TRACK"
                ) ?: "PREVIOUS_TRACK"
            )!!,
            rightTriplePressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "right_triple_press_action", "PREVIOUS_TRACK"
                ) ?: "PREVIOUS_TRACK"
            )!!,

            leftLongPressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "left_long_press_action", "CYCLE_NOISE_CONTROL_MODES"
                ) ?: "CYCLE_NOISE_CONTROL_MODES"
            )!!,
            rightLongPressAction = StemAction.fromString(
                sharedPreferences.getString(
                    "right_long_press_action", "DIGITAL_ASSISTANT"
                ) ?: "DIGITAL_ASSISTANT"
            )!!,

            cameraAction = sharedPreferences.getString("camera_action", null)
                ?.let { StemPressType.valueOf(it) },

            // AirPods device information
            airpodsName = sharedPreferences.getString("airpods_name", "") ?: "",
            airpodsModelNumber = sharedPreferences.getString("airpods_model_number", "") ?: "",
            airpodsManufacturer = sharedPreferences.getString("airpods_manufacturer", "") ?: "",
            airpodsSerialNumber = sharedPreferences.getString("airpods_serial_number", "") ?: "",
            airpodsLeftSerialNumber = sharedPreferences.getString("airpods_left_serial_number", "")
                ?: "",
            airpodsRightSerialNumber = sharedPreferences.getString(
                "airpods_right_serial_number", ""
            ) ?: "",
            airpodsVersion1 = sharedPreferences.getString("airpods_version1", "") ?: "",
            airpodsVersion2 = sharedPreferences.getString("airpods_version2", "") ?: "",
            airpodsVersion3 = sharedPreferences.getString("airpods_version3", "") ?: "",
            airpodsHardwareRevision = sharedPreferences.getString("airpods_hardware_revision", "")
                ?: "",
            airpodsUpdaterIdentifier = sharedPreferences.getString("airpods_updater_identifier", "")
                ?: "",

            selfMacAddress = sharedPreferences.getString("self_mac_address", "") ?: ""
        )
    }

    override fun onSharedPreferenceChanged(preferences: SharedPreferences?, key: String?) {
        if (preferences == null || key == null) return

        when (key) {
            "name" -> config.deviceName = preferences.getString(key, "AirPods") ?: "AirPods"
            "mac_address" -> {
                val selected = preferences.getString(key, "") ?: ""
                if (selected != macAddress) {
                    batteryNotification.reset()
                    sendBatteryBroadcast()
                }
                macAddress = selected
            }
            "automatic_ear_detection" -> config.earDetectionEnabled =
                preferences.getBoolean(key, true)

            "conversational_awareness_pause_music" -> config.conversationalAwarenessPauseMusic =
                preferences.getBoolean(key, false)

            "show_phone_battery_in_widget" -> {
                config.showPhoneBatteryInWidget = preferences.getBoolean(key, true)
                syncPhoneBatteryReceiver(config.showPhoneBatteryInWidget)
                updateBattery()
            }

            "relative_conversational_awareness_volume" -> config.relativeConversationalAwarenessVolume =
                preferences.getBoolean(key, true)

            "head_gestures" -> config.headGestures = preferences.getBoolean(key, true)
            "disconnect_when_not_wearing" -> config.disconnectWhenNotWearing =
                preferences.getBoolean(key, false)

            "conversational_awareness_volume" -> config.conversationalAwarenessVolume =
                preferences.getInt(key, 43)

            "qs_click_behavior" -> config.qsClickBehavior =
                preferences.getString(key, "cycle") ?: "cycle"

            // AirPods state-based takeover
            "takeover_when_disconnected" -> config.takeoverWhenDisconnected =
                preferences.getBoolean(key, true)

            "takeover_when_idle" -> config.takeoverWhenIdle = preferences.getBoolean(key, true)
            "takeover_when_music" -> config.takeoverWhenMusic = preferences.getBoolean(key, false)
            "takeover_when_call" -> config.takeoverWhenCall = preferences.getBoolean(key, true)

            // Phone state-based takeover
            "takeover_when_ringing_call" -> config.takeoverWhenRingingCall =
                preferences.getBoolean(key, true)

            "takeover_when_media_start" -> config.takeoverWhenMediaStart =
                preferences.getBoolean(key, true)

            "left_single_press_action" -> {
                config.leftSinglePressAction = StemAction.fromString(
                    preferences.getString(key, "PLAY_PAUSE") ?: "PLAY_PAUSE"
                )!!
                setupStemActions()
            }

            "right_single_press_action" -> {
                config.rightSinglePressAction = StemAction.fromString(
                    preferences.getString(key, "PLAY_PAUSE") ?: "PLAY_PAUSE"
                )!!
                setupStemActions()
            }

            "left_double_press_action" -> {
                config.leftDoublePressAction = StemAction.fromString(
                    preferences.getString(key, "PREVIOUS_TRACK") ?: "PREVIOUS_TRACK"
                )!!
                setupStemActions()
            }

            "right_double_press_action" -> {
                config.rightDoublePressAction = StemAction.fromString(
                    preferences.getString(key, "NEXT_TRACK") ?: "NEXT_TRACK"
                )!!
                setupStemActions()
            }

            "left_triple_press_action" -> {
                config.leftTriplePressAction = StemAction.fromString(
                    preferences.getString(key, "PREVIOUS_TRACK") ?: "PREVIOUS_TRACK"
                )!!
                setupStemActions()
            }

            "right_triple_press_action" -> {
                config.rightTriplePressAction = StemAction.fromString(
                    preferences.getString(key, "PREVIOUS_TRACK") ?: "PREVIOUS_TRACK"
                )!!
                setupStemActions()
            }

            "left_long_press_action" -> {
                config.leftLongPressAction = StemAction.fromString(
                    preferences.getString(key, "CYCLE_NOISE_CONTROL_MODES")
                        ?: "CYCLE_NOISE_CONTROL_MODES"
                )!!
                setupStemActions()
            }

            "right_long_press_action" -> {
                config.rightLongPressAction = StemAction.fromString(
                    preferences.getString(key, "DIGITAL_ASSISTANT") ?: "DIGITAL_ASSISTANT"
                )!!
                setupStemActions()
            }

            "camera_action" -> config.cameraAction =
                preferences.getString(key, null)?.let { StemPressType.valueOf(it) }

            // AirPods device information
            "airpods_name" -> config.airpodsName = preferences.getString(key, "") ?: ""
            "airpods_model_number" -> config.airpodsModelNumber =
                preferences.getString(key, "") ?: ""

            "airpods_manufacturer" -> config.airpodsManufacturer =
                preferences.getString(key, "") ?: ""

            "airpods_serial_number" -> config.airpodsSerialNumber =
                preferences.getString(key, "") ?: ""

            "airpods_left_serial_number" -> config.airpodsLeftSerialNumber =
                preferences.getString(key, "") ?: ""

            "airpods_right_serial_number" -> config.airpodsRightSerialNumber =
                preferences.getString(key, "") ?: ""

            "airpods_version1" -> config.airpodsVersion1 = preferences.getString(key, "") ?: ""
            "airpods_version2" -> config.airpodsVersion2 = preferences.getString(key, "") ?: ""
            "airpods_version3" -> config.airpodsVersion3 = preferences.getString(key, "") ?: ""
            "airpods_hardware_revision" -> config.airpodsHardwareRevision =
                preferences.getString(key, "") ?: ""

            "airpods_updater_identifier" -> config.airpodsUpdaterIdentifier =
                preferences.getString(key, "") ?: ""

            "self_mac_address" -> config.selfMacAddress = preferences.getString(key, "") ?: ""
        }
    }

    private fun logPacket(packet: ByteArray, @Suppress("SameParameterValue") source: String) {
        val packetHex = me.kavishdevar.librepods.bluetooth.PacketDiagnostics.format(packet)
        val logEntry = "$source: $packetHex"

        synchronized(inMemoryLogs) {
            inMemoryLogs.add(logEntry)
            if (inMemoryLogs.size > maxLogEntries) {
                inMemoryLogs.iterator().next().let {
                    inMemoryLogs.remove(it)
                }
            }

            _packetLogsFlow.value = inMemoryLogs.toSet()
        }

        serviceScope.launch(Dispatchers.IO) {
            val logs =
                sharedPreferencesLogs.getStringSet(packetLogKey, mutableSetOf())?.toMutableSet()
                    ?: mutableSetOf()
            logs.add(logEntry)

            if (logs.size > maxLogEntries) {
                val toKeep = logs.toList().takeLast(maxLogEntries).toSet()
                sharedPreferencesLogs.edit { putStringSet(packetLogKey, toKeep) }
            } else {
                sharedPreferencesLogs.edit { putStringSet(packetLogKey, logs) }
            }
        }
    }

    private fun clearPacketLogs() {
        synchronized(inMemoryLogs) {
            inMemoryLogs.clear()
            _packetLogsFlow.value = emptySet()
        }
        sharedPreferencesLogs.edit { remove(packetLogKey) }
    }

    fun clearLogs() {
        clearPacketLogs()
        _packetLogsFlow.value = emptySet()
    }

    override fun onBind(intent: Intent?): IBinder {
        return LocalBinder()
    }

    private var gestureDetector: GestureDetector? = null
    private var isInCall = false
    private var callNumber: String? = null

    private fun initGestureDetector() {
        if (gestureDetector == null) {
            gestureDetector = GestureDetector(this)
        }
    }


    /**
     * AirPods that advertise no host while the lid is open or a bud is out are free, so connect
     * to them the way Galaxy Buds connect when their case opens. AirPods already serving another
     * device (Idle/Music/Call) are left alone, and a closed case is never paged.
     */
    @SuppressLint("MissingPermission")
    private fun connectIfFree(status: BLEManager.AirPodsStatus) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            serviceScope.launch { connectIfFree(status) }
            return
        }
        observeConnectionCase(status)
        if (automaticConnectionGuard.paused) return
        if (!canConnectFromAdvertisement(status)) return
        if (BluetoothConnectionManager.aacpSocket?.isConnected == true ||
            connectionCoordinator.state.phase != ControlConnectionPhase.IDLE ||
            retryJob?.isActive == true) return
        if (sharedPreferences.getBoolean("control_manually_disconnected", false)) return
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return
        val target = try {
            adapter.bondedDevices.find { it.address == macAddress }
        } catch (_: SecurityException) { null } ?: return
        Log.i(TAG, "AirPods are free (lid ${if (status.lidOpen == true) "open" else "unknown/closed"}), connecting")
        connectToSocket(adapter, target, intent = ConnectionIntent.ADVERTISEMENT)
    }

    private fun publishReconnectHold() {
        _automaticReconnectPaused.value = automaticConnectionGuard.paused
        sharedPreferences.edit {
            putBoolean("control_handoff_paused", automaticConnectionGuard.paused)
            remove("control_hold_link_loss")
        }
    }

    private fun pauseAutomaticReconnect(reason: String, confirmed: Boolean = true) {
        val changed = !_automaticReconnectPaused.value
        if (confirmed) automaticConnectionGuard.pause()
        publishReconnectHold()
        retryJob?.cancel(); retryJob = null
        wearResumeGate.cancel()
        MediaController.cancelReplay()
        MediaController.pausedWhileTakingOver = false
        if (connectionCoordinator.state.phase in setOf(ControlConnectionPhase.CONNECTING, ControlConnectionPhase.INITIALIZING)) {
            stopControlConnection()
        }
        if (changed) Log.i(TAG, "Automatic reconnect paused: reason=$reason")
    }

    private fun resumeReconnectForUser() {
        automaticConnectionGuard.resumeForUser()
        publishReconnectHold()
        otherDeviceTookOver = false
        disconnectedBecauseReversed = false
        Log.i(TAG, "Automatic reconnect resumed by explicit user request")
    }

    private fun expectedClosedCase(): Boolean = bleManager.getMostRecentCaseStatus()?.let {
        SystemClock.elapsedRealtime() - it.lastSeen in 0L..15_000L &&
            it.lidOpen == false && it.isLeftCharging && it.isRightCharging &&
            it.leftBattery != null && it.rightBattery != null
    } == true

    /**
     * Both buds last reported themselves in the case over this connection. Closing the lid then
     * drops the link, often before (or, with the screen off, without) the case's closed
     * advertisement reaching the scanner, so this alone marks the loss as the case closing.
     */
    private var budsSeatedInCase = false
    /** The next ear status is the first of a new control session. */
    private var firstEarStatusOfSession = false

    /** When the AirPods last listed another device besides this phone. */
    private var otherHostOnAirPodsMillis = 0L
    /** Why the current (or last) control session was started. */
    private var sessionIntent: ConnectionIntent? = null
    /** The current (or last) control session's socket reached the AirPods. */
    private var sessionSocketConnected = false

    /** When a control session this phone started after the lid closed became ready. */
    private var caseReopenReadyMillis = 0L

    /**
     * [hciReason] is the stack's disconnect reason, or -1 when it isn't known. With both buds in
     * the case, the lid closing ends the link as "remote user terminated" (0x13); another device
     * taking them times out (0x08) or reports low resources (0x14) instead (seen 2026-10-19).
     */
    private fun recordLocalLinkLoss(hciReason: Int = -1) {
        val wasPaused = automaticConnectionGuard.paused
        val now = SystemClock.elapsedRealtime()
        // Dropped right after another device joined: that device took them, whatever the buds last said.
        val joinedByOther = now - otherHostOnAirPodsMillis < 30_000L
        val notTheLid = budsSeatedInCase && hciReason >= 0 && hciReason != 0x13
        // Without a reason: lost again within seconds of this phone reaching for them once the lid
        // had closed, with the buds still seated, is the AirPods going back to the device that has
        // them. Later it is just the lid closing again (a 90 s window paused a close 40 s after an
        // opening on 2026-10-20); another device taking them shows up in their device list.
        val pingPong = budsSeatedInCase && hciReason < 0 && sessionIntent == ConnectionIntent.CASE_REOPEN &&
            now - caseReopenReadyMillis < 10_000L
        val handedOff = joinedByOther || notTheLid || pingPong
        if (handedOff) {
            Log.i(TAG, "Link lost to another device (joined=$joinedByOther reason=$hciReason pingPong=$pingPong), not the lid")
            budsSeatedInCase = false
        }
        val expectedShutdown = (!handedOff && expectedClosedCase()) || budsSeatedInCase ||
            getSystemService(BluetoothManager::class.java).adapter?.isEnabled != true
        if (budsSeatedInCase && !expectedClosedCase()) Log.i(TAG, "Link lost with both buds in the case: the lid closed")
        budsSeatedInCase = false
        automaticConnectionGuard.localConnectionLost(expectedShutdown, SystemClock.elapsedRealtime())
        if (!wasPaused && automaticConnectionGuard.paused) pauseAutomaticReconnect("local_link_lost", confirmed = false)
        if (automaticConnectionGuard.closedByLid) {
            // Its closed advertisement may never come either: the lid closing ends the popup too.
            popupScreenGate.onLidClosedOrUnknown()
            dismissPopup()
            watchForCaseReopen()
        }
    }

    private var caseReopenJob: kotlinx.coroutines.Job? = null

    /**
     * The AirPods often don't reach back for this phone when their lid opens again, and their
     * lid-open advertisement may not arrive (seen 2026-10-19, screen on or off). They do answer
     * this phone reaching for them while the lid is open, so after the lid closes on them, try
     * them every 3 s for the first 2 min, every 8 s until 5 min, every 20 s until 10 min and every
     * 60 s until an hour, so the popup comes up soon after the lid opens. A closed case just
     * fails the attempt, but each one pages for seconds, so a case left shut longer is left to
     * the try when the screen comes on. Stops on a new link, a pause, or another device having
     * them.
     */
    private fun watchForCaseReopen() {
        caseReopenJob?.cancel()
        caseReopenJob = serviceScope.launch {
            val started = SystemClock.elapsedRealtime()
            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - started
                if (elapsed >= 60 * 60_000L) break
                delay(when {
                    elapsed < 2 * 60_000L -> 3_000L
                    elapsed < 5 * 60_000L -> 8_000L
                    elapsed < 10 * 60_000L -> 20_000L
                    else -> 60_000L
                })
                if (!automaticConnectionGuard.closedByLid || serviceDestroyed) break
                if (connectionCoordinator.state.phase != ControlConnectionPhase.IDLE) continue
                val adapter = getSystemService(BluetoothManager::class.java).adapter ?: break
                if (!adapter.isEnabled) continue
                val target = try { adapter.bondedDevices.find { it.address == macAddress } } catch (_: SecurityException) { null } ?: break
                connectToSocket(adapter, target, intent = ConnectionIntent.CASE_REOPEN)
            }
        }
    }



    private fun observeConnectionCase(status: BLEManager.AirPodsStatus) {
        if (!status.isCaseAdvertisement || status.lidOpen == null) return
        val wasPaused = automaticConnectionGuard.paused
        automaticConnectionGuard.observeCase(status.lidOpen, status.caseOpenCounter,
            status.leftBattery != null && status.rightBattery != null && status.isLeftCharging && status.isRightCharging,
            status.lastSeen)
        if (wasPaused && !automaticConnectionGuard.paused) {
            publishReconnectHold()
            Log.i(TAG, "Automatic reconnect hold resolved by a fresh closed case")
        }
    }

    private fun connectionEvidence(): ConnectionEvidence {
        val status = bleManager.getMostRecentStatus()?.takeIf { SystemClock.elapsedRealtime() - it.lastSeen in 0L..15_000L }
        status?.let(::observeConnectionCase)
        val localLink = localAclConnected || macAddress in audioConnectedAddresses
        val pod = freshPodStatus()
        val otherHost = !localLink && pod != null && pod.connectionState in setOf("Idle", "Music", "Call", "Ringing", "Hanging Up")
        return ConnectionEvidence(localLink, status?.let(::canConnectFromAdvertisement) == true,
            status?.isCaseAdvertisement == true, otherHost)
    }

    private fun canConnectFromAdvertisement(status: BLEManager.AirPodsStatus): Boolean =
        me.kavishdevar.librepods.bluetooth.AdvertisementConnectionPolicy.shouldConnect(
            connectionState = status.connectionState,
            lidOpen = status.lidOpen,
            inEar = status.isLeftInEar || status.isRightInEar,
            fromCase = status.isCaseAdvertisement,
            bothBudsSeated = status.leftBattery != null && status.rightBattery != null &&
                status.isLeftCharging && status.isRightCharging
        )

    private val popupScreenGate = PopupScreenGate()

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> bleManager.setInteractive(false)
                Intent.ACTION_SCREEN_ON -> {
                    bleManager.setInteractive(true)
                    reachForAirPodsAfterLidClose()
                    // Without a lock (or once unlocked) the popup can be seen right away.
                    if (!getSystemService(KeyguardManager::class.java).isKeyguardLocked) showDeferredLidPopup()
                }
                Intent.ACTION_USER_PRESENT -> showDeferredLidPopup()
            }
        }
    }

    private var lastCaseReopenAttemptMillis = 0L

    /**
     * With the screen off the AirPods may not reach back for this phone when their lid opens, and
     * their lid-open advertisement doesn't arrive either. So once the screen comes on after the
     * lid closed on them, try them directly: an open case answers, a closed one just fails. A short
     * wait lets the full-duty scan see whether another device has them first.
     */
    private fun reachForAirPodsAfterLidClose() {
        if (!automaticConnectionGuard.closedByLid) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastCaseReopenAttemptMillis < 30_000L) return
        lastCaseReopenAttemptMillis = now
        serviceScope.launch {
            delay(2_000)
            if (!automaticConnectionGuard.closedByLid || connectionCoordinator.state.phase != ControlConnectionPhase.IDLE) return@launch
            val adapter = getSystemService(BluetoothManager::class.java).adapter ?: return@launch
            val target = try { adapter.bondedDevices.find { it.address == macAddress } } catch (_: SecurityException) { null } ?: return@launch
            Log.i(TAG, "Screen on after the lid closed: trying the AirPods in case it has opened")
            connectToSocket(adapter, target, intent = ConnectionIntent.CASE_REOPEN)
        }
    }

    private fun showDeferredLidPopup() {
        if (popupScreenGate.onUserVisible(SystemClock.elapsedRealtime())) showLidPopup()
    }

    private fun showLidPopup(revealOptimizedAfterMs: Long = 0L) {
        showPopup(
            this,
            getSharedPreferences("settings", MODE_PRIVATE).getString("name", "AirPods Pro") ?: "AirPods",
            requestedAt = SystemClock.elapsedRealtime(),
            revealOptimizedAfterMs = revealOptimizedAfterMs
        )
    }

    var popupShown = false
        private set
    private var popupWindow: PopupWindow? = null
    fun showPopup(service: Service, name: String, requestedAt: Long? = null, revealOptimizedAfterMs: Long = 0L) {
        serviceScope.launch {
            if (serviceDestroyed || !sharedPreferences.getBoolean("show_bottom_sheet_popup", true)) return@launch
            if (!Settings.canDrawOverlays(service)) {
                Log.d(TAG, "No permission for SYSTEM_ALERT_WINDOW")
                return@launch
            }
            val earStatus = if (connectionCoordinator.state.phase == ControlConnectionPhase.READY) {
                earDetectionNotification.status.toByteArray()
            } else null
            popupWindow?.let {
                it.update(batteryNotification.getBattery(), earStatus)
                return@launch
            }
            lateinit var created: PopupWindow
            created = PopupWindow(service.applicationContext, onCloseCallback = {
                if (popupWindow === created) {
                    popupWindow = null
                    popupShown = false
                }
            }, model = airpodsInstance?.model,
                optimizedCharge = ::optimizedChargeState, onChargeFully = ::chargeFullyNow)
            popupWindow = created
            created.open(name, batteryNotification.getBattery(), earStatus, revealOptimizedAfterMs)
            popupShown = created.isOpen
            requestedAt?.let { Log.i(TAG, "Popup added ${SystemClock.elapsedRealtime() - it}ms after the lid event") }
        }
    }

    /**
     * What the case popup says about the Optimized Charge Limit. Like iPadOS 27 it tells that the
     * buds are held at the limit (about 80 %) as soon as the case's own report shows it, and offers
     * to charge fully once the AirPods are connected here, since that goes through this phone's
     * control connection. A bud taken out doesn't count; one still charging in the case keeps it.
     */
    fun optimizedChargeState(): PopupWindow.OptimizedCharge {
        if (sharedPreferences.getBoolean(CHARGE_FULLY_PENDING_KEY, false)) return PopupWindow.OptimizedCharge.None
        // Cleared while disconnected, when the last value the buds reported stands in.
        val reported = aacpManager.getControlCommandStatus(
            AACPManager.Companion.ControlCommandIdentifiers.DYNAMIC_END_OF_CHARGE)?.value?.firstOrNull()
        val limitOn = reported?.let { it == 0x01.toByte() } ?: sharedPreferences.getBoolean(OPTIMIZED_LIMIT_SEEN_KEY, false)
        if (!limitOn) return PopupWindow.OptimizedCharge.None
        return when {
            !batteryNotification.getBattery().heldAtOptimizedLimit() -> PopupWindow.OptimizedCharge.None
            connectionCoordinator.state.phase == ControlConnectionPhase.READY -> PopupWindow.OptimizedCharge.MessageAndButton
            else -> PopupWindow.OptimizedCharge.Message
        }
    }

    /**
     * "Charge Fully Now": turns the Optimized Charge Limit off so the buds charge to 100 %, and turns
     * it back on once they are full or taken out of the case.
     */
    fun chargeFullyNow() {
        if (connectionCoordinator.state.phase != ControlConnectionPhase.READY) return
        // Marked first, so whatever shows the delivered "off" already knows it's only until full.
        sharedPreferences.edit(commit = true) { putBoolean(CHARGE_FULLY_PENDING_KEY, true) }
        if (aacpManager.sendControlCommand(AACPManager.Companion.ControlCommandIdentifiers.DYNAMIC_END_OF_CHARGE.value, byteArrayOf(0x02))) {
            Log.i(TAG, "Charging fully: Optimized Charge Limit off until the buds are full")
        } else {
            sharedPreferences.edit { remove(CHARGE_FULLY_PENDING_KEY) }
        }
    }

    private fun restoreOptimizedChargeLimitIfDone() {
        if (connectionCoordinator.state.phase != ControlConnectionPhase.READY) return
        // Turned off "until tomorrow" in Settings: back on once the day has turned.
        val resumeAt = sharedPreferences.getLong(OPTIMIZED_LIMIT_RESUME_AT_KEY, 0L)
        if (resumeAt > 0L && System.currentTimeMillis() >= resumeAt) {
            if (aacpManager.sendControlCommand(AACPManager.Companion.ControlCommandIdentifiers.DYNAMIC_END_OF_CHARGE.value, byteArrayOf(0x01))) {
                sharedPreferences.edit { remove(OPTIMIZED_LIMIT_RESUME_AT_KEY) }
                Log.i(TAG, "Optimized Charge Limit back on (it was off until today)")
            }
            return
        }
        if (!sharedPreferences.getBoolean(CHARGE_FULLY_PENDING_KEY, false)) return
        val buds = batteryNotification.getBattery().filter { it.component != BatteryComponent.CASE }
        val full = buds.size == 2 && buds.all { it.hasReportedLevel() && it.level >= 100 }
        val takenOut = currentEarStatus().any { it == 0x00.toByte() || it == 0x01.toByte() }
        if (!full && !takenOut) return
        if (aacpManager.sendControlCommand(AACPManager.Companion.ControlCommandIdentifiers.DYNAMIC_END_OF_CHARGE.value, byteArrayOf(0x01))) {
            sharedPreferences.edit { remove(CHARGE_FULLY_PENDING_KEY) }
            Log.i(TAG, "Optimized Charge Limit back on (${if (full) "buds full" else "taken out"})")
        }
    }

    private fun dismissPopup() {
        serviceScope.launch {
            popupWindow?.dismissImmediately()
            popupWindow = null
            popupShown = false
        }
    }

    var islandWindow: IslandWindow? = null

    @SuppressLint("MissingPermission")
    fun showIsland(
        service: Service,
        batteryPercentage: Int,
        type: IslandType = IslandType.CONNECTED,
        reversed: Boolean = false,
        otherDeviceName: String? = null
    ) {
        Log.d(TAG, "Showing island window")
        if (!sharedPreferences.getBoolean("show_island_popup", true)) {
            return
        }
        if (!Settings.canDrawOverlays(service)) {
            Log.d(TAG, "No permission for SYSTEM_ALERT_WINDOW")
            return
        }
        serviceScope.launch {
            if (serviceDestroyed || islandWindow?.isVisible == true) return@launch
            val window = IslandWindow(service.applicationContext)
            if (window.show(
                sharedPreferences.getString("name", "AirPods Pro").toString(),
                batteryPercentage,
                this@AirPodsService,
                type,
                reversed,
                otherDeviceName
            )) islandWindow = window
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun startMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    //    var isConnectedLocally = false
    var device: BluetoothDevice? = null

    private lateinit var earReceiver: BroadcastReceiver
    var widgetMobileBatteryEnabled = false

    private var phoneBatteryReceiverRegistered = false
    /** The phone's level and charging state the widget last showed. */
    private var widgetPhoneBattery: Pair<Int, Boolean>? = null
    private val phoneBatteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent) {
            if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                // Sent for every voltage and temperature change, every few seconds on a charger.
                // Only the widget shows the phone's battery, so redraw it when that changes.
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val charging = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_CHARGING
                if (widgetPhoneBattery == level to charging) return
                widgetPhoneBattery = level to charging
                updateBatteryWidget()
            }
        }
    }

    private fun syncPhoneBatteryReceiver(enabled: Boolean) {
        widgetMobileBatteryEnabled = enabled
        if (enabled == phoneBatteryReceiverRegistered) return
        if (enabled) {
            widgetPhoneBattery = null
            registerReceiver(phoneBatteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), RECEIVER_NOT_EXPORTED)
            phoneBatteryReceiverRegistered = true
        } else {
            unregisterReceiver(phoneBatteryReceiver)
            phoneBatteryReceiverRegistered = false
        }
        Log.d(TAG, "Phone battery receiver registered=$phoneBatteryReceiverRegistered")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun startForegroundNotification() {
        val disconnectedNotificationChannel = NotificationChannel(
            "background_service_status",
            getString(R.string.channel_background_service),
            NotificationManager.IMPORTANCE_NONE
        )

        val connectedNotificationChannel = NotificationChannel(
            "airpods_connection_status",
            getString(R.string.channel_connection_status),
            NotificationManager.IMPORTANCE_LOW,
        )

        val socketFailureChannel = NotificationChannel(
            "socket_connection_failure",
            getString(R.string.channel_connection_issues),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_connection_issues_description)
            enableLights(true)
            lightColor = Color.RED
            enableVibration(true)
        }

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(disconnectedNotificationChannel)
        notificationManager.createNotificationChannel(connectedNotificationChannel)
        notificationManager.createNotificationChannel(socketFailureChannel)

        val notificationSettingsIntent =
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, "background_service_status")
            }
        val pendingIntentNotifDisable = PendingIntent.getActivity(
            this,
            0,
            notificationSettingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, "background_service_status")
            .setSmallIcon(R.drawable.airpods).setContentTitle(getString(R.string.background_service_running))
            .setContentText(getString(R.string.background_service_running_description))
            .setContentIntent(pendingIntentNotifDisable).setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true).build()

        try {
            startForeground(1, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Suppress("KotlinUnreachableCode")
    @OptIn(ExperimentalMaterial3Api::class)
    private fun showSocketConnectionFailureNotification(errorMessage: String) {
        return // something causes too many notifications. turning off for now
        if (BuildConfig.FLAVOR != "xposed") {
            Log.w(
                TAG,
                "Not showing BluetoothConnectionManager.aacpSocket? error notification to user, the service shouldn't be running if it isn't supported."
            )
            return
        }
        val notificationManager = getSystemService(NotificationManager::class.java)

        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, "socket_connection_failure")
            .setSmallIcon(R.drawable.airpods).setContentTitle("AirPods Connection Issue")
            .setContentText("Unable to connect to AirPods over L2CAP").setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Your AirPods are connected via Bluetooth, but LibrePods couldn't connect to AirPods using L2CAP. Error: $errorMessage"
                )
            ).setContentIntent(pendingIntent).setCategory(Notification.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()

        notificationManager.notify(3, notification)
    }

    fun sendANCBroadcast() {
        sendBroadcast(Intent(AirPodsNotifications.ANC_DATA).apply {
            putExtra("data", ancNotification.status)
            setPackage(packageName)
        })
    }

    fun sendBatteryBroadcast() {
        broadcastBatteryInformation()
        sendBroadcast(Intent(AirPodsNotifications.BATTERY_DATA).apply {
            putParcelableArrayListExtra("data", ArrayList(batteryNotification.getBattery()))
            setPackage(packageName)
        })
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    fun sendBatteryNotification() {
        updateNotificationContent(
            true,
            getSharedPreferences("settings", MODE_PRIVATE).getString("name", device?.name),
            batteryNotification.getBattery()
        )
    }

    fun setBatteryMetadata() {
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED) {
            device?.let { it ->
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_CASE_BATTERY,
                    batteryNotification.getBattery()
                        .find { it.component == BatteryComponent.CASE }?.level.toString()
                        .toByteArray()
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_CASE_CHARGING,
                    (if (batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.CASE }?.status
                            .let { it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING }
                    ) "1".toByteArray() else "0".toByteArray())
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_LEFT_BATTERY,
                    batteryNotification.getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level.toString()
                        .toByteArray()
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_LEFT_CHARGING,
                    (if (batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.status
                            .let { it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING }
                    ) "1".toByteArray() else "0".toByteArray())
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_RIGHT_BATTERY,
                    batteryNotification.getBattery()
                        .find { it.component == BatteryComponent.RIGHT }?.level.toString()
                        .toByteArray()
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_RIGHT_CHARGING,
                    (if (batteryNotification.getBattery()
                            .find { it.component == BatteryComponent.RIGHT }?.status
                            .let { it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING }
                    ) "1".toByteArray() else "0".toByteArray())
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun updateBatteryWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, BatteryWidget::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(componentName)

        val remoteViews = RemoteViews(packageName, R.layout.battery_widget).also { it ->
            val openActivityIntent = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            it.setOnClickPendingIntent(R.id.battery_widget, openActivityIntent)

            val leftBattery =
                batteryNotification.getBattery().find { it.component == BatteryComponent.LEFT }
            val rightBattery =
                batteryNotification.getBattery().find { it.component == BatteryComponent.RIGHT }
            val caseBattery =
                batteryNotification.getBattery().find { it.component == BatteryComponent.CASE }

            it.setTextViewText(R.id.left_battery_widget, leftBattery?.let {
                "${it.level}%"
            } ?: "")
            it.setProgressBar(
                R.id.left_battery_progress, 100, leftBattery?.level ?: 0, false
            )
            it.setViewVisibility(
                R.id.left_charging_icon,
                if (leftBattery?.status == BatteryStatus.CHARGING || leftBattery?.status == BatteryStatus.OPTIMIZED_CHARGING) View.VISIBLE else View.GONE
            )

            it.setTextViewText(R.id.right_battery_widget, rightBattery?.let {
                "${it.level}%"
            } ?: "")
            it.setProgressBar(
                R.id.right_battery_progress, 100, rightBattery?.level ?: 0, false
            )
            it.setViewVisibility(
                R.id.right_charging_icon,
                if (rightBattery?.status == BatteryStatus.CHARGING || rightBattery?.status == BatteryStatus.OPTIMIZED_CHARGING ) View.VISIBLE else View.GONE
            )

            it.setTextViewText(R.id.case_battery_widget, caseBattery?.let {
                "${it.level}%"
            } ?: "")
            it.setProgressBar(
                R.id.case_battery_progress, 100, caseBattery?.level ?: 0, false
            )
            it.setViewVisibility(
                R.id.case_charging_icon,
                if (caseBattery?.status == BatteryStatus.CHARGING || caseBattery?.status == BatteryStatus.OPTIMIZED_CHARGING ) View.VISIBLE else View.GONE
            )

            it.setViewVisibility(
                R.id.phone_battery_widget_container,
                if (widgetMobileBatteryEnabled) View.VISIBLE else View.GONE
            )
            if (widgetMobileBatteryEnabled) {
                val batteryManager = getSystemService(BatteryManager::class.java)
                val batteryLevel =
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val charging =
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) == BatteryManager.BATTERY_STATUS_CHARGING
                it.setTextViewText(
                    R.id.phone_battery_widget, "$batteryLevel%"
                )
                it.setViewVisibility(
                    R.id.phone_charging_icon, if (charging) View.VISIBLE else View.GONE
                )
                it.setProgressBar(
                    R.id.phone_battery_progress, 100, batteryLevel, false
                )
            }
        }
        appWidgetManager.updateAppWidget(widgetIds, remoteViews)
    }

    @SuppressLint("MissingPermission")
    @OptIn(ExperimentalMaterial3Api::class)
    fun updateBattery() {
        setBatteryMetadata()
        updateBatteryWidget()
        sendBatteryBroadcast()
        sendBatteryNotification()
        checkChargingAlerts()
    }

    /** Low levels already warned about while the buds are in use; cleared once they charge. */
    private val lowBatteryAlerted = mutableSetOf<Int>()
    private var fullChargeAlerted = false

    /**
     * Charging Alerts, as on iOS: tells when the buds in use run low (at 20% and again at 10%) and
     * when the buds charging in the case are full. Only from the AirPods' own reports while they
     * are connected here, so a stale reading never raises one.
     */
    private fun checkChargingAlerts() {
        if (connectionCoordinator.state.phase != ControlConnectionPhase.READY) return
        val buds = batteryNotification.getBattery()
            .filter { it.component != BatteryComponent.CASE && it.hasReportedLevel() }
        if (buds.isEmpty()) return
        val inUse = buds.filterNot { it.isOnCharge() }
        if (inUse.isEmpty()) lowBatteryAlerted.clear()
        val lowest = inUse.minOfOrNull { it.level }
        if (lowest != null) {
            lowBatteryAlerted.removeAll { lowest > it + 5 }
            val level = LOW_BATTERY_ALERT_LEVELS.filter { lowest <= it && it !in lowBatteryAlerted }.minOrNull()
            if (level != null) {
                lowBatteryAlerted += LOW_BATTERY_ALERT_LEVELS.filter { it >= level }
                postChargingAlert(getString(R.string.charging_alert_low_title), getString(R.string.charging_alert_low_text, lowest))
            }
        }
        val full = buds.size == 2 && buds.all { it.isOnCharge() && it.level >= 100 }
        if (full && !fullChargeAlerted) {
            fullChargeAlerted = true
            postChargingAlert(getString(R.string.charging_alert_full_title), getString(R.string.charging_alert_full_text))
        } else if (buds.any { !it.isOnCharge() || it.level < 95 }) {
            fullChargeAlerted = false
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun postChargingAlert(title: String, text: String) {
        if (!sharedPreferences.getBoolean(CHARGING_ALERTS_KEY, true)) return
        Log.i(TAG, "Charging alert: $title")
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(NotificationChannel(
            CHARGING_ALERTS_CHANNEL, getString(R.string.charging_alerts_channel), NotificationManager.IMPORTANCE_DEFAULT
        ))
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        notificationManager.notify(CHARGING_ALERT_ID, NotificationCompat.Builder(this, CHARGING_ALERTS_CHANNEL)
            .setSmallIcon(R.drawable.airpods)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build())
    }

    /**
     * Whether Off is one of the listening modes: the AirPods' own "Off Listening Mode" setting
     * when they have reported it, otherwise the last value saved. Off like Apple until then.
     */
    fun isOffListeningModeAllowed(): Boolean {
        val reported = aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.ALLOW_OFF_OPTION)
            ?.value?.firstOrNull()
        return if (reported != null) reported == 0x01.toByte() else sharedPreferences.getBoolean("off_listening_mode", false)
    }

    fun updateNoiseControlWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, NoiseControlWidget::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(componentName)
        val remoteViews = RemoteViews(packageName, R.layout.noise_control_widget).also { it ->
            val ancStatus = ancNotification.status
            val allowOffMode = isOffListeningModeAllowed()
            it.setInt(
                R.id.widget_off_button,
                "setBackgroundResource",
                if (ancStatus == 1) R.drawable.widget_button_checked_shape_start else R.drawable.widget_button_shape_start
            )
            it.setInt(
                R.id.widget_transparency_button,
                "setBackgroundResource",
                if (ancStatus == 3) (if (allowOffMode) R.drawable.widget_button_checked_shape_middle else R.drawable.widget_button_checked_shape_start) else (if (allowOffMode) R.drawable.widget_button_shape_middle else R.drawable.widget_button_shape_start)
            )
            it.setInt(
                R.id.widget_adaptive_button,
                "setBackgroundResource",
                if (ancStatus == 4) R.drawable.widget_button_checked_shape_middle else R.drawable.widget_button_shape_middle
            )
            it.setInt(
                R.id.widget_anc_button,
                "setBackgroundResource",
                if (ancStatus == 2) R.drawable.widget_button_checked_shape_end else R.drawable.widget_button_shape_end
            )
            it.setViewVisibility(
                R.id.widget_off_button, if (allowOffMode) View.VISIBLE else View.GONE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                it.setViewLayoutMargin(
                    R.id.widget_transparency_button,
                    RemoteViews.MARGIN_START,
                    if (allowOffMode) 2f else 12f,
                    TypedValue.COMPLEX_UNIT_DIP
                )
            } else {
                it.setViewPadding(
                    R.id.widget_transparency_button,
                    if (allowOffMode) 2.dpToPx() else 12.dpToPx(),
                    12.dpToPx(),
                    2.dpToPx(),
                    12.dpToPx()
                )
            }
        }

        appWidgetManager.updateAppWidget(widgetIds, remoteViews)
    }

    /** Title, text and action of the status notification as last posted, or null when it isn't up. */
    private var postedStatusNotification: String? = null

    @OptIn(ExperimentalMaterial3Api::class)
    fun updateNotificationContent(
        connected: Boolean, airpodsName: String? = null, batteryList: List<Battery>? = null
    ) {
        val notificationManager = getSystemService(NotificationManager::class.java)

        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (!connected) {
            notificationManager.cancel(2)
            postedStatusNotification = null
            return
        }
        if (BluetoothConnectionManager.aacpSocket == null) {
            return
        }
        if (BluetoothConnectionManager.aacpSocket?.isConnected == true) {
            val title = airpodsName ?: config.deviceName
            val text = """${
                        batteryList?.find { it.component == BatteryComponent.LEFT }?.let {
                            if (it.status != BatteryStatus.DISCONNECTED) {
                                "${getString(R.string.battery_left_short)}: ${if (it.status == BatteryStatus.CHARGING || it.status == BatteryStatus.OPTIMIZED_CHARGING) "⚡" else ""} ${it.level}%"
                            } else {
                                ""
                            }
                        } ?: ""
                    } ${
                        batteryList?.find { it.component == BatteryComponent.RIGHT }?.let {
                            if (it.status != BatteryStatus.DISCONNECTED) {
                                "${getString(R.string.battery_right_short)}: ${if (it.status == BatteryStatus.CHARGING || it.status == BatteryStatus.OPTIMIZED_CHARGING) "⚡" else ""} ${it.level}%"
                            } else {
                                ""
                            }
                        } ?: ""
                    } ${
                        batteryList?.find { it.component == BatteryComponent.CASE }?.let {
                            if (it.status != BatteryStatus.DISCONNECTED) {
                                "${getString(R.string.battery_case_short)}: ${if (it.status == BatteryStatus.CHARGING || it.status == BatteryStatus.OPTIMIZED_CHARGING) "⚡" else ""} ${it.level}%"
                            } else {
                                ""
                            }
                        } ?: ""
                    }"""
            // Every battery report and phone battery change lands here; the same text again only
            // costs the system a redraw.
            val shown = "$title|$text|$disconnectedBecauseReversed"
            if (shown == postedStatusNotification) return
            val updatedNotificationBuilder =
                NotificationCompat.Builder(this, "airpods_connection_status")
                    .setSmallIcon(R.drawable.airpods)
                    .setContentTitle(title).setContentText(text)
                    .setContentIntent(pendingIntent).setCategory(Notification.CATEGORY_STATUS)
                    .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true)

            if (disconnectedBecauseReversed) {
                updatedNotificationBuilder.addAction(
                    R.drawable.ic_bluetooth, "Reconnect", PendingIntent.getService(
                        this, 0, Intent(this, AirPodsService::class.java).apply {
                            action = "me.kavishdevar.librepods.RECONNECT_AFTER_REVERSE"
                        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }

            val updatedNotification = updatedNotificationBuilder.build()

            notificationManager.notify(2, updatedNotification)
            postedStatusNotification = shown
            notificationManager.cancel(1)
        } else if (!connected) {
            notificationManager.cancel(2)
        } else if (!config.bleOnlyMode && BluetoothConnectionManager.aacpSocket?.isConnected != true) {
            showSocketConnectionFailureNotification("BluetoothConnectionManager.aacpSocket? created, but not connected. Check logs")
        }
    }

    fun handleIncomingCall() {
        if (isInCall || callGestureGuard.phase != CallPhase.RINGING || device == null ||
            connectionCoordinator.state.phase != ControlConnectionPhase.READY ||
            checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return
        val callToken = callGestureGuard.arm(connectionCoordinator.state.sessionId) ?: return
        if (config.headGestures) {
            initGestureDetector()
            headTrackingForCall = !isHeadTrackingActive
            startHeadTracking()
            gestureDetector?.startDetection { accepted ->
                if (!callGestureGuard.consume(callToken, connectionCoordinator.state.sessionId,
                        connectionCoordinator.state.phase == ControlConnectionPhase.READY) ||
                    checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) return@startDetection
                if (accepted) {
                    answerCall()
                    handleIncomingCallOnceConnected = false
                } else {
                    rejectCall()
                    handleIncomingCallOnceConnected = false
                }
            }

        }
    }

    private fun endCallGestureDetection() {
        gestureDetector?.stopDetection(doNotStop = true)
        if (headTrackingForCall) stopHeadTracking()
        headTrackingForCall = false
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun testHeadGestures(): Boolean {
        if (connectionCoordinator.state.phase != ControlConnectionPhase.READY || device == null) return false
        initGestureDetector()
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { gestureDetector?.stopDetection(doNotStop = true) }
            gestureDetector?.startDetection(doNotStop = true) { accepted ->
                if (continuation.isActive) {
                    continuation.resume(accepted) { _, _, _ ->
                        gestureDetector?.stopDetection()
                    }
                }
            }
        }
    }

    private fun answerCall() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
                if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    telecomManager.acceptRingingCall() // Request; the call-state callback is the confirmation.
                } else { sendToast("전화 권한이 필요합니다."); return }
            } else {
                val telephonyService = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
                val telephonyClass = Class.forName(telephonyService.javaClass.name)
                val method = telephonyClass.getDeclaredMethod("getITelephony")
                method.isAccessible = true
                val telephonyInterface = method.invoke(telephonyService)
                val answerCallMethod =
                    telephonyInterface.javaClass.getDeclaredMethod("answerRingingCall")
                answerCallMethod.invoke(telephonyInterface)
            }

            sendToast("통화 응답을 요청했습니다.")
        } catch (e: Exception) {
            e.printStackTrace()
            sendToast("Failed to answer call: ${e.message}")
        } finally {
            islandWindow?.close()
        }
    }

    private fun rejectCall() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
                if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED) {
                    if (!telecomManager.endCall()) { sendToast("통화 종료 요청이 거부되었습니다."); return }
                } else { sendToast("전화 권한이 필요합니다."); return }
            } else {
                val telephonyService = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
                val telephonyClass = Class.forName(telephonyService.javaClass.name)
                val method = telephonyClass.getDeclaredMethod("getITelephony")
                method.isAccessible = true
                val telephonyInterface = method.invoke(telephonyService)
                val endCallMethod = telephonyInterface.javaClass.getDeclaredMethod("endCall")
                endCallMethod.invoke(telephonyInterface)
            }

            sendToast("통화 종료를 요청했습니다.")
        } catch (e: Exception) {
            e.printStackTrace()
            sendToast("Failed to reject call: ${e.message}")
        } finally {
            islandWindow?.close()
        }
    }

    fun sendToast(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun processHeadTrackingData(data: ByteArray) {
        val horizontal = ByteBuffer.wrap(data, 51, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
        val vertical = ByteBuffer.wrap(data, 53, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
        try {
            gestureDetector?.processHeadOrientation(horizontal, vertical)
        } catch (e: Exception) {
            Log.w(TAG, "gesture detector on ${data.toHexString()}: ${e.message}")
        }
    }

    private lateinit var connectionReceiver: BroadcastReceiver

    private fun resToUri(resId: Int): Uri? {
        return try {
            Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority("me.kavishdevar.librepods")
                .appendPath(applicationContext.resources.getResourceTypeName(resId))
                .appendPath(applicationContext.resources.getResourceEntryName(resId)).build()
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    @Suppress("PrivatePropertyName")
    private val VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV = "+IPHONEACCEV"

    @Suppress("PrivatePropertyName")
    private val VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV_BATTERY_LEVEL = 1

    @Suppress("PrivatePropertyName")
    private val APPLE = 0x004C

    @Suppress("PrivatePropertyName")
    private val ACTION_BATTERY_LEVEL_CHANGED =
        "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"

    @Suppress("PrivatePropertyName")
    private val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

    @Suppress("PrivatePropertyName")
    private val PACKAGE_ASI = "com.google.android.settings.intelligence"

    @Suppress("PrivatePropertyName")
    private val ACTION_ASI_UPDATE_BLUETOOTH_DATA = "batterywidget.impl.action.update_bluetooth_data"

    @SuppressLint("MissingPermission")
    fun broadcastBatteryInformation() {
        if (device == null || checkSelfPermission("android.permission.INTERACT_ACROSS_USERS") != PackageManager.PERMISSION_GRANTED) return

        val batteryList = batteryNotification.getBattery()
        val leftBattery = batteryList.find { it.component == BatteryComponent.LEFT }
        val rightBattery = batteryList.find { it.component == BatteryComponent.RIGHT }

        // Calculate unified battery level (minimum of left and right)
        val batteryUnified = minOf(
            leftBattery?.level ?: 100, rightBattery?.level ?: 100
        )

        // Check charging status
        val isLeftCharging = leftBattery?.status == BatteryStatus.CHARGING || leftBattery?.status == BatteryStatus.OPTIMIZED_CHARGING
        val isRightCharging = rightBattery?.status == BatteryStatus.CHARGING || rightBattery?.status == BatteryStatus.OPTIMIZED_CHARGING
        isLeftCharging && isRightCharging

        // Create arguments for vendor-specific event
        val arguments = arrayOf<Any>(
            1, // Number of key/value pairs
            VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV_BATTERY_LEVEL, // IndicatorType: Battery Level
            batteryUnified // Battery Level
        )

        // Broadcast vendor-specific event
        val intent = Intent(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT).apply {
            putExtra(
                BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD,
                VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV
            )
            putExtra(
                BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD_TYPE,
                BluetoothHeadset.AT_CMD_TYPE_SET
            )
            putExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS, arguments)
            putExtra(BluetoothDevice.EXTRA_DEVICE, device)
            putExtra(BluetoothDevice.EXTRA_NAME, device?.name)
            addCategory("${BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY}.$APPLE")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sendBroadcastAsUser(
                    intent,
                    UserHandle.getUserHandleForUid(-1),
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            } else {
                sendBroadcastAsUser(intent, UserHandle.getUserHandleForUid(-1))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send vendor-specific event: ${e.message}")
        }

        // Broadcast battery level changes
        val batteryIntent = Intent(ACTION_BATTERY_LEVEL_CHANGED).apply {
            putExtra(BluetoothDevice.EXTRA_DEVICE, device)
            putExtra(EXTRA_BATTERY_LEVEL, batteryUnified)
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sendBroadcast(batteryIntent, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                sendBroadcastAsUser(batteryIntent, UserHandle.getUserHandleForUid(-1))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send battery level broadcast: ${e.message}")
        }

        // Update Android Settings Intelligence's battery widget
        val statusIntent = Intent(ACTION_ASI_UPDATE_BLUETOOTH_DATA).apply {
            setPackage(PACKAGE_ASI)
            putExtra(ACTION_BATTERY_LEVEL_CHANGED, intent)
        }

        try {
            sendBroadcastAsUser(statusIntent, UserHandle.getUserHandleForUid(-1))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send ASI battery level broadcast: ${e.message}")
        }

        Log.d(TAG, "Broadcast battery level $batteryUnified% to system")
    }

    private fun setMetadatas(d: BluetoothDevice) {
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") != PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "no permission BLUETOOTH_PRIVILEGED, returning")
            return
        }
        Log.d(TAG, "has permission BLUETOOTH_PRIVILEGED, proceeding")
        d.let { device ->
            val instance = airpodsInstance
            if (instance != null) {
                val metadataSet = SystemApisUtils.setMetadata(
                    device, device.METADATA_MODEL_NAME, instance.model.name.toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_DEVICE_TYPE,
                    device.DEVICE_TYPE_UNTETHERED_HEADSET.toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_CASE_ICON,
                    resToUri(instance.model.caseRes).toString().toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_RIGHT_ICON,
                    resToUri(instance.model.rightBudsRes).toString().toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_LEFT_ICON,
                    resToUri(instance.model.leftBudsRes).toString().toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_MANUFACTURER_NAME,
                    instance.model.manufacturer.toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device, device.METADATA_COMPANION_APP, "me.kavishdevar.librepods".toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_CASE_LOW_BATTERY_THRESHOLD,
                    "20".toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_LEFT_LOW_BATTERY_THRESHOLD,
                    "20".toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_RIGHT_LOW_BATTERY_THRESHOLD,
                    "20".toByteArray()
                )
                Log.d(TAG, "Metadata set: $metadataSet")
            } else {
                Log.w(
                    TAG,
                    "AirPods demoInstance is not of type AirPodsInstance, skipping metadata setting"
                )
            }
        }
    }

    @Suppress("ClassName")
    private val bluetoothReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                stopControlConnection()
                bleManager.stopScanning()
                return
            }
            val bluetoothDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(
                    "android.bluetooth.device.extra.DEVICE", BluetoothDevice::class.java
                )
            } else {
                intent.getParcelableExtra("android.bluetooth.device.extra.DEVICE") as BluetoothDevice?
            }
            val action = intent.action
            if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                        stopControlConnection()
                        localAclConnected = false
                        audioConnectedAddresses.clear()
                        audioProfiles.clear()
                        bleManager.stopScanning()
                    }
                    BluetoothAdapter.STATE_ON -> {
                        retryAttempts = 0
                        bleManager.startScanning()
                    }
                }
                return
            }
            if (bluetoothDevice != null && (action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ||
                    action == BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)) {
                val profile = if (action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED) BluetoothProfile.A2DP
                    else BluetoothProfile.HEADSET
                val profiles = audioProfiles.getOrPut(bluetoothDevice.address) { mutableSetOf() }
                when (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        profiles.add(profile)
                        audioConnectedAddresses.add(bluetoothDevice.address)
                        if (bluetoothDevice.address == macAddress) {
                            localAclConnected = true
                            automaticConnectionGuard.localConnectionEstablished()
                        }
                        if (bluetoothDevice.address == macAddress && profile == BluetoothProfile.A2DP) serviceScope.launch(Dispatchers.IO) {
                            me.kavishdevar.librepods.data.LastConnectionLocationStore.recordConnection(this@AirPodsService, bluetoothDevice.address)
                        }
                        if (!automaticConnectionGuard.paused && profile == BluetoothProfile.A2DP && wearResumeGate.consume(
                                connectionCoordinator.state.sessionId, bluetoothDevice.address,
                                connectionCoordinator.state.phase == ControlConnectionPhase.READY,
                                earDetectionNotification.status.contains(0x00.toByte()),
                                callGestureGuard.phase != CallPhase.IDLE)) {
                            MediaController.sendPlay()
                        }
                        if (!automaticConnectionGuard.paused && profile == BluetoothProfile.A2DP && bluetoothDevice.address == macAddress &&
                            connectionCoordinator.state.phase == ControlConnectionPhase.READY &&
                            earDetectionNotification.status.contains(0x00.toByte()) && MediaController.pausedWhileTakingOver &&
                            callGestureGuard.phase == CallPhase.IDLE) {
                            MediaController.sendPlay(replayWhenPaused = true)
                        }
                        if (bluetoothDevice.address == macAddress) {
                            connectToSocket(getSystemService(BluetoothManager::class.java).adapter, bluetoothDevice)
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        profiles.remove(profile)
                        if (profiles.isEmpty()) {
                            audioProfiles.remove(bluetoothDevice.address)
                            audioConnectedAddresses.remove(bluetoothDevice.address)
                            if (bluetoothDevice.address == macAddress && !localAclConnected) recordLocalLinkLoss()
                        }
                    }
                }
            }
            if (action == BluetoothDevice.ACTION_ACL_CONNECTED && bluetoothDevice?.address == macAddress) {
                localAclConnected = true
            }
            if (action == BluetoothDevice.ACTION_ACL_DISCONNECTED && bluetoothDevice?.address == macAddress) {
                // The stack attaches the HCI reason on many builds (hidden extra). The lid closing
                // reads as the AirPods ending the link (0x13); another device taking them doesn't.
                val reason = intent.getIntExtra("android.bluetooth.device.extra.REASON", -1)
                Log.d(TAG, "AirPods link down, HCI reason ${if (reason >= 0) "0x%02x".format(reason) else "unknown"}")
                recordLocalLinkLoss(reason)
                localAclConnected = false
                stopControlConnection()
                audioConnectedAddresses.remove(macAddress)
                audioProfiles.remove(macAddress)
                if (!automaticConnectionGuard.paused && !expectedClosedCase()) {
                    scheduleControlRetry(getSystemService(BluetoothManager::class.java).adapter, bluetoothDevice)
                }
            }
            val context = context?.applicationContext
            val name = context?.getSharedPreferences("settings", MODE_PRIVATE)
                ?.getString("name", bluetoothDevice?.name)
            if (bluetoothDevice != null && !action.isNullOrEmpty()) {
                Log.d(TAG, "Received bluetooth connection broadcast: action=$action")
                val uuid = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")

                if (BluetoothDevice.ACTION_ACL_CONNECTED == action) {
                    if (bluetoothDevice.uuids?.contains(uuid) == true) {
                        val intent = Intent(AirPodsNotifications.AIRPODS_CONNECTION_DETECTED)
                        intent.putExtra("name", name)
                        intent.putExtra("device", bluetoothDevice)
                        intent.setPackage(packageName)
                        context?.sendBroadcast(intent)
                    } else {
                        bluetoothDevice.fetchUuidsWithSdp()
                    }
                } else if ("android.bluetooth.device.action.UUID" == action) {
                    val savedMac = context?.getSharedPreferences("settings", MODE_PRIVATE)
                        ?.getString("mac_address", "") ?: ""
                    val matchedByMac = savedMac.isNotEmpty() && bluetoothDevice.address == savedMac
                    val matchedByUuid = bluetoothDevice.uuids?.contains(uuid) == true
                    if (matchedByUuid || matchedByMac) {
                        val intent = Intent(AirPodsNotifications.AIRPODS_CONNECTION_DETECTED)
                        intent.putExtra("name", name)
                        intent.putExtra("device", bluetoothDevice)
                        intent.setPackage(packageName)
                        context?.sendBroadcast(intent)
                    }
                }
            }
        }
    }

    val externalBroadcastFilter = IntentFilter().apply {
        addAction("me.kavishdevar.librepods.SET_ANC_MODE")
        addAction("me.kavishdevar.librepods.CONVO_DETECT")
    }
    var externalBroadcastReceiver: BroadcastReceiver? = null

    @SuppressLint("InlinedApi", "MissingPermission", "UnspecifiedRegisterReceiverFlag")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service started with intent action: ${intent?.action}")

        if (intent?.action == AirPodsCompanionService.ACTION_PRESENT) {
            val association = CompanionRegistration.selectedAssociation(this)
            val address = intent.getStringExtra("companion_address")
            if (association?.deviceMacAddress?.toString()?.equals(address, ignoreCase = true) == true &&
                address?.equals(macAddress, ignoreCase = true) == true &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                val adapter = getSystemService(BluetoothManager::class.java).adapter
                val target = adapter?.bondedDevices?.find { it.address.equals(address, ignoreCase = true) }
                if (target != null) {
                    if (localAclConnected || target.address in audioConnectedAddresses) connectToSocket(adapter, target)
                    else bleManager.getMostRecentStatus()?.let(::connectIfFree)
                }
            }
        }

        if (intent?.action == "me.kavishdevar.librepods.RECONNECT_AFTER_REVERSE") {
            Log.d(TAG, "reconnect after reversed received, taking over")
            disconnectedBecauseReversed = false
            otherDeviceTookOver = false
            takeOver("music", manualTakeOverAfterReversed = true)
        }

        return START_STICKY
    }

    private var earStatusSession: Long? = null

    /** The buds' in-ear status from this session; empty until they report it, so it can't block anything. */
    fun currentEarStatus(): List<Byte> =
        if (earStatusSession == connectionCoordinator.state.sessionId) earDetectionNotification.status.take(2) else emptyList()

    private fun freshPodStatus(): BLEManager.AirPodsStatus? =
        bleManager.getMostRecentPodStatus()?.takeIf {
            SystemClock.elapsedRealtime() - it.lastSeen in 0L..15_000L
        }

    private fun currentTakeoverInEar(): Boolean? {
        if (earStatusSession == connectionCoordinator.state.sessionId &&
            connectionCoordinator.state.phase == ControlConnectionPhase.READY &&
            BluetoothConnectionManager.aacpSocket?.isConnected == true) {
            return earDetectionNotification.status.contains(0x00.toByte())
        }
        return freshPodStatus()?.let { it.isLeftInEar || it.isRightInEar }
    }

    private fun currentTakeoverHostState(): String? {
        freshPodStatus()?.connectionState?.takeIf { it != "Unknown" }?.let { return it }
        if (connectionCoordinator.state.phase != ControlConnectionPhase.READY) return null
        val source = aacpManager.audioSource ?: return null
        return when (source.type) {
            AACPManager.Companion.AudioSourceType.NONE -> "Idle"
            AACPManager.Companion.AudioSourceType.MEDIA -> if (source.mac != localMac) "Music" else null
            AACPManager.Companion.AudioSourceType.CALL -> if (source.mac != localMac) "Call" else null
        }
    }

    /** Dialog writes use the same captured session as the main settings screen. */
    fun requestControlCommand(identifier: Byte, value: ByteArray) {
        val session = connectionCoordinator.state.sessionId
        val socket = BluetoothConnectionManager.aacpSocket
        val desired = value.copyOf()
        serviceScope.launch {
            if (serviceDestroyed || socket == null || !socket.isConnected ||
                connectionCoordinator.state.phase != ControlConnectionPhase.READY ||
                connectionCoordinator.state.sessionId != session ||
                BluetoothConnectionManager.aacpSocket !== socket) {
                val token = aacpManager.commandTracker.begin(identifier, desired)
                aacpManager.commandTracker.sendFailed(identifier, token)
                return@launch
            }
            BluetoothConnectionManager.withSessionSocket(socket) {
                aacpManager.sendControlCommand(identifier, desired)
            }
        }
    }

    fun takeOver(
        takingOverFor: String,
        manualTakeOverAfterReversed: Boolean = false,
        startHeadTrackingAgain: Boolean = false
    ) {
        if (serviceDestroyed || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return
        val manual = takingOverFor == "reverse" || manualTakeOverAfterReversed || startHeadTrackingAgain
        if (manual) resumeReconnectForUser()
        if (!manual) {
            if (automaticConnectionGuard.paused) return
            val supported = XposedState.isAvailable && XposedState.bluetoothScopeEnabled &&
                XposedRemotePrefProvider.create().getBoolean("vendor_id_hook", false)
            val allowed = AudioTakeoverPolicy.allows(takingOverFor, currentTakeoverHostState(), currentTakeoverInEar(),
                AudioTakeoverOptions(config.takeoverWhenMediaStart, config.takeoverWhenRingingCall,
                    config.takeoverWhenDisconnected, config.takeoverWhenIdle, config.takeoverWhenMusic, config.takeoverWhenCall))
            if (!supported || !allowed) {
                Log.d(TAG, "Automatic audio takeover blocked by settings or unavailable evidence")
                return
            }
        }
        if (takingOverFor == "reverse") {
            aacpManager.sendControlCommand(
                AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value, 1
            )
            aacpManager.sendMediaInformataion(
                localMac
            )
            aacpManager.sendHijackReversed(
                localMac
            )
            connectAudio(
                this@AirPodsService, device, ConnectionIntent.USER
            )
            otherDeviceTookOver = false
        }
        val ownsConnection = aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION)?.value?.firstOrNull()?.toInt()
        Log.d(
            TAG, "owns connection: $ownsConnection"
        )
        if (BluetoothConnectionManager.aacpSocket?.isConnected == true) {
            if (!XposedRemotePrefProvider.create().getBoolean("vendor_id_hook", false) || ownsConnection == 0) {
                Log.d(TAG, "not taking over, vendorid is probably not set to apple")
                return
            }
            if (aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION)?.value?.firstOrNull()?.toInt() != 1 || (aacpManager.audioSource?.mac != localMac && aacpManager.audioSource?.type != AACPManager.Companion.AudioSourceType.NONE)) {
                if (disconnectedBecauseReversed) {
                    if (manualTakeOverAfterReversed) {
                        Log.d(TAG, "forcefully taking over despite reverse as user requested")
                        disconnectedBecauseReversed = false
                    } else {
                        Log.d(
                            TAG,
                            "connected locally, but can not hijack as other device had reversed"
                        )
                        return
                    }
                }

                Log.d(TAG, "already connected locally, hijacking connection by asking AirPods")
                aacpManager.sendControlCommand(
                    AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value, 1
                )
                aacpManager.sendMediaInformataion(
                    localMac
                )
                aacpManager.sendSmartRoutingShowUI(
                    localMac
                )
                aacpManager.sendHijackRequest(
                    localMac
                )
                otherDeviceTookOver = false
                connectAudio(this, device, if (manual) ConnectionIntent.USER else ConnectionIntent.TAKEOVER)
                batteryNotification.getBattery()
                    .filter { it.component == BatteryComponent.LEFT || it.component == BatteryComponent.RIGHT }
                    .filter { it.status != BatteryStatus.DISCONNECTED }
                    .minOfOrNull { it.level }?.let { level ->
                        showIsland(this, level, IslandType.CONNECTED)
                    }

                val takeoverSession = connectionCoordinator.state.sessionId
                val takeoverSocket = BluetoothConnectionManager.aacpSocket
                serviceScope.launch {
                    delay(500) // a2dp takes time, and so does taking control + AirPods pause it for no reason after connecting
                    if (connectionCoordinator.state.sessionId != takeoverSession ||
                        connectionCoordinator.state.phase != ControlConnectionPhase.READY ||
                        BluetoothConnectionManager.aacpSocket !== takeoverSocket) return@launch
                    if (takingOverFor == "music") {
                        if (audioProfiles[macAddress]?.contains(BluetoothProfile.A2DP) == true &&
                            earDetectionNotification.status.contains(0x00.toByte()) && callGestureGuard.phase == CallPhase.IDLE) {
                            MediaController.sendPlay(replayWhenPaused = true)
                        }
                    } else if (startHeadTrackingAgain) {
                        if (takeoverSocket != null) BluetoothConnectionManager.withSessionSocket(takeoverSocket) { startHeadTracking() }
                    }
                }
            } else {
                Log.d(
                    TAG, "Already connected locally and already own connection, skipping takeover"
                )
            }
            return
        }

        if (takingOverFor == "music") {
            Log.d(TAG, "Pausing music so that it doesn't play through speakers")
            MediaController.pausedWhileTakingOver = true
            MediaController.sendPause(true)
        } else {
            handleIncomingCallOnceConnected = true
        }

        Log.d(TAG, "Taking over audio")
//        CrossDevice.sendRemotePacket(CrossDevicePackets.REQUEST_DISCONNECT.packet)
        Log.d(TAG, macAddress)

//        sharedPreferences.edit { putBoolean("CrossDeviceIsAvailable", false) }
        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        val bluetoothAdapter = bluetoothManager.adapter ?: return
        device = try { bluetoothAdapter.bondedDevices.find { it.address == macAddress } }
            catch (_: SecurityException) { return }

        if (device != null) {
            if (config.bleOnlyMode) {
                // In BLE-only mode, just show connecting status without actual L2CAP connection
                Log.d(TAG, "BLE-only mode: showing connecting status without L2CAP connection")
                updateNotificationContent(
                    true, config.deviceName, batteryNotification.getBattery()
                )
                // Set a temporary connecting state
//                isConnectedLocally = false // Keep as false since we're not actually connecting to L2CAP
            } else {
                connectToSocket(bluetoothAdapter, device!!, manual = manual, intent = ConnectionIntent.TAKEOVER)
                connectAudio(this, device, if (manual) ConnectionIntent.USER else ConnectionIntent.TAKEOVER)
//                isConnectedLocally = true
            }
        }
        showIsland(
            this,
            batteryNotification.getBattery().combinedBudsBattery()?.level ?: -1,
            IslandType.TAKING_OVER
        )

//        CrossDevice.isAvailable = false
    }

    @SuppressLint("MissingPermission")
    fun connectToSocket(adapter: BluetoothAdapter, device: BluetoothDevice, manual: Boolean = false,
        intent: ConnectionIntent = ConnectionIntent.EXISTING_LINK) {
        // Every caller, including BLE and receivers, enters the same main-thread owner.
        serviceScope.launch {
            if (serviceDestroyed || config.bleOnlyMode ||
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED ||
                !adapter.isEnabled) return@launch
            if (!manual && sharedPreferences.getBoolean("control_manually_disconnected", false)) return@launch
            if (!manual && retryJob?.isActive == true) return@launch
            if (manual) resumeReconnectForUser()
            if (connectionCoordinator.state.phase != ControlConnectionPhase.IDLE &&
                !(manual && connectionCoordinator.state.phase == ControlConnectionPhase.BLOCKED)) return@launch
            val origin = if (manual) ConnectionIntent.USER else intent
            if (!automaticConnectionGuard.claimControl(origin, connectionEvidence())) {
                Log.d(TAG, "Control request suppressed: origin=$origin paused=${automaticConnectionGuard.paused}")
                return@launch
            }
            val session = connectionCoordinator.begin(device.address, manual) ?: return@launch
            sessionIntent = origin
            firstEarStatusOfSession = true
            sessionSocketConnected = false
            controlConnectionRequests++
            if (manual) sharedPreferences.edit { putBoolean("control_manually_disconnected", false) }
            retryJob?.cancel()
            retryJob = null
            _controlConnectionState.value = connectionCoordinator.state
            val startedAt = SystemClock.elapsedRealtime()
            // After the lid closed this phone keeps trying AirPods that are mostly still in a closed
            // case: their audio is asked for only once the socket reaches them, since every failed
            // audio request makes One UI show a "can't connect" toast.
            if (origin == ConnectionIntent.ADVERTISEMENT) connectAudio(this@AirPodsService, device, origin)
            sessionJob = launch {
                var socket: BluetoothSocket? = null
                var failureReason = "Control connection ended"
                var blocked = false
                try {
                    val created = withContext(Dispatchers.IO) {
                        createBluetoothSocket(adapter, device,
                            ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a"), 4097).also { socket = it }
                    }
                    socket = created
                    if (automaticConnectionGuard.paused) return@launch
                    if (!connectionCoordinator.attach(session, created)) return@launch
                    // A good connect takes about 0.6 s. One started while the link to the buds is still
                    // coming up can hang instead, and a fresh attempt then connects at once.
                    val deadline = SocketDeadline(socketWatchdog, created, CONNECT_DEADLINE_MS) {
                        serviceScope.launch { finishControlSession(session, created, "Connect timeout", adapter, device) }
                    }
                    try {
                        withContext(Dispatchers.IO) { created.connect() }
                        if (deadline.didExpire()) throw IOException("Connect timeout")
                    } finally {
                        deadline.close()
                    }
                    if (!connectionCoordinator.initializing(session)) return@launch
                    sessionSocketConnected = true
                    if (origin == ConnectionIntent.CASE_REOPEN) connectAudio(this@AirPodsService, device, origin)
                    this@AirPodsService.device = device
                    BluetoothConnectionManager.publishSocket(created)
                    _controlConnectionState.value = connectionCoordinator.state
                    if (XposedRemotePrefProvider.create().getBoolean("vendor_id_hook", false)) {
                        attManager.connected(adapter, device)
                    }
                    if (airpodsInstance == null && config.airpodsModelNumber.isNotEmpty()) {
                        AirPodsModels.getModelByModelNumber(config.airpodsModelNumber)?.let { model ->
                            airpodsInstance = AirPodsInstance(
                                name = config.airpodsName, model = model,
                                actualModelNumber = config.airpodsModelNumber,
                                serialNumber = config.airpodsSerialNumber,
                                leftSerialNumber = config.airpodsLeftSerialNumber,
                                rightSerialNumber = config.airpodsRightSerialNumber,
                                version1 = config.airpodsVersion1, version2 = config.airpodsVersion2,
                                version3 = config.airpodsVersion3
                            )
                            setMetadatas(device)
                        }
                    }
                    sendBroadcast(Intent(AirPodsNotifications.AIRPODS_L2CAP_CONNECTED).apply {
                        putExtra("session_id", session.id)
                        setPackage(packageName)
                    })
                    initializationDeadline = SocketDeadline(socketWatchdog, created, 8000L) {
                        serviceScope.launch { finishControlSession(session, created, "Initialization timeout", adapter, device) }
                    }
                    var initialized = false
                    var receivedStatus = false
                    fun publishReadyIfPossible() {
                        if (!initialized || !receivedStatus || !connectionCoordinator.ready(session)) return
                        initializationDeadline?.close()
                        initializationDeadline = null
                        retryAttempts = 0
                        automaticConnectionGuard.localConnectionEstablished()
                        _controlConnectionState.value = connectionCoordinator.state
                        sharedPreferences.edit {
                            putBoolean("connection_successful", true)
                            if (!sharedPreferences.contains("first_connection_successful_time")) {
                                putLong("first_connection_successful_time", System.currentTimeMillis())
                            }
                        }
                        Log.i(TAG, "Control ready: session=${session.id}, elapsedMs=${SystemClock.elapsedRealtime() - startedAt}")
                        if (origin == ConnectionIntent.CASE_REOPEN) caseReopenReadyMillis = SystemClock.elapsedRealtime()
                        updateNotificationContent(true, config.deviceName, batteryNotification.getBattery())
                        if (device.address in audioConnectedAddresses && earDetectionNotification.status.contains(0x00.toByte()) &&
                            MediaController.pausedWhileTakingOver) MediaController.sendPlay(replayWhenPaused = true)
                        sendBroadcast(Intent(AirPodsNotifications.AIRPODS_CONNECTED).apply {
                            putExtra("device", device)
                            putExtra("session_id", session.id)
                            setPackage(packageName)
                        })
                        showIsland(this@AirPodsService,
                            batteryNotification.getBattery().combinedBudsBattery()?.level ?: -1)
                        restoreOptimizedChargeLimitIfDone()
                        // The case popup may now offer to charge fully.
                        popupWindow?.refreshOptimized()
                        // If the buds still haven't reported battery or in-ear status, ask for them again.
                        serviceScope.launch {
                            delay(1500)
                            if (connectionCoordinator.isCurrent(session) &&
                                batteryNotification.getBattery().none { it.hasReportedLevel() } &&
                                earStatusSession != connectionCoordinator.state.sessionId) {
                                Log.i(TAG, "No battery or in-ear status yet; requesting notifications again")
                                withContext(Dispatchers.IO) {
                                    BluetoothConnectionManager.withSessionSocket(created) { aacpManager.sendNotificationRequest() }
                                }
                            }
                        }
                        // The high heart rate alert needs the sensor running whenever the buds are connected.
                        if (sharedPreferences.getBoolean(HEART_RATE_ALERT_KEY, false)) startHeartRate()
                        checkHeartRateAuto()
                        // No unsolicited head-tracking probes or old-session delayed handshakes.
                        serviceScope.launch(Dispatchers.IO) {
                            if (connectionCoordinator.isCurrent(session)) {
                                BluetoothConnectionManager.withSessionSocket(created) { setupStemActions() }
                            }
                        }
                        if (handleIncomingCallOnceConnected) handleIncomingCall()
                    }
                    val answered = java.util.concurrent.atomic.AtomicBoolean(false)
                    val reader = launch(Dispatchers.IO) {
                        // L2CAP is packet based and truncates reads into a short buffer; microphone
                        // stream packets can exceed 1 KB.
                        val buffer = ByteArray(4096)
                        var resubscribed = false
                        try {
                        while (isActive && connectionCoordinator.isCurrent(session)) {
                            val count = created.inputStream.read(buffer)
                            if (count < 0) throw IOException("Control socket EOF")
                            if (count == 0) continue
                            val packet = buffer.copyOf(count)
                            // While their link is still settling the buds can refuse the handshake
                            // (status 0x85) and then stay silent; a fresh connection is accepted.
                            if (packet.size >= 5 && packet[0] == 0x01.toByte() && packet[2] == 0x04.toByte() &&
                                packet[4] != 0x00.toByte()) {
                                throw IOException("Handshake refused (status 0x%02x)".format(packet[4]))
                            }
                            answered.set(true)
                            // The setup requests go out with the handshake, before the buds answer it, and
                            // the buds sometimes drop them: then battery and in-ear status never arrive.
                            // Ask again once the handshake is answered.
                            if (!resubscribed && packet.size >= 4 && packet[0] == 0x01.toByte() && packet[2] == 0x04.toByte()) {
                                resubscribed = true
                                BluetoothConnectionManager.withSessionSocket(created) {
                                    aacpManager.sendSetFeatureFlagsPacket()
                                    aacpManager.sendNotificationRequest()
                                }
                            }
                            withContext(Dispatchers.Main.immediate) {
                                if (!connectionCoordinator.isCurrent(session)) return@withContext
                                try {
                                    BluetoothConnectionManager.withSessionSocket(created) {
                                        aacpManager.receivePacket(packet)
                                    }
                                } catch (e: Exception) {
                                    Log.w(TAG, "Ignored malformed control packet", e)
                                    return@withContext
                                }
                                if (me.kavishdevar.librepods.bluetooth.isInitialControlStatus(packet)) {
                                    receivedStatus = true
                                    publishReadyIfPossible()
                                }
                                sendBroadcast(Intent(AirPodsNotifications.AIRPODS_DATA).apply {
                                    putExtra("data", packet)
                                    putExtra("session_id", session.id)
                                    setPackage(packageName)
                                })
                                if (!isHeadTrackingData(packet)) logPacket(packet, "AirPods")
                            }
                        }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main.immediate) {
                                finishControlSession(session, created, e.message ?: "Control read failed", adapter, device)
                            }
                        }
                    }
                    withContext(Dispatchers.IO) {
                        BluetoothConnectionManager.withSessionSocket(created) {
                            if (!aacpManager.sendPacket(aacpManager.createHandshakePacket()) ||
                                !aacpManager.sendSetFeatureFlagsPacket() ||
                                !aacpManager.sendNotificationRequest()) {
                                throw IOException("Control initialization write failed")
                            }
                            aacpManager.sendRequestProximityKeys(
                                (AACPManager.Companion.ProximityKeyType.IRK.value +
                                    AACPManager.Companion.ProximityKeyType.ENC_KEY.value).toByte())
                        }
                    }
                    // While the phone is still bringing up HFP and A2DP the buds sometimes ignore the
                    // handshake; they answer a resend at once instead of after the 8 s timeout.
                    launch(Dispatchers.IO) {
                        repeat(HANDSHAKE_RESENDS) { attempt ->
                            delay(HANDSHAKE_RESEND_MS)
                            if (answered.get() || !connectionCoordinator.isCurrent(session)) return@launch
                            Log.i(TAG, "No answer to the handshake yet; sending it again (${attempt + 1})")
                            BluetoothConnectionManager.withSessionSocket(created) {
                                aacpManager.sendPacket(aacpManager.createHandshakePacket())
                                aacpManager.sendSetFeatureFlagsPacket()
                                aacpManager.sendNotificationRequest()
                            }
                        }
                    }
                    initialized = true
                    publishReadyIfPossible()
                    reader.join()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failureReason = e.message ?: e.javaClass.simpleName
                    blocked = e is SecurityException || e is ReflectiveOperationException
                    Log.w(TAG, "Control session ${session.id} failed: $failureReason", e)
                    if (connectionCoordinator.isCurrent(session)) {
                        if (manual) sendToast("Couldn't connect to AirPods controls: $failureReason")
                        else showSocketConnectionFailureNotification("AirPods controls unavailable: $failureReason")
                    }
                } finally {
                    finishControlSession(session, socket, failureReason, adapter, device, blocked)
                    // Even a factory result discarded by withContext cancellation must be closed.
                    socket?.let { runCatching { it.close() } }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun finishControlSession(
        session: ConnectionCoordinator.Session, socket: BluetoothSocket?, reason: String,
        adapter: BluetoothAdapter, target: BluetoothDevice, blocked: Boolean = false
    ) {
        if (!connectionCoordinator.finish(session, reason, blocked)) return
        initializationDeadline?.close()
        initializationDeadline = null
        socket?.let(BluetoothConnectionManager::clearSocket)
        sessionJob?.cancel()
        sessionJob = null
        aacpManager.disconnected()
        attManager.disconnected()
        wearResumeGate.cancel()
        MediaController.cancelReplay()
        callGestureGuard.invalidate()
        endCallGestureDetection()
        HeartRateMonitor.off()
        heartRateAutoStarted = false
        heartRateAutoHeld = false
        HealthConnectHeartRate.flush(this)
        cancelHeartRateAlert()
        stopRecording()
        _controlConnectionState.value = connectionCoordinator.state
        updateNotificationContent(false)
        // Without the connection the popup can no longer offer to charge fully.
        popupWindow?.refreshOptimized()
        sendBroadcast(Intent(AirPodsNotifications.AIRPODS_DISCONNECTED).apply {
            putExtra("session_id", session.id)
            setPackage(packageName)
        })
        if (blocked || serviceDestroyed || automaticConnectionGuard.paused) return
        // A try at AirPods whose case is still closed just fails; the case-reopen watcher paces
        // the next one, and a backed-off retry here would hold it off for up to 30 s.
        if (sessionIntent == ConnectionIntent.CASE_REOPEN && !sessionSocketConnected &&
            automaticConnectionGuard.closedByLid) return
        scheduleControlRetry(adapter, target)
    }

    @SuppressLint("MissingPermission")
    private fun scheduleControlRetry(adapter: BluetoothAdapter, target: BluetoothDevice) {
        retryJob?.cancel()
        // The first retry goes almost at once: most failures are a connect that hung while the link
        // came up. Later ones back off.
        val delayMillis = if (retryAttempts == 0) FIRST_RETRY_MS
            else (1000L shl (retryAttempts - 1).coerceAtMost(5)).coerceAtMost(30_000L)
        retryAttempts++
        retryJob = serviceScope.launch {
            delay(delayMillis + kotlin.random.Random.nextLong(0, 250))
            if (serviceDestroyed || config.bleOnlyMode || !adapter.isEnabled ||
                checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) return@launch
            if (!automaticConnectionGuard.claimControl(ConnectionIntent.RETRY, connectionEvidence())) return@launch
            if (target.address != macAddress || adapter.bondedDevices.none { it.address == target.address }) return@launch
            retryJob = null
            connectToSocket(adapter, target, intent = ConnectionIntent.RETRY)
        }
    }

    private fun stopControlConnection(manual: Boolean = false, shutdown: Boolean = false) {
        if (manual) sharedPreferences.edit { putBoolean("control_manually_disconnected", true) }
        val oldSocket = BluetoothConnectionManager.aacpSocket
        connectionCoordinator.disconnect(manual, shutdown)
        initializationDeadline?.close()
        initializationDeadline = null
        retryJob?.cancel()
        retryJob = null
        sessionJob?.cancel()
        sessionJob = null
        oldSocket?.let(BluetoothConnectionManager::clearSocket)
        aacpManager.disconnected()
        attManager.disconnected()
        wearResumeGate.cancel()
        MediaController.cancelReplay()
        callGestureGuard.invalidate()
        endCallGestureDetection()
        HeartRateMonitor.off()
        heartRateAutoStarted = false
        heartRateAutoHeld = false
        HealthConnectHeartRate.flush(this)
        cancelHeartRateAlert()
        stopRecording()
        _controlConnectionState.value = connectionCoordinator.state
        updateNotificationContent(false)
        if (!shutdown) sendBroadcast(Intent(AirPodsNotifications.AIRPODS_DISCONNECTED).setPackage(packageName))
    }


    fun disconnectForCD() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            serviceScope.launch { disconnectForCD() }
            return
        }
        stopControlConnection(manual = true)
        MediaController.pausedWhileTakingOver = false
        Log.d(TAG, "Disconnected from AirPods, showing island.")
        showIsland(
            this,
            batteryNotification.getBattery().combinedBudsBattery()?.level ?: -1,
            IslandType.MOVED_TO_REMOTE
        )
        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter
        bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.A2DP) {
                    val connectedDevices = proxy.connectedDevices
                    if (connectedDevices.isNotEmpty()) {
                        MediaController.sendPause()
                    }
                }
                bluetoothAdapter.closeProfileProxy(profile, proxy)
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)
//        isConnectedLocally = false
//        CrossDevice.isAvailable = true
    }

    fun disconnectAirPods() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            serviceScope.launch { disconnectAirPods() }
            return
        }
        stopControlConnection(manual = true)

        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED){
            bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.A2DP) {
                        val connectedDevices = proxy.connectedDevices
                        if (connectedDevices.isNotEmpty()) {
                            MediaController.sendPause()
                        }
                    }
                    bluetoothAdapter.closeProfileProxy(profile, proxy)
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.A2DP)
            try {
                if (Build.VERSION.SDK_INT >= 37) device?.disconnect()
            } catch (e: Exception) {
                Log.w(TAG, "device.disconnect() failed, $e")
            }
        }
        if (checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == PackageManager.PERMISSION_GRANTED){
            bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HEADSET) {
                        val connectedDevices = proxy.connectedDevices
                        if (connectedDevices.isNotEmpty()) {
                            MediaController.sendPause()
                        }
                    }
                    bluetoothAdapter.closeProfileProxy(profile, proxy)
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.HEADSET)
        }
        Log.d(TAG, "Disconnected AirPods upon user request")
    }

    val earDetectionNotification = AirPodsNotifications.EarDetection()
    val ancNotification = AirPodsNotifications.ANC()
    val batteryNotification = AirPodsNotifications.BatteryNotification()
    val conversationAwarenessNotification =
        AirPodsNotifications.ConversationalAwarenessNotification()

    @Suppress("unused")
    fun setEarDetection(enabled: Boolean) {
        if (config.earDetectionEnabled != enabled) {
            config.earDetectionEnabled = enabled
            sharedPreferences.edit { putBoolean("automatic_ear_detection", enabled) }
        }
    }

    fun getBattery(): List<Battery> {
//        if (!isConnectedLocally && CrossDevice.isAvailable) {
//            batteryNotification.setBattery(CrossDevice.batteryBytes)
//        }
        return batteryNotification.getBattery()
    }

    fun getANC(): Int {
//        if (!isConnectedLocally && CrossDevice.isAvailable) {
//            ancNotification.setStatus(CrossDevice.ancBytes)
//        }
        return ancNotification.status
    }

    fun disconnectAudio(context: Context, device: BluetoothDevice?) {
        val bluetoothAdapter = context.getSystemService(BluetoothManager::class.java).adapter
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED) {
            bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.A2DP) {
                        try {
                            if (proxy.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED) {
                                Log.d(TAG, "Already disconnected from A2DP")
                                return
                            }
                            val method = proxy.javaClass.getMethod(
                                "setConnectionPolicy", BluetoothDevice::class.java, Int::class.java
                            )
                            Log.d(TAG, "calling A2DP.setConnectionPolicy for ${device?.address} to 0")
                            method.invoke(proxy, device, 0)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                        }
                    }
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.A2DP)
        } else {
            Log.d(TAG, "not disconnecting A2DP, no BLUETOOTH_PRIVILEGED permission")
        }
        if (checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == PackageManager.PERMISSION_GRANTED) {
            bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HEADSET) {
                        try {
                            val method =
                                proxy.javaClass.getMethod(
                                    "setConnectionPolicy",
                                    BluetoothDevice::class.java,
                                    Int::class.java
                                )
                            Log.d(TAG, "calling HEADSET.setConnectionPolicy for ${device?.address} to 0")
                            method.invoke(proxy, device, 0)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                        }
                    }
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.HEADSET)
        } else {
            Log.d(TAG, "not disconnecting HEADSET, no MODIFIY_PHONE_STATE permission")
        }
    }

    fun connectAudio(context: Context, device: BluetoothDevice?, intent: ConnectionIntent = ConnectionIntent.EXISTING_LINK) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            serviceScope.launch { connectAudio(context, device, intent) }
            return
        }
        if (serviceDestroyed || config.bleOnlyMode || device == null || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED) return
        val owns = aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION)
            ?.value?.firstOrNull()?.let { it == 1.toByte() }
        if (!automaticConnectionGuard.allowsAudio(intent, device.address in audioConnectedAddresses,
            connectionCoordinator.state.phase == ControlConnectionPhase.READY, owns, connectionEvidence().otherHost)) {
            Log.d(TAG, "Audio request suppressed: origin=$intent paused=${automaticConnectionGuard.paused}")
            return
        }
        val privileged = context.checkSelfPermission(Manifest.permission.BLUETOOTH_PRIVILEGED) == PackageManager.PERMISSION_GRANTED
        val associated = CompanionRegistration.selectedAssociation(context)?.deviceMacAddress?.toString()
            ?.equals(device.address, ignoreCase = true) == true
        if (Build.VERSION.SDK_INT >= 37 && (privileged || associated)) {
            try {
                // SUCCESS means the request was accepted. Profile broadcasts confirm actual connection.
                profileConnectionRequests++
                val result = device.connect()
                Log.i(TAG, "Android profile connection requested: status=$result")
            } catch (e: Exception) {
                Log.w(TAG, "Android profile connection request unavailable", e)
            }
            return
        }
        val bluetoothAdapter = context.getSystemService(BluetoothManager::class.java).adapter
        val requestRevision = automaticConnectionGuard.revision

        bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (automaticConnectionGuard.revision != requestRevision || (automaticConnectionGuard.paused && intent != ConnectionIntent.USER)) {
                    bluetoothAdapter.closeProfileProxy(profile, proxy)
                    return
                }
                if (profile == BluetoothProfile.A2DP) {
                    if (context.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED) {
                        try {
                            val policyMethod = proxy.javaClass.getMethod(
                                "setConnectionPolicy",
                                BluetoothDevice::class.java,
                                Int::class.java
                            )
                            Log.d(TAG, "calling A2DP.setConnectionPolicy for ${device?.address} to 100")
                            policyMethod.invoke(proxy, device, 100)

                            val connectMethod =
                                proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            connectMethod.invoke(
                                proxy, device
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                        }
                    }
                    else {
                        try {
                            val connectMethod = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            connectMethod.invoke(proxy, device)
                        } catch (e: Exception) {
                            Log.w(TAG, "Legacy audio connection unavailable; use Android Bluetooth settings", e)
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                        }
                    }
                }
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)

        bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (automaticConnectionGuard.revision != requestRevision || (automaticConnectionGuard.paused && intent != ConnectionIntent.USER)) {
                    bluetoothAdapter.closeProfileProxy(profile, proxy)
                    return
                }
                if (profile == BluetoothProfile.HEADSET) {
                    if (checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == PackageManager.PERMISSION_GRANTED) {
                        try {
                            val policyMethod = proxy.javaClass.getMethod(
                                "setConnectionPolicy",
                                BluetoothDevice::class.java,
                                Int::class.java
                            )
                            Log.d(
                                TAG,
                                "calling HEADSET.setConnectionPolicy for ${device?.address} to 100"
                            )
                            policyMethod.invoke(proxy, device, 100)
                            val connectMethod =
                                proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            connectMethod.invoke(proxy, device)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                        }
                    } else {
                        Log.d(TAG, "not setting connection policy for HEADSET, no MODIFIY_PHONE_STATE permission")
                        bluetoothAdapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                    }
                }
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.HEADSET)
    }

    fun setName(name: String) {
        aacpManager.sendRename(name)

        if (config.deviceName != name) {
            config.deviceName = name
            runCatching { device?.alias = name }
            sharedPreferences.edit { putString("name", name) }
        }

        updateNotificationContent(true, name, batteryNotification.getBattery())
        Log.d(TAG, "Local display name updated")
    }

    @SuppressLint("MissingPermission")
    override fun onDestroy() {
        serviceDestroyed = true
        syncPhoneBatteryReceiver(false)
        dismissPopup()
        stopControlConnection(shutdown = true)
        attManager.close()
        MediaController.release()
        serviceScope.cancel()
        socketWatchdog.shutdownNow()
        clearPacketLogs()
        Log.d(TAG, "Service stopped is being destroyed for some reason!")

        sharedPreferences.unregisterOnSharedPreferenceChangeListener(this)

        try {
            unregisterReceiver(bluetoothReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            unregisterReceiver(externalBroadcastReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            unregisterReceiver(connectionReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            unregisterReceiver(earReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        runCatching { unregisterReceiver(screenReceiver) }
        try {
            bleManager.stopScanning()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (phoneCallbackRegistered) runCatching { telephonyManager.unregisterTelephonyCallback(phoneStateListener) }
        phoneCallbackRegistered = false
//        isConnectedLocally = false
//        CrossDevice.isAvailable = true
        super.onDestroy()
    }

    var isHeadTrackingActive = false

    fun refreshCallStateMonitoring() {
        if (serviceDestroyed || !this::phoneStateListener.isInitialized) return
        val permitted = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        if (!permitted && phoneCallbackRegistered) {
            runCatching { telephonyManager.unregisterTelephonyCallback(phoneStateListener) }
            phoneCallbackRegistered = false
            endCallGestureDetection()
        } else if (permitted && !phoneCallbackRegistered) {
            phoneCallbackRegistered = runCatching {
                telephonyManager.registerTelephonyCallback(mainExecutor, phoneStateListener); true
            }.getOrDefault(false)
        }
    }

    fun startHeadTracking() {
        isHeadTrackingActive = true
        val useAlternatePackets =
            sharedPreferences.getBoolean("use_alternate_head_tracking_packets", true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && aacpManager.getControlCommandStatus(
                AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION
            )?.value?.firstOrNull()?.toInt() != 1
        ) {
            takeOver("call", startHeadTrackingAgain = true)
            Log.d(TAG, "Taking over for head tracking")
        } else {
            Log.w(TAG, "Will not be taking over for head tracking, might not work.")
        }
        if (useAlternatePackets) {
            aacpManager.sendDataPacket(aacpManager.createAlternateStartHeadTrackingPacket())
        } else {
            aacpManager.sendStartHeadTracking()
        }
        HeadTracking.reset()
    }

    fun stopHeadTracking() {
        val useAlternatePackets =
            sharedPreferences.getBoolean("use_alternate_head_tracking_packets", true)
        if (useAlternatePackets) {
            aacpManager.sendDataPacket(aacpManager.createAlternateStopHeadTrackingPacket())
        } else {
            aacpManager.sendStopHeadTracking()
        }
        isHeadTrackingActive = false
        gestureDetector?.stopDetection(doNotStop = true)
    }

    val supportsHeartRate: Boolean
        get() = airpodsInstance?.model?.capabilities?.contains(Capability.HRM) == true

    /** Firmware 9 and later starts heart rate through a different sensor service. */
    private fun heartRateService() =
        SensorDataWx.heartRateService(sharedPreferences.getString("airpods_version3", "") ?: "")

    private var staleHeartRateStopped = false

    /** Measuring that wearing started, so taking the AirPods off stops it again. */
    private var heartRateAutoStarted = false
    /** Turned off by hand while worn: wearing starts it again only after the AirPods come off. */
    private var heartRateAutoHeld = false

    /**
     * "Measure When Worn": starts heart rate once a bud is in an ear and stops it when both are out,
     * unless it was started by hand or the high heart rate alert keeps it running.
     */
    fun checkHeartRateAuto() {
        if (!sharedPreferences.getBoolean(HEART_RATE_AUTO_KEY, false)) return
        val worn = currentEarStatus().contains(0x00.toByte())
        val measuring = HeartRateMonitor.state.value.status != HeartRateStatus.OFF
        if (!worn) {
            heartRateAutoHeld = false
            if (heartRateAutoStarted && measuring && !sharedPreferences.getBoolean(HEART_RATE_ALERT_KEY, false)) {
                Log.i(TAG, "Heart rate off: AirPods taken off")
                stopHeartRate()
            }
            heartRateAutoStarted = false
            return
        }
        if (heartRateAutoHeld || measuring) return
        if (startHeartRate()) {
            heartRateAutoStarted = true
            Log.i(TAG, "Heart rate on: AirPods worn")
        }
    }

    /** Measuring turned off in the app; with "Measure When Worn" it stays off until the next wear. */
    fun stopHeartRateByUser() {
        if (currentEarStatus().contains(0x00.toByte())) heartRateAutoHeld = true
        heartRateAutoStarted = false
        stopHeartRate()
    }

    /** "Measure When Worn" turned on or off: act on the current wear now. */
    fun heartRateAutoChanged(enabled: Boolean) {
        if (enabled) {
            heartRateAutoHeld = false
            checkHeartRateAuto()
        } else if (heartRateAutoStarted) {
            heartRateAutoStarted = false
            if (!sharedPreferences.getBoolean(HEART_RATE_ALERT_KEY, false)) stopHeartRate()
        }
    }

    fun startHeartRate(): Boolean {
        if (!supportsHeartRate || connectionCoordinator.state.phase != ControlConnectionPhase.READY) return false
        staleHeartRateStopped = false
        val sent = aacpManager.setHeartRateReporting(heartRateService(), true)
        if (sent) HeartRateMonitor.measuring()
        return sent
    }

    fun stopHeartRate() {
        if (connectionCoordinator.state.phase == ControlConnectionPhase.READY)
            aacpManager.setHeartRateReporting(heartRateService(), false)
        HeartRateMonitor.off()
        HealthConnectHeartRate.flush(this)
        cancelHeartRateAlert()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun checkHeartRateAlert(bpm: Int) {
        if (!sharedPreferences.getBoolean(HEART_RATE_ALERT_KEY, false)) return
        val threshold = sharedPreferences.getInt(HEART_RATE_ALERT_THRESHOLD_KEY, HeartRateMonitor.DEFAULT_ALERT_THRESHOLD)
            .coerceIn(HeartRateMonitor.ALERT_RANGE)
        if (bpm <= threshold) {
            cancelHeartRateAlert()
            return
        }
        Log.i(TAG, "Heart rate $bpm is above the $threshold alert threshold")
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(NotificationChannel(
            HEART_RATE_ALERT_CHANNEL, getString(R.string.high_heart_rate), NotificationManager.IMPORTANCE_HIGH
        ))
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        notificationManager.notify(HEART_RATE_ALERT_ID, NotificationCompat.Builder(this, HEART_RATE_ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_heart_rate)
            .setContentTitle(getString(R.string.high_heart_rate))
            .setContentText(getString(R.string.high_heart_rate_notification_text, bpm, threshold))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build())
    }

    @Volatile private var recorder: AirPodsRecorder? = null

    /** Records the AirPods' own microphone (firmware 8 and later) to a WAV file. */
    fun startRecording(): Boolean {
        if (recorder != null || connectionCoordinator.state.phase != ControlConnectionPhase.READY) return false
        val file = Recordings.newFile(this)
        val started = runCatching { AirPodsRecorder(file) { RecordingMonitor.level(it) } }
            .onFailure { Log.e(TAG, "Recorder setup failed", it) }.getOrNull() ?: return false
        recorder = started
        if (!aacpManager.sendDataPacket(MicrophoneStream.startPacket())) {
            recorder = null
            started.finish().delete()
            return false
        }
        RecordingMonitor.started()
        return true
    }

    fun stopRecording() {
        val active = recorder ?: return
        recorder = null
        if (connectionCoordinator.state.phase == ControlConnectionPhase.READY)
            aacpManager.sendDataPacket(MicrophoneStream.stopPacket())
        RecordingMonitor.stopped()
        serviceScope.launch(Dispatchers.IO) {
            val file = active.finish()
            // Nothing arrived: don't keep an empty file.
            if (file.length() <= 44) file.delete()
            RecordingMonitor.changed()
        }
    }

    private fun cancelHeartRateAlert() {
        getSystemService(NotificationManager::class.java).cancel(HEART_RATE_ALERT_ID)
    }

    @SuppressLint("MissingPermission")
    fun reconnectFromSavedMac() {
        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter
        val target = bluetoothAdapter.bondedDevices.find {
            it.address == macAddress
        } ?: return
        serviceScope.launch {
                if (connectionCoordinator.state.phase in listOf(ControlConnectionPhase.CONNECTING,
                        ControlConnectionPhase.INITIALIZING)) return@launch
                resumeReconnectForUser()
                Log.d(TAG, "Explicit reconnect requested")
                connectToSocket(bluetoothAdapter, target, manual = true)
                connectAudio(this@AirPodsService, target, ConnectionIntent.USER)
        }
    }
}

private fun Int.dpToPx(): Int {
    val density = Resources.getSystem().displayMetrics.density
    return (this * density).toInt()
}

fun getNextMode(currentMode: Int, configByte: Int, offmodeEnabled: Boolean): Int {
    val enabledModes = buildList {
        if ((configByte and 0x01) != 0 && offmodeEnabled) add(1)
        if ((configByte and 0x04) != 0) add(3)
        if ((configByte and 0x08) != 0) add(4)
        if ((configByte and 0x02) != 0) add(2)
    }
    Log.d(TAG, "currentMode: $currentMode, config: ${configByte.toString(2)}")

    if (enabledModes.isEmpty()) return currentMode

    val currentIndex = enabledModes.indexOf(currentMode)
    val nextIndex = if (currentIndex == -1) 0 else (currentIndex + 1) % enabledModes.size

    return enabledModes[nextIndex]
}
