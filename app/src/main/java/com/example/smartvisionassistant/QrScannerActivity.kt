package com.example.smartvisionassistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

class QrScannerActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var resultText: TextView

    private val CAMERA_REQUEST_CODE = 301
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var isProcessing = false  // Prevents multiple triggers

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_qrscanner)

        previewView = findViewById(R.id.qrPreview)
        resultText = findViewById(R.id.qrResultText)

        resultText.text = "Point QR towards the camera…"

        if (!hasCameraPermission()) requestCameraPermission()
        else startCamera()
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED

    private fun requestCameraPermission() =
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            CAMERA_REQUEST_CODE
        )

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            analysis.setAnalyzer(cameraExecutor) { img ->
                scanBarcode(img)
            }

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                this,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis
            )

        }, ContextCompat.getMainExecutor(this))
    }

    private fun scanBarcode(imageProxy: ImageProxy) {
        if (isProcessing) {
            imageProxy.close()
            return
        }

        val mediaImg = imageProxy.image ?: return imageProxy.close()
        val img = InputImage.fromMediaImage(mediaImg, imageProxy.imageInfo.rotationDegrees)

        BarcodeScanning.getClient()
            .process(img)
            .addOnSuccessListener { barcodes ->
                for (barcode in barcodes) {
                    isProcessing = true
                    val value = barcode.rawValue ?: ""
                    Log.d("QR", "QR value: $value")

                    runOnUiThread {
                        resultText.text = value
                    }

                    openResult(value)
                    break
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun openResult(value: String) {
        when {
            value.startsWith("http") -> {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(value)))
                finish()
            }

            value.startsWith("geo:") || value.contains("maps") -> {
                val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(value))
                mapIntent.setPackage("com.google.android.apps.maps")
                startActivity(mapIntent)
                finish()
            }

            else -> {
                // Keep text on screen — no speaking
                resultText.text = "Scanned: $value"
            }
        }
    }
}
