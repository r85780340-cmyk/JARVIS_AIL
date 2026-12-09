package com.raju.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private lateinit var jarvis: Jarvis
    private var recognizer: SpeechRecognizer? = null
    private val messages = mutableStateListOf<Pair<Boolean, String>>()
    private var listening by mutableStateOf(false)
    private var thinking by mutableStateOf(false)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        jarvis = Jarvis(this)
        tts = TextToSpeech(this, this)
        permLauncher.launch(
            arrayOf(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS
            )
        )
        messages.add(false to "नमस्ते राजू, मैं JARVIS हूँ। माइक दबाकर बोलो।")
        setContent { JarvisUI() }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale("hi", "IN")
            speak("नमस्ते राजू, मैं जार्विस हूँ")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
        recognizer?.destroy()
    }

    private fun speak(t: String) {
        tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    private fun reply(t: String) {
        messages.add(false to t)
        speak(t)
    }

    private fun process(input: String) {
        if (input.isBlank()) return
        messages.add(true to input)
        val local = try {
            jarvis.handle(input)
        } catch (e: Exception) {
            "दिक्कत आई: ${e.message}"
        }
        if (local != null) {
            reply(local)
            return
        }
        val key = getSharedPreferences("jarvis", MODE_PRIVATE).getString("key", "") ?: ""
        if (key.isBlank()) {
            reply("AI जवाब के लिए ऊपर सेटिंग में API key डालो।")
            return
        }
        thinking = true
        Thread {
            val ans = jarvis.askAI(input, key)
            runOnUiThread {
                thinking = false
                reply(ans)
            }
        }.start()
    }

    private fun onMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        startListening()
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            reply("इस फोन में स्पीच रिकग्निशन उपलब्ध नहीं है।")
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(e: Int) { listening = false }
            override fun onResults(r: Bundle?) {
                listening = false
                val list = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!list.isNullOrEmpty()) process(list[0])
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        recognizer?.startListening(i)
    }

    @Composable
    private fun JarvisUI() {
        val cyan = Color(0xFF00E5FF)
        val bg = Color(0xFF05080F)
        var text by remember { mutableStateOf("") }
        var showKey by remember { mutableStateOf(false) }
        var keyText by remember { mutableStateOf("") }
        val listState = rememberLazyListState()
        LaunchedEffect(messages.size) {
            if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
        }
        Column(Modifier.fillMaxSize().background(bg).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "J.A.R.V.I.S", color = cyan, fontSize = 24.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { keyText = ""; showKey = true }) {
                    Icon(Icons.Filled.Settings, "Settings", tint = cyan)
                }
            }
            Text(
                if (listening) "सुन रहा हूँ..." else if (thinking) "सोच रहा हूँ..." else "तैयार",
                color = Color.Gray, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(messages.size) { idx ->
                    val m = messages[idx]
                    val isUser = m.first
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isUser) Color(0xFF0B3A4A) else Color(0xFF111A2B),
                            border = BorderStroke(1.dp, cyan.copy(alpha = 0.4f)),
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Text(m.second, color = Color.White, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("कुछ भी पूछो या कमांड दो") },
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = cyan,
                        unfocusedBorderColor = cyan.copy(alpha = 0.4f),
                        cursorColor = cyan
                    )
                )
                IconButton(onClick = { process(text); text = "" }) {
                    Icon(Icons.Filled.Send, "Send", tint = cyan)
                }
                IconButton(
                    onClick = { onMic() },
                    modifier = Modifier.size(52.dp).clip(CircleShape)
                        .background(if (listening) Color.Red else cyan)
                ) {
                    Icon(Icons.Filled.Mic, "Mic", tint = bg)
                }
            }
        }
        if (showKey) {
            AlertDialog(
                onDismissRequest = { showKey = false },
                title = { Text("Anthropic API key") },
                text = {
                    OutlinedTextField(
                        value = keyText,
                        onValueChange = { keyText = it },
                        placeholder = { Text("sk-ant-...") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        getSharedPreferences("jarvis", MODE_PRIVATE)
                            .edit().putString("key", keyText.trim()).apply()
                        showKey = false
                        reply("API key सेव हो गई")
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { showKey = false }) { Text("Cancel") }
                }
            )
        }
    }
}
