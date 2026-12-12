package com.openjarvis.android

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        tts = TextToSpeech(this) {}
        requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.RECORD_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS), 0)
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("digest", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DigestWorker>(24, TimeUnit.HOURS).build())
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { Surface { Chat { tts?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "j") } } } }
    }
    override fun onDestroy() { tts?.shutdown(); super.onDestroy() }
}

@Composable
fun Chat(speak: (String) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }; var tools by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }

    fun ask(label: String?, job: suspend () -> String) {
        if (busy) return; busy = true; label?.let { msgs.add(true to it) }
        scope.launch {
            val a = try { job() } catch (e: Exception) { "Error: ${e.message}" }
            msgs.add(false to a); busy = false; speak(a)
        }
    }
    fun send(q: String) { if (q.isBlank()) return; input = ""
        ask(q) { val e = Jarvis.engine(ctx)
            if (tools) ReActAgent(e, Jarvis.tools(ctx)).run(q) else e.generate(q) } }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(::send) }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Jarvis", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            FilterChip(selected = tools, onClick = { tools = !tools }, label = { Text("Tools") })
            TextButton(onClick = { ask(null) { Jarvis.digest(ctx) } }) { Text("Digest") }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(msgs) { (me, t) -> Text(if (me) "You: $t" else t,
                color = if (me) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(vertical = 6.dp)) }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Ask Jarvis…") })
            TextButton(onClick = { mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }) { Text("Mic") }
            Button(onClick = { send(input) }) { Text("Send") }
        }
    }
}
