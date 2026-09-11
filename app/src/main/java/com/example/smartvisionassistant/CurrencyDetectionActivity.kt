package com.example.smartvisionassistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.*

class CurrencyDetectionActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var resultText: TextView
    private lateinit var detectButton: Button
    private lateinit var tts: TextToSpeech

    private val CAMERA_REQUEST_CODE = 501

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_currency_detection)

        previewView = findViewById(R.id.currencyPreview)
        resultText = findViewById(R.id.resultText)
        detectButton = findViewById(R.id.btnDetectCurrency)

        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) {
                tts.language = Locale("en", "IN")
            }
        }

        detectButton.setOnClickListener {
            detectCurrencyFromFrame()
        }

        if (!hasCameraPermission()) {
            requestCameraPermission()
        } else {
            startCamera()
        }
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED

    private fun requestCameraPermission() {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            CAMERA_REQUEST_CODE
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_REQUEST_CODE &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview
            )
        }, ContextCompat.getMainExecutor(this))
    }

    private fun detectCurrencyFromFrame() {
        val bitmap = previewView.bitmap
        if (bitmap == null) {
            resultText.text = "Camera not ready. Try again."
            tts.speak("Camera not ready. Try again.", TextToSpeech.QUEUE_FLUSH, null, null)
            return
        }

        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                val text = visionText.text.uppercase(Locale.ROOT)
                val result = classifyCurrency(text)

                if (result != null) {
                    resultText.text = "Detected: $result"
                    tts.speak(result, TextToSpeech.QUEUE_FLUSH, null, null)
                } else {
                    resultText.text = "Could not identify note"
                    tts.speak(
                        "Could not identify the currency. Please hold the note closer and try again.",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        null
                    )
                }
            }
            .addOnFailureListener {
                resultText.text = "Error detecting currency"
                tts.speak(
                    "Error detecting currency.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    null
                )
            }
    }

    private fun classifyCurrency(text: String): String? {
        // Very simple matching based on typical note text / numbers
        return when {
            text.contains("₹10") || text.contains("TEN RUPEES") || Regex("\\b10\\b").containsMatchIn(text) ->
                "Ten Rupees"

            text.contains("₹20") || text.contains("TWENTY RUPEES") || Regex("\\b20\\b").containsMatchIn(text) ->
                "Twenty Rupees"

            text.contains("₹50") || text.contains("FIFTY RUPEES") || Regex("\\b50\\b").containsMatchIn(text) ->
                "Fifty Rupees"

            text.contains("₹100") || text.contains("ONE HUNDRED RUPEES") || Regex("\\b100\\b").containsMatchIn(text) ->
                "One Hundred Rupees"

            text.contains("₹200") || text.contains("TWO HUNDRED RUPEES") || Regex("\\b200\\b").containsMatchIn(text) ->
                "Two Hundred Rupees"

            text.contains("₹500") || text.contains("FIVE HUNDRED RUPEES") || Regex("\\b500\\b").containsMatchIn(text) ->
                "Five Hundred Rupees"

            text.contains("₹2000") || text.contains("TWO THOUSAND RUPEES") || Regex("\\b2000\\b").containsMatchIn(text) ->
                "Two Thousand Rupees"

            else -> null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }
}
