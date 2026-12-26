
package com.argai.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread

class ScreenVision(
    private val context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onScreenCaptured(bitmap: Bitmap)
        fun onCaptureError(error: String)
    }

    companion object {
        const val REQUEST_SCREEN_CAPTURE = 9001
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    private var width = 0
    private var height = 0
    private var density = 0

    private var isCapturing = false

    fun requestPermission(activity: Activity) {
        val manager = context.getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        activity.startActivityForResult(
            manager.createScreenCaptureIntent(),
            REQUEST_SCREEN_CAPTURE
        )
    }

    fun startCapture(
        resultCode: Int,
        data: Intent
    ) {
        stopCapture()

        try {
            val manager = context.getSystemService(
                Context.MEDIA_PROJECTION_SERVICE
            ) as MediaProjectionManager

            projection = manager.getMediaProjection(
                resultCode,
                data
            )

            if (projection == null) {
                listener.onCaptureError(
                    "No se pudo iniciar la captura."
                )
                return
            }

            val metrics = context.resources.displayMetrics

            width = metrics.widthPixels
            height = metrics.heightPixels
            density = metrics.densityDpi

            handlerThread = HandlerThread(
                "ARG-AI-ScreenVision"
            ).apply {
                start()
            }

            handler = Handler(handlerThread!!.looper)

            imageReader = ImageReader.newInstance(
                width,
                height,
                PixelFormat.RGBA_8888,
                2
            )

            imageReader?.setOnImageAvailableListener(
                { reader ->
                    try {
                        reader.acquireLatestImage()?.use { image ->

                            val plane = image.planes[0]
                            val buffer = plane.buffer

                            val pixelStride = plane.pixelStride
                            val rowStride = plane.rowStride

                            val rowPadding =
                                rowStride - pixelStride * width

                            val paddedWidth =
                                width + rowPadding / pixelStride

                            val fullBitmap = Bitmap.createBitmap(
                                paddedWidth,
                                height,
                                Bitmap.Config.ARGB_8888
                            )

                            buffer.rewind()

                            fullBitmap.copyPixelsFromBuffer(
                                buffer
                            )

                            val bitmap = Bitmap.createBitmap(
                                fullBitmap,
                                0,
                                0,
                                width,
                                height
                            )

                            fullBitmap.recycle()

                            listener.onScreenCaptured(bitmap)
                        }
                    } catch (e: Exception) {
                        listener.onCaptureError(
                            e.message ?: "Error al capturar pantalla."
                        )
                    }
                },
                handler
            )

            projection?.registerCallback(
                object : MediaProjection.Callback() {
                    override fun onStop() {
                        isCapturing = false
                        releaseResources()
                    }
                },
                handler
            )

            virtualDisplay = projection?.createVirtualDisplay(
                "ARG-AI-Screen",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                handler
            )

            isCapturing = virtualDisplay != null

            if (!isCapturing) {
                listener.onCaptureError(
                    "No se pudo crear la pantalla virtual."
                )
            }

        } catch (e: Exception) {
            listener.onCaptureError(
                e.message ?: "Error iniciando ScreenVision."
            )
            stopCapture()
        }
    }

    fun stopCapture() {
        isCapturing = false

        try {
            projection?.stop()
        } catch (_: Exception) {
        }

        releaseResources()
    }

    private fun releaseResources() {
        virtualDisplay?.release()
        virtualDisplay = null

        imageReader?.setOnImageAvailableListener(null, null)
        imageReader?.close()
        imageReader = null

        handlerThread?.quitSafely()
        handlerThread = null
        handler = null

        projection = null
    }

    fun isRunning(): Boolean {
        return isCapturing
    }
}
