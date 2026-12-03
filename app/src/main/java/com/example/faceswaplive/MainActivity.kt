package com.example.faceswaplive

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection as MlKitFaceDetection
import com.google.mlkit.vision.face.FaceDetector as MlKitFaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private const val REQUEST_CODE_PERMISSIONS = 10
private const val REQUEST_CODE_PICK_IMAGE = 20
private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)

class MainActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private var sourceBitmap: Bitmap? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var isSwapping = false

    // ML Kit detector (works on main branch; ONNX pipeline integration pending model download)
    private lateinit var mlKitDetector: MlKitFaceDetector

    // Activity Result APIs
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            startCamera()
        } else {
            Toast.makeText(this, "Camera permission required", Toast.LENGTH_LONG).show()
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            loadSourceFace(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        mlKitDetector = MlKitFaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .build()
        )

        // Build UI
        val root = FrameLayout(this)
        root.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )

        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(previewView)

        // Control panel (bottom)
        val controls = LinearLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { gravity = 0x800055 }
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
        }

        val title = TextView(this).apply {
            text = "FaceSwap Live (ONNX)"
            textSize = 24f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = android.view.Gravity.CENTER
        }
        controls.addView(title)

        val status = TextView(this).apply {
            text = "ONNX models not downloaded — using ML Kit demo mode"
            textSize = 12f
            setTextColor(0xFFFFFF00.toInt())
            gravity = android.view.Gravity.CENTER
        }
        controls.addView(status)

        val btnPick = Button(this).apply {
            text = "Pick Source Face"
            setOnClickListener { pickImageLauncher.launch("image/*") }
        }
        controls.addView(btnPick)

        val btnSwap = Button(this).apply {
            text = "Start Swap (Demo)"
            setOnClickListener {
                isSwapping = !isSwapping
                text = if (isSwapping) "Stop Swap" else "Start Swap (Demo)"
                status.text = if (isSwapping) "Demo swap active" else "Paused"
            }
        }
        controls.addView(btnSwap)

        val        btnModels = Button(this@MainActivity).apply {
            text = "Download ONNX Models (~739 MB)"
            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "Models download from HuggingFace on first launch. " +
                        "See ModelDownloader.kt for URLs.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        controls.addView(btnModels)

        val btnPerm = Button(this).apply {
            text = "Request Camera Permission"
            setOnClickListener {
                if (allPermissionsGranted()) {
                    startCamera()
                } else {
                    requestPermissionLauncher.launch(REQUIRED_PERMISSIONS)
                }
            }
        }
        controls.addView(btnPerm)

        root.addView(controls)
        setContentView(root)

        // Check permissions
        if (allPermissionsGranted()) {
            startCamera()
        } else {
            requestPermissionLauncher.launch(REQUIRED_PERMISSIONS)
        }
    }

    private fun allPermissionsGranted(): Boolean {
        return REQUIRED_PERMISSIONS.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun loadSourceFace(uri: Uri) {
        try {
            val bitmap = MediaStore.Images.Media.getBitmap(contentResolver, uri)
            val scaled = scaleDownBitmap(bitmap, 512)
            sourceBitmap = scaled
            Toast.makeText(this, "Source face loaded", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e("FaceSwap", "Failed to load source image", e)
            Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show()
        }
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / max(width, height)
        return Bitmap.createScaledBitmap(
            bitmap,
            (width * scale).toInt(),
            (height * scale).toInt(),
            true
        )
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()

                val preview = androidx.camera.core.Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val imageAnalyzer = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                imageAnalyzer.setAnalyzer(ContextCompat.getMainExecutor(this)) { proxy ->
                    processFrame(proxy)
                    proxy.close()
                }

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                cameraProvider?.unbindAll()
                cameraProvider?.bindToLifecycle(
                    this as androidx.lifecycle.LifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalyzer
                )

            } catch (e: Exception) {
                Log.e("FaceSwap", "Failed to bind camera", e)
                Toast.makeText(this, "Camera error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processFrame(proxy: ImageProxy) {
        val image = proxy.image ?: return
        val rotation = proxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(image, rotation)

        mlKitDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (faces.isNotEmpty() && isSwapping) {
                    // Demo mode: ML Kit detection works; ONNX neural swap
                    // requires model files downloaded via ModelDownloader
                }
            }
            .addOnFailureListener { e ->
                Log.e("FaceSwap", "ML Kit detection failed", e)
            }
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}
