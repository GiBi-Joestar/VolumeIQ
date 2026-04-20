package com.volumeiq.app.bridge

import android.Manifest
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission
import com.getcapacitor.annotation.PermissionCallback
import com.volumeiq.app.data.SettingsRepository
import com.volumeiq.app.service.AudioForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@CapacitorPlugin(
    name = "VolumeIQ",
    permissions = [
        Permission(
            alias = "microphone",
            strings = [Manifest.permission.RECORD_AUDIO]
        )
    ]
)
class VolumeIQPlugin : Plugin() {

    private val scope = CoroutineScope(Dispatchers.Main)
    private lateinit var settingsRepository: SettingsRepository

    override fun load() {
        super.load()
        settingsRepository = SettingsRepository(context)
        
        scope.launch {
            AudioForegroundService.isActive.collectLatest { active ->
                val ret = JSObject()
                ret.put("active", active)
                notifyListeners("statusChange", ret)
            }
        }
        scope.launch {
            AudioForegroundService.currentDb.collectLatest { db ->
                val ret = JSObject()
                ret.put("db", db.toInt())
                notifyListeners("dbUpdate", ret)
            }
        }
    }

    @PluginMethod
    fun updateSettings(call: PluginCall) {
        val sensitivity = call.getInt("sensitivity")
        val reactionSpeed = call.getInt("reactionSpeed")
        val mode = call.getString("mode")
        val activeMode = call.getString("activeMode")
        val runInBackground = call.getBoolean("runInBackground")

        sensitivity?.let { settingsRepository.sensitivity = it }
        reactionSpeed?.let { settingsRepository.reactionSpeed = it }
        mode?.let { settingsRepository.mode = it }
        activeMode?.let { settingsRepository.activeMode = it }
        runInBackground?.let { settingsRepository.runInBackground = it }

        call.resolve()
    }

    @PluginMethod
    fun rateTrainingEntry(call: PluginCall) {
        val id = call.getInt("id") ?: return call.reject("ID is required")
        val rating = call.getInt("rating") ?: return call.reject("Rating is required")
        val label = call.getString("label") ?: "Normal"
        
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        scope.launch {
            aiRepo.getAllTrainingData().collect { list ->
                val entry = list.find { it.id == id }
                if (entry != null) {
                    val updated = entry.copy(userRating = rating, userLabel = label)
                    aiRepo.updateTrainingData(updated)
                    call.resolve()
                } else {
                    call.reject("Entry not found")
                }
            }
        }
    }

    @PluginMethod
    fun toggleFavorite(call: PluginCall) {
        val id = call.getInt("id") ?: return call.reject("ID is required")
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        scope.launch {
            aiRepo.getAllTrainingData().collect { list ->
                val entry = list.find { it.id == id }
                if (entry != null) {
                    val updated = entry.copy(isFavorite = !entry.isFavorite)
                    aiRepo.updateTrainingData(updated)
                    call.resolve()
                } else {
                    call.reject("Entry not found")
                }
            }
        }
    }

    @PluginMethod
    fun learnPreference(call: PluginCall) {
        val dbValue = AudioForegroundService.currentDb.value
        val volumeRepo = com.volumeiq.app.data.VolumeRepository(context)
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        val settings = com.volumeiq.app.data.SettingsRepository(context)
        
        val currentVolume = volumeRepo.getCurrentVolume().toFloat()
        val maxVolume = volumeRepo.getMaxVolume().toFloat()
        val percent = (currentVolume / maxVolume * 100).toInt()
        
        scope.launch {
            aiRepo.insertTrainingData(com.volumeiq.app.data.TrainingData(
                timestamp = System.currentTimeMillis(),
                decibelValue = dbValue,
                volumeLevel = percent,
                mode = settings.activeMode,
                audioType = "Manual",
                deviceType = if (com.volumeiq.app.service.HeadphoneReceiver.isHeadsetConnected.value) "HEADPHONES" else "SPEAKER",
                isManualTrigger = true,
                triggerSource = "MANUAL_OVERRIDE",
                userRating = 5,
                userLabel = "Perfect",
                confidenceScore = 1.0f
            ))
            call.resolve()
        }
    }

    @PluginMethod
    fun getTrainingData(call: PluginCall) {
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        scope.launch {
            aiRepo.getAllTrainingData().collect { list ->
                val arr = com.getcapacitor.JSArray()
                list.forEach { item ->
                    val obj = JSObject()
                    obj.put("id", item.id)
                    obj.put("timestamp", item.timestamp)
                    obj.put("db", item.decibelValue)
                    obj.put("volume", item.volumeLevel)
                    obj.put("mode", item.mode)
                    obj.put("audioType", item.audioType)
                    obj.put("deviceType", item.deviceType)
                    obj.put("isManual", item.isManualTrigger)
                    obj.put("rating", item.userRating)
                    obj.put("label", item.userLabel)
                    obj.put("triggerSource", item.triggerSource)
                    obj.put("isFavorite", item.isFavorite)
                    arr.put(obj)
                }
                val ret = JSObject()
                ret.put("data", arr)
                call.resolve(ret)
            }
        }
    }

    @PluginMethod
    fun deleteTrainingEntry(call: PluginCall) {
        val id = call.getInt("id") ?: return call.reject("ID is required")
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        scope.launch {
            aiRepo.getAllTrainingData().collect { list ->
                val entry = list.find { it.id == id }
                entry?.let { aiRepo.deleteTrainingData(it) }
                call.resolve()
            }
        }
    }

    @PluginMethod
    fun resetAI(call: PluginCall) {
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        scope.launch {
            aiRepo.clearAll()
            call.resolve()
        }
    }

    @PluginMethod
    fun getReportData(call: PluginCall) {
        val aiRepo = com.volumeiq.app.data.AIRepository(context)
        val volumeRepo = com.volumeiq.app.data.VolumeRepository(context)
        val dbValue = AudioForegroundService.currentDb.value
        
        scope.launch {
            aiRepo.getAllTrainingData().collect { list ->
                val recentEvents = list.take(10)
                val eventsArr = com.getcapacitor.JSArray()
                recentEvents.forEach { item ->
                    val date = java.util.Date(item.timestamp)
                    eventsArr.put("$date: ${item.decibelValue.toInt()}dB -> ${item.volumeLevel}% (${item.triggerSource})")
                }

                val confidence = aiRepo.calculateConfidence(dbValue, settingsRepository.activeMode)
                
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                val version = pInfo.versionName

                val ret = JSObject()
                ret.put("mode", settingsRepository.activeMode)
                ret.put("db", dbValue.toInt())
                ret.put("volume", (volumeRepo.getCurrentVolume().toFloat() / volumeRepo.getMaxVolume() * 100).toInt())
                ret.put("device", if (com.volumeiq.app.service.HeadphoneReceiver.isHeadsetConnected.value) "HEADPHONES" else "SPEAKER")
                ret.put("confidence", (confidence * 100).toInt())
                ret.put("recentEvents", eventsArr)
                ret.put("version", version)
                
                call.resolve(ret)
            }
        }
    }

    @PluginMethod
    fun toggleService(call: PluginCall) {
        if (getPermissionState("microphone") != com.getcapacitor.PermissionState.GRANTED) {
            requestPermissionForAlias("microphone", call, "microphoneCallback")
        } else {
            executeToggle(call)
        }
    }

    @PermissionCallback
    private fun microphoneCallback(call: PluginCall) {
        if (getPermissionState("microphone") == com.getcapacitor.PermissionState.GRANTED) {
            executeToggle(call)
        } else {
            call.reject("Microphone permission is required")
        }
    }

    private fun executeToggle(call: PluginCall) {
        if (AudioForegroundService.isActive.value) {
            AudioForegroundService.stopService(context)
        } else {
            AudioForegroundService.startService(context)
        }
        call.resolve()
    }

    @PluginMethod
    fun getStatus(call: PluginCall) {
        val ret = JSObject()
        ret.put("active", AudioForegroundService.isActive.value)
        ret.put("db", AudioForegroundService.currentDb.value.toInt())
        ret.put("sensitivity", settingsRepository.sensitivity)
        ret.put("reactionSpeed", settingsRepository.reactionSpeed)
        ret.put("mode", settingsRepository.mode)
        ret.put("activeMode", settingsRepository.activeMode)
        ret.put("runInBackground", settingsRepository.runInBackground)
        call.resolve(ret)
    }
}
