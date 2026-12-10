package com.raju.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Jarvis(private val ctx: Context) {

    private val alias = mapOf(
        "यूट्यूब" to "youtube", "व्हाट्सएप" to "whatsapp", "वॉट्सऐप" to "whatsapp",
        "कैमरा" to "camera", "क्रोम" to "chrome", "सेटिंग" to "settings",
        "सेटिंग्स" to "settings", "गैलरी" to "gallery", "इंस्टाग्राम" to "instagram",
        "गूगल" to "google", "मैप" to "maps", "मैप्स" to "maps",
        "कैलकुलेटर" to "calculator", "घड़ी" to "clock"
    )

    private fun start(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    private fun torch(on: Boolean): String {
        return try {
            val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            cm.setTorchMode(cm.cameraIdList[0], on)
            if (on) "टॉर्च चालू कर दी" else "टॉर्च बंद कर दी"
        } catch (e: Exception) {
            "टॉर्च नहीं चल पाई"
        }
    }

    private fun lookupContact(name: String): String? {
        if (name.isBlank()) return null
        return try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$name%"), null
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    fun handle(raw: String): String? {
        val t = raw.lowercase().trim()
        fun has(vararg k: String) = k.any { t.contains(it) }
        val words = t.split(" ").filter { it.isNotBlank() }

        if (has("torch", "flashlight", "टॉर्च", "टार्च", "फ्लैशलाइट")) {
            return torch(!has("off", "band", "बंद", "बन्द"))
        }
        if (has("wifi", "wi-fi", "वाईफाई", "वाई-फाई")) {
            start(Intent(Settings.ACTION_WIFI_SETTINGS))
            return "वाईफाई सेटिंग खोल रहा हूँ"
        }
        if (has("bluetooth", "ब्लूटूथ")) {
            start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            return "ब्लूटूथ सेटिंग खोल रहा हूँ"
        }
        if (has("volume", "वॉल्यूम", "आवाज")) {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val up = has("up", "badha", "बढ़ा", "बढा", "ज्यादा", "zyada", "increase")
            val dir = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
            return if (up) "वॉल्यूम बढ़ा दिया" else "वॉल्यूम कम कर दिया"
        }
        if (has("कितने बजे", "kitne baje", "टाइम क्या", "समय क्या", "time kya")) {
            val s = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
            return "अभी समय है $s"
        }
        if (has("तारीख", "tarikh", "आज की डेट", "aaj ki date")) {
            val s = SimpleDateFormat("dd MMMM yyyy, EEEE", Locale.getDefault()).format(Date())
            return "आज की तारीख है $s"
        }
        if (has("call", "कॉल", "फोन लगा", "phone lagao")) {
            val stop = setOf("call", "कॉल", "karo", "करो", "kar", "do", "दो", "को", "ko",
                "phone", "फोन", "लगाओ", "lagao", "लगा", "please", "मुझे", "mujhe", "ek", "एक")
            val name = words.filter { it !in stop }.joinToString(" ")
            val digits = t.filter { it.isDigit() }
            val number = if (digits.length >= 6) digits else lookupContact(name)
            if (name.isBlank() && number == null) return "किसे कॉल करूँ?"
            if (number == null) return "$name का नंबर नहीं मिला"
            val granted = ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            val action = if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL
            start(Intent(action, Uri.parse("tel:$number")))
            return "कॉल लगा रहा हूँ"
        }
        if (has("search", "सर्च", "गूगल पर", "google par")) {
            val stop = setOf("search", "सर्च", "karo", "करो", "kar", "do", "दो", "गूगल", "google",
                "पर", "par", "on", "for", "please")
            val q = words.filter { it !in stop }.joinToString(" ")
            if (q.isBlank()) return "क्या सर्च करूँ?"
            val url = "https://www.google.com/search?q=" + URLEncoder.encode(q, "UTF-8")
            start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            return "$q सर्च कर रहा हूँ"
        }
        if (has("open", "खोल", "kholo", "khol", "ओपन", "launch")) {
            val stop = setOf("open", "खोलो", "खोल", "kholo", "khol", "ओपन", "launch", "करो", "karo",
                "kar", "do", "दो", "ऐप", "app", "please", "को", "ko", "the")
            val n = words.filter { it !in stop }.joinToString(" ")
            if (n.isBlank()) return "कौन सा ऐप खोलूँ?"
            val key = alias[n] ?: n
            val pm = ctx.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val hit = pm.queryIntentActivities(main, 0)
                .firstOrNull { it.loadLabel(pm).toString().lowercase().contains(key) }
            val li = hit?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
            if (li == null) return "$n ऐप नहीं मिला"
            start(li)
            return "$n खोल रहा हूँ"
        }
        return null
    }

    fun askAI(q: String, key: String): String {
        return try {
            val sysText = "You are JARVIS, a helpful voice assistant. Reply in the same language the user speaks (Hindi, Hinglish or English). Keep answers short and clear, plain text only."
            val sys = JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysText)))
            val part = JSONObject().put("text", q)
            val content = JSONObject().put("role", "user").put("parts", JSONArray().put(part))
            val body = JSONObject()
            body.put("system_instruction", sys)
            body.put("contents", JSONArray().put(content))
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("content-type", "application/json")
            c.setRequestProperty("x-goog-api-key", key.trim())
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) return "AI error ($code): " + text.take(150)
            val parts = JSONObject(text).optJSONArray("candidates")
                ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    sb.append(parts.getJSONObject(i).optString("text"))
                }
            }
            sb.toString().ifBlank { "कोई जवाब नहीं मिला" }
        } catch (e: Exception) {
            "इंटरनेट या AI में दिक्कत: ${e.message}"
        }
    }
}
