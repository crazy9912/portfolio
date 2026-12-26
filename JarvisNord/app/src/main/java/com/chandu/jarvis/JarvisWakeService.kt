package com.chandu.jarvis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * User-enabled, visible microphone foreground service.
 *
 * SpeechRecognizer is session-based, not a guaranteed continuous hotword engine.
 * The app restarts sessions when recognition completes. Screen-off and OEM battery
 * management may pause it. Users can stop through the persistent notification.
 */
class JarvisWakeService : Service(), TextToSpeech.OnInitListener {
    companion object {
        const val ACTION_START = "com.chandu.jarvis.START_HANDSFREE"
        const val ACTION_STOP = "com.chandu.jarvis.STOP_HANDSFREE"
        private const val CHANNEL = "jarvis_listener_v1"
        private const val NOTIFICATION_ID = 4101
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var readyToSpeak = false
    private var active = false
    private var isSpeaking = false
    private var awaitingCommand = false
    private var restartCount = 0
    private var pending = false
    private var overlay: TextView? = null
    private var manager: WindowManager? = null
    private var torchOn = false
    private val notes by lazy { getSharedPreferences("jarvis_notes", Context.MODE_PRIVATE) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
        manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEverything()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (active) return START_NOT_STICKY
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
                    !Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                try {
                    startForeground(NOTIFICATION_ID, notification())
                    active = true
                    showBubble()
                    postStatus("● WAITING FOR HEY JARVIS")
                    listen(600)
                } catch (_: Exception) {
                    stopEverything()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL, "Jarvis hands-free microphone",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Visible microphone activity. Tap Stop to end Hey Jarvis mode." }
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
    }

    private fun notification(): Notification {
        val launch = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, JarvisWakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jarvis Nord · Microphone active")
            .setContentText("Say Hey Jarvis. Tap Stop to stop listening.")
            .setContentIntent(launch)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop).build())
            .build()
    }

    private fun bubbleBackground(): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(Color.rgb(14, 45, 56))
        setStroke(dp(2), Color.rgb(103, 232, 197))
    }
    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun showBubble() {
        if (!Settings.canDrawOverlays(this) || overlay != null) return
        val view = TextView(this).apply {
            text = "J"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(103, 232, 197))
            background = bubbleBackground()
            setOnClickListener {
                try {
                    startActivity(Intent(this@JarvisWakeService, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                } catch (_: Exception) { }
            }
            contentDescription = "Jarvis active. Tap to open assistant."
        }
        val params = WindowManager.LayoutParams(
            dp(56), dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(14)
        }
        try {
            manager?.addView(view, params)
            overlay = view
        } catch (_: Exception) {
            // Some OEM overlays are blocked. Notification still provides stop control.
        }
    }

    private fun postStatus(message: String) {
        handler.post { overlay?.contentDescription = message }
    }

    private fun listen(delay: Long = 500) {
        if (!active || isSpeaking || pending) return
        pending = true
        handler.postDelayed({
            pending = false
            if (!active || isSpeaking) return@postDelayed
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                speak("Android speech recognition is unavailable. Install a supported speech provider.", false)
                stopEverything()
                stopSelf()
                return@postDelayed
            }
            recognizer?.cancel()
            recognizer?.destroy()
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        postStatus("Listening for Hey Jarvis")
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                    override fun onError(error: Int) {
                        if (!active) return
                        restartCount = (restartCount + 1).coerceAtMost(6)
                        val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                                          error == SpeechRecognizer.ERROR_CLIENT) 1600L else 500L
                        listen((backoff * restartCount).coerceAtMost(6000L))
                    }
                    override fun onResults(results: Bundle?) {
                        if (!active) return
                        restartCount = 0
                        val recognized = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()?.trim().orEmpty()
                        process(recognized)
                    }
                })
                val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                try { startListening(request) }
                catch (_: Exception) { handler.postDelayed({ listen(2000) }, 1000) }
            }
        }, delay)
    }

    private fun process(raw: String) {
        if (!active) return
        val spoken = raw.lowercase(Locale.ENGLISH).trim()
        val wake = Regex("\\b(?:hey\\s+)?jarvis\\b")
        val match = wake.find(spoken)
        if (match != null) {
            val command = spoken.substring(match.range.last + 1).trim()
            awaitingCommand = command.isEmpty()
            if (awaitingCommand) speak("Yes?") else execute(command)
            return
        }
        if (awaitingCommand && spoken.isNotBlank()) {
            awaitingCommand = false
            execute(spoken)
        } else listen()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            readyToSpeak = (tts?.setLanguage(Locale.ENGLISH) ?: TextToSpeech.LANG_NOT_SUPPORTED) >= 0
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { handler.post { isSpeaking = false; listen(700) } }
                @Deprecated("Deprecated in Android")
                override fun onError(utteranceId: String?) { handler.post { isSpeaking = false; listen(900) } }
            })
        }
    }

    private fun speak(message: String, resume: Boolean = true) {
        if (!active) return
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        isSpeaking = true
        postStatus(message)
        if (!readyToSpeak) {
            isSpeaking = false
            if (resume) listen(900)
            return
        }
        val result = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis-" + System.nanoTime())
        if (result == TextToSpeech.ERROR) {
            isSpeaking = false
            if (resume) listen(900)
        }
    }

    private fun launch(intent: Intent, name: String) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            speak("Opening $name.")
        } catch (_: Exception) {
            speak("Android blocked opening $name in the background. Tap the Jarvis bubble and try again.")
        }
    }

    private fun torch(enable: Boolean) {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            speak("Please open Jarvis and allow camera permission for the flashlight.")
            return
        }
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: run { speak("Flashlight unavailable."); return }
            cm.setTorchMode(id, enable)
            torchOn = enable
            speak(if (enable) "Flashlight on." else "Flashlight off.")
        } catch (_: Exception) { speak("The flashlight is busy or unavailable.") }
    }

    private fun askAI(question: String) {
        if (JarvisTools.aiKey(this).isBlank()) {
            speak("AI is not configured. Open Jarvis and add your Gemini key.")
            return
        }
        isSpeaking = true
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        postStatus("ASKING GEMINI")
        Thread {
            val result = JarvisTools.askGemini(this, question)
            handler.post {
                if (!active) return@post
                isSpeaking = false
                speak(result)
            }
        }.start()
    }

    private fun draftMessage(recipient: String, message: String) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            speak("Allow Contacts permission in Jarvis first, then try again.")
            return
        }
        val number = JarvisTools.findContactPhone(this, recipient)
        if (number.isNullOrBlank()) {
            speak("I couldn't find that saved contact. Open Jarvis to check the name and number.")
            return
        }
        launch(JarvisTools.whatsappDraft(number, message), "WhatsApp draft for $recipient. Review and tap Send to confirm")
    }

    private fun execute(cmd: String) {
        val c = cmd.lowercase(Locale.ENGLISH)
        when {
            JarvisTools.messageRequest(cmd) != null -> {
                val (recipient, body) = JarvisTools.messageRequest(cmd)!!
                draftMessage(recipient, body)
            }
            c == "unlock" || c.contains("unlock my phone") || c.contains("unlock phone") ->
                speak("Android requires your PIN or biometric verification to unlock the screen.")
            c.startsWith("ask ") || c.startsWith("explain ") || c.startsWith("tell me ") ||
                c.startsWith("who is ") || c.startsWith("what is ") ||
                c.startsWith("why ") || c.startsWith("how ") -> askAI(cmd)

            c.contains("flashlight") || c.contains("torch") -> torch(!c.contains("off"))
            c == "battery" || c.contains("battery status") -> {
                val level = (getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
                    .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                speak(if (level in 0..100) "Battery is at $level percent." else "Battery data unavailable.")
            }
            c == "volume up" || c == "increase volume" -> {
                (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                    .adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                speak("Volume increased.")
            }
            c == "volume down" || c == "decrease volume" -> {
                (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                    .adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                speak("Volume decreased.")
            }
            c.contains("wifi") || c.contains("wi-fi") ->
                launch(Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi settings")
            c.contains("bluetooth") -> launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth settings")
            c == "open settings" -> launch(Intent(Settings.ACTION_SETTINGS), "settings")
            c.startsWith("open ") -> {
                val name = c.removePrefix("open ").trim()
                val appIntent = JarvisTools.appIntent(this, name)
                if (appIntent != null) launch(appIntent, name)
                else speak("I couldn't find $name. Use the Jarvis main screen or verify the app is installed.")
            }
            c.startsWith("search ") -> launch(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=" + Uri.encode(c.removePrefix("search ")))), "search")
            c == "time" || c.contains("what time") ->
                speak("It is " + SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date()))
            c.contains("date") || c.contains("what day") ->
                speak("Today is " + SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date()))
            c.startsWith("remember ") -> {
                val previous = notes.getString("notes", "").orEmpty()
                notes.edit().putString("notes", (previous + "\n" + c.removePrefix("remember ")).takeLast(8000)).apply()
                speak("Saved your note.")
            }
            c == "stop listening" || c == "goodbye" || c == "go offline" -> {
                speak("Going offline.", false)
                handler.postDelayed({ stopEverything(); stopSelf() }, 1300)
            }
            c == "hello" || c == "hi" -> speak("Hello. I'm listening.")
            c == "help" -> speak("Try open WhatsApp, battery status, volume up, flashlight on, open Wi-Fi settings, search for something, or say go offline.")
            else -> if (JarvisTools.aiKey(this).isNotBlank()) askAI(cmd) else speak("Unknown command. " + JarvisTools.supportList())
        }
    }

    private fun stopEverything() {
        active = false
        handler.removeCallbacksAndMessages(null)
        try { recognizer?.cancel(); recognizer?.destroy() } catch (_: Exception) {}
        recognizer = null
        try { if (overlay != null) manager?.removeView(overlay) } catch (_: Exception) {}
        overlay = null
        tts?.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopEverything()
        tts?.shutdown()
        super.onDestroy()
    }
}
