package com.example.faceswaplive

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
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
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlin.math.max
import kotlin.math.min

private const val REQUEST_CODE_PERMISSIONS = 10
private const val REQUEST_CODE_PICK_IMAGE = 20
private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)

class MainActivity : ComponentActivity() {

    private lateinit var faceDetector: FaceDetector
    private var sourceBitmap: Bitmap? = null
    private var sourceFaceBox: RectF? = null

    private lateinit var previewView: PreviewView
    private lateinit var overlayView: FaceSwapOverlay
    private var cameraProvider: ProcessCameraProvider? = null
    private var isSwapping = false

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

        faceDetector = FaceDetection.getClient(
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

        overlayView = FaceSwapOverlay(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(overlayView)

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
            text = "FaceSwap Live"
            textSize = 24f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = android.view.Gravity.CENTER
        }
        controls.addView(title)

        val btnPick = Button(this).apply {
            text = "Pick Source Face"
            setOnClickListener { pickImageLauncher.launch("image/*") }
        }
        controls.addView(btnPick)

        val btnSwap = Button(this).apply {
            text = "Start Swap"
            setOnClickListener {
                isSwapping = !isSwapping
                text = if (isSwapping) "Stop Swap" else "Start Swap"
                overlayView.setSwapping(isSwapping)
                overlayView.setSourceFace(sourceBitmap, sourceFaceBox)
            }
        }
        controls.addView(btnSwap)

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
            detectSourceFace(scaled)
            overlayView.setSourceFace(sourceBitmap, sourceFaceBox)
            Toast.makeText(this, "Source face loaded", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e("FaceSwap", "Failed to load source image", e)
            Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show()
        }
    }

    private fun detectSourceFace(bitmap: Bitmap) {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (faces.isNotEmpty()) {
                    val face = faces[0]
                    sourceFaceBox = RectF(
                        face.boundingBox.left.toFloat(),
                        face.boundingBox.top.toFloat(),
                        face.boundingBox.right.toFloat(),
                        face.boundingBox.bottom.toFloat()
                    )
                    overlayView.setSourceFace(sourceBitmap, sourceFaceBox)
                }
            }
            .addOnFailureListener { e ->
                Log.e("FaceSwap", "Source face detection failed", e)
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
                    overlayView.processFrame(proxy, faceDetector)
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
}

class FaceSwapOverlay(context: android.content.Context) : android.view.View(context) {

    private val boxPaint = Paint().apply {
        color = android.graphics.Color.GREEN
        strokeWidth = 4f
        style = Paint.Style.STROKE
        isAntiAlias = true
    }

    private var sourceBitmap: Bitmap? = null
    private var sourceFaceBox: RectF? = null
    private var currentFaceBox: RectF? = null
    private var isSwapping = false

    fun setSourceFace(bitmap: Bitmap?, box: RectF?) {
        sourceBitmap = bitmap
        sourceFaceBox = box
        postInvalidate()
    }

    fun setSwapping(swapping: Boolean) {
        isSwapping = swapping
        postInvalidate()
    }

    fun processFrame(proxy: androidx.camera.core.ImageProxy, detector: FaceDetector) {
        val image = proxy.image ?: return
        val rotation = proxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(image, rotation)

        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                if (faces.isNotEmpty() && isSwapping) {
                    currentFaceBox = RectF(
                        faces[0].boundingBox.left.toFloat(),
                        faces[0].boundingBox.top.toFloat(),
                        faces[0].boundingBox.right.toFloat(),
                        faces[0].boundingBox.bottom.toFloat()
                    )
                    postInvalidate()
                }
            }
            .addOnFailureListener { e ->
                android.util.Log.e("FaceSwap", "Live detection failed", e)
            }

        proxy.close()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        sourceFaceBox?.let { box ->
            boxPaint.color = android.graphics.Color.GREEN
            canvas.drawRect(box, boxPaint)
        }

        currentFaceBox?.let { box ->
            boxPaint.color = if (isSwapping) android.graphics.Color.CYAN else android.graphics.Color.RED
            canvas.drawRect(box, boxPaint)
        }

        if (isSwapping && sourceBitmap != null && currentFaceBox != null && sourceFaceBox != null) {
            drawSwap(canvas, sourceBitmap!!, sourceFaceBox!!, currentFaceBox!!)
        }
    }

    private fun drawSwap(canvas: Canvas, source: Bitmap, srcBox: RectF, dstBox: RectF) {
        val srcW = srcBox.width()
        val srcH = srcBox.height()
        val dstW = dstBox.width()
        val dstH = dstBox.height()

        if (srcW <= 0f || srcH <= 0f || dstW <= 0f || dstH <= 0f) return

        val scaleX = dstW / srcW
        val scaleY = dstH / srcH
        val scale = min(scaleX, scaleY) * 0.85f

        val matrix = Matrix()
        matrix.postScale(scale, scale)
        matrix.postTranslate(
            dstBox.centerX() - srcBox.centerX() * scale,
            dstBox.centerY() - srcBox.centerY() * scale
        )

        canvas.save()
        canvas.concat(matrix)
        canvas.drawBitmap(source, 0f, 0f, boxPaint)
        canvas.restore()
    }
}
