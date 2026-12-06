package com.tikrec.app.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.arthenica.ffmpegkit.FFmpegSession
import com.tikrec.app.R
import com.tikrec.app.data.RecordingBus
import com.tikrec.app.data.RecordingSession
import com.tikrec.app.net.TikTokLiveResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Foreground service that owns every concurrent recording. Sessions are shared
 * with the UI through [RecordingBus]; the UI never binds — it just fires
 * start/stop/remove intents.
 */
class RecordingService : Service() {

    companion object {
        private const val CHANNEL_ID = "tikrec_channel"
        private const val NOTIF_ID = 1001

        const val ACTION_START = "com.tikrec.app.action.START"
        const val ACTION_STOP = "com.tikrec.app.action.STOP"
        const val ACTION_REMOVE = "com.tikrec.app.action.REMOVE"
        const val EXTRA_USERNAME = "username"
        const val EXTRA_ID = "id"

        fun startIntent(ctx: Context, username: String): Intent =
            Intent(ctx, RecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_USERNAME, username)

        fun stopIntent(ctx: Context, id: String): Intent =
            Intent(ctx, RecordingService::class.java)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_ID, id)

        fun removeIntent(ctx: Context, id: String): Intent =
            Intent(ctx, RecordingService::class.java)
                .setAction(ACTION_REMOVE)
                .putExtra(EXTRA_ID, id)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engines = mutableMapOf<String, FFmpegSession>()
    private val resolveJobs = mutableMapOf<String, Job>()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        goForeground()
        scope.launch {
            RecordingBus.sessions.collect { updateNotification(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> intent.getStringExtra(EXTRA_USERNAME)?.let { startRecording(it) }
            ACTION_STOP -> intent.getStringExtra(EXTRA_ID)?.let { stopRecording(it) }
            ACTION_REMOVE -> intent.getStringExtra(EXTRA_ID)?.let { removeSession(it) }
        }
        return START_STICKY
    }

    // ------------------------------------------------------------------ start

    private fun startRecording(username: String) {
        val id = UUID.randomUUID().toString()
        RecordingBus.upsert(
            RecordingSession(id = id, username = username, status = RecordingSession.Status.RESOLVING)
        )

        resolveJobs[id] = scope.launch {
            try {
                val info = TikTokLiveResolver.resolve(username)
                if (RecordingBus.get(id) == null) return@launch // removed while resolving

                RecordingBus.upsert(
                    RecordingBus.get(id)!!.copy(
                        status = RecordingSession.Status.RECORDING,
                        startedAt = System.currentTimeMillis(),
                        roomId = info.roomId,
                    )
                )

                val tmp = File(cacheDir, "tikrec_$id.mp4")
                engines[id] = FfmpegEngine.start(
                    url = info.streamUrl,
                    outputPath = tmp.absolutePath,
                    onDone = { scope.launch { finalize(id, tmp) } },
                    onSize = { size ->
                        RecordingBus.get(id)?.let {
                            RecordingBus.upsert(it.copy(fileSize = size))
                        }
                    },
                )
            } catch (e: Exception) {
                RecordingBus.get(id)?.let {
                    RecordingBus.upsert(it.copy(status = RecordingSession.Status.ERROR, error = e.message))
                }
            } finally {
                resolveJobs.remove(id)
            }
        }
    }

    // ------------------------------------------------------------------- stop

    private fun stopRecording(id: String) {
        val cur = RecordingBus.get(id) ?: return
        when (cur.status) {
            RecordingSession.Status.RESOLVING -> {
                resolveJobs[id]?.cancel()
                resolveJobs.remove(id)
                RecordingBus.remove(id)
            }
            RecordingSession.Status.RECORDING -> {
                RecordingBus.upsert(cur.copy(status = RecordingSession.Status.STOPPING))
                engines[id]?.cancel() // triggers onDone -> finalize saves partial file
            }
            else -> Unit
        }
        maybeStop()
    }

    private fun removeSession(id: String) {
        val cur = RecordingBus.get(id) ?: return
        if (cur.status == RecordingSession.Status.RECORDING ||
            cur.status == RecordingSession.Status.RESOLVING ||
            cur.status == RecordingSession.Status.STOPPING
        ) {
            stopRecording(id)
        }
        RecordingBus.remove(id)
        maybeStop()
    }

    // --------------------------------------------------------------- finalize

    private suspend fun finalize(id: String, tmp: File) {
        engines.remove(id)
        val cur = RecordingBus.get(id)
        if (cur == null) {
            tmp.delete()
            return
        }
        if (!tmp.exists() || tmp.length() < 32 * 1024) {
            tmp.delete()
            RecordingBus.upsert(
                cur.copy(status = RecordingSession.Status.ERROR, error = "No data captured (stream ended?)")
            )
            return
        }
        try {
            val dest = saveToGallery(cur.username, tmp)
            RecordingBus.upsert(
                cur.copy(status = RecordingSession.Status.SAVED, savedTo = dest, fileSize = tmp.length())
            )
        } catch (e: IOException) {
            RecordingBus.upsert(
                cur.copy(status = RecordingSession.Status.ERROR, error = "Save failed: ${e.message}")
            )
        } finally {
            tmp.delete()
        }
    }

    private fun saveToGallery(username: String, src: File): String {
        val name = "tikrec_${username}_${System.currentTimeMillis()}.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/TikRec")
            }
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore insert failed")
        contentResolver.openOutputStream(uri)?.use { out ->
            src.inputStream().use { it.copyTo(out) }
        } ?: throw IOException("MediaStore stream failed")
        return "Movies/TikRec/$name"
    }

    // ------------------------------------------------------------------- misc

    private fun activeCount(list: List<RecordingSession>) =
        list.count {
            it.status == RecordingSession.Status.RESOLVING ||
                it.status == RecordingSession.Status.RECORDING ||
                it.status == RecordingSession.Status.STOPPING
        }

    private fun maybeStop() {
        if (RecordingBus.sessions.value.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Recording",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "TikRec live recordings" }
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_rec)
            .setContentTitle("TikRec")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun goForeground() {
        val notification = buildNotification("Ready")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun updateNotification(list: List<RecordingSession>) {
        val active = activeCount(list)
        val text = if (active > 0) "Recording $active live stream(s)"
        else "${list.size} session(s) — idle"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    override fun onDestroy() {
        engines.values.forEach { it.cancel() }
        engines.clear()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
