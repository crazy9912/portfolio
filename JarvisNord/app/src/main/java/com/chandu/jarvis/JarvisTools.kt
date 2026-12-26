package com.chandu.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** All external app actions require the usual Android confirmations and system permissions. */
object JarvisTools {
    private val packages = mapOf(
        "whatsapp" to "com.whatsapp",
        "phonepe" to "com.phonepe.app",
        "google pay" to "com.google.android.apps.nbu.paisa.user",
        "gpay" to "com.google.android.apps.nbu.paisa.user",
        "paytm" to "net.one97.paytm",
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "spotify" to "com.spotify.music",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "instagram" to "com.instagram.android",
        "telegram" to "org.telegram.messenger",
        "files" to "com.google.android.documentsui"
    )
    fun appIntent(context: Context, name: String): Intent? {
        val key = name.lowercase(Locale.ROOT).trim()
        return when(key) {
            "gallery", "photos", "my photos" -> Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            "contacts" -> Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
            "phone", "dialer" -> Intent(Intent.ACTION_DIAL)
            "messages", "sms" -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
            "settings" -> Intent(Settings.ACTION_SETTINGS)
            "camera" -> Intent("android.media.action.IMAGE_CAPTURE")
            else -> {
                val direct = packages[key]?.let { context.packageManager.getLaunchIntentForPackage(it) }
                if (direct != null) direct else {
                    val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val matches = context.packageManager.queryIntentActivities(query, 0)
                    val exact = matches.firstOrNull {
                        it.loadLabel(context.packageManager).toString().trim().equals(name.trim(), true)
                    }
                    val matching = exact ?: matches.firstOrNull {
                        it.loadLabel(context.packageManager).toString().trim().startsWith(name.trim(), true)
                    }
                    matching?.activityInfo?.packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
                }
            }
        }
    }
    fun supportList(): String =
        "Try open gallery, PhonePe, WhatsApp, Instagram, Telegram, YouTube, Gmail, contacts, maps or settings. " +
        "I can prepare WhatsApp drafts to saved contacts, answer questions with your optional Gemini API key, and check battery, time, or volume."

    fun messageRequest(command: String): Pair<String,String>? {
        val match = Regex("(?i)^(?:send|write|compose)\\s+(?:a\\s+)?(?:whatsapp\\s+)?(?:message\\s+)?to\\s+(.+?)\\s+(?:saying|that says|message)\\s+(.+)$")
            .find(command.trim()) ?: return null
        val recipient = match.groupValues[1].trim()
        val message = match.groupValues[2].trim()
        return if (recipient.isBlank() || message.isBlank()) null else recipient to message
    }
    fun findContactPhone(context: Context, name: String): String? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            return null
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val columns = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val cursor = context.contentResolver.query(
            uri, columns,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + name + "%"), null
        ) ?: return null
        cursor.use {
            val idx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            if (idx < 0 || !it.moveToFirst()) return null
            return it.getString(idx)?.filter { ch -> ch.isDigit() || ch == '+' }
        }
    }
    fun whatsappDraft(recipientPhone: String, body: String): Intent {
        val digits = recipientPhone.filter { it.isDigit() }
        return Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + digits + "?text=" + Uri.encode(body)))
    }
    fun aiKey(context: Context): String =
        context.getSharedPreferences("jarvis_ai", Context.MODE_PRIVATE).getString("gemini_key", "").orEmpty()
    fun aiModel(context: Context): String =
        context.getSharedPreferences("jarvis_ai", Context.MODE_PRIVATE)
            .getString("gemini_model", "gemini-2.5-flash").orEmpty().ifBlank { "gemini-2.5-flash" }

    fun askGemini(context: Context, question: String): String {
        val key = aiKey(context).trim()
        if (key.isBlank()) return "AI answers are not configured yet. Open Jarvis and save your own Gemini API key."
        val model = aiModel(context)
        if (!Regex("[a-zA-Z0-9._-]+").matches(model))
            return "Invalid Gemini model identifier. Check your model setting."
        val connection = URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent").openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 12000
            connection.readTimeout = 18000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("x-goog-api-key", key)
            val part = JSONObject().put("text", "You are Jarvis, a concise voice assistant. Answer clearly in 1 to 4 sentences. Do not claim to operate the phone. Question: " + question.take(2000))
            val request = JSONObject().put("contents", JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray().put(part))
            )).put("generationConfig", JSONObject().put("maxOutputTokens", 300))
            connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299)
                return "AI service error " + connection.responseCode + ". Check your key, model and network."
            val result = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val text = result.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                ?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")?.trim().orEmpty()
            text.ifBlank { "No AI response was generated." }.take(1300)
        } catch (_: Exception) {
            "AI request failed. Check your internet connection and Gemini API setup."
        } finally { connection.disconnect() }
    }
}
