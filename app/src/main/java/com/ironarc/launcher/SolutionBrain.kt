package com.ironarc.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class SolutionBrain(
    private val context: Context,
    private val config: AuraConfig,
    private val listener: Listener
) : TextToSpeech.OnInitListener {

    interface Listener {
        fun onStateChanged(state: State, statusText: String)
        fun onResponse(userText: String, replyText: String)
        fun onSwitchTheme(theme: HeroTheme)
        fun onToggleFlashlight(turnOn: Boolean?)
        fun onLaunchAppByName(appName: String): Boolean
        fun onOpenControlDeck()
    }

    enum class State {
        IDLE,
        PASSIVE_WAKE,
        LISTENING,
        THINKING,
        SPEAKING
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var currentState = State.IDLE
    private var isManualListen = false
    private var destroyed = false

    // Rolling conversation history (last 16 messages)
    private val chatHistory = mutableListOf<Pair<String, String>>() // ("user"|"model", text)

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            tts?.setPitch(0.92f)
            tts?.setSpeechRate(1.06f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    setState(State.SPEAKING, "SOLUTION: Speaking...")
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        if (config.handsFreeEnabled && !destroyed) {
                            startPassiveWakeListening()
                        } else {
                            setState(State.IDLE, "SOLUTION Standby")
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onDone(utteranceId)
                }
            })
            ttsReady = true
        }
    }

    private fun setState(state: State, statusText: String) {
        currentState = state
        mainHandler.post { listener.onStateChanged(state, statusText) }
    }

    fun startManualListening() {
        isManualListen = true
        tts?.stop()
        startRecognizer(State.LISTENING, "SOLUTION: Listening...")
    }

    fun startPassiveWakeListening() {
        if (!config.handsFreeEnabled || destroyed) return
        if (currentState == State.SPEAKING || currentState == State.THINKING) return
        isManualListen = false
        startRecognizer(State.PASSIVE_WAKE, "Hands-Free: Say \"Solution\"...")
    }

    fun stopListening() {
        isManualListen = false
        mainHandler.post {
            try {
                recognizer?.stopListening()
                recognizer?.cancel()
            } catch (_: Exception) {}
            setState(State.IDLE, "SOLUTION Standby")
        }
    }

    private fun startRecognizer(targetState: State, statusText: String) {
        mainHandler.post {
            if (destroyed || !SpeechRecognizer.isRecognitionAvailable(context)) {
                setState(State.IDLE, "Voice recognition unavailable")
                return@post
            }
            try {
                recognizer?.destroy()
                recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(createRecognitionListener())
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                setState(targetState, statusText)
                recognizer?.startListening(intent)
            } catch (_: Exception) {
                setState(State.IDLE, "Mic error")
            }
        }
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                if (spoken.isEmpty()) {
                    restartIfHandsFree()
                    return
                }

                if (isManualListen) {
                    isManualListen = false
                    processInput(spoken)
                } else {
                    val lower = spoken.lowercase(Locale.ROOT)
                    if (lower.contains("solution")) {
                        val command = lower.substringAfter("solution").trim()
                        if (command.isEmpty()) {
                            speak("At your service, Aura. What do you need?")
                            mainHandler.postDelayed({ startManualListening() }, 1800L)
                        } else {
                            processInput(command)
                        }
                    } else {
                        restartIfHandsFree()
                    }
                }
            }

            override fun onError(error: Int) {
                if (isManualListen) {
                    isManualListen = false
                    setState(State.IDLE, "SOLUTION Standby")
                }
                restartIfHandsFree(delayMs = 900L)
            }
        }
    }

    private fun restartIfHandsFree(delayMs: Long = 400L) {
        if (config.handsFreeEnabled && !destroyed && currentState != State.SPEAKING && currentState != State.THINKING) {
            mainHandler.postDelayed({ startPassiveWakeListening() }, delayMs)
        }
    }

    fun processInput(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty()) return
        val lower = text.lowercase(Locale.ROOT)

        // 1. Instant local memory save
        if (lower.startsWith("remember that ") || lower.startsWith("remember ")) {
            val fact = text.replaceFirst(Regex("(?i)^remember\\s+(that\\s+)?"), "").trim()
            if (fact.isNotEmpty()) {
                config.addMemory(fact)
                deliverReply(text, "Stored in permanent memory, Aura: $fact.")
                return
            }
        }

        // 2. Instant local theme switching
        val themeMatch = when {
            lower.contains("doom") -> HeroTheme.DOOMSDAY
            lower.contains("thor") -> HeroTheme.THOR
            lower.contains("spider") -> HeroTheme.SPIDERMAN
            lower.contains("captain") -> HeroTheme.CAPTAIN
            lower.contains("iron man") || lower.contains("stark") -> HeroTheme.IRONMAN
            lower.contains("panda") || lower.contains("kung fu") -> HeroTheme.KUNG_FU_PANDA
            else -> null
        }
        if (themeMatch != null && (lower.contains("theme") || lower.contains("switch") || lower.contains("mode") || lower.contains("activate"))) {
            mainHandler.post { listener.onSwitchTheme(themeMatch) }
            deliverReply(text, "Switching interface to ${themeMatch.displayName}, Aura.")
            return
        }

        // 3. Instant flashlight control
        if (lower.contains("flashlight") || lower.contains("torch")) {
            val turnOn = when {
                lower.contains("on") -> true
                lower.contains("off") -> false
                else -> null
            }
            mainHandler.post { listener.onToggleFlashlight(turnOn) }
            val reply = when (turnOn) {
                true -> "Flashlight engaged."
                false -> "Flashlight disengaged."
                null -> "Toggling flashlight now."
            }
            deliverReply(text, reply)
            return
        }

        // 4. Instant Control Deck
        if (lower.contains("control deck") || lower.contains("open settings")) {
            mainHandler.post { listener.onOpenControlDeck() }
            deliverReply(text, "Opening the Control Deck.")
            return
        }

        // 5. Instant App Launcher ("open <app>")
        if (lower.startsWith("open ") || lower.startsWith("launch ")) {
            val targetApp = text.replaceFirst(Regex("(?i)^(open|launch)\\s+"), "").trim()
            if (targetApp.isNotEmpty()) {
                val launched = listener.onLaunchAppByName(targetApp)
                if (launched) {
                    deliverReply(text, "Launching $targetApp, Aura.")
                } else {
                    deliverReply(text, "I couldn't locate an app named $targetApp on this device.")
                }
                return
            }
        }

        // 6. Conversational AI (Gemini API with Permanent + Rolling Memory)
        val apiKey = config.solutionApiKey
        if (apiKey.isEmpty()) {
            deliverReply(
                text,
                "My cloud link isn't configured yet, Aura. Add your Gemini API key in the Control Deck to unlock full conversation."
            )
            return
        }

        setState(State.THINKING, "SOLUTION: Thinking...")
        executor.execute {
            val reply = queryGemini(apiKey, text)
            deliverReply(text, reply)
        }
    }

    private fun queryGemini(apiKey: String, userMessage: String): String {
        return try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
            }

            val memories = config.getMemories()
            val memoryBlock = if (memories.isEmpty()) {
                "No saved personal memories yet."
            } else {
                memories.joinToString("\n") { "- $it" }
            }

            val systemPrompt = """
                You are SOLUTION, a hyper-intelligent personal OS AI assistant built for AURA.
                Speak with the crisp, composed, witty, and loyal tone of J.A.R.V.I.S.
                Keep responses concise (1 to 3 sentences) so they sound natural when spoken aloud.
                Never use markdown asterisks or bullet points in spoken replies.
                Saved memories about AURA:
                $memoryBlock
            """.trimIndent()

            val contents = JSONArray()
            chatHistory.takeLast(14).forEach { (role, msg) ->
                contents.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", msg)))
                )
            }
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            )

            val payload = JSONObject()
                .put(
                    "system_instruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
                .put("contents", contents)

            OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }

            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val root = JSONObject(body)
            val replyText = root
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()

            chatHistory.add("user" to userMessage)
            chatHistory.add("model" to replyText)
            if (chatHistory.size > 16) {
                chatHistory.removeAt(0)
                chatHistory.removeAt(0)
            }

            replyText
        } catch (e: Exception) {
            "I hit a connection snag reaching my cloud core, Aura. Check your internet or API key."
        }
    }

    private fun deliverReply(userText: String, replyText: String) {
        mainHandler.post {
            listener.onResponse(userText, replyText)
            speak(replyText)
        }
    }

    fun speak(text: String) {
        if (!ttsReady) {
            setState(State.IDLE, "SOLUTION Standby")
            return
        }
        val clean = text.replace("*", "").replace("#", "").trim()
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "sol_${System.currentTimeMillis()}")
    }

    fun destroy() {
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        try {
            recognizer?.destroy()
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {}
        executor.shutdownNow()
    }
}
