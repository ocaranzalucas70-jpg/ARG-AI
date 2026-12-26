
package com.argai.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import java.util.concurrent.atomic.AtomicBoolean

object ScreenCaptureManager {

    const val REQUEST_CODE = 9010

    interface Listener {
        fun onCaptureReady(bitmap: Bitmap)
        fun onCaptureError(message: String)
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var listener: Listener? = null

    private val capturing = AtomicBoolean(false)

    private var screenWidth = 0
    private var screenHeight = 0
    private var screenDensity = 0

    /**
     * Solicita permiso de captura al usuario.
     * Debe llamarse desde una Activity.
     */
    fun requestPermission(activity: Activity) {
        val manager = activity.getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        activity.startActivityForResult(
            manager.createScreenCaptureIntent(),
            REQUEST_CODE
        )
    }

    /**
     * Inicia la captura después de recibir autorización.
     */
    @Synchronized
    fun startCapture(
        activity: Activity,
        resultCode: Int,
        data: Intent,
        captureListener: Listener
    ): Boolean {
        stopCapture()

        return try {
            listener = captureListener

            val metrics = getDisplayMetrics(activity)

            screenWidth = metrics.widthPixels
            screenHeight = metrics.heightPixels
            screenDensity = metrics.densityDpi

            if (screenWidth <= 0 || screenHeight <= 0) {
                throw IllegalStateException(
                    "No se pudo obtener la resolución de pantalla."
                )
            }

            val manager = activity.getSystemService(
                Context.MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

            projection = manager.getMediaProjection(
                resultCode,
                data
            ) ?: throw IllegalStateException(
                "Android no concedió el permiso de captura."
            )

            handlerThread = HandlerThread(
                "ARG_AI_ScreenCapture"
            ).apply {
                start()
            }

            handler = Handler(handlerThread!!.looper)

            imageReader = ImageReader.newInstance(
                screenWidth,
                screenHeight,
                PixelFormat.RGBA_8888,
                2
            )

            imageReader?.setOnImageAvailableListener(
                { reader ->
                    processLatestImage(reader)
                },
                handler
            )

            virtualDisplay = projection?.createVirtualDisplay(
                "ARG_AI_Display",
                screenWidth,
                screenHeight,
                screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                handler
            ) ?: throw IllegalStateException(
                "No se pudo iniciar la captura."
            )

            projection?.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        capturing.set(false)
                        listener?.onCaptureError(
                            "Android detuvo la captura de pantalla."
                        )
                        stopCapture()
                    }
                },
                handler
            )

            capturing.set(true)
            true

        } catch (e: Exception) {
            stopCapture()

            captureListener.onCaptureError(
                e.message ?: "Error al iniciar la captura."
            )

            false
        }
    }

    private fun processLatestImage(reader: ImageReader) {
        if (!capturing.get()) return

        var image: Image? = null

        try {
            image = reader.acquireLatestImage() ?: return

            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * screenWidth

            val paddedWidth =
                screenWidth + rowPadding / pixelStride

            val fullBitmap = Bitmap.createBitmap(
                paddedWidth,
                screenHeight,
                Bitmap.Config.ARGB_8888
            )

            fullBitmap.copyPixelsFromBuffer(buffer)

            val croppedBitmap = Bitmap.createBitmap(
                fullBitmap,
                0,
                0,
                screenWidth,
                screenHeight
            )

            if (croppedBitmap !== fullBitmap) {
                fullBitmap.recycle()
            }

            if (capturing.get()) {
                handler?.post {
                    if (capturing.get()) {
                        listener?.onCaptureReady(croppedBitmap)
                    } else {
                        croppedBitmap.recycle()
                    }
                } ?: croppedBitmap.recycle()
            } else {
                croppedBitmap.recycle()
            }

        } catch (e: Exception) {
            listener?.onCaptureError(
                e.message ?: "Error al procesar la captura."
            )
        } finally {
            image?.close()
        }
    }

    private fun getDisplayMetrics(
        context: Context
    ): DisplayMetrics {
        val metrics = DisplayMetrics()

        @Suppress("DEPRECATION")
        val windowManager = context.getSystemService(
            Context.WINDOW_SERVICE
        ) as WindowManager

        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)

        return metrics
    }

    @Synchronized
    fun stopCapture() {
        capturing.set(false)

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }

        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }

        imageReader = null

        try {
            projection?.stop()
        } catch (_: Exception) {
        }

        projection = null

        handlerThread?.quitSafely()
        handlerThread = null
        handler = null

        listener = null
    }

    fun isCapturing(): Boolean {
        return capturing.get()
    }
}
