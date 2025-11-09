package com.example.couple_guard_child

import android.content.Context
import android.util.Log
import android.os.Handler
import android.os.Looper
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import android.view.ViewGroup

object CameraUtils {

    private const val TAG = "CameraUtils"
    private var cameraExecutor: ExecutorService? = null

    fun capturePhoto(
        frontCamera: Boolean,
        context: Context,
        callback: (File?) -> Unit
    ) {
        try {
            val mainHandler = Handler(Looper.getMainLooper())
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

            cameraProviderFuture.addListener({

                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder().build()

                // Gunakan PreviewView untuk surfaceProvider
                val previewView = PreviewView(context)
                previewView.layoutParams = ViewGroup.LayoutParams(1, 1) // ukuran 1x1 px
                previewView.alpha = 0f // invisible
                if (context is android.app.Activity) {
                    context.addContentView(previewView, previewView.layoutParams)
                }

                preview.setSurfaceProvider(previewView.surfaceProvider)

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                val cameraSelector = if (frontCamera)
                    CameraSelector.DEFAULT_FRONT_CAMERA
                else
                    CameraSelector.DEFAULT_BACK_CAMERA

                // Bind lifecycle
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    context as LifecycleOwner,
                    cameraSelector,
                    preview,
                    imageCapture
                )

                // File output
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val fileName = "CAM_${if (frontCamera) "FRONT" else "BACK"}_$timestamp.jpg"
                val photoFile = File(context.cacheDir, fileName)

                Log.i(TAG, "📸 Capturing photo to: ${photoFile.absolutePath}")

                // Executor
                cameraExecutor = Executors.newSingleThreadExecutor()
                imageCapture.takePicture(
                    ImageCapture.OutputFileOptions.Builder(photoFile).build(),
                    cameraExecutor!!,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            Log.i(TAG, "✅ Photo captured successfully: ${photoFile.absolutePath}")
                            mainHandler.post {
                                callback(photoFile)
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Log.e(TAG, "❌ Capture failed: ${exception.message}", exception)
                            mainHandler.post {
                                callback(null)
                            }
                        }
                    }
                )

            }, ContextCompat.getMainExecutor(context))

        } catch (e: Exception) {
            Log.e(TAG, "❌ Exception in capturePhoto: ${e.message}", e)
            callback(null)
        }
    }

    fun shutdown() {
        cameraExecutor?.shutdown()
    }
}
