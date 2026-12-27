package com.example.core

import com.example.data.model.PendingAction
import com.example.data.model.ThemeMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class OfflineResult(
    val reply: String,
    val action: PendingAction? = null,
    val executeImmediately: Boolean = false
)

/**
 * Handles instant, zero-latency commands completely offline without waiting for Gemini.
 * Covers English, Hindi, and Hinglish everyday commands.
 */
object OfflineCommandParser {

    fun parse(rawInput: String): OfflineResult? {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.ROOT)
        if (lower.isBlank()) return null

        // Time
        if (lower.matches(Regex(".*(what time|current time|time kya|kitne baje|samay|समय).*"))) {
            val formatted = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return OfflineResult("Abhi time hua hai $formatted (It's $formatted).")
        }

        // Date
        if (lower.matches(Regex(".*(what('s| is) (the )?date|today('s)? date|aaj ki date|aaj kya din|tarikh|तारीख).*"))) {
            val formatted = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())
            return OfflineResult("Aaj hai $formatted.")
        }

        // Flashlight ON / OFF
        if (lower.contains("flashlight") || lower.contains("torch") || lower.contains("टॉर्च")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("बंद")
            val turnOn = lower.contains("on") || lower.contains("chalu") || lower.contains("jalao") || lower.contains("चालू")
            if (turnOff && !turnOn) {
                return OfflineResult("Turning flashlight off.", PendingAction.ToggleFlashlight(false), executeImmediately = true)
            }
            if (turnOn) {
                return OfflineResult("Turning flashlight on.", PendingAction.ToggleFlashlight(true), executeImmediately = true)
            }
        }

        // Theme switch
        if (lower.contains("dark mode") || lower.contains("dark theme")) {
            return OfflineResult("Switching Aura to Dark theme.", PendingAction.SwitchTheme(ThemeMode.DARK), executeImmediately = true)
        }
        if (lower.contains("light mode") || lower.contains("light theme")) {
            return OfflineResult("Switching Aura to Light theme.", PendingAction.SwitchTheme(ThemeMode.LIGHT), executeImmediately = true)
        }

        // Volume percent
        if (lower.contains("volume") || lower.contains("awaz") || lower.contains("आवाज़")) {
            val pct = Regex("(\\d{1,3})").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            if (pct != null && pct in 0..100) {
                return OfflineResult("Setting media volume to $pct%.", PendingAction.SetVolume(pct), executeImmediately = true)
            }
            if (lower.contains("mute") || lower.contains("band") || lower.contains("silent")) {
                return OfflineResult("Muting media volume.", PendingAction.SetVolume(0), executeImmediately = true)
            }
            if (lower.contains("max") || lower.contains("full")) {
                return OfflineResult("Setting media volume to 100%.", PendingAction.SetVolume(100), executeImmediately = true)
            }
        }

        // Simple Timer: "timer 5 minutes" / "5 minute ka timer"
        if (lower.contains("timer") || lower.contains("टाइमर")) {
            val min = Regex("(\\d+)\\s*(min|minute|minutes|मिनट)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val sec = Regex("(\\d+)\\s*(sec|second|seconds|सेकंड)").find(lower)?.groupValues?.get(1)?.toIntOrNull()
            val totalSeconds = (min?.times(60) ?: 0) + (sec ?: 0)
            if (totalSeconds > 0) {
                val label = if (min != null) "$min min timer" else "$sec sec timer"
                return OfflineResult("Starting a $label.", PendingAction.SetTimer(totalSeconds, label), executeImmediately = true)
            }
        }

        // Alarm: "alarm 7:30 am" / "set alarm for 6 am"
        if (lower.contains("alarm") || lower.contains("अलार्म")) {
            val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(lower)
            if (m != null) {
                var hour = m.groupValues[1].toIntOrNull() ?: return null
                val minute = m.groupValues[2].toIntOrNull() ?: 0
                val ampm = m.groupValues[3]
                if (ampm == "pm" && hour < 12) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                if (hour in 0..23 && minute in 0..59) {
                    val label = String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
                    return OfflineResult("Setting alarm for $label.", PendingAction.SetAlarm(hour, minute, "Aura Alarm"), executeImmediately = true)
                }
            }
        }

        // Open common apps
        val openMatch = Regex("^(open|launch|kholo|start)\\s+([a-z0-9 ]+)$").find(lower)
        if (openMatch != null) {
            val target = openMatch.groupValues[2].trim()
            val knownApps = mapOf(
                "camera" to "Camera",
                "whatsapp" to "WhatsApp",
                "maps" to "Maps",
                "google maps" to "Maps",
                "calendar" to "Calendar",
                "calculator" to "Calculator",
                "settings" to "Settings",
                "clock" to "Clock",
                "phone" to "Phone",
                "messages" to "Messages",
                "browser" to "Browser"
            )
            val matched = knownApps.entries.firstOrNull { target.contains(it.key) }?.value
            if (matched != null) {
                return OfflineResult("Opening $matched.", PendingAction.OpenApp(matched), executeImmediately = true)
            }
        }

        // Pure math expression (offline calculator)
        val cleanedMath = lower
            .removePrefix("calculate")
            .removePrefix("calc")
            .removePrefix("what is")
            .removePrefix("what's")
            .replace("plus", "+")
            .replace("minus", "-")
            .replace("times", "*")
            .replace("multiply by", "*")
            .replace("divided by", "/")
            .replace("×", "*")
            .replace("÷", "/")
            .replace("?", "")
            .trim()
        if (cleanedMath.matches(Regex("^[0-9.+\\-*/()\\s]+$")) && cleanedMath.any { it in "+-*/" }) {
            val value = evaluateExpression(cleanedMath)
            if (value != null && value.isFinite()) {
                val formatted = if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.getDefault(), "%.4f", value).trimEnd('0').trimEnd('.')
                return OfflineResult("$cleanedMath = $formatted")
            }
        }

        return null
    }

    /** Safe recursive-descent arithmetic evaluator supporting +, -, *, /, parentheses. */
    fun evaluateExpression(expression: String): Double? {
        return try {
            val s = expression.replace("\\s+".toRegex(), "")
            if (s.isEmpty()) return null
            var pos = -1
            var ch = -1

            fun nextChar() {
                pos++
                ch = if (pos < s.length) s[pos].code else -1
            }

            fun eat(charToEat: Int): Boolean {
                while (ch == ' '.code) nextChar()
                if (ch == charToEat) {
                    nextChar()
                    return true
                }
                return false
            }

            lateinit var parseExpression: () -> Double
            lateinit var parseTerm: () -> Double
            lateinit var parseFactor: () -> Double

            parseFactor = {
                when {
                    eat('+'.code) -> parseFactor()
                    eat('-'.code) -> -parseFactor()
                    else -> {
                        val startPos = pos
                        val x: Double
                        when {
                            eat('('.code) -> {
                                x = parseExpression()
                                if (!eat(')'.code)) throw IllegalArgumentException("Unmatched parenthesis")
                            }
                            (ch in '0'.code..'9'.code) || ch == '.'.code -> {
                                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                                x = s.substring(startPos, pos).toDouble()
                            }
                            else -> throw IllegalArgumentException("Unexpected char")
                        }
                        x
                    }
                }
            }

            parseTerm = {
                var x = parseFactor()
                var done = false
                while (!done) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> x / parseFactor()
                        else -> {
                            done = true
                            x
                        }
                    }
                }
                x
            }

            parseExpression = {
                var x = parseTerm()
                var done = false
                while (!done) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> {
                            done = true
                            x
                        }
                    }
                }
                x
            }

            nextChar()
            val result = parseExpression()
            if (pos < s.length) null else result
        } catch (_: Exception) {
            null
        }
    }

    fun greetingForTime(displayName: String, langLabel: String): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val name = displayName.substringBefore(" ").ifBlank { "Friend" }
        return when (langLabel) {
            "HINDI" -> when (hour) {
                in 5..11 -> "सुप्रभात, $name"
                in 12..16 -> "नमस्ते, $name"
                in 17..21 -> "शुभ संध्या, $name"
                else -> "शुभ रात्रि, $name"
            }
            "HINGLISH" -> when (hour) {
                in 5..11 -> "Good morning, $name"
                in 12..16 -> "Namaste, $name"
                in 17..21 -> "Good evening, $name"
                else -> "Late night, $name?"
            }
            else -> when (hour) {
                in 5..11 -> "Good morning, $name"
                in 12..16 -> "Good afternoon, $name"
                in 17..21 -> "Good evening, $name"
                else -> "Hello, $name"
            }
        }
    }
}
