package com.ultron.phone

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import java.util.regex.Pattern

class AyraCommandHandler(
    private val context: Context,
    private val onSpeak: (String) -> Unit,
    private val onWriteToChat: (String) -> Unit,
    private val onReplyNotification: (sender: String, replyText: String) -> Boolean,
    private val getUnreadMessages: () -> List<Pair<String, String>>
) {
    private var waitingForAlarmTime = false

    fun handleInput(rawInput: String) {
        val text = rawInput.trim().lowercase()

        // 1. Follow-up: Alarm time after "Good night"
        if (waitingForAlarmTime) {
            val time = parseHourAndMinute(text)
            if (time != null) {
                setAlarm(time.first, time.second)
                waitingForAlarmTime = false
                onSpeak("जी सर, ${time.first}:${String.format("%02d", time.second)} का अलार्म सेट कर दिया है।")
                return
            } else if (text.contains("no") || text.contains("cancel") || text.contains("nahi")) {
                waitingForAlarmTime = false
                onSpeak("जी सर")
                return
            }
        }

        when {
            // 2. Greetings
            text.contains("good morning") || text.contains("गुड मॉर्निंग") -> {
                onSpeak("Good morning, Sir! Have a great day ahead.")
            }

            text.contains("good night") || text.contains("गुड नाइट") -> {
                waitingForAlarmTime = true
                onSpeak("Good night, Sir! What time should I set the alarm for tomorrow morning?")
            }

            // 3. Notifications / Messages
            text.contains("how many messages") || (text.contains("message") && text.contains("tell me")) -> {
                val msgs = getUnreadMessages()
                if (msgs.isEmpty()) {
                    onSpeak("Sir, you have no new messages.")
                } else {
                    val summary = msgs.joinToString(". ") { "${it.first} sent ${it.second}" }
                    onSpeak(summary)
                }
            }

            text.startsWith("reply ") && text.contains(" to ") -> {
                val body = text.removePrefix("reply ").substringBefore(" to ").trim()
                val sender = text.substringAfter(" to ").trim()
                val sent = onReplyNotification(sender, body)
                if (sent) {
                    onSpeak("जी सर")
                } else {
                    onSpeak("Sir, I couldn't find a recent notification from $sender.")
                }
            }

            // 4. Write down vs Direct Answer
            text.startsWith("write down") || text.startsWith("write ") -> {
                val query = text.removePrefix("write down").removePrefix("write").removeSuffix("for me").trim()
                val answer = solveBasicMath(query) ?: "Answer for '$query'"
                onWriteToChat("$query = $answer")
                onSpeak("जी सर")
            }

            // 5. Battery Status
            text.contains("battery") -> {
                val pct = getBatteryPercentage()
                onSpeak("$pct%")
            }

            // 6. Torch Controls
            text.contains("torch on") || text.contains("flashlight on") -> {
                setTorch(true)
                onSpeak("जी सर")
            }
            text.contains("torch off") || text.contains("flashlight off") -> {
                setTorch(false)
                onSpeak("जी सर")
            }

            // 7. Brightness Control
            text.contains("brightness") -> {
                val pct = extractPercentage(text)
                if (pct != null) {
                    setBrightness(pct)
                    onSpeak("जी सर")
                }
            }

            // 8. Volume & Ringer Controls
            text.contains("volume") -> {
                val pct = extractPercentage(text)
                if (pct != null) {
                    setVolume(pct)
                    onSpeak("जी सर")
                }
            }
            text.contains("mute") -> {
                setRingerMode(AudioManager.RINGER_MODE_SILENT)
                onSpeak("जी सर")
            }
            text.contains("vibration") || text.contains("vibrate") -> {
                setRingerMode(AudioManager.RINGER_MODE_VIBRATE)
                onSpeak("जी सर")
            }

            // 9. Math / General Fallback
            else -> {
                val mathResult = solveBasicMath(text)
                if (mathResult != null) {
                    onSpeak(mathResult)
                } else {
                    onSpeak("जी सर")
                }
            }
        }
    }

    private fun setAlarm(hour: Int, minute: Int) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Ayra Alarm")
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    private fun setTorch(enabled: Boolean) {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cm.cameraIdList.firstOrNull() ?: return
        cm.setTorchMode(cameraId, enabled)
    }

    private fun setBrightness(percent: Int) {
        if (Settings.System.canWrite(context)) {
            val value = (percent.coerceIn(0, 100) * 255) / 100
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        } else {
            onSpeak("Sir, please allow Modify System Settings permission for brightness control.")
        }
    }

    private fun setVolume(percent: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (percent.coerceIn(0, 100) * max) / 100
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    private fun setRingerMode(mode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = mode
    }

    private fun getBatteryPercentage(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }

    private fun extractPercentage(text: String): Int? {
        val matcher = Pattern.compile("(\d{1,3})\s*%?").matcher(text)
        return if (matcher.find()) matcher.group(1)?.toIntOrNull()?.coerceIn(0, 100) else null
    }

    private fun parseHourAndMinute(text: String): Pair<Int, Int>? {
        val matcher = Pattern.compile("(\d{1,2})(?::(\d{2}))?").matcher(text)
        if (!matcher.find()) return null
        val hour = matcher.group(1)?.toIntOrNull() ?: return null
        val minute = matcher.group(2)?.toIntOrNull() ?: 0
        return if (hour in 0..23 && minute in 0..59) Pair(hour, minute) else null
    }

    private fun solveBasicMath(text: String): String? {
        val matcher = Pattern.compile("(\d+(?:\.\d+)?)\s*([+\-*/])\s*(\d+(?:\.\d+)?)").matcher(text)
        if (!matcher.find()) return null
        val a = matcher.group(1)?.toDoubleOrNull() ?: return null
        val op = matcher.group(2) ?: return null
        val b = matcher.group(3)?.toDoubleOrNull() ?: return null
        val res = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b != 0.0) a / b else return "Cannot divide by zero"
            else -> return null
        }
        return if (res % 1.0 == 0.0) res.toInt().toString() else res.toString()
    }
}
