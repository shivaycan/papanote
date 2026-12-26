package com.papanotes.capture

import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import androidx.work.*
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.*
import kotlinx.coroutines.flow.collect
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

class Transcription(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val name = inputData.getString("file") ?: return Result.failure()
        if (name.contains('/') || !name.endsWith(".wav")) return Result.failure()
        val dir = State.directory(applicationContext)
        val file = File(dir, name)
        if (!file.exists()) return Result.success()
        val meta = File(dir, name.removeSuffix(".wav") + ".json")
        val recognizer = SpeechRecognition.getClient(speechRecognizerOptions {
            locale = Locale.forLanguageTag("hi-IN")
            preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC
        })
        try {
            writeState(meta, "transcribing", null, null)
            when (recognizer.checkStatus()) {
                FeatureStatus.AVAILABLE -> Unit
                FeatureStatus.DOWNLOADABLE -> {
                    if (!applicationContext.getSharedPreferences("test", 0).getBoolean("modelDownloadAllowed", false)) {
                        writeState(meta, "failed", null, "Hindi model needs a download. Enable it in Settings and retry.")
                        return Result.success()
                    }
                    writeState(meta, "downloading", null, null)
                    var failure: String? = null
                    recognizer.download().collect { if (it is DownloadStatus.DownloadFailed) failure = "Model download failed" }
                    if (failure != null || recognizer.checkStatus() != FeatureStatus.AVAILABLE)
                        return retryModel(meta, failure ?: "Hindi model is not ready")
                }
                else -> return retryModel(meta, "Hindi model unavailable or still downloading")
            }
            val source = AudioSource.fromFile(file)
            val parts = mutableListOf<String>()
            var failure: String? = null
            try {
                val request = speechRecognizerRequest { audioSource = source }
                recognizer.startRecognition(request).collect { response ->
                    when (response) {
                        is SpeechRecognizerResponse.FinalTextResponse -> if (response.text.isNotBlank()) parts.add(response.text.trim())
                        is SpeechRecognizerResponse.ErrorResponse -> failure = response.e.message ?: "Speech recognition failed"
                        else -> Unit
                    }
                }
            } finally { source.close() }
            val result = parts.joinToString(" ")
            if (failure != null || result.isBlank()) writeState(meta, "failed", null, failure ?: "No speech recognized")
            else writeState(meta, "ready", result, null)
            return Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) {
            writeState(meta, "failed", null, e.message ?: "Transcription failed")
            return Result.success()
        } finally { recognizer.close() }
    }
    private fun retryModel(meta: File, message: String): Result {
        if (runAttemptCount >= 4) {
            writeState(meta, "failed", null, "$message. Tap Transcribe to retry.")
            return Result.success()
        }
        writeState(meta, "waiting", null, null)
        return Result.retry()
    }
    private fun writeState(file: File, state: String, transcript: String?, error: String?) {
        synchronized(META_LOCK) {
            if (!file.exists()) return
            val json = JSONObject(file.readText())
            json.put("transcriptionState", state)
            if (transcript != null) json.put("transcript", transcript)
            if (error != null) json.put("transcriptionError", error) else json.remove("transcriptionError")
            val atomic = AtomicFile(file)
            val stream = atomic.startWrite()
            try { stream.write(json.toString(2).toByteArray(Charsets.UTF_8)); atomic.finishWrite(stream) }
            catch (e: Exception) { atomic.failWrite(stream); throw e }
        }
        RecordWidget.refresh(applicationContext)
        applicationContext.sendBroadcast(Intent(State.UPDATE).setPackage(applicationContext.packageName).putExtra("done",true))
    }
    companion object {
        @JvmField val META_LOCK = Any()
        @JvmStatic fun enqueue(context: Context, file: File) {
            val request = OneTimeWorkRequestBuilder<Transcription>().setInputData(workDataOf("file" to file.name))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork("transcribe:" + file.name, ExistingWorkPolicy.KEEP, request)
        }
    }
}
