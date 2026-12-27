package com.rasekh.shortsmanager

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.view.Display
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executor

/** On-device OCR helper. No screenshots or text are sent to a server. */
class OnDeviceOcr(private val service: AccessibilityService, private val executor: Executor) {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun readScreen(onResult: (List<Hit>) -> Unit, onError: (() -> Unit)? = null) {
        if (Build.VERSION.SDK_INT < 30) { onError?.invoke(); return }
        service.takeScreenshot(Display.DEFAULT_DISPLAY, executor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    var bitmap: Bitmap? = null
                    try {
                        val hardwareBitmap = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        result.hardwareBuffer.close()
                        val imageBitmap = hardwareBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                        hardwareBitmap?.recycle()
                        if (imageBitmap == null) { onError?.invoke(); return }
                        val image = InputImage.fromBitmap(imageBitmap, 0)
                        recognizer.process(image)
                            .addOnSuccessListener(executor) { visionText ->
                                val hits = visionText.textBlocks.flatMap { block ->
                                    block.lines.mapNotNull { line ->
                                        val r = line.boundingBox ?: return@mapNotNull null
                                        Hit(line.text, Rect(r))
                                    }
                                }
                                onResult(hits)
                                imageBitmap.recycle()
                            }
                            .addOnFailureListener(executor) {
                                imageBitmap.recycle(); onError?.invoke()
                            }
                    } catch (_: Exception) {
                        try { result.hardwareBuffer.close() } catch (_: Exception) {}
                        onError?.invoke()
                    }
                }
                override fun onFailure(errorCode: Int) { onError?.invoke() }
            })
    }

    data class Hit(val text: String, val bounds: Rect)
}
