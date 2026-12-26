package com.chandu.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Foreground-only, user-initiated assistant. No background microphone or device-admin access. */
class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val bg = Color.rgb(9, 16, 29)
    private val panel = Color.rgb(21, 36, 54)
    private val cyan = Color.rgb(103, 232, 197)
    private val muted = Color.rgb(172, 193, 210)
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var entry: EditText
    private lateinit var talk: Button
    private var speech: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var torchOn = false
    private val prefs by lazy { getSharedPreferences("jarvis_notes", MODE_PRIVATE) }
    private val permissionAudio = 201
    private val permissionCamera = 202
    private val permissionHandsFree = 203
    private val permissionNotification = 204
    private val permissionOptionalCamera = 205
    private val permissionContacts = 206
    private var pendingMessage: Pair<String, String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        tts = TextToSpeech(this, this)
        render()
    }

    private fun rounded(color: Int, border: Int = Color.rgb(44, 69, 84)): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(17).toFloat()
            setStroke(dp(1), border)
        }
    }
    private fun dp(n: Int): Int = (n * resources.displayMetrics.density).toInt()
    private fun label(text: String, size: Float, color: Int = Color.WHITE, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
    }
    private fun button(text: String, action: () -> Unit): Button {
        return Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 13f
            setTextColor(Color.WHITE)
            background = rounded(panel)
            setOnClickListener { action() }
        }
    }
    private fun render() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(21), dp(27), dp(21), dp(28))
        }
        scroll.addView(root)
        root.addView(label("J A R V I S   /   N O R D", 13f, cyan, true))
        root.addView(label("Your personal assistant.", 31f, Color.WHITE, true).apply {
            setPadding(0, dp(13), 0, dp(7))
        })
        root.addView(label("Version 3.0 · Android 13 · OnePlus Nord 2 5G", 13f, muted))
        val core = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(15), dp(31), dp(15), dp(22))
            background = rounded(panel)
        }
        root.addView(core, LinearLayout.LayoutParams(-1, dp(240)).apply { topMargin = dp(27) })
        core.addView(label("◉", 86f, cyan).apply { gravity = Gravity.CENTER })
        status = label("READY FOR YOUR COMMAND", 12f, cyan, true).apply { gravity = Gravity.CENTER }
        core.addView(status)
        talk = button("◉  ENABLE HEY JARVIS · HANDS-FREE") { startHandsFree() }
        root.addView(talk, LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(18) })
        root.addView(button("■  Stop hands-free listening") {
            startService(Intent(this, JarvisWakeService::class.java).setAction(JarvisWakeService.ACTION_STOP))
            status.text = "HANDS-FREE DISABLED"
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        root.addView(button("Tap-to-speak (optional fallback)") { beginListening() },
            LinearLayout.LayoutParams(-1, dp(49)).apply { topMargin = dp(8) })
        transcript = label("Try: ‘open WhatsApp’, ‘battery status’, or ‘turn on flashlight’", 13f, muted)
        root.addView(transcript.apply { setPadding(0, dp(16), 0, dp(11)) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        entry = EditText(this).apply {
            hint = "Or type a command..."
            setHintTextColor(Color.rgb(125, 147, 166))
            setTextColor(Color.WHITE)
            textSize = 14f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            background = rounded(panel)
            setPadding(dp(13), 0, dp(13), 0)
        }
        row.addView(entry, LinearLayout.LayoutParams(0, dp(49), 1f))
        row.addView(button("RUN") {
            val command = entry.text.toString().trim()
            if (command.isNotEmpty()) { execute(command); entry.text.clear() }
        }, LinearLayout.LayoutParams(dp(83), dp(49)).apply { leftMargin = dp(8) })
        root.addView(row)
        root.addView(label("OPTIONAL AI ASSISTANT", 12f, cyan, true).apply { setPadding(0, dp(20), 0, dp(6)) })
        root.addView(label("For open-ended questions, save your own Gemini API key. Your questions are sent to Google's API.", 12f, muted))
        val apiEntry = EditText(this).apply {
            hint = "Gemini API key"
            setHintTextColor(Color.rgb(125, 147, 166))
            setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            background = rounded(panel)
            setPadding(dp(13), 0, dp(13), 0)
        }
        root.addView(apiEntry, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        root.addView(button("Save AI key") {
            val key = apiEntry.text.toString().trim()
            if (key.isNotBlank()) {
                getSharedPreferences("jarvis_ai", MODE_PRIVATE).edit().putString("gemini_key", key).apply()
                apiEntry.text.clear()
                say("AI is configured. Ask Jarvis a question.")
            } else say("Please paste your Gemini API key.")
        })
        root.addView(button("Delete saved AI key") {
            getSharedPreferences("jarvis_ai", MODE_PRIVATE).edit().remove("gemini_key").apply()
            say("Saved API key deleted.")
        })
        root.addView(label("QUICK COMMANDS", 12f, cyan, true).apply { setPadding(0, dp(27), 0, dp(10)) })
        val commands = listOf(
            "Flashlight on" to "turn on flashlight",
            "Flashlight off" to "turn off flashlight",
            "Battery" to "battery status",
            "Wi-Fi" to "open wifi settings",
            "Bluetooth" to "open bluetooth settings",
            "Volume up" to "volume up",
            "Camera" to "open camera",
            "WhatsApp" to "open whatsapp",
            "Gallery" to "open gallery",
            "PhonePe" to "open phonepe",
            "Google search" to "search cyber security news",
            "Show notes" to "show notes",
            "Time" to "what time is it",
            "Help" to "help"
        )
        commands.chunked(2).forEach { pair ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { (title, cmd) ->
                line.addView(button(title) { execute(cmd) }, LinearLayout.LayoutParams(0, dp(49), 1f).apply {
                    rightMargin = dp(6)
                })
            }
            root.addView(line, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
        root.addView(label("PRIVACY", 12f, cyan, true).apply { setPadding(0, dp(17), 0, dp(7)) })
        root.addView(label("Hands-free is optional and must be explicitly started while the app is open. It uses an ongoing microphone foreground service and a visible bubble over other apps. The system speech provider may send audio online. Stop at any time using this app or the notification. No root, accessibility takeover or hidden microphone access.", 12f, muted))
        setContentView(scroll)
    }

    override fun onInit(result: Int) {
        if (result == TextToSpeech.SUCCESS) {
            ttsReady = tts?.setLanguage(Locale.ENGLISH) != TextToSpeech.LANG_MISSING_DATA
        }
    }
    private fun say(message: String) {
        status.text = "JARVIS RESPONSE"
        transcript.text = message
        if (ttsReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_response")
    }
    private fun startHandsFree() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionHandsFree)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("notification_requested", false)) {
            prefs.edit().putBoolean("notification_requested", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), permissionNotification)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            status.text = "ENABLE DISPLAY OVER OTHER APPS"
            transcript.text = "Allow Jarvis Nord to display over other apps. Return here and enable Hey Jarvis."
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
            return
        }
        try {
            startForegroundService(Intent(this, JarvisWakeService::class.java)
                .setAction(JarvisWakeService.ACTION_START))
            status.text = "HEY JARVIS MODE ACTIVE"
            transcript.text = "Now you can leave this app and say Hey Jarvis. A small bubble and an ongoing microphone notification indicate listening. To stop, use Stop or the notification."
        } catch (e: Exception) {
            say("Hands-free could not start. Check Android battery and microphone permissions.")
        }
    }
    private fun beginListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), permissionAudio)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            say("Speech recognition is unavailable. Please type your command or install an Android speech service.")
            return
        }
        speech?.destroy()
        speech = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "LISTENING..." }
                override fun onBeginningOfSpeech() { status.text = "HEARING YOU..." }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "PROCESSING..." }
                override fun onError(error: Int) {
                    status.text = "READY FOR YOUR COMMAND"
                    say("I couldn't understand that. Please try again or type a command.")
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (text.isNullOrBlank()) say("No words detected.") else execute(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            startListening(intent)
        }
    }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            when (requestCode) {
                permissionAudio -> beginListening()
                permissionCamera -> toggleTorch(true)
                permissionHandsFree, permissionNotification, permissionHandsFree + 1 -> startHandsFree()
            }
        } else if (requestCode == permissionNotification || requestCode == permissionHandsFree + 1) {
            // Notifications and camera are optional for listening.
            startHandsFree()
        } else say("Permission denied. This function needs your approval in Android settings.")
    }
    private fun safeStart(intent: Intent, name: String) {
        try { startActivity(intent); say("Opening $name.") }
        catch (e: Exception) { say("I couldn't open $name on this phone.") }
    }
    private fun openApp(appName: String) {
        val key = appName.lowercase(Locale.ROOT).trim()
        val packages = mapOf(
            "whatsapp" to "com.whatsapp",
            "youtube" to "com.google.android.youtube",
            "chrome" to "com.android.chrome",
            "gmail" to "com.google.android.gm",
            "spotify" to "com.spotify.music",
            "maps" to "com.google.android.apps.maps",
            "google maps" to "com.google.android.apps.maps"
        )
        val pkg = packages[key]
        if (pkg == null) { say("I don't have a shortcut for $key yet. Try WhatsApp, YouTube, Chrome, Gmail, Spotify, or Maps."); return }
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) safeStart(intent, key) else say("$key isn't installed or Android couldn't find it.")
    }
    private fun toggleTorch(enable: Boolean) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), permissionCamera)
            return
        }
        try {
            val manager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.firstOrNull { cameraId ->
                manager.getCameraCharacteristics(cameraId).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: run { say("This device has no accessible flashlight."); return }
            manager.setTorchMode(id, enable)
            torchOn = enable
            say(if (enable) "Flashlight switched on." else "Flashlight switched off.")
        } catch (e: Exception) { say("Flashlight is unavailable right now. Try closing the camera app.") }
    }
    private fun battery() {
        val manager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (level in 0..100) say("Battery is at $level percent.") else say("Battery level is unavailable.")
    }
    private fun changeVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        say("Media volume adjusted.")
    }
    private fun searchWeb(query: String) {
        if (query.isBlank()) { say("Tell me what you want to search for."); return }
        safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))), "web search")
    }
    private fun saveNote(note: String) {
        if (note.isBlank()) { say("Tell me what to remember."); return }
        val previous = prefs.getString("notes", "") ?: ""
        val updated = (previous + "\n" + SimpleDateFormat("MMM d, HH:mm", Locale.ENGLISH).format(Date()) + " · " + note).takeLast(8000)
        prefs.edit().putString("notes", updated.trim()).apply()
        say("Saved your note on this device.")
    }
    private fun openContactDraft(name: String, body: String) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            pendingMessage = name to body
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), permissionContacts)
            return
        }
        val number = JarvisTools.findContactPhone(this, name)
        if (number.isNullOrBlank()) {
            say("I couldn't find $name in your contacts. Check the saved phone number and country code.")
            return
        }
        safeStart(JarvisTools.whatsappDraft(number, body), "WhatsApp draft for $name. Tap Send to confirm")
    }
    private fun askAI(question: String) {
        if (JarvisTools.aiKey(this).isBlank()) {
            say("To answer general questions, save a Gemini API key in Jarvis settings.")
            return
        }
        status.text = "ASKING AI..."
        transcript.text = "Thinking..."
        Thread {
            val answer = JarvisTools.askGemini(this, question)
            runOnUiThread { if (!isFinishing && !isDestroyed) say(answer) }
        }.start()
    }
    private fun execute(raw: String) {
        val original = raw.trim()
        val command = original.lowercase(Locale.ENGLISH).removePrefix("hey jarvis ").removePrefix("jarvis ").trim()
        status.text = "PROCESSING COMMAND"
        when {
            JarvisTools.messageRequest(command) != null -> {
                val (who, body) = JarvisTools.messageRequest(command)!!
                openContactDraft(who, body)
            }
            command.startsWith("ask ") || command.startsWith("explain ") ||
                command.startsWith("tell me ") || command.startsWith("who is ") ||
                command.startsWith("what is ") || command.startsWith("why ") ||
                command.startsWith("how ") -> askAI(original)
            command == "unlock phone" || command == "unlock my phone" ->
                say("I cannot bypass Android's PIN or biometrics. Unlock using your normal phone security.")
            command == "help" || command == "commands" -> say("You can ask me to open WhatsApp, YouTube, Chrome, Gmail or Maps, turn the flashlight on or off, change volume, show battery status, open Wi-Fi and Bluetooth settings, set an alarm, search the web, dial a number, compose a text or save notes.")
            "flashlight" in command || "torch" in command -> toggleTorch(!("off" in command))
            command == "battery" || "battery status" in command || "battery percentage" in command -> battery()
            command == "volume up" || command == "increase volume" -> changeVolume(AudioManager.ADJUST_RAISE)
            command == "volume down" || command == "decrease volume" -> changeVolume(AudioManager.ADJUST_LOWER)
            command.startsWith("open wifi") || command.startsWith("wifi settings") || command == "turn on wifi" || command == "turn off wifi" -> safeStart(Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi settings")
            command.startsWith("open bluetooth") || command.startsWith("bluetooth settings") || command == "turn on bluetooth" || command == "turn off bluetooth" -> safeStart(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth settings")
            command == "open settings" -> safeStart(Intent(Settings.ACTION_SETTINGS), "device settings")
            command == "open camera" || command == "camera" -> safeStart(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "camera")
            command.startsWith("open ") -> {
                val name = command.removePrefix("open ")
                val intent = JarvisTools.appIntent(this, name)
                if (intent != null) safeStart(intent, name) else openApp(name)
            }
            command.startsWith("search ") -> searchWeb(original.substring(7))
            command.startsWith("google ") -> searchWeb(original.substring(7))
            command.startsWith("remember ") -> saveNote(original.substring(9))
            command.startsWith("take a note ") -> saveNote(original.substring(12))
            command == "show notes" || command == "read notes" -> say((prefs.getString("notes", "") ?: "").ifBlank { "You don't have saved notes yet." })
            command.startsWith("dial ") || command.startsWith("call ") -> {
                val number = original.substringAfter(' ').filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                if (number.length in 3..18) safeStart(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))), "dialer")
                else say("Please provide a phone number after the word dial. I'll open the dialer for your confirmation.")
            }
            command.startsWith("text ") || command.startsWith("message ") -> safeStart(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")), "messages composer")
            command.startsWith("alarm") || command.startsWith("set alarm") -> safeStart(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_SKIP_UI, false), "alarm setup")
            command.startsWith("timer") || command.startsWith("set timer") -> safeStart(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_SKIP_UI, false), "timer setup")
            command.contains("time") -> say("It is " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()))
            command.contains("date") || command.contains("day") -> say("Today is " + SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date()))
            command == "hello" || command == "hi" || command == "hey" -> say("Hello. Jarvis Nord is online. How can I help?")
            else -> {
                if (JarvisTools.aiKey(this).isNotBlank()) askAI(original)
                else say("Unknown phone command. " + JarvisTools.supportList())
            }
        }
    }
    override fun onDestroy() {
        speech?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}