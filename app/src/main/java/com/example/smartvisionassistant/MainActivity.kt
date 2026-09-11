package com.example.smartvisionassistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    // UI
    private lateinit var btnOcr: Button
    private lateinit var btnObject: Button
    private lateinit var btnCurrency: Button
    private lateinit var btnVoice: Button
    private lateinit var btnQr: Button

    // TTS
    private lateinit var tts: TextToSpeech

    // Speech recognizer
    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var recognizerIntent: Intent
    private var isListening = false

    companion object {
        private const val AUDIO_REQUEST_CODE = 101
        private const val TAG = "VOICE_ASSIST"
        private const val WAKE_WORD = "hey vision"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // ---- Find views ----
        btnOcr = findViewById(R.id.btnOcr)
        btnObject = findViewById(R.id.btnObject)
        btnCurrency = findViewById(R.id.btnCurrency)
        btnVoice = findViewById(R.id.voiceButton)
        btnQr = findViewById(R.id.qrButton)

        // ---- Button navigation (backup if voice fails) ----
        btnOcr.setOnClickListener {
            startActivity(Intent(this, OcrActivity::class.java))
        }

        btnObject.setOnClickListener {
            startActivity(Intent(this, ObjectDetectionActivity::class.java))
        }

        btnCurrency.setOnClickListener {
            startActivity(Intent(this, CurrencyDetectionActivity::class.java))
        }

        btnQr.setOnClickListener {
            startActivity(Intent(this, QrScannerActivity::class.java))
        }

        // Voice button -> manual start / stop listening
        btnVoice.setOnClickListener {
            if (isListening) {
                stopListening()
            } else {
                checkAudioPermissionAndStart()
            }
        }

        // ---- Text-to-Speech ----
        tts = TextToSpeech(this, this)

        // ---- Prepare recognizer intent (common config) ----
        recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        // Automatically prepare speech recognizer if permission already granted
        if (hasAudioPermission()) {
            initSpeechRecognizer()
        } else {
            requestAudioPermission()
        }
    }

    // ------------------ Permissions ------------------

    private fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestAudioPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.RECORD_AUDIO),
            AUDIO_REQUEST_CODE
        )
    }

    private fun checkAudioPermissionAndStart() {
        if (hasAudioPermission()) {
            if (speechRecognizer == null) {
                initSpeechRecognizer()
            }
            startListening()
        } else {
            requestAudioPermission()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AUDIO_REQUEST_CODE &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            initSpeechRecognizer()
            startListening()
        } else {
            Toast.makeText(this, "Audio permission needed for voice commands", Toast.LENGTH_LONG)
                .show()
        }
    }

    // ------------------ TTS ------------------

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.US
            tts.speak(
                "Welcome! Tap voice command, then say Hey Vision and your command.",
                TextToSpeech.QUEUE_FLUSH,
                null,
                "welcome"
            )
        }
    }

    // ------------------ Speech Recognizer ------------------

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition not available", Toast.LENGTH_LONG).show()
            return
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    Log.d(TAG, "Ready for speech")
                    vibrateShort()
                    btnVoice.text = "Listening..."
                }

                override fun onBeginningOfSpeech() {
                    Log.d(TAG, "Beginning of speech")
                }

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    Log.d(TAG, "End of speech")
                    btnVoice.text = "Voice Command"
                }

                override fun onError(error: Int) {
                    Log.e(TAG, "Recognizer error: $error")
                    isListening = false
                    btnVoice.text = "Voice Command"
                    // Auto-restart a little later could be added, but not crucial for demo
                }

                override fun onResults(results: Bundle?) {
                    val matches =
                        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.lowercase(Locale.getDefault()) ?: ""
                    Log.d(TAG, "Result: $text")
                    handleVoiceText(text)
                    // For continuous listening, start again:
                    startListening()
                }

                override fun onPartialResults(partialResults: Bundle?) {}

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    private fun startListening() {
        if (speechRecognizer == null) return
        if (isListening) return

        isListening = true
        speechRecognizer?.startListening(recognizerIntent)
    }

    private fun stopListening() {
        isListening = false
        speechRecognizer?.stopListening()
        btnVoice.text = "Voice Command"
    }

    // ------------------ Voice Command Logic ------------------

    private fun handleVoiceText(raw: String) {
        val text = raw.trim()
        if (!text.contains(WAKE_WORD)) {
            // Ignore anything without wake word
            Log.d(TAG, "Wake word not detected in: $text")
            return
        }

        vibrateShort()

        // Part after "hey vision"
        val command = text.substringAfter(WAKE_WORD).trim()
        Log.d(TAG, "Command part: $command")

        when {
            command.contains("read", true) ||
                    command.contains("text", true) ||
                    command.contains("ocr", true) -> {
                speakAndOpen("Opening text reader.", OcrActivity::class.java)
            }

            command.contains("object", true) ||
                    command.contains("detect", true) -> {
                speakAndOpen("Opening object detection.", ObjectDetectionActivity::class.java)
            }

            command.contains("currency", true) ||
                    command.contains("money", true) ||
                    command.contains("note", true) -> {
                speakAndOpen("Opening currency detection.", CurrencyDetectionActivity::class.java)
            }

            command.contains("qr", true) ||
                    command.contains("code", true) ||
                    command.contains("scan", true) -> {
                speakAndOpen("Opening QR scanner.", QrScannerActivity::class.java)
            }

            command.contains("exit", true) ||
                    command.contains("close", true) ||
                    command.contains("back", true) -> {
                tts.speak("Closing the app. Goodbye!", TextToSpeech.QUEUE_FLUSH, null, "exit")
                finish()
            }

            else -> {
                tts.speak(
                    "I heard $command. Please say read text, object detection, currency, scan QR, or exit.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "unknown"
                )
            }
        }
    }

    private fun speakAndOpen(message: String, activityClass: Class<*>) {
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "open")
        startActivity(Intent(this, activityClass))
    }

    // ------------------ Helpers ------------------

    private fun vibrateShort() {
        val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(
                VibrationEffect.createOneShot(
                    150,
                    VibrationEffect.DEFAULT_AMPLITUDE
                )
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(150)
        }
    }

    override fun onResume() {
        super.onResume()
        // Optional: auto-start listening when main screen appears
        if (hasAudioPermission()) {
            if (speechRecognizer == null) {
                initSpeechRecognizer()
            }
            startListening()
        }
    }

    override fun onPause() {
        super.onPause()
        stopListening()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts.stop()
        tts.shutdown()
    }
}
