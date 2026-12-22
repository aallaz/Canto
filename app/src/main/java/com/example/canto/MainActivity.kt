package com.example.canto

import android.Manifest
import android.animation.ValueAnimator
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.location.LocationManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.Xml
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import java.io.File
import org.xmlpull.v1.XmlPullParser

data class StoryFolder(
    val name: String,
    val path: String,
    val audioCount: Int,
    val coverPath: String?,
    /** Date de modification de la pochette : une nouvelle image au même chemin est rechargée. */
    val coverVersion: Long = 0L,
    val title: String?,
    val trackTitles: List<String>
)

class MainActivity : ComponentActivity() {
    private val storyFoldersState: MutableState<List<StoryFolder>> = mutableStateOf(emptyList())
    private val storiesRootsState: MutableState<List<StorageLocator.StoriesRoot>> = mutableStateOf(emptyList())
    private val musicFoldersState: MutableState<List<StoryFolder>> = mutableStateOf(emptyList())
    private val musicRootsState: MutableState<List<StorageLocator.StoriesRoot>> = mutableStateOf(emptyList())
    private val musicMessageState: MutableState<String> = mutableStateOf("")
    /** Niveau affiché : menu principal ou rubrique (le lecteur s'affiche par-dessus une rubrique). */
    private val navLevelState: MutableState<NavLevel> = mutableStateOf(NavLevel.Main)
    private val categoryState: MutableState<Category> = mutableStateOf(Category.Stories)
    private val isScanningState: MutableState<Boolean> = mutableStateOf(true)
    private val messageState: MutableState<String> = mutableStateOf("Recherche des histoires…")
    /** Histoire ou album chargé dans le lecteur (la lecture continue quand on quitte l'écran du lecteur). */
    private val selectedStoryState: MutableState<StoryFolder?> = mutableStateOf(null)
    /** Fenêtre « Reprendre / Recommencer » affichée pour [pendingResumeStory]. */
    private val resumePromptState: MutableState<ResumePromptUiState?> = mutableStateOf(null)
    private var pendingResumeStory: StoryFolder? = null
    /** Écran du lecteur affiché. */
    private val playerOpenState: MutableState<Boolean> = mutableStateOf(false)
    /** Dernière piste terminée : toucher la tuile relance l'histoire depuis le début. */
    private var storyFinished = false
    private val audioFilesState: MutableState<List<File>> = mutableStateOf(emptyList())
    private val currentAudioNameState: MutableState<String> = mutableStateOf("")
    private val currentIndexState: MutableState<Int> = mutableStateOf(0)
    private val isPlayingState: MutableState<Boolean> = mutableStateOf(false)
    private val playerInfoState: MutableState<PlayerInfo> = mutableStateOf(PlayerInfo.Track)
    /** Durée de chaque piste de l'histoire en cours (ms, -1 si inconnue), lue en arrière-plan. */
    private val trackDurationsState: MutableState<List<Long>> = mutableStateOf(emptyList())
    /** Ordre de lecture (indices des fichiers) : dans l'ordre, ou mélangé pour la musique en aléatoire. */
    private val playOrderState: MutableState<List<Int>> = mutableStateOf(emptyList())
    /** Rang de la piste en cours dans [playOrderState]. */
    private val orderPositionState: MutableState<Int> = mutableStateOf(0)
    private val musicShuffleState: MutableState<Boolean> = mutableStateOf(false)
    private val musicRepeatState: MutableState<Boolean> = mutableStateOf(false)
    /** Lecture de la dernière session déjà rechargée (une seule fois, au premier scan). */
    private var playbackRestored = false

    // Minuterie de veille : lancée à la main dans les réglages, pour une seule fois.
    private val sleepTimerMinutesState: MutableState<Int> = mutableStateOf(AppSettings.DEFAULT_SLEEP_TIMER_MINUTES)
    private val sleepWaitTrackEndState: MutableState<Boolean> = mutableStateOf(true)
    private val sleepPowerOffState: MutableState<Boolean> = mutableStateOf(false)
    private val wifiAutoOffState: MutableState<Boolean> = mutableStateOf(true)
    private val bluetoothAutoOffState: MutableState<Boolean> = mutableStateOf(true)
    /** Minutes restantes (0 = attente de la fin de la piste), null si la minuterie ne tourne pas. */
    private val sleepMinutesLeftState: MutableState<Int?> = mutableStateOf(null)
    private var sleepEndAt = 0L
    /** La minuterie est écoulée : la lecture s'arrêtera à la fin de la piste en cours. */
    private var sleepStopAfterTrack = false
    private val batteryLevelState: MutableState<Int> = mutableStateOf(-1)
    private val isChargingState: MutableState<Boolean> = mutableStateOf(false)
    private val wifiConnectedState: MutableState<Boolean> = mutableStateOf(false)
    private val bluetoothState: MutableState<BluetoothUiState> = mutableStateOf(BluetoothUiState())
    private val wifiState: MutableState<WifiUiState> = mutableStateOf(WifiUiState())
    private val normalizeVolumeState: MutableState<Boolean> = mutableStateOf(false)
    private val normalizer = VolumeNormalizer()
    /**
     * Session audio commune à toutes les pistes : la normalisation y reste branchée d'une piste à l'autre.
     * Recréée à chaque piste, elle repartait à zéro et laissait passer un pic sonore au début.
     */
    private var audioSessionId = 0
    /** Piste lancée à la main : courte montée du volume (pas sur les enchaînements automatiques). */
    private val fadeInRunnable = object : Runnable {
        var step = 0
        override fun run() {
            val player = mediaPlayer ?: return
            step++
            val ramp = (step.toFloat() / FADE_IN_STEPS).coerceIn(0f, 1f)
            val volume = ramp * ramp
            runCatching { player.setVolume(volume, volume) }
            if (step < FADE_IN_STEPS) mainHandler.postDelayed(this, FADE_STEP_MS)
        }
    }
    /**
     * Kiosque en pause (5 min) : barre d'Android et notifications accessibles, par exemple pour
     * valider une association Bluetooth dont la demande arrive en notification.
     */
    private var kioskPausedUntil = 0L
    private val kioskPausedState: MutableState<Boolean> = mutableStateOf(false)
    private val resumeKioskRunnable = Runnable { resumeKiosk() }
    /** Changement de piste en cours : seul le dernier demandé aboutit (touchers rapides). */
    private var trackSwitchToken = 0
    /** Piste suivante préparée à l'avance et enchaînée par Android, sans blanc entre les pistes. */
    private var nextPlayer: MediaPlayer? = null
    private var nextPlayerReady = false
    private val updateState: MutableState<UpdateUiState> = mutableStateOf(UpdateUiState())
    private val brightnessState: MutableState<Float> = mutableStateOf(AppSettings.DEFAULT_BRIGHTNESS)
    private val volumeState: MutableState<Int> = mutableStateOf(0)
    private val volumeLimitState: MutableState<Int> = mutableStateOf(0)
    private val screenDarkState: MutableState<Boolean> = mutableStateOf(false)
    private val screenOffDelayState: MutableState<Int> = mutableStateOf(AppSettings.DEFAULT_SCREEN_OFF_DELAY)
    private val darkModeState: MutableState<Boolean> = mutableStateOf(false)
    private val showSettingsState: MutableState<Boolean> = mutableStateOf(false)
    private val needsAllFilesAccessState: MutableState<Boolean> = mutableStateOf(false)
    private val wifiUrlState: MutableState<String?> = mutableStateOf(null)
    private val settingsInfoState: MutableState<String> = mutableStateOf("")

    private lateinit var settings: AppSettings
    private lateinit var audioManager: AudioManager
    private lateinit var transferServer: WifiTransferServer
    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var speakers: BluetoothSpeakers
    private lateinit var wifiNetworks: WifiNetworks
    private lateinit var updater: AppUpdater
    private var pendingBluetoothScan = false
    private var brightnessAnimator: ValueAnimator? = null
    private var installAfterPermission = false
    private val kioskState: MutableState<KioskUiState> = mutableStateOf(KioskUiState())
    private val pinEnabledState: MutableState<Boolean> = mutableStateOf(true)

    @Suppress("DEPRECATION")
    private val playbackWakeLock: PowerManager.WakeLock by lazy {
        (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "canto:lecture")
            .apply { setReferenceCounted(false) }
    }
    private var mediaPlayer: MediaPlayer? = null
    private var awaitingExternalSettings = false

    /** Dossiers Histoires et Musique trouvés au dernier scan (lus depuis les threads du serveur). */
    @Volatile
    private var scannedRoots: List<File> = emptyList()
    @Volatile
    private var scannedMusicRoots: List<File> = emptyList()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val rescanRunnable = Runnable { scanStoryFolders() }
    private val idleRunnable = Runnable { setScreenDark(true) }
    private val endVolumePreview = Runnable { finishVolumePreview() }

    /** Part du volume (0..1 de la limite) à rétablir après l'aperçu du volume max. */
    private var volumePreviewFraction: Float? = null
    private val updateCheckRunnable = object : Runnable {
        override fun run() {
            checkForUpdate(silent = true)
            mainHandler.postDelayed(this, UPDATE_CHECK_INTERVAL_MS)
        }
    }

    // --- Veille automatique ---

    private lateinit var deepSleepRadios: DeepSleepRadios
    private var isDeepSleeping = false
    private val deepSleepRunnable = Runnable { enterDeepSleep() }

    /** Lecture écran éteint : le processeur ne doit pas s'endormir entre deux pistes. */
    private val playbackCpuLock: PowerManager.WakeLock by lazy {
        (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "canto:lecture-cpu")
            .apply { setReferenceCounted(false) }
    }

    /**
     * Pendant un transfert : processeur et Wi-Fi gardés éveillés (sans économie d'énergie), même si
     * l'écran s'éteint, sinon la boîte cesse de répondre à la page web.
     */
    private val transferCpuLock: PowerManager.WakeLock by lazy {
        (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "canto:transfert")
            .apply { setReferenceCounted(false) }
    }
    @Suppress("DEPRECATION")
    private val transferWifiLock: WifiManager.WifiLock by lazy {
        (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "canto:transfert")
            .apply { setReferenceCounted(false) }
    }

    private fun holdTransferLocks(hold: Boolean) {
        if (hold) {
            transferCpuLock.acquire(TRANSFER_LOCK_MAX_MS)
            runCatching { transferWifiLock.acquire() }
        } else {
            if (transferCpuLock.isHeld) transferCpuLock.release()
            if (transferWifiLock.isHeld) runCatching { transferWifiLock.release() }
        }
    }

    /** Garde le processeur éveillé pendant le délai avant la veille (sinon il ne s'écoule pas écran éteint). */
    private val sleepDelayWakeLock: PowerManager.WakeLock by lazy {
        (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "canto:veille")
            .apply { setReferenceCounted(false) }
    }

    /** Le bouton marche/arrêt éteint l'écran sans arrêter la lecture ; le rallumage réveille Canto. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenTurnedOff()
                Intent.ACTION_SCREEN_ON -> onScreenTurnedOn()
            }
        }
    }

    /** Recherche Wi-Fi sans mode propriétaire : Android demande l'autorisation « Position ». */
    private val wifiPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasPermissions(wifiScanPermissions())) {
            wifiNetworks.scan()
        } else {
            settingsInfoState.value = "Sans l'autorisation « Position », Android ne permet pas de rechercher les réseaux Wi-Fi."
        }
    }

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (hasPermissions(bluetoothConnectPermissions())) speakers.start()
        if (pendingBluetoothScan && hasPermissions(bluetoothScanPermissions())) {
            speakers.scan()
        } else if (pendingBluetoothScan) {
            settingsInfoState.value = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                "Sans l'autorisation « Position », Android ne permet pas de rechercher de nouvelles enceintes. " +
                    "Les enceintes déjà appairées restent utilisables."
            } else {
                "Autorise Canto à utiliser le Bluetooth pour rechercher une enceinte."
            }
        }
        pendingBluetoothScan = false
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshAllFilesAccess()
        if (results.values.any { it } || hasStorageAccess()) {
            scanStoryFolders()
        } else {
            messageState.value = "L'accès au stockage est nécessaire pour lire les histoires. Autorise-le dans les réglages ⚙."
            isScanningState.value = false
        }
        askInstallPermissionOnFirstLaunch()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            batteryLevelState.value = if (level >= 0 && scale > 0) level * 100 / scale else -1
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isChargingState.value = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        }
    }

    /** Relance la recherche quand une carte SD est insérée ou retirée. */
    private val mediaReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val story = selectedStoryState.value
            if (story != null && !File(story.path).isDirectory) stopPlayback()
            scheduleRescan()
        }
    }

    /**
     * Tout changement de volume, quelle que soit la sortie (une enceinte Bluetooth a son propre volume,
     * qui ne passe pas toujours par les réglages du système) : la limite est réappliquée aussitôt.
     */
    private val volumeChangedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshVolume()
    }

    /** Sortie audio branchée ou retirée (casque jack, enceinte) : priorité au jack, limite réappliquée. */
    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = onAudioOutputsChanged()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = onAudioOutputsChanged()
    }
    private val refreshVolumeRunnable = Runnable { refreshVolume() }
    /** Enceinte déconnectée parce qu'un casque a été branché : reconnectée au débranchement du casque. */
    private var speakerPausedForJack: String? = null

    /** Suit le volume, y compris quand il est changé par les boutons physiques. */
    private val volumeObserver by lazy {
        object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) = refreshVolume()
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val wifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            mainHandler.post { wifiConnectedState.value = wifi }
        }

        override fun onLost(network: Network) {
            mainHandler.post { wifiConnectedState.value = false }
        }
    }

    private val navigationActions = NavigationActions(
        onOpenCategory = { openCategory(it) },
        onOpenSettings = { openSettings() },
        onSelectStory = { selectStory(it) },
        onSwipeForward = { navigateForward() },
        onSwipeBack = { navigateBack() }
    )

    private val statusActions = StatusBarActions(
        onVolumeChange = { setVolume(it) },
        onOpenPlayer = { if (selectedStoryState.value != null) playerOpenState.value = true },
        onToggleDarkMode = { toggleDarkMode() }
    )

    private val settingsActions = object : SettingsActions {
        override fun hasPin(): Boolean = settings.hasPin
        override fun isPinEnabled(): Boolean = settings.pinEnabled
        override fun onTogglePin() {
            settings.pinEnabled = !settings.pinEnabled
            pinEnabledState.value = settings.pinEnabled
        }
        override fun onRemoveDeviceOwner() = removeDeviceOwner()
        override fun onPauseKiosk() = pauseKiosk()
        override fun onResumeKiosk() = resumeKiosk()
        override fun checkPin(pin: String): Boolean = settings.checkPin(pin)
        override fun savePin(pin: String) = settings.setPin(pin)
        override fun onBrightnessChange(value: Float) = setBrightness(value)
        override fun onVolumeChange(value: Int) = setVolume(value)
        override fun onVolumeLimitChange(value: Int) = setVolumeLimit(value)
        override fun onToggleNormalize() {
            val enabled = !normalizeVolumeState.value
            settings.normalizeVolume = enabled
            normalizeVolumeState.value = enabled
            // Effet immédiat sur la piste en cours.
            normalizer.attach(audioSessionId, enabled)
        }
        override fun onScreenOffDelayChange(seconds: Int) {
            settings.screenOffDelaySeconds = seconds
            screenOffDelayState.value = seconds
            restartIdleTimer()
        }
        override fun onRescan() = scanStoryFolders()
        override fun onRequestAllFilesAccess() = requestAllFilesAccess()
        override fun onToggleWifi() = toggleWifiTransfer()
        override fun onBluetoothToggle() {
            if (bluetoothState.value.isEnabled) {
                if (!speakers.disable()) settingsInfoState.value = "Android refuse de couper le Bluetooth depuis Canto : utilise « Réglages Android »."
            } else if (!speakers.enable()) {
                openExternalSettings(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
        }
        override fun onBluetoothScan() {
            // La permission n'est demandée qu'ici, au moment où le parent lance une recherche.
            val needed = bluetoothConnectPermissions() + bluetoothScanPermissions()
            if (hasPermissions(needed)) {
                speakers.scan()
            } else {
                pendingBluetoothScan = true
                bluetoothPermissionLauncher.launch(needed)
            }
        }
        override fun onBluetoothConnect(address: String) {
            if (!hasPermissions(bluetoothConnectPermissions())) {
                bluetoothPermissionLauncher.launch(bluetoothConnectPermissions())
                return
            }
            if (!speakers.connect(address)) {
                settingsInfoState.value = "Connexion impossible depuis Canto : utilise « Réglages Android »."
            }
        }
        override fun onBluetoothDisconnect(address: String) {
            if (!speakers.disconnect(address)) {
                settingsInfoState.value = "Déconnexion impossible depuis Canto : utilise « Réglages Android »."
            }
        }
        override fun onOpenBluetoothSettings() {
            // Pause du kiosque : même de retour dans Canto, la demande d'association reste visible.
            pauseKiosk()
            openExternalSettings(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        override fun onWifiToggle() = toggleWifi()
        override fun onWifiScan() = scanWifi()
        override fun onWifiConnect(ssid: String, password: String?) {
            settingsInfoState.value = wifiNetworks.connect(ssid, password) ?: ""
        }
        override fun onCheckUpdate() = checkForUpdate(silent = false)
        override fun onInstallUpdate() = installUpdate()
        override fun onPowerOff() = powerOff()
        override fun onExitApp() = exitApp()
        override fun onClose() {
            showSettingsState.value = false
            settingsInfoState.value = ""
        }
        override fun onSleepTimerMinutesChange(minutes: Int) {
            settings.sleepTimerMinutes = minutes
            sleepTimerMinutesState.value = settings.sleepTimerMinutes
        }
        override fun onToggleSleepTimer() = toggleSleepTimer()
        override fun onToggleSleepWaitTrackEnd() {
            settings.sleepWaitTrackEnd = !sleepWaitTrackEndState.value
            sleepWaitTrackEndState.value = settings.sleepWaitTrackEnd
        }
        override fun onToggleSleepPowerOff() {
            settings.sleepPowerOff = !sleepPowerOffState.value
            sleepPowerOffState.value = settings.sleepPowerOff
        }
        override fun onToggleWifiAutoOff() {
            settings.wifiAutoOff = !wifiAutoOffState.value
            wifiAutoOffState.value = settings.wifiAutoOff
            scheduleWifiAutoOff()
        }
        override fun onToggleBluetoothAutoOff() {
            settings.bluetoothAutoOff = !bluetoothAutoOffState.value
            bluetoothAutoOffState.value = settings.bluetoothAutoOff
            resetBluetoothAutoOff()
        }
        override fun onToggleShuffle() {
            settings.musicShuffle = !musicShuffleState.value
            musicShuffleState.value = settings.musicShuffle
        }
        override fun onToggleRepeat() {
            settings.musicRepeat = !musicRepeatState.value
            musicRepeatState.value = settings.musicRepeat
            // La piste préparée d'avance dépend de la répétition (dernière piste -> première).
            if (mediaPlayer != null && !sleepStopAfterTrack) prepareNextTrack()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = AppSettings(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioSessionId = audioManager.generateAudioSessionId()
        volumeLimitState.value = settings.volumeLimit(maxVolume())
        screenOffDelayState.value = settings.screenOffDelaySeconds
        darkModeState.value = settings.darkMode
        playerInfoState.value = settings.playerInfo
        musicShuffleState.value = settings.musicShuffle
        musicRepeatState.value = settings.musicRepeat
        sleepTimerMinutesState.value = settings.sleepTimerMinutes
        sleepWaitTrackEndState.value = settings.sleepWaitTrackEnd
        sleepPowerOffState.value = settings.sleepPowerOff
        wifiAutoOffState.value = settings.wifiAutoOff
        bluetoothAutoOffState.value = settings.bluetoothAutoOff
        applyPalette()
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        speakers = BluetoothSpeakers(this) { state -> runOnUiThread { onBluetoothStateChanged(state) } }
        // Canto a pu s'arrêter pendant une veille profonde : radios rallumées au démarrage.
        deepSleepRadios = DeepSleepRadios(this).apply { restore() }
        updater = AppUpdater(this)
        updateState.value = UpdateUiState(currentVersion = updater.currentVersionName)
        AppUpdater.listener = { event -> runOnUiThread { onInstallEvent(event) } }
        transferServer = WifiTransferServer(
            uploadPage = assets.open("upload.html").bufferedReader().use { it.readText() },
            library = { category -> if (category == Category.Music) musicFoldersState.value else storyFoldersState.value },
            transferTarget = ::findTransferTarget,
            storageAccessProblem = ::storageAccessProblem,
            cacheDir = cacheDir,
            onFilesChanged = { runOnUiThread { scheduleRescan() } }
        )

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        kioskState.value = Kiosk.applyOwnerPolicies(this)
        pinEnabledState.value = settings.pinEnabled
        normalizeVolumeState.value = settings.normalizeVolume
        normalizer.attach(audioSessionId, normalizeVolumeState.value)
        brightnessState.value = settings.brightness
        applyBrightness(brightnessState.value)
        enterKioskMode()

        // Diffusions du système : RECEIVER_EXPORTED obligatoire, car avec NOT_EXPORTED,
        // ContextCompat les bloque sur Android < 13 (la batterie restait alors à « ? »).
        ContextCompat.registerReceiver(
            this,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )?.let { sticky -> batteryReceiver.onReceive(this, sticky) }
        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(this, mediaReceiver, mediaFilter, ContextCompat.RECEIVER_EXPORTED)
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, screenFilter, ContextCompat.RECEIVER_EXPORTED)
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        ContextCompat.registerReceiver(
            this,
            volumeChangedReceiver,
            IntentFilter(VOLUME_CHANGED_ACTION),
            ContextCompat.RECEIVER_EXPORTED
        )
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        refreshVolume()
        runCatching { connectivityManager.registerDefaultNetworkCallback(networkCallback) }
        if (hasPermissions(bluetoothConnectPermissions())) speakers.start()
        wifiNetworks = WifiNetworks(this) { state ->
            runOnUiThread {
                val justEnabled = state.enabled && !wifiState.value.enabled
                wifiState.value = state
                if (justEnabled) scheduleWifiAutoOff()
            }
        }
        wifiNetworks.start()
        mainHandler.postDelayed(updateCheckRunnable, FIRST_UPDATE_CHECK_DELAY_MS)
        mainHandler.postDelayed(savePlaybackRunnable, SAVE_PLAYBACK_INTERVAL_MS)

        setContent {
            CantoTheme {
                val story = selectedStoryState.value
                AppScreen(
                    nav = NavigationUiState(
                        level = navLevelState.value,
                        category = categoryState.value,
                        stories = storyFoldersState.value,
                        music = musicFoldersState.value,
                        isScanning = isScanningState.value,
                        storiesMessage = messageState.value,
                        musicMessage = musicMessageState.value,
                        currentStoryPath = story?.path
                    ),
                    navActions = navigationActions,
                    status = StatusBarState(
                        batteryLevel = batteryLevelState.value,
                        isCharging = isChargingState.value,
                        volume = volumeState.value,
                        volumeLimit = volumeLimitState.value,
                        wifiEnabled = wifiState.value.enabled,
                        wifiConnected = wifiConnectedState.value,
                        transferActive = wifiUrlState.value != null,
                        bluetoothConnected = bluetoothState.value.speakers.any { it.isConnected },
                        updateAvailable = updateState.value.availableVersion != null,
                        isDarkMode = darkModeState.value,
                        nowPlaying = if (story != null && !playerOpenState.value) isPlayingState.value else null,
                        sleepMinutesLeft = sleepMinutesLeftState.value
                    ),
                    statusActions = statusActions,
                    player = story?.takeIf { playerOpenState.value }?.let {
                        PlayerUiState(
                            story = it,
                            currentAudioName = currentAudioNameState.value,
                            currentIndex = currentIndexState.value,
                            audioCount = audioFilesState.value.size,
                            isPlaying = isPlayingState.value,
                            info = playerInfoState.value,
                            order = playOrderState.value,
                            orderPosition = orderPositionState.value,
                            position = ::currentPositionMs,
                            trackDurationsMs = trackDurationsState.value
                        )
                    },
                    settings = if (showSettingsState.value) {
                        SettingsUiState(
                            batteryLevel = batteryLevelState.value,
                            storageUsedPercent = storageUsedPercent(),
                            brightness = brightnessState.value,
                            volume = volumeState.value,
                            volumeLimit = volumeLimitState.value,
                            screenOffDelaySeconds = screenOffDelayState.value,
                            normalizeVolume = normalizeVolumeState.value,
                            maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                            storiesRoots = storiesRootsState.value,
                            musicRoots = musicRootsState.value,
                            kiosk = kioskState.value,
                            kioskPaused = kioskPausedState.value,
                            pinEnabled = pinEnabledState.value,
                            needsAllFilesAccess = needsAllFilesAccessState.value,
                            wifiUrl = wifiUrlState.value,
                            bluetooth = bluetoothState.value,
                            wifi = wifiState.value,
                            update = updateState.value,
                            info = settingsInfoState.value,
                            sleepTimerMinutes = sleepTimerMinutesState.value,
                            sleepMinutesLeft = sleepMinutesLeftState.value,
                            sleepWaitTrackEnd = sleepWaitTrackEndState.value,
                            sleepPowerOff = sleepPowerOffState.value,
                            wifiAutoOff = wifiAutoOffState.value,
                            bluetoothAutoOff = bluetoothAutoOffState.value,
                            musicShuffle = musicShuffleState.value,
                            musicRepeat = musicRepeatState.value
                        )
                    } else {
                        null
                    },
                    settingsActions = settingsActions,
                    onBack = ::goHome,
                    onTogglePlayPause = ::togglePlayPause,
                    onPrevious = ::playPrevious,
                    onNext = ::playNext,
                    onSeek = ::seekBy,
                    onCycleInfo = ::cyclePlayerInfo,
                    isScreenDark = screenDarkState.value,
                    onScreenWake = { wakeUp() },
                    resumePrompt = resumePromptState.value,
                    onResumeChoice = ::onResumeChoice
                )
            }
        }

        refreshAllFilesAccess()
        if (hasStorageAccess()) {
            scanStoryFolders()
            askInstallPermissionOnFirstLaunch()
        } else {
            // La demande d'autorisation d'installation suit, une fois celle-ci traitée.
            permissionLauncher.launch(requiredPermissions())
        }
    }

    override fun onResume() {
        super.onResume()
        // Le statut de propriétaire peut avoir été donné par ADB pendant que Canto tournait :
        // règles appliquées une seule fois, au changement (jamais à chaque reprise).
        if (!kioskState.value.isOwner && Kiosk.isOwner(this)) kioskState.value = Kiosk.applyOwnerPolicies(this)
        enterKioskMode()
        restartIdleTimer()
        if (awaitingExternalSettings) {
            awaitingExternalSettings = false
            refreshAllFilesAccess()
            scanStoryFolders()
            resumeInstallAfterPermission()
        }
    }

    override fun onPause() {
        savePlayback()
        mainHandler.removeCallbacks(idleRunnable)
        super.onPause()
    }

    /** Tout toucher relance le compte à rebours de l'écran noir automatique. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        restartIdleTimer()
        return super.dispatchTouchEvent(event)
    }

    private fun restartIdleTimer() {
        mainHandler.removeCallbacks(idleRunnable)
        mainHandler.postDelayed(idleRunnable, screenOffDelayState.value * 1000L)
        if (isDeepSleeping) wakeUp() else scheduleSleep()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterKioskMode()
    }

    @Deprecated("Back is intentionally disabled for kiosk mode.")
    override fun onBackPressed() {
        // Verrouillé volontairement. Sortie possible via ⚙ > code parent > Quitter.
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(rescanRunnable)
        if (playbackWakeLock.isHeld) playbackWakeLock.release()
        if (playbackCpuLock.isHeld) playbackCpuLock.release()
        mainHandler.removeCallbacks(idleRunnable)
        mainHandler.removeCallbacks(wifiAutoOffRunnable)
        mainHandler.removeCallbacks(bluetoothAutoOffRunnable)
        mainHandler.removeCallbacks(transferAutoOffRunnable)
        mainHandler.removeCallbacks(endVolumePreview)
        mainHandler.removeCallbacks(updateCheckRunnable)
        mainHandler.removeCallbacks(savePlaybackRunnable)
        mainHandler.removeCallbacks(sleepTickRunnable)
        mainHandler.removeCallbacks(sleepFadeRunnable)
        AppUpdater.listener = null
        contentResolver.unregisterContentObserver(volumeObserver)
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        speakers.stop()
        wifiNetworks.stop()
        runCatching { unregisterReceiver(batteryReceiver) }
        runCatching { unregisterReceiver(mediaReceiver) }
        runCatching { unregisterReceiver(screenReceiver) }
        runCatching { unregisterReceiver(volumeChangedReceiver) }
        runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
        mainHandler.removeCallbacks(refreshVolumeRunnable)
        mainHandler.removeCallbacks(deepSleepRunnable)
        if (sleepDelayWakeLock.isHeld) sleepDelayWakeLock.release()
        transferServer.stop()
        holdTransferLocks(false)
        mainHandler.removeCallbacks(fadeInRunnable)
        mainHandler.removeCallbacks(resumeKioskRunnable)
        releaseNextPlayer()
        normalizer.release()
        mediaPlayer?.release()
        mediaPlayer = null
        super.onDestroy()
    }

    // --- Stockage ---

    private fun requiredPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_IMAGES)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else ->
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private fun hasAllFilesAccess(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
    }

    private fun hasStorageAccess(): Boolean {
        return hasAllFilesAccess() || requiredPermissions().all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun refreshAllFilesAccess() {
        needsAllFilesAccessState.value = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccess()
    }

    /** Android 11+ : l'accès complet est nécessaire pour la carte SD, les .nfo et l'écriture des transferts. */
    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        if (!openExternalSettings(appIntent)) {
            openExternalSettings(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private fun scheduleRescan() {
        mainHandler.removeCallbacks(rescanRunnable)
        mainHandler.postDelayed(rescanRunnable, RESCAN_DELAY_MS)
    }

    private fun scanStoryFolders() {
        isScanningState.value = true
        if (storyFoldersState.value.isEmpty()) messageState.value = "Recherche des histoires…"

        Thread {
            val start = System.currentTimeMillis()
            val roots = StorageLocator.existingRoots(this, Category.Stories.dirName)
            val folders = roots.flatMap { scanRoot(it.dir) }
            val musicRoots = StorageLocator.existingRoots(this, Category.Music.dirName)
            val albums = musicRoots.flatMap { scanRoot(it.dir) }
            Log.i("Canto", "Recherche : ${folders.size} histoires, ${albums.size} albums en ${System.currentTimeMillis() - start} ms")
            runOnUiThread {
                applyScanResult(roots, folders)
                applyMusicScanResult(musicRoots, albums)
                restorePlaybackOnce()
            }
        }.start()
    }

    private fun applyMusicScanResult(roots: List<StorageLocator.StoriesRoot>, albums: List<StoryFolder>) {
        musicRootsState.value = roots
        musicFoldersState.value = albums
        scannedMusicRoots = roots.map { it.dir }
        musicMessageState.value = when {
            roots.isEmpty() ->
                "Aucun dossier Musique trouvé. Crée un dossier Musique à côté du dossier Histoires, avec un dossier par album."
            albums.isEmpty() -> "Aucun album trouvé dans ${roots.joinToString { it.dir.absolutePath }}."
            else -> ""
        }
    }

    private fun applyScanResult(roots: List<StorageLocator.StoriesRoot>, folders: List<StoryFolder>) {
        storiesRootsState.value = roots
        storyFoldersState.value = folders
        scannedRoots = roots.map { it.dir }
        // Histoire supprimée (interface web, carte retirée) pendant qu'elle est ouverte.
        selectedStoryState.value?.let { story -> if (!File(story.path).isDirectory) stopPlayback() }
        messageState.value = when {
            roots.isEmpty() ->
                "Aucun dossier Histoires trouvé sur la carte SD ni dans le stockage interne. " +
                    "Crée un dossier Histoires ou envoie des histoires par Wi-Fi depuis les réglages."
            folders.isEmpty() ->
                "Aucune histoire trouvée dans ${roots.joinToString { it.dir.absolutePath }}."
            else -> ""
        }
        isScanningState.value = false
    }

    private fun scanRoot(root: File): List<StoryFolder> {
        return root.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name.lowercase() }
            ?.mapNotNull { folder ->
                val metadata = readNfoMetadata(folder)
                val coverPath = findCoverPath(folder, metadata.posterPath)
                val audioFiles = listAudioFiles(folder)

                if (audioFiles.isEmpty()) {
                    null
                } else {
                    StoryFolder(
                        name = folder.name,
                        path = folder.absolutePath,
                        audioCount = audioFiles.size,
                        coverPath = coverPath,
                        coverVersion = coverPath?.let { File(it).lastModified() } ?: 0L,
                        title = metadata.title,
                        trackTitles = metadata.trackTitles
                    )
                }
            }
            .orEmpty()
    }

    /**
     * Premier dossier de la rubrique réellement accessible en écriture (test d'écriture, car
     * File.canWrite() se trompe souvent sur carte SD), sinon celui du stockage interne.
     * Sans dossier Musique, il est créé à côté du dossier Histoires.
     */
    private fun findTransferTarget(category: Category): TransferTarget {
        val found = if (category == Category.Music) {
            scannedMusicRoots + scannedRoots.mapNotNull { it.parentFile?.let { parent -> File(parent, Category.Music.dirName) } }
        } else {
            scannedRoots
        }
        val candidates = (found + StorageLocator.localRoot(category.dirName)).distinctBy { it.absolutePath }
        candidates.firstOrNull(::canWriteTo)?.let { return TransferTarget(it, null) }

        val hint = storageAccessProblem()
            ?: "Aucun dossier accessible en écriture (${candidates.joinToString { it.absolutePath }})."
        return TransferTarget(null, hint)
    }

    private fun storageAccessProblem(): String? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccess() ->
            "Canto n'a pas l'accès aux fichiers. Sur la boîte : réglages → Autoriser l'accès " +
                "(ou adb shell appops set --uid com.example.canto MANAGE_EXTERNAL_STORAGE allow)."
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED ->
            "Canto n'a pas le droit d'écrire : adb shell pm grant com.example.canto android.permission.WRITE_EXTERNAL_STORAGE"
        else -> null
    }

    /** Place occupée (en %) sur le stockage des histoires : carte SD si elle est utilisée, sinon interne ; -1 si inconnue. */
    private fun storageUsedPercent(): Int = runCatching {
        val dir = storiesRootsState.value.firstOrNull()?.dir ?: Environment.getExternalStorageDirectory()
        val stat = StatFs(dir.absolutePath)
        val total = stat.totalBytes
        if (total <= 0) -1 else Math.round((total - stat.availableBytes) * 100.0 / total).toInt()
    }.getOrDefault(-1)

    private fun canWriteTo(dir: File): Boolean = runCatching {
        if (!dir.isDirectory) dir.mkdirs()
        val probe = File(dir, ".canto-test")
        probe.writeText("ok")
        probe.delete()
    }.getOrDefault(false)

    // --- Lecture ---

    // --- Navigation : menu principal > rubrique > écran noir ---

    private fun openCategory(category: Category) {
        categoryState.value = category
        navLevelState.value = NavLevel.Category
    }

    /** Glissement vers la gauche : niveau suivant (rubrique, puis lecteur si une histoire est chargée). */
    private fun navigateForward() {
        when {
            playerOpenState.value -> Unit
            navLevelState.value == NavLevel.Main -> navLevelState.value = NavLevel.Category
            selectedStoryState.value != null -> playerOpenState.value = true
        }
    }

    /** Glissement de gauche à droite : niveau précédent ; depuis le menu principal, les réglages. */
    private fun navigateBack() {
        when {
            playerOpenState.value -> closePlayer()
            navLevelState.value == NavLevel.Category -> navLevelState.value = NavLevel.Main
            else -> openSettings()
        }
    }

    /**
     * Tuile touchée : l'histoire déjà chargée reprend où elle en était. Une autre histoire commencée
     * fait apparaître « Reprendre / Recommencer » ; sinon (ou pour la musique) elle démarre au début.
     */
    private fun selectStory(story: StoryFolder) {
        if (selectedStoryState.value?.path == story.path && audioFilesState.value.isNotEmpty() && !storyFinished) {
            playerOpenState.value = true
            return
        }
        val progress = if (isMusic(story)) null else settings.storyProgress(story.path)
        if (progress != null && (progress.trackIndex > 0 || progress.positionMs >= RESUME_MIN_POSITION_MS)) {
            pendingResumeStory = story
            resumePromptState.value = ResumePromptUiState(
                title = story.title ?: story.name,
                detail = "Piste ${progress.trackIndex + 1} · ${formatClock(progress.positionMs)}"
            )
            return
        }
        startStory(story, null)
    }

    /** Choix dans la fenêtre « Reprendre / Recommencer » ; null = fenêtre fermée sans choisir. */
    private fun onResumeChoice(resume: Boolean?) {
        val story = pendingResumeStory
        pendingResumeStory = null
        resumePromptState.value = null
        if (story == null || resume == null) return
        if (resume) {
            startStory(story, settings.storyProgress(story.path))
        } else {
            settings.clearStoryProgress(story.path)
            startStory(story, null)
        }
    }

    /** Charge l'histoire et lance la lecture, au début ou à la place mémorisée [progress]. */
    private fun startStory(story: StoryFolder, progress: AppSettings.StoryProgress?) {
        // L'histoire quittée garde sa place.
        savePlayback()
        playerOpenState.value = true
        selectedStoryState.value = story
        val audioFiles = listAudioFiles(File(story.path))

        audioFilesState.value = audioFiles
        val order = audioFiles.indices.toList().let { if (isMusic(story) && musicShuffleState.value) it.shuffled() else it }
        playOrderState.value = order
        val startIndex = progress?.trackIndex?.takeIf { it in audioFiles.indices }
        orderPositionState.value = startIndex?.let { order.indexOf(it).coerceAtLeast(0) } ?: 0
        currentIndexState.value = order.getOrNull(orderPositionState.value) ?: 0
        loadTrackDurations(story, audioFiles)
        when {
            audioFiles.isEmpty() -> {
                currentAudioNameState.value = "Aucun fichier audio"
                setPlaying(false)
            }
            startIndex != null -> {
                loadTrackPaused(audioFiles[currentIndexState.value], progress?.positionMs ?: 0L)
                togglePlayPause()
            }
            else -> playTrack(audioFiles[currentIndexState.value])
        }
    }

    /** 754 000 ms -> "12:34", ou "1:02:03" au-delà d'une heure. */
    private fun formatClock(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** Durées lues dans les fichiers en arrière-plan (sans les décoder), pour le temps total de l'album. */
    private fun loadTrackDurations(story: StoryFolder, files: List<File>) {
        trackDurationsState.value = emptyList()
        Thread {
            val durations = files.map { file ->
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: -1L
                } catch (e: Exception) {
                    -1L
                } finally {
                    runCatching { retriever.release() }
                }
            }
            mainHandler.post {
                if (selectedStoryState.value?.path == story.path) {
                    trackDurationsState.value = durations
                    mediaPlayer?.let { fillTrackDuration(currentIndexState.value, it) }
                }
            }
        }.start()
    }

    /** Si la durée d'une piste n'a pas pu être lue à l'avance, celle du lecteur la remplace. */
    private fun fillTrackDuration(index: Int, player: MediaPlayer) {
        val durations = trackDurationsState.value
        if (durations.getOrNull(index) != -1L) return
        val duration = runCatching { player.duration }.getOrDefault(-1)
        if (duration > 0) trackDurationsState.value = durations.toMutableList().also { it[index] = duration.toLong() }
    }

    private fun currentPositionMs(): Long =
        runCatching { mediaPlayer?.currentPosition?.toLong() }.getOrNull() ?: 0L

    /** Appui sur le compteur du lecteur : piste, puis temps de la piste, puis temps total. */
    private fun cyclePlayerInfo() {
        val values = PlayerInfo.values()
        val next = values[(playerInfoState.value.ordinal + 1) % values.size]
        playerInfoState.value = next
        settings.playerInfo = next
    }

    /** Retour aux tuiles : la lecture continue (le bouton de la barre du haut ramène au lecteur). */
    private fun closePlayer() {
        playerOpenState.value = false
    }

    /** Bouton maison du lecteur : retour au menu principal (Histoires, Musique), la lecture continue. */
    private fun goHome() {
        closePlayer()
        navLevelState.value = NavLevel.Main
    }

    /** Appui long sur suivant / précédent : avance ou recule dans la piste en cours. */
    private fun seekBy(deltaMs: Int) {
        val player = mediaPlayer ?: return
        val duration = runCatching { player.duration }.getOrDefault(-1)
        val end = if (duration > 0) maxOf(0, duration - 1000) else Int.MAX_VALUE
        val target = (runCatching { player.currentPosition }.getOrDefault(0) + deltaMs).coerceIn(0, end)
        runCatching { player.seekTo(target) }
    }

    /** Arrêt complet (histoire supprimée, carte SD retirée). */
    private fun stopPlayback() {
        trackSwitchToken++
        releaseNextPlayer()
        playerOpenState.value = false
        selectedStoryState.value = null
        audioFilesState.value = emptyList()
        trackDurationsState.value = emptyList()
        playOrderState.value = emptyList()
        orderPositionState.value = 0
        currentAudioNameState.value = ""
        currentIndexState.value = 0
        setPlaying(false)
        mediaPlayer?.release()
        mediaPlayer = null
        settings.clearSavedPlayback()
    }

    private fun togglePlayPause() {
        val files = audioFilesState.value
        if (files.isEmpty()) return
        val player = mediaPlayer
        if (player == null) {
            playTrack(files[currentIndexState.value])
            return
        }
        if (player.isPlaying) {
            trackSwitchToken++
            player.pause()
            setPlaying(false)
            savePlayback()
            // Minuterie qui attendait la fin de la piste : la pause la termine.
            if (sleepStopAfterTrack) finishSleepTimer()
        } else {
            mainHandler.removeCallbacks(sleepFadeRunnable)
            runCatching { player.setVolume(1f, 1f) }
            player.start()
            setPlaying(true)
        }
    }

    /**
     * Pendant la lecture, l'écran ne doit jamais se verrouiller (même si le délai Android est atteint) :
     * verrou de réveil en plus de FLAG_KEEP_SCREEN_ON, relâché dès que la lecture s'arrête.
     */
    private fun setPlaying(playing: Boolean) {
        isPlayingState.value = playing
        if (playing && !playbackWakeLock.isHeld) {
            playbackWakeLock.acquire(PLAYBACK_WAKE_LOCK_MAX_MS)
        } else if (!playing && playbackWakeLock.isHeld) {
            playbackWakeLock.release()
        }
        if (playing) {
            playbackCpuLock.acquire(PLAYBACK_WAKE_LOCK_MAX_MS)
            mainHandler.removeCallbacks(deepSleepRunnable)
        } else {
            if (playbackCpuLock.isHeld) playbackCpuLock.release()
            scheduleSleep()
        }
    }

    private fun pausePlayback() {
        trackSwitchToken++
        if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        setPlaying(false)
    }

    private fun playPrevious() {
        val order = playOrderState.value
        if (order.isEmpty() || audioFilesState.value.isEmpty()) return
        val position = orderPositionState.value
        goToPosition(if (position > 0) position - 1 else order.lastIndex)
    }

    private fun playNext() {
        val files = audioFilesState.value
        if (files.isEmpty() || playOrderState.value.isEmpty()) return
        val next = nextPosition()
        if (next == null) {
            // Fin de l'histoire : arrêt sur la dernière piste, revenue au début.
            mediaPlayer?.pause()
            mediaPlayer?.seekTo(0)
            storyFinished = true
            setPlaying(false)
            settings.clearSavedPlayback()
            selectedStoryState.value?.let { settings.clearStoryProgress(it.path) }
            val index = currentIndexState.value
            files.getOrNull(index)?.let { currentAudioNameState.value = trackName(it, index) }
            return
        }
        goToPosition(next)
    }

    private fun goToPosition(position: Int) {
        val index = playOrderState.value.getOrNull(position) ?: return
        val file = audioFilesState.value.getOrNull(index) ?: return
        orderPositionState.value = position
        currentIndexState.value = index
        playTrack(file)
    }

    /** Rang suivant dans l'ordre de lecture ; null à la fin (sauf musique en répétition : retour au début). */
    private fun nextPosition(): Int? {
        val order = playOrderState.value
        val position = orderPositionState.value
        return when {
            position < order.lastIndex -> position + 1
            order.isNotEmpty() && musicRepeatState.value && selectedStoryState.value?.let(::isMusic) == true -> 0
            else -> null
        }
    }

    /** Album de la rubrique Musique (l'aléatoire et la répétition ne s'appliquent qu'à elle). */
    private fun isMusic(story: StoryFolder): Boolean =
        musicFoldersState.value.any { it.path == story.path } ||
            scannedMusicRoots.any { root -> story.path.startsWith(root.absolutePath + File.separator) }

    /**
     * Piste suivante, précédente ou autre histoire : si une piste joue, elle s'éteint en fondu (80 ms)
     * au lieu d'être coupée net, ce qui faisait un claquement.
     */
    private fun playTrack(file: File) {
        val current = mediaPlayer
        val token = ++trackSwitchToken
        mainHandler.removeCallbacks(fadeInRunnable)
        if (current == null || !runCatching { current.isPlaying }.getOrDefault(false)) {
            startTrack(file)
            return
        }
        for (step in 1..FADE_OUT_STEPS) {
            mainHandler.postDelayed({
                if (token == trackSwitchToken && mediaPlayer === current) {
                    val volume = 1f - step.toFloat() / FADE_OUT_STEPS
                    runCatching { current.setVolume(volume, volume) }
                }
            }, step * FADE_STEP_MS)
        }
        mainHandler.postDelayed({ if (token == trackSwitchToken) startTrack(file) }, (FADE_OUT_STEPS + 1) * FADE_STEP_MS)
    }

    private fun startTrack(file: File) {
        storyFinished = false
        releaseNextPlayer()
        mediaPlayer?.release()
        mediaPlayer = null

        val player = runCatching {
            createPlayer(file).apply {
                prepare()
                setVolume(0f, 0f)
                start()
            }
        }.getOrNull()

        mediaPlayer = player
        if (player != null) {
            fadeInRunnable.step = 0
            mainHandler.post(fadeInRunnable)
            fillTrackDuration(currentIndexState.value, player)
            prepareNextTrack()
        }
        val name = trackName(file, currentIndexState.value)
        currentAudioNameState.value = if (player != null) name else "Lecture impossible : $name"
        setPlaying(player != null)
    }

    private fun createPlayer(file: File): MediaPlayer = MediaPlayer().apply {
        // Même session audio pour toutes les pistes : la normalisation reste branchée.
        if (this@MainActivity.audioSessionId > 0) setAudioSessionId(this@MainActivity.audioSessionId)
        setDataSource(file.absolutePath)
        setOnCompletionListener { finished -> onTrackCompleted(finished) }
    }

    private fun trackName(file: File, index: Int): String =
        selectedStoryState.value?.trackName(file, index) ?: cleanDisplayName(file.nameWithoutExtension)

    /**
     * Prépare la piste suivante pendant que la piste en cours joue, et la confie à Android
     * (setNextMediaPlayer) : elle démarre à l'instant exact où la précédente se termine.
     */
    private fun prepareNextTrack() {
        releaseNextPlayer()
        val current = mediaPlayer ?: return
        if (sleepStopAfterTrack) return
        val files = audioFilesState.value
        val index = nextPosition()?.let { playOrderState.value.getOrNull(it) } ?: return
        val file = files.getOrNull(index) ?: return
        val next = runCatching { createPlayer(file) }.getOrNull() ?: return
        nextPlayer = next
        next.setOnPreparedListener { prepared ->
            if (nextPlayer !== prepared || mediaPlayer !== current) return@setOnPreparedListener
            nextPlayerReady = runCatching { current.setNextMediaPlayer(prepared) }.isSuccess
        }
        if (runCatching { next.prepareAsync() }.isFailure) releaseNextPlayer()
    }

    private fun releaseNextPlayer() {
        val next = nextPlayer ?: return
        nextPlayer = null
        nextPlayerReady = false
        runCatching { mediaPlayer?.setNextMediaPlayer(null) }
        runCatching { next.release() }
    }

    /** Fin d'une piste : la suivante a déjà démarré (enchaînement sans blanc), sinon on la lance. */
    private fun onTrackCompleted(finished: MediaPlayer) {
        if (finished !== mediaPlayer) return
        if (sleepStopAfterTrack) {
            // Minuterie écoulée : on s'arrête ici, la piste suivante est chargée en pause pour la reprise.
            releaseNextPlayer()
            val next = nextPosition()
            if (next != null) {
                orderPositionState.value = next
                currentIndexState.value = playOrderState.value[next]
                audioFilesState.value.getOrNull(currentIndexState.value)?.let { loadTrackPaused(it, 0L) }
            } else {
                playNext() // fin de l'histoire
            }
            finishSleepTimer()
            return
        }
        val next = nextPlayer
        if (next == null || !nextPlayerReady) {
            releaseNextPlayer()
            playNext()
            return
        }
        nextPlayer = null
        nextPlayerReady = false
        if (!runCatching { next.isPlaying }.getOrDefault(false)) runCatching { next.start() }
        mediaPlayer = next
        runCatching { finished.release() }
        storyFinished = false
        val position = nextPosition() ?: 0
        val index = playOrderState.value.getOrNull(position) ?: 0
        orderPositionState.value = position
        currentIndexState.value = index
        audioFilesState.value.getOrNull(index)?.let { currentAudioNameState.value = trackName(it, index) }
        fillTrackDuration(index, next)
        prepareNextTrack()
    }

    /** Piste chargée sans démarrer (reprise après redémarrage, arrêt par la minuterie). */
    private fun loadTrackPaused(file: File, positionMs: Long) {
        trackSwitchToken++
        storyFinished = false
        releaseNextPlayer()
        mediaPlayer?.release()
        mediaPlayer = null
        val player = runCatching {
            createPlayer(file).apply {
                prepare()
                if (positionMs > 0) seekTo(positionMs.toInt())
            }
        }.getOrNull()
        mediaPlayer = player
        if (player != null) {
            fillTrackDuration(currentIndexState.value, player)
            prepareNextTrack()
        }
        val name = trackName(file, currentIndexState.value)
        currentAudioNameState.value = if (player != null) name else "Lecture impossible : $name"
        setPlaying(false)
    }

    // --- Reprise après redémarrage ---

    /** Mémorise l'histoire, la piste et la seconde en cours (relu au prochain lancement). */
    private fun savePlayback() {
        val story = selectedStoryState.value ?: return
        if (storyFinished || audioFilesState.value.isEmpty()) return
        val positionMs = currentPositionMs()
        settings.savePlayback(
            AppSettings.SavedPlayback(story.path, playOrderState.value, orderPositionState.value, positionMs)
        )
        // Chaque histoire (pas la musique) garde sa place, pour « Reprendre » plus tard.
        if (!isMusic(story)) {
            settings.saveStoryProgress(story.path, AppSettings.StoryProgress(currentIndexState.value, positionMs))
        }
    }

    /** Sauvegarde toutes les 10 s pendant la lecture (une coupure de batterie ne perd presque rien). */
    private val savePlaybackRunnable = object : Runnable {
        override fun run() {
            if (isPlayingState.value) savePlayback()
            mainHandler.postDelayed(this, SAVE_PLAYBACK_INTERVAL_MS)
        }
    }

    /** Premier scan terminé : l'histoire de la dernière fois est rechargée en pause, à la même seconde. */
    private fun restorePlaybackOnce() {
        if (playbackRestored) return
        val saved = settings.savedPlayback()
        if (saved == null || selectedStoryState.value != null) {
            playbackRestored = true
            return
        }
        // Histoire introuvable (carte SD pas encore prête) : nouvel essai au prochain scan.
        val story = (storyFoldersState.value + musicFoldersState.value).firstOrNull { it.path == saved.path } ?: return
        val files = listAudioFiles(File(story.path))
        if (files.isEmpty()) return
        playbackRestored = true
        val order = saved.order.takeIf { it.size == files.size && it.sorted() == files.indices.toList() } ?: files.indices.toList()
        val position = saved.orderPosition.coerceIn(0, order.lastIndex)
        selectedStoryState.value = story
        audioFilesState.value = files
        playOrderState.value = order
        orderPositionState.value = position
        currentIndexState.value = order[position]
        loadTrackDurations(story, files)
        loadTrackPaused(files[order[position]], saved.positionMs)
    }

    // --- Minuterie de veille ---

    private fun toggleSleepTimer() {
        if (sleepMinutesLeftState.value != null) cancelSleepTimer() else startSleepTimer()
    }

    private fun startSleepTimer() {
        cancelSleepTimer()
        sleepEndAt = SystemClock.elapsedRealtime() + sleepTimerMinutesState.value * 60_000L
        sleepTickRunnable.run()
    }

    private fun cancelSleepTimer() {
        mainHandler.removeCallbacks(sleepTickRunnable)
        mainHandler.removeCallbacks(sleepFadeRunnable)
        sleepStopAfterTrack = false
        sleepMinutesLeftState.value = null
        mediaPlayer?.let { runCatching { it.setVolume(1f, 1f) } }
        if (nextPlayer == null && mediaPlayer != null) prepareNextTrack()
    }

    /** Compte à rebours (relu toutes les 5 s, sur l'horloge qui avance aussi écran éteint). */
    private val sleepTickRunnable = object : Runnable {
        override fun run() {
            val left = sleepEndAt - SystemClock.elapsedRealtime()
            if (left <= 0) {
                onSleepTimerExpired()
                return
            }
            sleepMinutesLeftState.value = ((left + 59_999) / 60_000).toInt()
            mainHandler.postDelayed(this, minOf(SLEEP_TICK_MS, left))
        }
    }

    private fun onSleepTimerExpired() {
        if (isPlayingState.value && sleepWaitTrackEndState.value) {
            // La piste en cours va jusqu'au bout, puis la lecture s'arrête (voir onTrackCompleted).
            sleepStopAfterTrack = true
            sleepMinutesLeftState.value = 0
            releaseNextPlayer()
            return
        }
        if (isPlayingState.value) {
            sleepFadeRunnable.step = 0
            sleepFadeRunnable.run()
        } else {
            finishSleepTimer()
        }
    }

    /** Arrêt en douceur : le son baisse pendant [SLEEP_FADE_STEPS] × [SLEEP_FADE_STEP_MS], puis pause. */
    private val sleepFadeRunnable = object : Runnable {
        var step = 0
        override fun run() {
            val player = mediaPlayer
            if (player == null || !isPlayingState.value) {
                finishSleepTimer()
                return
            }
            step++
            val volume = (1f - step.toFloat() / SLEEP_FADE_STEPS).coerceIn(0f, 1f)
            runCatching { player.setVolume(volume * volume, volume * volume) }
            if (step < SLEEP_FADE_STEPS) {
                mainHandler.postDelayed(this, SLEEP_FADE_STEP_MS)
            } else {
                pausePlayback()
                savePlayback()
                runCatching { player.setVolume(1f, 1f) }
                finishSleepTimer()
            }
        }
    }

    /** Fin de la minuterie : écran noir, ou extinction du téléphone si l'option est choisie. */
    private fun finishSleepTimer() {
        mainHandler.removeCallbacks(sleepTickRunnable)
        sleepStopAfterTrack = false
        sleepMinutesLeftState.value = null
        savePlayback()
        showSettingsState.value = false
        setScreenDark(true)
        if (sleepPowerOffState.value) {
            // Extinction réelle avec root ; sinon veille profonde (écran éteint, Wi-Fi et Bluetooth coupés).
            Thread {
                if (!PowerController.shutdownWithRoot()) runOnUiThread { enterDeepSleep() }
            }.start()
        }
    }

    // --- Réglages ---

    private fun openSettings() {
        if (!kioskState.value.isOwner && Kiosk.isOwner(this)) kioskState.value = Kiosk.applyOwnerPolicies(this)
        refreshVolume()
        if (hasPermissions(bluetoothConnectPermissions())) speakers.start()
        refreshAllFilesAccess()
        wifiUrlState.value = if (transferServer.isRunning) transferServer.url() ?: "Pas de Wi-Fi" else null
        settingsInfoState.value = ""
        showSettingsState.value = true
        if (!updateState.value.isBusy) checkForUpdate(silent = true)
    }

    private fun maxVolume(): Int = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    private fun refreshVolume() {
        volumeState.value = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        enforceVolumeLimit()
    }

    /** Le volume ne dépasse jamais la limite fixée dans les réglages, même avec les boutons physiques. */
    private fun enforceVolumeLimit() {
        if (volumeState.value > volumeLimitState.value) setVolume(volumeLimitState.value)
    }

    private fun setVolume(value: Int) {
        val bounded = value.coerceIn(0, volumeLimitState.value)
        if (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) != bounded) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, bounded, 0)
        }
        volumeState.value = bounded
    }

    /**
     * Réglage du volume max : pendant le réglage, le son passe à ce maximum pour l'entendre ;
     * 2 s après le dernier mouvement, il revient à la même proportion qu'avant dans la barre du haut.
     */
    private fun setVolumeLimit(value: Int) {
        val bounded = value.coerceIn(1, maxVolume())
        if (volumePreviewFraction == null) {
            volumePreviewFraction = volumeState.value.toFloat() / volumeLimitState.value.coerceAtLeast(1)
        }
        settings.volumeLimitValue = bounded
        volumeLimitState.value = bounded
        setVolume(bounded)
        mainHandler.removeCallbacks(endVolumePreview)
        mainHandler.postDelayed(endVolumePreview, VOLUME_PREVIEW_MS)
    }

    private fun finishVolumePreview() {
        val fraction = volumePreviewFraction ?: return
        volumePreviewFraction = null
        setVolume(Math.round(fraction * volumeLimitState.value))
    }

    private fun wiredHeadsetPlugged(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

    /**
     * Casque jack prioritaire : Android enverrait le son à l'enceinte Bluetooth, et le volume réglé
     * serait celui de l'enceinte. L'enceinte est donc déconnectée tant que le casque est branché,
     * puis reconnectée. Dans tous les cas, Android applique le volume mémorisé de la nouvelle sortie
     * un instant après : la limite est revérifiée juste après.
     */
    private fun onAudioOutputsChanged() {
        val jack = wiredHeadsetPlugged()
        val connectedSpeaker = bluetoothState.value.speakers.firstOrNull { it.isConnected }
        if (jack && connectedSpeaker != null) {
            if (speakers.disconnect(connectedSpeaker.address)) speakerPausedForJack = connectedSpeaker.address
        } else if (!jack) {
            speakerPausedForJack?.let { address ->
                speakerPausedForJack = null
                speakers.connect(address)
            }
        }
        refreshVolume()
        mainHandler.removeCallbacks(refreshVolumeRunnable)
        mainHandler.postDelayed(refreshVolumeRunnable, OUTPUT_CHANGE_VOLUME_CHECK_MS)
        mainHandler.postDelayed(refreshVolumeRunnable, OUTPUT_CHANGE_VOLUME_CHECK_MS * 4)
    }

    private fun applyPalette() {
        CantoColors.palette = if (darkModeState.value) Palettes.Sombre else Palettes.Couleurs
    }

    private fun toggleDarkMode() {
        darkModeState.value = !darkModeState.value
        settings.darkMode = darkModeState.value
        applyPalette()
    }

    private fun setBrightness(value: Float) {
        val boundedValue = value.coerceIn(AppSettings.MIN_BRIGHTNESS, AppSettings.MAX_BRIGHTNESS)
        brightnessState.value = boundedValue
        settings.brightness = boundedValue
        applyBrightness(boundedValue)
    }

    /**
     * Écran noir : rétroéclairage au minimum sous un voile noir. L'écran n'est pas réellement
     * éteint, car il faudrait le bouton power (caché dans la boîte) pour le rallumer.
     */
    private fun setScreenDark(dark: Boolean) {
        if (screenDarkState.value == dark) return
        screenDarkState.value = dark
        // Le rétroéclairage suit le voile noir en fondu (même durée que dans CantoUi).
        val current = window.attributes.screenBrightness.takeIf { it >= 0f } ?: brightnessState.value
        val target = if (dark) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF else brightnessState.value
        brightnessAnimator?.cancel()
        brightnessAnimator = ValueAnimator.ofFloat(current, target).apply {
            duration = (if (dark) SCREEN_FADE_OUT_MS else SCREEN_FADE_IN_MS).toLong()
            addUpdateListener { animator ->
                window.attributes = window.attributes.apply { screenBrightness = animator.animatedValue as Float }
            }
            start()
        }
    }

    private fun applyBrightness(value: Float) {
        window.attributes = window.attributes.apply {
            screenBrightness = value.coerceIn(AppSettings.MIN_BRIGHTNESS, AppSettings.MAX_BRIGHTNESS)
        }
    }

    private fun toggleWifiTransfer() {
        if (transferServer.isRunning) {
            mainHandler.removeCallbacks(transferAutoOffRunnable)
            transferServer.stop()
            holdTransferLocks(false)
            wifiUrlState.value = null
            scheduleSleep()
            scheduleWifiAutoOff()
            return
        }
        if (!transferServer.start()) {
            settingsInfoState.value = "Impossible de démarrer le transfert (port ${WifiTransferServer.PORT} occupé ?)"
            return
        }
        holdTransferLocks(true)
        mainHandler.removeCallbacks(transferAutoOffRunnable)
        mainHandler.postDelayed(transferAutoOffRunnable, TRANSFER_AUTO_OFF_CHECK_MS)
        val url = transferServer.url()
        wifiUrlState.value = url ?: "Pas de Wi-Fi"
        settingsInfoState.value = if (url == null) "Connecte d'abord le téléphone à un réseau Wi-Fi." else ""
    }

    /**
     * Transfert oublié : arrêté après [TRANSFER_AUTO_OFF_MINUTES] min sans aucune requête, sinon la boîte
     * ne se met jamais en veille (écran, Wi-Fi et processeur restent allumés).
     */
    private val transferAutoOffRunnable = object : Runnable {
        override fun run() {
            if (!transferServer.isRunning) return
            if (transferServer.idleMs() >= TRANSFER_AUTO_OFF_MINUTES * 60_000L) {
                toggleWifiTransfer()
            } else {
                mainHandler.postDelayed(this, TRANSFER_AUTO_OFF_CHECK_MS)
            }
        }
    }

    // --- Veille automatique ---

    /**
     * Compte à rebours de la veille, sans lecture ni toucher : l'écran noir arrive au délai choisi dans
     * les réglages, puis la veille (écran vraiment éteint) [DEEP_SLEEP_DELAY_MS] plus tard. Écran déjà
     * éteint (bouton marche/arrêt) : veille après [DEEP_SLEEP_DELAY_MS] seulement. Relancé à chaque
     * toucher et à chaque arrêt de la lecture, annulé quand la lecture démarre.
     */
    private fun scheduleSleep() {
        mainHandler.removeCallbacks(deepSleepRunnable)
        if (isDeepSleeping || isPlayingState.value) return
        val screenOn = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        val delay = if (screenOn) screenOffDelayState.value * 1000L + DEEP_SLEEP_DELAY_MS else DEEP_SLEEP_DELAY_MS
        mainHandler.postDelayed(deepSleepRunnable, delay)
        // Lecture terminée écran éteint : le processeur doit rester éveillé jusqu'à la veille.
        if (!screenOn) sleepDelayWakeLock.acquire(DEEP_SLEEP_DELAY_MS + 10_000L)
    }

    /** Écran éteint par le bouton : la lecture continue ; sans lecture, la veille arrive 1 min après. */
    private fun onScreenTurnedOff() {
        if (isDeepSleeping || isPlayingState.value) return
        mainHandler.removeCallbacks(deepSleepRunnable)
        mainHandler.postDelayed(deepSleepRunnable, DEEP_SLEEP_DELAY_MS)
        // Écran éteint, le processeur s'endort : il doit rester éveillé jusqu'à la veille.
        sleepDelayWakeLock.acquire(DEEP_SLEEP_DELAY_MS + 10_000L)
    }

    private fun onScreenTurnedOn() {
        if (sleepDelayWakeLock.isHeld) sleepDelayWakeLock.release()
        wakeUp()
        restartIdleTimer()
    }

    /**
     * Veille : écran vraiment éteint, vérifications de mise à jour suspendues, Wi-Fi et Bluetooth coupés.
     * Pas de veille pendant un transfert Wi-Fi ; le Bluetooth reste allumé si une enceinte est connectée.
     */
    private fun enterDeepSleep() {
        if (sleepDelayWakeLock.isHeld) sleepDelayWakeLock.release()
        if (isDeepSleeping || isPlayingState.value || transferServer.isRunning) return
        isDeepSleeping = true
        showSettingsState.value = false
        mainHandler.removeCallbacks(updateCheckRunnable)
        deepSleepRadios.switchOff(keepBluetooth = bluetoothState.value.speakers.any { it.isConnected })
        if (!Kiosk.turnScreenOff(this)) {
            // Sans le droit d'éteindre l'écran : écran noir, et Android l'éteint à son propre délai.
            setScreenDark(true)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /** Réveil (bouton marche/arrêt ou toucher) : les connexions reviennent comme avant la veille. */
    private fun wakeUp() {
        setScreenDark(false)
        if (!isDeepSleeping) return
        isDeepSleeping = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        deepSleepRadios.restore()
        mainHandler.removeCallbacks(updateCheckRunnable)
        mainHandler.postDelayed(updateCheckRunnable, FIRST_UPDATE_CHECK_DELAY_MS)
        scheduleSleep()
    }

    // --- Wi-Fi ---

    private val wifiAutoOffRunnable = Runnable { autoSwitchWifiOff() }

    /** Relance le délai de coupure automatique : à l'allumage du Wi-Fi et à la fin d'un transfert. */
    private fun scheduleWifiAutoOff() {
        mainHandler.removeCallbacks(wifiAutoOffRunnable)
        if (settings.wifiAutoOff && wifiState.value.enabled) {
            mainHandler.postDelayed(wifiAutoOffRunnable, AppSettings.WIFI_AUTO_OFF_MINUTES * 60_000L)
        }
    }

    /** Délai écoulé : coupe le Wi-Fi, sauf pendant un transfert ou une mise à jour (nouvel essai plus tard). */
    private fun autoSwitchWifiOff() {
        if (!settings.wifiAutoOff || !wifiState.value.enabled) return
        if (transferServer.isRunning || updateState.value.isBusy) {
            scheduleWifiAutoOff()
            return
        }
        wifiNetworks.setEnabled(false)
    }

    /** Réglages : allumer ou éteindre le Wi-Fi (l'éteindre arrête le transfert). */
    private fun toggleWifi() {
        val enable = !wifiState.value.enabled
        if (!enable && transferServer.isRunning) toggleWifiTransfer()
        settingsInfoState.value = if (wifiNetworks.setEnabled(enable)) {
            ""
        } else {
            "Android refuse : seul Canto propriétaire de l'appareil (mode kiosque) peut changer le Wi-Fi."
        }
        // Le Wi-Fi met quelques secondes à démarrer avant de pouvoir chercher les réseaux.
        if (enable) mainHandler.postDelayed({ if (wifiState.value.enabled) scanWifi() }, WIFI_START_SCAN_DELAY_MS)
    }

    private fun wifiScanPermissions(): Array<String> =
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Recherche des réseaux : autorisation « Position » et localisation activée, exigées par Android. */
    private fun scanWifi() {
        Kiosk.allowWifiScan(this)
        if (!hasPermissions(wifiScanPermissions())) {
            wifiPermissionLauncher.launch(wifiScanPermissions())
            return
        }
        val location = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && !location.isLocationEnabled) {
            settingsInfoState.value = "Active la localisation du téléphone : Android l'exige pour lister les réseaux Wi-Fi."
        }
        wifiNetworks.scan()
    }

    // --- Bluetooth ---

    /** Derniers instants (horloge sans pause en veille) où un appareil était connecté et où Canto lisait. */
    private var bluetoothLastConnectedAt = 0L
    private var bluetoothLastPlayingAt = 0L
    private val bluetoothAutoOffRunnable = Runnable { checkBluetoothAutoOff() }

    private fun onBluetoothStateChanged(state: BluetoothUiState) {
        val justEnabled = state.isEnabled && !bluetoothState.value.isEnabled
        bluetoothState.value = state
        if (justEnabled) resetBluetoothAutoOff()
        if (state.speakers.any { it.isConnected }) {
            bluetoothLastConnectedAt = SystemClock.elapsedRealtime()
            // Enceinte connectée alors qu'un casque est branché : le casque reste prioritaire.
            if (wiredHeadsetPlugged()) onAudioOutputsChanged()
        }
    }

    /** Repart de zéro (allumage du Bluetooth, réglage changé) et lance la vérification chaque minute. */
    private fun resetBluetoothAutoOff() {
        val now = SystemClock.elapsedRealtime()
        bluetoothLastConnectedAt = now
        bluetoothLastPlayingAt = now
        mainHandler.removeCallbacks(bluetoothAutoOffRunnable)
        if (settings.bluetoothAutoOff && bluetoothState.value.isEnabled) {
            mainHandler.postDelayed(bluetoothAutoOffRunnable, BLUETOOTH_AUTO_OFF_CHECK_MS)
        }
    }

    /**
     * Coupe le Bluetooth après 10 min sans aucun appareil connecté, ou après 10 min sans lecture.
     * Jamais pendant la pause du kiosque (association en cours dans les réglages d'Android).
     */
    private fun checkBluetoothAutoOff() {
        if (!settings.bluetoothAutoOff || !bluetoothState.value.isEnabled) return
        val now = SystemClock.elapsedRealtime()
        if (bluetoothState.value.speakers.any { it.isConnected }) bluetoothLastConnectedAt = now
        if (isPlayingState.value) bluetoothLastPlayingAt = now
        if (now < kioskPausedUntil) {
            bluetoothLastConnectedAt = now
            bluetoothLastPlayingAt = now
        }
        val limit = AppSettings.BLUETOOTH_AUTO_OFF_MINUTES * 60_000L
        if (now - bluetoothLastConnectedAt >= limit || now - bluetoothLastPlayingAt >= limit) {
            if (speakers.disable()) return
        }
        mainHandler.postDelayed(bluetoothAutoOffRunnable, BLUETOOTH_AUTO_OFF_CHECK_MS)
    }

    /** Lister et connecter les enceintes appairées (aucune demande avant Android 12). */
    private fun bluetoothConnectPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        emptyArray()
    }

    /** Rechercher de nouvelles enceintes : avant Android 12, Android exige la permission de position. */
    private fun bluetoothScanPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun hasPermissions(permissions: Array<String>): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    // --- Mise à jour ---

    private fun checkForUpdate(silent: Boolean) {
        if (!silent) updateState.value = updateState.value.copy(message = "Recherche d'une mise à jour…")
        Thread {
            val latest = updater.fetchLatest()
            runOnUiThread {
                val current = updateState.value
                updateState.value = when {
                    latest == null -> current.copy(message = if (silent) current.message else "Impossible de joindre GitHub (Wi-Fi ?).")
                    latest.versionCode > updater.currentVersionCode -> current.copy(availableVersion = latest.versionName, message = "")
                    else -> current.copy(
                        availableVersion = null,
                        message = if (silent) "" else
                            "Canto est à jour (installée : ${updater.currentVersionName}, publiée sur GitHub : ${latest.versionName})."
                    )
                }
            }
        }.start()
    }

    /**
     * Au tout premier lancement (parent présent), propose d'autoriser Canto à installer ses mises à jour,
     * pour ne pas avoir à le faire plus tard depuis les réglages.
     */
    private fun askInstallPermissionOnFirstLaunch() {
        if (settings.installPermissionAsked || updater.canInstall()) return
        settings.installPermissionAsked = true
        openInstallPermissionSettings()
    }

    private fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            openExternalSettings(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
        }
    }

    /** Au retour de l'écran d'autorisation, l'installation demandée reprend toute seule. */
    private fun resumeInstallAfterPermission() {
        if (!installAfterPermission) return
        installAfterPermission = false
        if (updater.canInstall()) {
            installUpdate()
        } else {
            updateState.value = updateState.value.copy(message = "Installation annulée : Canto n'a pas été autorisé à installer des applications.")
        }
    }

    private fun installUpdate() {
        if (!updater.canInstall()) {
            installAfterPermission = true
            updateState.value = updateState.value.copy(message = "Autorise Canto à installer des applications : l'installation reprendra ensuite.")
            openInstallPermissionSettings()
            return
        }
        updateState.value = updateState.value.copy(isBusy = true, message = "Téléchargement…")
        Thread {
            val apk = updater.download { percent ->
                runOnUiThread { updateState.value = updateState.value.copy(message = "Téléchargement… $percent%") }
            }
            runOnUiThread {
                if (apk == null) {
                    updateState.value = updateState.value.copy(isBusy = false, message = "Téléchargement impossible (Wi-Fi ?).")
                    return@runOnUiThread
                }
                pausePlayback()
                updateState.value = updateState.value.copy(message = "Installation…")
                runCatching { updater.install(apk) }.onFailure {
                    updateState.value = updateState.value.copy(isBusy = false, message = "Installation impossible : ${it.message}")
                }
            }
        }.start()
    }

    private fun onInstallEvent(event: InstallEvent) {
        when (event) {
            is InstallEvent.NeedsConfirmation -> openExternalSettings(event.intent)
            is InstallEvent.Failed -> updateState.value = updateState.value.copy(isBusy = false, message = event.message)
        }
    }

    /**
     * Extinction : root si disponible (LineageOS + su), sinon menu d'extinction du système
     * via le service d'accessibilité, sinon ouverture des réglages pour activer ce service.
     */
    private fun powerOff() {
        pausePlayback()
        settingsInfoState.value = "Extinction…"
        Thread {
            if (PowerController.shutdownWithRoot()) return@Thread
            runOnUiThread {
                if (PowerService.showPowerDialog()) {
                    settingsInfoState.value = ""
                } else {
                    settingsInfoState.value =
                        "Active « Canto » dans Réglages > Accessibilité, puis appuie à nouveau sur Éteindre."
                    openExternalSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }.start()
    }

    /** Ouvre un écran système en sortant temporairement du mode kiosque (réactivé au retour). */
    private fun openExternalSettings(intent: Intent): Boolean {
        runCatching { stopLockTask() }
        return runCatching {
            startActivity(intent)
            awaitingExternalSettings = true
        }.isSuccess
    }

    /** Suspend le kiosque [KIOSK_PAUSE_MS] : barre d'état et notifications d'Android visibles. */
    private fun pauseKiosk() {
        kioskPausedUntil = SystemClock.elapsedRealtime() + KIOSK_PAUSE_MS
        kioskPausedState.value = true
        runCatching { stopLockTask() }
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        mainHandler.removeCallbacks(resumeKioskRunnable)
        mainHandler.postDelayed(resumeKioskRunnable, KIOSK_PAUSE_MS)
    }

    /** Fin de la pause : kiosque rétabli tout de suite si Canto est affiché, sinon à son retour. */
    private fun resumeKiosk() {
        mainHandler.removeCallbacks(resumeKioskRunnable)
        kioskPausedUntil = 0L
        kioskPausedState.value = false
        if (hasWindowFocus()) enterKioskMode()
    }

    private fun enterKioskMode() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (SystemClock.elapsedRealtime() < kioskPausedUntil) return
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        // Déjà épinglé : ne pas recommencer (sans mode propriétaire, Android redemanderait confirmation).
        if (!Kiosk.isInLockTask(this)) runCatching { startLockTask() }
    }

    /**
     * Sortie vers les réglages Android (Canto reste l'écran d'accueil : le bouton accueil y ramène,
     * et le mode kiosque reprend tout seul au retour).
     */
    private fun exitApp() {
        pausePlayback()
        showSettingsState.value = false
        openExternalSettings(Intent(Settings.ACTION_SETTINGS))
    }

    private fun removeDeviceOwner() {
        val removed = Kiosk.removeOwner(this)
        kioskState.value = KioskUiState(isOwner = Kiosk.isOwner(this))
        settingsInfoState.value = if (removed) {
            "Mode propriétaire retiré : Canto est une app ordinaire (désinstallable)."
        } else {
            "Impossible de retirer le mode propriétaire."
        }
        if (removed) runCatching { stopLockTask() }
    }

    // --- Fichiers et métadonnées ---

    /** cover/folder.jpg, sinon l'affiche du .nfo, sinon n'importe quelle image du dossier. */
    private fun findCoverPath(folder: File, posterPath: String?): String? {
        val images = folder.listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in COVER_EXTENSIONS }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()

        images.firstOrNull { it.nameWithoutExtension.lowercase() in COVER_NAMES }
            ?.let { return it.absolutePath }

        // Affiche du .nfo : nom comparé sans tenir compte des majuscules (poster.png pour poster.PNG).
        posterPath
            ?.let(::File)
            ?.let { poster -> if (poster.isFile) poster else images.firstOrNull { it.name.equals(poster.name, ignoreCase = true) } }
            ?.let { return it.absolutePath }

        return (images.firstOrNull { image -> COVER_HINTS.any { it in image.name.lowercase() } } ?: images.firstOrNull())
            ?.absolutePath
    }

    private fun readNfoMetadata(folder: File): NfoMetadata {
        val nfoFile = folder.listFiles()
            ?.firstOrNull { it.isFile && it.extension.equals("nfo", ignoreCase = true) }
            ?: return NfoMetadata()

        return runCatching {
            val parser = Xml.newPullParser()
            nfoFile.inputStream().use { input ->
                parser.setInput(input, null)
                parseNfo(parser)
            }
        }.getOrDefault(NfoMetadata())
    }

    private fun parseNfo(parser: XmlPullParser): NfoMetadata {
        var albumTitle: String? = null
        var posterPath: String? = null
        val trackTitles = mutableListOf<String>()
        var inTrack = false

        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "track" -> inTrack = true
                        "title" -> {
                            val value = parser.nextText().trim()
                            if (value.isNotEmpty()) {
                                if (inTrack) {
                                    trackTitles += cleanDisplayName(value)
                                } else if (albumTitle == null) {
                                    albumTitle = cleanDisplayName(value)
                                }
                            }
                        }
                        "poster" -> {
                            val value = parser.nextText().trim()
                            if (value.isNotEmpty()) posterPath = value
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("track", ignoreCase = true)) inTrack = false
                }
            }
        }

        return NfoMetadata(albumTitle, posterPath, trackTitles)
    }


    private companion object {
        const val RESCAN_DELAY_MS = 1500L
        const val SAVE_PLAYBACK_INTERVAL_MS = 10_000L
        /** En dessous (sur la première piste), l'histoire recommence sans poser la question. */
        const val RESUME_MIN_POSITION_MS = 15_000L
        const val SLEEP_TICK_MS = 5_000L
        /** Fondu de fin de minuterie : 50 × 200 ms = 10 s. */
        const val SLEEP_FADE_STEPS = 50
        const val SLEEP_FADE_STEP_MS = 200L
        const val VOLUME_PREVIEW_MS = 2000L
        /** Sécurité : le verrou se relâche seul après 3 h même si la lecture n'a pas signalé sa fin. */
        const val PLAYBACK_WAKE_LOCK_MAX_MS = 3 * 60 * 60 * 1000L
        const val FIRST_UPDATE_CHECK_DELAY_MS = 20_000L
        const val UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
        /** Veille 1 min après la fin de la lecture (sans toucher entre-temps). */
        const val DEEP_SLEEP_DELAY_MS = 60_000L
        const val WIFI_START_SCAN_DELAY_MS = 3000L
        const val BLUETOOTH_AUTO_OFF_CHECK_MS = 60_000L
        const val TRANSFER_AUTO_OFF_MINUTES = 10
        /** Diffusion (non publique, mais envoyée par toutes les versions d'Android) à chaque changement de volume. */
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        const val OUTPUT_CHANGE_VOLUME_CHECK_MS = 400L
        const val TRANSFER_AUTO_OFF_CHECK_MS = 60_000L
        /** Sécurité : le verrou du transfert se relâche seul au bout de 2 h. */
        const val TRANSFER_LOCK_MAX_MS = 2 * 60 * 60 * 1000L
        const val KIOSK_PAUSE_MS = 5 * 60 * 1000L
        /** Fondu d'entrée de chaque piste : 6 × 25 ms. */
        /** Piste lancée à la main : 100 ms de montée ; piste interrompue : 80 ms de fondu. */
        const val FADE_STEP_MS = 20L
        const val FADE_IN_STEPS = 5
        const val FADE_OUT_STEPS = 4
    }
}

private data class NfoMetadata(
    val title: String? = null,
    val posterPath: String? = null,
    val trackTitles: List<String> = emptyList()
)

private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "m4b", "wav", "aac", "ogg", "flac")
private val COVER_NAMES = setOf("cover", "folder")
private val COVER_EXTENSIONS = setOf("jpg", "jpeg", "png")
private val COVER_HINTS = listOf("cover", "folder", "front", "album")

/** Fichiers audio lisibles d'un dossier, dans l'ordre de lecture. */
fun listAudioFiles(folder: File): List<File> {
    return folder.listFiles()
        ?.filter { it.isFile && it.length() > 0 && it.canRead() && isAudioFile(it.name) }
        ?.sortedBy { it.name.lowercase() }
        .orEmpty()
}

private fun isAudioFile(fileName: String): Boolean {
    return fileName.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS
}

/** Titre de la piste : celui du .nfo s'il existe, sinon le nom du fichier. */
fun StoryFolder.trackName(file: File, index: Int): String {
    return trackTitles.getOrNull(index) ?: cleanDisplayName(file.nameWithoutExtension)
}

fun StoryFolder.displayTitle(): String {
    return title?.takeIf { it.isNotBlank() } ?: cleanDisplayName(name)
}

private fun cleanDisplayName(value: String): String {
    return value
        .replace('_', ' ')
        .trim()
}
