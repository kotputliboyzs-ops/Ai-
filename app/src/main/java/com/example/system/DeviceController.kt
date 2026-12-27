package com.example.system

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.Location
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import java.net.URLEncoder

private const val TAG = "DeviceController"
const val REMINDER_CHANNEL_ID = "aura_reminders"

class DeviceController(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var flashlightOnState = false

    private val rearFlashCameraId: String? by lazy {
        try {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
        } catch (e: Exception) {
            Log.w(TAG, "No rear flash camera found: ${e.message}")
            null
        }
    }

    fun isFlashlightSupported(): Boolean = rearFlashCameraId != null

    fun setFlashlight(on: Boolean): Result<Boolean> {
        val camId = rearFlashCameraId ?: return Result.failure(
            IllegalStateException("Flashlight hardware is unavailable on this device.")
        )
        return try {
            cameraManager?.setTorchMode(camId, on)
            flashlightOnState = on
            Result.success(on)
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight error", e)
            Result.failure(e)
        }
    }

    fun getMediaVolumePercent(): Int {
        val am = audioManager ?: return 50
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    fun setMediaVolumePercent(percent: Int): Result<Int> {
        val am = audioManager ?: return Result.failure(IllegalStateException("AudioManager unavailable"))
        return try {
            val safe = percent.coerceIn(0, 100)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = ((safe / 100f) * max).toInt().coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
            Result.success(safe)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getRingVolumePercent(): Int {
        val am = audioManager ?: return 50
        val max = am.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
        val current = am.getStreamVolume(AudioManager.STREAM_RING)
        return ((current.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    fun setRingVolumePercent(percent: Int): Result<Int> {
        val am = audioManager ?: return Result.failure(IllegalStateException("AudioManager unavailable"))
        return try {
            val safe = percent.coerceIn(0, 100)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_RING)
            val target = ((safe / 100f) * max).toInt().coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_RING, target, AudioManager.FLAG_SHOW_UI)
            Result.success(safe)
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Do Not Disturb policy blocked ringer change."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun canWriteBrightness(): Boolean = Settings.System.canWrite(context)

    fun openWriteSettingsPermission() {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchSafely(intent)
    }

    fun getBrightnessPercent(): Int {
        return try {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            ((raw / 255f) * 100f).toInt().coerceIn(0, 100)
        } catch (_: Exception) {
            50
        }
    }

    fun setBrightnessPercent(percent: Int): Result<Int> {
        if (!canWriteBrightness()) {
            return Result.failure(IllegalStateException("Grant 'Modify system settings' permission to adjust brightness."))
        }
        return try {
            val safe = percent.coerceIn(5, 100)
            val value = ((safe / 100f) * 255f).toInt().coerceIn(10, 255)
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            Result.success(safe)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openWifiPanel() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        launchSafely(intent)
    }

    fun openBluetoothSettings() {
        launchSafely(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openDisplaySettings() {
        launchSafely(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openNotificationListenerSettings() {
        launchSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun isNotificationListenerEnabled(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun setAlarm(hour: Int, minute: Int, label: String): Result<Unit> {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Aura Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(intent)
    }

    fun setTimer(seconds: Int, label: String): Result<Unit> {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Aura Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(intent)
    }

    fun openDialer(phone: String): Result<Unit> {
        val sanitized = phone.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        val uri = if (sanitized.isNotEmpty()) Uri.parse("tel:$sanitized") else Uri.parse("tel:")
        return launchSafely(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun draftSms(recipient: String, message: String): Result<Unit> {
        val sanitized = recipient.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$sanitized")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(intent)
    }

    fun openWhatsAppDraft(phone: String, message: String): Result<Unit> {
        val digits = phone.filter { it.isDigit() }
        val encoded = URLEncoder.encode(message, "UTF-8")
        val url = if (digits.length >= 8) {
            "https://wa.me/$digits?text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(intent)
    }

    fun openMaps(query: String, navigate: Boolean = false): Result<Unit> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val uri = if (navigate) {
            Uri.parse("google.navigation:q=$encoded")
        } else {
            Uri.parse("geo:0,0?q=$encoded")
        }
        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchSafely(mapsIntent).recoverCatching {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(webIntent)
        }
    }

    fun exportCalendarEvent(title: String, description: String?, location: String?, startMillis: Long, endMillis: Long): Result<Unit> {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            description?.let { putExtra(CalendarContract.Events.DESCRIPTION, it) }
            location?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSafely(intent)
    }

    fun openAppByName(name: String): Result<Unit> {
        val lower = name.lowercase().trim()
        val intent = when {
            lower.contains("camera") -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            lower.contains("whatsapp") -> context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://web.whatsapp.com"))
            lower.contains("map") -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
            lower.contains("calendar") -> Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
            lower.contains("calculator") -> context.packageManager.getLaunchIntentForPackage("com.google.android.calculator")
                ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            lower.contains("clock") || lower.contains("alarm") -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            lower.contains("setting") -> Intent(Settings.ACTION_SETTINGS)
            lower.contains("phone") || lower.contains("dialer") -> Intent(Intent.ACTION_DIAL)
            lower.contains("message") || lower.contains("sms") -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
            lower.contains("browser") || lower.contains("chrome") -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            else -> return Result.failure(IllegalStateException("App \"$name\" is not mapped for launch."))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchSafely(intent)
    }

    fun scheduleReminderNotification(title: String, body: String, triggerAtMillis: Long) {
        ensureReminderChannel()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("title", title)
            putExtra("body", body)
        }
        val reqCode = (title.hashCode() and 0x7FFF)
        val pending = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 5_000L), pending)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to schedule reminder alarm: ${e.message}")
        }
    }

    private fun ensureReminderChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                "Aura Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Scheduled reminders and alerts from Aura"
            }
            nm.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission")
    fun getLastKnownCoarseLocation(): Location? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            providers.firstNotNullOfOrNull { provider ->
                if (lm.isProviderEnabled(provider)) lm.getLastKnownLocation(provider) else null
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun launchSafely(intent: Intent): Result<Unit> {
        return try {
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Intent launch failed: ${e.message}")
            Result.failure(IllegalStateException("No compatible app found to complete this action."))
        }
    }
}
