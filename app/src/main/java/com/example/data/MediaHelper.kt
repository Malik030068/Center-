package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

object MediaHelper {
    private const val MAX_IMAGE_DIM = 480
    private const val MAX_BASE64_LEN = 160_000

    fun bitmapToAttachment(bitmap: Bitmap, isCamera: Boolean): MediaAttachment? {
        val scaled = scaleBitmap(bitmap, MAX_IMAGE_DIM)
        var quality = 68
        var encoded = ""
        var rawBytes = ByteArray(0)
        while (quality >= 28) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            rawBytes = out.toByteArray()
            encoded = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
            if (encoded.length <= MAX_BASE64_LEN) break
            quality -= 12
        }
        if (encoded.length > MAX_BASE64_LEN) return null
        val name = if (isCamera) "camera_${System.currentTimeMillis()}.jpg" else "image_${System.currentTimeMillis()}.jpg"
        return MediaAttachment(
            messageType = if (isCamera) "camera" else "image",
            fileName = name,
            mimeType = "image/jpeg",
            sizeBytes = rawBytes.size.toLong(),
            base64Data = encoded
        )
    }

    fun uriImageToAttachment(context: Context, uri: Uri): MediaAttachment? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val fileName = queryFileName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
            bitmapToAttachment(decoded, isCamera = false)?.copy(fileName = fileName)
        } catch (_: Exception) {
            null
        }
    }

    fun uriDocumentToAttachment(context: Context, uri: Uri): MediaAttachment? {
        return try {
            val fileName = queryFileName(context, uri) ?: "document_${System.currentTimeMillis()}"
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val size = queryFileSize(context, uri)
            // Keep document metadata safe and fast inside Firestore; embed preview only if very small
            val base64 = if (size in 1..90_000L) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val b = stream.readBytes()
                    if (b.size <= 90_000) Base64.encodeToString(b, Base64.NO_WRAP) else ""
                } ?: ""
            } else {
                ""
            }
            MediaAttachment(
                messageType = "document",
                fileName = fileName.take(180),
                mimeType = mime.take(90),
                sizeBytes = max(0L, size),
                base64Data = if (base64.length <= MAX_BASE64_LEN) base64 else ""
            )
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Document"
        val kb = bytes / 1024.0
        return if (kb < 1024) "%.0f KB".format(kb) else "%.1f MB".format(kb / 1024.0)
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val ratio = max(src.width, src.height).toFloat() / maxDim.toFloat()
        if (ratio <= 1f) return src
        val w = (src.width / ratio).toInt().coerceAtLeast(1)
        val h = (src.height / ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }

    class VoiceRecorder(private val context: Context) {
        private var recorder: MediaRecorder? = null
        private var outputFile: File? = null
        private var startedAtMs: Long = 0L

        fun start(): Boolean {
            return try {
                val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
                val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(context)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }
                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioEncodingBitRate(24_000)
                r.setAudioSamplingRate(16_000)
                r.setOutputFile(file.absolutePath)
                r.prepare()
                r.start()
                recorder = r
                outputFile = file
                startedAtMs = System.currentTimeMillis()
                true
            } catch (_: Exception) {
                cancel()
                false
            }
        }

        fun stop(): MediaAttachment? {
            val file = outputFile ?: return null
            val durationSec = ((System.currentTimeMillis() - startedAtMs) / 1000L).coerceIn(1L, 120L)
            return try {
                recorder?.stop()
                recorder?.release()
                recorder = null
                val bytes = file.readBytes()
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                file.delete()
                outputFile = null
                if (encoded.length <= MAX_BASE64_LEN) {
                    MediaAttachment(
                        messageType = "voice",
                        fileName = "voice_${durationSec}s.m4a",
                        mimeType = "audio/mp4",
                        sizeBytes = bytes.size.toLong(),
                        base64Data = encoded,
                        voiceDurationSec = durationSec
                    )
                } else {
                    MediaAttachment(
                        messageType = "voice",
                        fileName = "voice_${durationSec}s.m4a",
                        mimeType = "audio/mp4",
                        sizeBytes = bytes.size.toLong(),
                        base64Data = "",
                        voiceDurationSec = durationSec
                    )
                }
            } catch (_: Exception) {
                cancel()
                null
            }
        }

        fun cancel() {
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
            recorder = null
            outputFile?.delete()
            outputFile = null
        }
    }

    class VoicePlayer(private val context: Context) {
        private var player: MediaPlayer? = null
        var currentlyPlayingId: String? = null
            private set

        fun playBase64(id: String, base64: String, onComplete: () -> Unit) {
            stop()
            if (base64.isBlank()) {
                onComplete()
                return
            }
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val temp = File(context.cacheDir, "play_${id.take(16)}.m4a")
                FileOutputStream(temp).use { it.write(bytes) }
                val mp = MediaPlayer()
                mp.setDataSource(temp.absolutePath)
                mp.setOnCompletionListener {
                    stop()
                    temp.delete()
                    onComplete()
                }
                mp.prepare()
                mp.start()
                player = mp
                currentlyPlayingId = id
            } catch (_: Exception) {
                stop()
                onComplete()
            }
        }

        fun stop() {
            try {
                player?.stop()
            } catch (_: Exception) {
            }
            try {
                player?.release()
            } catch (_: Exception) {
            }
            player = null
            currentlyPlayingId = null
        }
    }
}
