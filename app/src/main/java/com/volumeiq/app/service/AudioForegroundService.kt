package com.volumeiq.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.volumeiq.app.MainActivity
import com.volumeiq.app.R
import com.volumeiq.app.data.*
import com.volumeiq.app.domain.AudioMode
import com.volumeiq.app.domain.AudioState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest

class AudioForegroundService : LifecycleService() {

    companion object {
        private const val CHANNEL_ID = "VolumeIQ_Channel"
        private const val NOTIFICATION_ID = 1
        
        const val ACTION_CHANGE_MODE = "com.volumeiq.app.ACTION_CHANGE_MODE"
        const val EXTRA_MODE = "extra_mode"
        
        private val _isActive = MutableStateFlow(false)
        val isActive = _isActive.asStateFlow()

        private val _currentDb = MutableStateFlow(0f)
        val currentDb = _currentDb.asStateFlow()

        fun startService(context: Context) {
            val intent = Intent(context, AudioForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, AudioForegroundService::class.java)
            context.stopService(intent)
        }
    }

    private val audioRepository = AudioRepository()
    private lateinit var volumeRepository: VolumeRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var aiRepository: AIRepository
    private val headphoneReceiver = HeadphoneReceiver()
    
    private var monitoringJob: Job? = null
    private var smoothedDb = 50f
    private var currentState = AudioState.NORMAL
    private var lastVolumePercent = -1f
    
    private var lastCandidateState = AudioState.NORMAL
    private var stateCandidateStartTime = 0L

    override fun onCreate() {
        super.onCreate()
        volumeRepository = VolumeRepository(applicationContext)
        settingsRepository = SettingsRepository(applicationContext)
        aiRepository = AIRepository(applicationContext)
        createNotificationChannel()
        currentState = AudioState.valueOf(settingsRepository.lastKnownState)
        registerReceiver(headphoneReceiver, IntentFilter(Intent.ACTION_HEADSET_PLUG))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        
        if (intent?.action == ACTION_CHANGE_MODE) {
            val modeStr = intent.getStringExtra(EXTRA_MODE)
            if (modeStr != null) {
                settingsRepository.activeMode = modeStr
                // Log manual mode change
                lifecycleScope.launch {
                    aiRepository.insertTrainingData(TrainingData(
                        timestamp = System.currentTimeMillis(),
                        decibelValue = smoothedDb,
                        volumeLevel = (lastVolumePercent * 100).toInt(),
                        mode = modeStr,
                        audioType = "Manual",
                        deviceType = getDeviceType(),
                        triggerSource = "MANUAL_MODE",
                        isManualTrigger = true
                    ))
                }
            }
        }

        startForeground(NOTIFICATION_ID, createNotification())
        _isActive.value = true
        settingsRepository.isActive = true
        startMonitoring()
        
        return START_STICKY
    }

    private fun startMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = lifecycleScope.launch(Dispatchers.Default) {
            audioRepository.startRecording().collectLatest { rawDb ->
                processAudioInput(rawDb)
            }
        }
    }

    private var lastModeSwitchTime = 0L

    private fun processAudioInput(rawDb: Float) {
        val currentMode = getEffectiveMode()
        val alpha = currentMode.smoothingAlpha
        smoothedDb = alpha * rawDb + (1 - alpha) * smoothedDb
        _currentDb.value = smoothedDb
        
        // Auto Mode Switching Logic
        if (settingsRepository.activeMode == "AUTO") {
            lifecycleScope.launch(Dispatchers.Default) {
                val now = System.currentTimeMillis()
                if (now - lastModeSwitchTime > 60000) { // 60s cooldown
                    val recommendedMode = aiRepository.getBestModeForEnvironment(smoothedDb)
                    if (recommendedMode != null && recommendedMode != settingsRepository.activeMode) {
                        settingsRepository.activeMode = recommendedMode
                        lastModeSwitchTime = now
                        withContext(Dispatchers.Main) {
                            updateNotification()
                        }
                    }
                }
            }
        }

        val nextCandidate = AudioState.fromDb(smoothedDb, currentState, currentMode.hysteresis)
        
        if (nextCandidate != currentState) {
            if (nextCandidate != lastCandidateState) {
                lastCandidateState = nextCandidate
                stateCandidateStartTime = System.currentTimeMillis()
            } else {
                if (System.currentTimeMillis() - stateCandidateStartTime > currentMode.stabilityMs) {
                    updateState(nextCandidate)
                }
            }
        } else {
            lastCandidateState = currentState
        }
        
        // Update notification periodically to show mode/db
        updateNotification()
    }

    private fun getEffectiveMode(): AudioMode {
        return if (HeadphoneReceiver.isHeadsetConnected.value) {
            AudioMode.HEADPHONES
        } else {
            try {
                AudioMode.valueOf(settingsRepository.activeMode)
            } catch (e: Exception) {
                AudioMode.COLLEGE
            }
        }
    }

    private fun updateState(newState: AudioState) {
        currentState = newState
        settingsRepository.lastKnownState = newState.name
        
        lifecycleScope.launch(Dispatchers.Default) {
            val aiPrediction = aiRepository.getPredictiveVolume(smoothedDb)
            val maxVolume = volumeRepository.getMaxVolume()
            val targetVolumePercent = aiPrediction ?: newState.volumePercent
            val targetVolume = (maxVolume * targetVolumePercent).toInt()
            
            withContext(Dispatchers.Main) {
                // Feature 2: Only record if volume actually changes
                if (targetVolumePercent != lastVolumePercent) {
                    volumeRepository.setVolume(targetVolume)
                    
                    aiRepository.insertTrainingData(TrainingData(
                        timestamp = System.currentTimeMillis(),
                        decibelValue = smoothedDb,
                        volumeLevel = (targetVolumePercent * 100).toInt(),
                        mode = settingsRepository.activeMode,
                        audioType = "Ambient",
                        deviceType = getDeviceType(),
                        triggerSource = if (aiPrediction != null) "AI_AUTO" else "DEFAULT_FALLBACK",
                        isManualTrigger = false,
                        confidenceScore = if (aiPrediction != null) 0.8f else 0.5f
                    ))
                    lastVolumePercent = targetVolumePercent
                }
            }
        }
    }

    private fun getDeviceType() = if (HeadphoneReceiver.isHeadsetConnected.value) "HEADPHONES" else "SPEAKER"

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "VolumeIQ Service", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        
        val mode = settingsRepository.activeMode
        
        val notificationLayout = RemoteViews(packageName, R.layout.notification_collapsed)
        notificationLayout.setTextViewText(R.id.notification_title, "VolumeIQ Active")
        notificationLayout.setTextViewText(R.id.notification_subtitle, "Mode: $mode | Ambient: ${smoothedDb.toInt()} dB")
        
        // Setup buttons
        notificationLayout.setOnClickPendingIntent(R.id.btn_library, getModePendingIntent("LIBRARY"))
        notificationLayout.setOnClickPendingIntent(R.id.btn_college, getModePendingIntent("COLLEGE"))
        notificationLayout.setOnClickPendingIntent(R.id.btn_outdoor, getModePendingIntent("OUTDOOR"))
        notificationLayout.setOnClickPendingIntent(R.id.btn_gaming, getModePendingIntent("GAMING"))
        notificationLayout.setOnClickPendingIntent(R.id.btn_auto, getModePendingIntent("AUTO"))

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setCustomContentView(notificationLayout)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, createNotification())
    }

    private fun getModePendingIntent(mode: String): PendingIntent {
        val intent = Intent(this, AudioForegroundService::class.java).apply {
            action = ACTION_CHANGE_MODE
            putExtra(EXTRA_MODE, mode)
        }
        return PendingIntent.getService(this, mode.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    override fun onDestroy() {
        super.onDestroy()
        monitoringJob?.cancel()
        audioRepository.stopRecording()
        unregisterReceiver(headphoneReceiver)
        _isActive.value = false
        settingsRepository.isActive = false
    }
}
