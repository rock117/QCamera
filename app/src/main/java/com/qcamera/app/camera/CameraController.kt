package com.qcamera.app.camera

import android.content.Context
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.video.AudioConfig
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.Executor

class CameraController(context: Context) {
    private val appContext = context.applicationContext
    private val mainExecutor: Executor = ContextCompat.getMainExecutor(appContext)
    private var recording: Recording? = null

    val previewController: LifecycleCameraController = LifecycleCameraController(appContext).apply {
        setEnabledUseCases(
            CameraController.IMAGE_CAPTURE or CameraController.VIDEO_CAPTURE,
        )
        imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        videoCaptureQualitySelector = QualitySelector.fromOrderedList(
            listOf(Quality.HD, Quality.SD, Quality.LOWEST),
            FallbackStrategy.lowerQualityOrHigherThan(Quality.HD),
        )
        cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
    }

    val isRecording: Boolean
        get() = recording != null

    fun bind(lifecycleOwner: LifecycleOwner) {
        previewController.bindToLifecycle(lifecycleOwner)
    }

    fun unbind() {
        stopRecording()
        previewController.unbind()
    }

    fun toggleLens() {
        val back = previewController.cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA
        previewController.cameraSelector = if (back) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
    }

    fun takePicture(output: File, onDone: (Result<File>) -> Unit) {
        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal =
                previewController.cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA
        }
        val options = ImageCapture.OutputFileOptions.Builder(output)
            .setMetadata(metadata)
            .build()
        previewController.takePicture(
            options,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onDone(Result.success(output))
                }

                override fun onError(exception: ImageCaptureException) {
                    onDone(Result.failure(exception))
                }
            },
        )
    }

    fun startRecording(
        output: File,
        withAudio: Boolean,
        onEvent: (VideoRecordEvent) -> Unit,
    ) {
        val options = FileOutputOptions.Builder(output).build()
        val audio = if (withAudio) AudioConfig.create(true) else AudioConfig.AUDIO_DISABLED
        recording = previewController.startRecording(options, audio, mainExecutor) { event ->
            if (event is VideoRecordEvent.Finalize) {
                recording = null
            }
            onEvent(event)
        }
    }

    fun stopRecording() {
        recording?.stop()
        recording = null
    }
}

fun showToast(context: Context, text: String) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}
