package com.hyperdialer.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VoiceMemoRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null

    fun start(): File {
        check(recorder == null) { "A voice memo is already recording" }
        val directory = File(context.filesDir, "voice-notes").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val output = File(directory, "memo-$stamp.m4a")
        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            instance.setAudioSource(MediaRecorder.AudioSource.MIC)
            instance.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            instance.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            instance.setAudioEncodingBitRate(96_000)
            instance.setAudioSamplingRate(44_100)
            instance.setOutputFile(output.absolutePath)
            instance.prepare()
            instance.start()
            recorder = instance
            currentFile = output
            return output
        } catch (error: Throwable) {
            runCatching { instance.reset() }
            instance.release()
            output.delete()
            throw error
        }
    }

    fun stop(): File? {
        val instance = recorder ?: return null
        val output = currentFile
        return try {
            instance.stop()
            output
        } catch (_: RuntimeException) {
            output?.delete()
            null
        } finally {
            instance.reset()
            instance.release()
            recorder = null
            currentFile = null
        }
    }

    fun isRecording(): Boolean = recorder != null
}
