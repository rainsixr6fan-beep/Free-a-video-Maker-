package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.WebView
import androidx.core.content.FileProvider
import com.example.data.VideoProject
import com.example.data.VideoScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.resume

data class ExportProgress(
    val currentFrame: Int,
    val totalFrames: Int,
    val status: String
) {
    val fraction: Float get() = if (totalFrames > 0) currentFrame.toFloat() / totalFrames else 0f
}

object VideoExporter {

    /**
     * Captures deterministic frames from the active WebView canvas using window.__cfCaptureFrame
     * and encodes a real H.264 MP4 using native Android MediaCodec + MediaMuxer.
     */
    suspend fun exportToMp4(
        context: Context,
        webView: WebView,
        project: VideoProject,
        exportWidth: Int,
        exportHeight: Int,
        exportFps: Int,
        durationSec: Double,
        onProgress: (ExportProgress) -> Unit
    ): Result<Uri> {
        val w = (exportWidth / 2) * 2
        val h = (exportHeight / 2) * 2
        val fps = exportFps.coerceIn(1, 60)
        val totalFrames = (durationSec * fps).toInt().coerceAtLeast(1)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = project.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40).ifBlank { "codeframe" }
        val tempMp4 = File(exportDir, "${safeName}_${System.currentTimeMillis()}.mp4")

        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        return try {
            onProgress(ExportProgress(0, totalFrames, "Initializing H.264 encoder…"))

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
                )
                val bitRate = (w * h * fps * 0.14).toInt().coerceIn(800_000, 20_000_000)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(tempMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps
            val pixels = IntArray(w * h)

            for (frameIdx in 0 until totalFrames) {
                val timeSec = frameIdx.toDouble() / fps
                val dataUrl = captureFrameDataUrl(webView, timeSec, w, h)
                val bitmap = decodeDataUrlToBitmap(dataUrl, w, h)
                    ?: throw IllegalStateException("Frame capture failed at ${"%.2f".format(timeSec)}s")

                val ptsUs = frameIdx * frameDurationUs
                withContext(Dispatchers.Default) {
                    val inputIndex = codec.dequeueInputBuffer(20_000L)
                    if (inputIndex >= 0) {
                        val image = codec.getInputImage(inputIndex)
                        if (image != null) {
                            fillImageFromBitmap(image, bitmap, pixels, w, h)
                            codec.queueInputBuffer(inputIndex, 0, w * h * 3 / 2, ptsUs, 0)
                        } else {
                            val inputBuf = codec.getInputBuffer(inputIndex)
                            if (inputBuf != null) {
                                val yuv = bitmapToNV12(bitmap, pixels, w, h)
                                inputBuf.clear()
                                inputBuf.put(yuv, 0, minOf(yuv.size, inputBuf.remaining()))
                                codec.queueInputBuffer(inputIndex, 0, minOf(yuv.size, inputBuf.limit()), ptsUs, 0)
                            }
                        }
                    }
                    bitmap.recycle()

                    val drainResult = drainEncoder(codec, muxer, bufferInfo, false, trackIndex, muxerStarted)
                    trackIndex = drainResult.first
                    muxerStarted = drainResult.second
                }

                onProgress(
                    ExportProgress(
                        currentFrame = frameIdx + 1,
                        totalFrames = totalFrames,
                        status = "Encoding frame ${frameIdx + 1} / $totalFrames"
                    )
                )
            }

            // Signal End-of-Stream
            val eosIndex = codec.dequeueInputBuffer(20_000L)
            if (eosIndex >= 0) {
                codec.queueInputBuffer(eosIndex, 0, 0, totalFrames * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            val finalDrain = drainEncoder(codec, muxer, bufferInfo, true, trackIndex, muxerStarted)
            trackIndex = finalDrain.first
            muxerStarted = finalDrain.second

            codec.stop()
            codec.release()
            codec = null

            if (muxerStarted) {
                muxer.stop()
            }
            muxer.release()
            muxer = null

            val savedUri = saveMp4ToGallery(context, tempMp4, "${safeName}.mp4")
            onProgress(ExportProgress(totalFrames, totalFrames, "Saved MP4 to Movies/CodeFrame"))
            Result.success(savedUri)
        } catch (e: CancellationException) {
            tempMp4.delete()
            throw e
        } catch (e: Exception) {
            tempMp4.delete()
            Result.failure(e)
        } finally {
            try { codec?.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private suspend fun captureFrameDataUrl(
        webView: WebView,
        timeSec: Double,
        w: Int,
        h: Int
    ): String = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val script = "window.__cfCaptureFrame ? window.__cfCaptureFrame($timeSec, $w, $h) : '';"
            webView.evaluateJavascript(script) { raw ->
                val cleaned = raw
                    ?.trim()
                    ?.removePrefix("\"")
                    ?.removeSuffix("\"")
                    ?.replace("\\u003d", "=")
                    ?.replace("\\/", "/")
                    .orEmpty()
                if (cont.isActive) cont.resume(cleaned)
            }
        }
    }

    private fun decodeDataUrlToBitmap(dataUrl: String, targetW: Int, targetH: Int): Bitmap? {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx < 0) return null
        val b64 = dataUrl.substring(commaIdx + 1)
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return if (decoded.width == targetW && decoded.height == targetH) {
            decoded
        } else {
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            decoded.recycle()
            scaled
        }
    }

    private fun fillImageFromBitmap(
        image: android.media.Image,
        bitmap: Bitmap,
        pixels: IntArray,
        w: Int,
        h: Int
    ) {
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        for (row in 0 until h) {
            for (col in 0 until w) {
                val argb = pixels[row * w + col]
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuf.put(row * yRowStride + col * yPixelStride, y.coerceIn(0, 255).toByte())
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    val uvRow = row / 2
                    val uvCol = col / 2
                    val uIdx = uvRow * uRowStride + uvCol * uPixelStride
                    val vIdx = uvRow * vRowStride + uvCol * vPixelStride
                    if (uIdx < uBuf.capacity()) uBuf.put(uIdx, u.coerceIn(0, 255).toByte())
                    if (vIdx < vBuf.capacity()) vBuf.put(vIdx, v.coerceIn(0, 255).toByte())
                }
            }
        }
    }

    private fun bitmapToNV12(bitmap: Bitmap, pixels: IntArray, w: Int, h: Int): ByteArray {
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val ySize = w * h
        val nv12 = ByteArray(ySize + ySize / 2)
        var yIdx = 0
        var uvIdx = ySize
        for (row in 0 until h) {
            for (col in 0 until w) {
                val argb = pixels[row * w + col]
                val r = (argb shr 16) and 0xFF
                val g = (argb shr 8) and 0xFF
                val b = argb and 0xFF
                nv12[yIdx++] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255).toByte()
                if (row % 2 == 0 && col % 2 == 0 && uvIdx + 1 < nv12.size) {
                    nv12[uvIdx++] = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255).toByte()
                    nv12[uvIdx++] = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255).toByte()
                }
            }
        }
        return nv12
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        initialTrackIndex: Int,
        initialStarted: Boolean
    ): Pair<Int, Boolean> {
        var trackIndex = initialTrackIndex
        var muxerStarted = initialStarted
        var attempts = 0
        while (attempts < 40) {
            attempts++
            val status = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = muxer.addTrack(codec.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                }
                status >= 0 -> {
                    val encodedData = codec.getOutputBuffer(status)
                    if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                    }
                    codec.releaseOutputBuffer(status, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
        return trackIndex to muxerStarted
    }

    private suspend fun saveMp4ToGallery(
        context: Context,
        tempFile: File,
        displayName: String
    ): Uri = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CodeFrame")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create MediaStore video entry.")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(tempFile).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            tempFile.delete()
            uri
        } else {
            val destDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "CodeFrame")
                .apply { mkdirs() }
            val dest = File(destDir, displayName)
            tempFile.copyTo(dest, overwrite = true)
            tempFile.delete()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
        }
    }

    fun shareTextAsFile(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String,
        chooserTitle: String
    ) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun shareVideoUri(context: Context, uri: Uri, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share MP4 Video"))
    }

    fun buildHtmlFile(project: VideoProject, scenes: List<VideoScene>): String =
        VideoTemplates.buildStandaloneHtml(project, scenes, autoPlay = true, embeddedControls = true)
}
