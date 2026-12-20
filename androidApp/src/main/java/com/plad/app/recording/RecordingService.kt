package com.plad.app.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.StatFs
import com.plad.app.AppGraph
import com.plad.app.MainActivity
import com.plad.app.calls.CallNotifications
import com.plad.app.work.ProcessingQueue
import com.plad.shared.audio.AudioLevel
import com.plad.shared.model.Highlight
import com.plad.shared.model.Recording
import com.plad.shared.model.Status
import com.plad.shared.settings.RecordingSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Grava em blocos (setNextOutputFile troca de arquivo sem cortar o som) e, ao parar, une os blocos num .m4a.
 * Tempo gravado = blocos fechados ([doneMs]) + bloco aberto; pausas e lacunas não contam e viram Highlight.
 */
class RecordingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settings get() = AppGraph.settings
    private var recorder: MediaRecorder? = null
    private var wake: PowerManager.WakeLock? = null
    private var ticker: Job? = null
    private var resumeJob: Job? = null
    private var levelJob: Job? = null
    private var id = 0L
    private var source = "mic"
    private var dir = File("")
    private var nextIdx = 0
    private var doneMs = 0L
    private var segStart = 0L
    private var paused = false
    private var silenced = false
    private var warned = false
    private var running = false
    private var starting = false   // true entre o toque e o fim do insert suspenso: um segundo toque não cria outra gravação
    private val prefs by lazy { getSharedPreferences("rec_active", MODE_PRIVATE) }
    private val callback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
            val now = segStart > 0 && configs.any { it.isClientSilenced }
            if (now && !silenced) mark("Sem áudio: microfone ocupado")
            silenced = now
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> finish()
            ACTION_MARK -> mark("")
            ACTION_PAUSE -> togglePause()
            else -> begin(intent?.getStringExtra(EXTRA_SOURCE), restartedBySystem = intent == null)   // intent nulo = o sistema reiniciou o serviço (START_STICKY)
        }
        return START_STICKY
    }

    private fun begin(newSource: String?, restartedBySystem: Boolean) {
        if (running || starting) return
        createChannel()
        try {
            startForeground(NOTIF, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (e: Exception) {   // aparelho não deixa ligar o microfone em segundo plano
            if (newSource != null && newSource != "mic") CallNotifications.ask(this, newSource)
            stopSelf(); return
        }
        starting = true
        val savedId = prefs.getLong("id", 0)
        val resume = RecordingLimits.shouldResume(restartedBySystem, savedId, prefs.getLong("last", 0), System.currentTimeMillis())
        if (savedId != 0L && !resume) {   // sobrou de uma gravação antiga: vira uma gravação própria, não se junta à nova
            prefs.edit().clear().apply()
            scope.launch { saveRecording(savedId, File(filesDir, "rec/$savedId")) }
        }
        scope.launch {
            if (resume) {   // continua a gravação que o sistema interrompeu
                id = savedId; source = prefs.getString("source", "mic")!!
                dir = File(filesDir, "rec/$id")
                val blocks = dir.listFiles()?.sorted().orEmpty()
                doneMs = blocks.sumOf { blockMs(it) }
                nextIdx = blocks.size
                mark("Lacuna: gravação retomada")
            } else {
                source = newSource ?: "mic"
                id = AppGraph.recordings.insert(Recording(startedAt = System.currentTimeMillis(), source = source))
                dir = File(filesDir, "rec/$id").also { it.mkdirs() }
                prefs.edit().putLong("id", id).putString("source", source).putLong("last", System.currentTimeMillis()).apply()
                buzz()
            }
            RecorderController.activeSource = source
            running = true; starting = false
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "plad:rec")
                .apply { acquire(limitMs() + 10 * 60_000) }
            getSystemService(AudioManager::class.java).registerAudioRecordingCallback(callback, Handler(Looper.getMainLooper()))
            if (!startBlock()) lostMic()
            ticker = launch { while (isActive) { tick(); delay(1000) } }
            levelJob = launch { watchLevel() }
        }
    }

    /** Lê getMaxAmplitude a cada ~100 ms SÓ enquanto a tela de gravação pede (watchingLevel); parado, não acorda nem lê nada. */
    private suspend fun watchLevel() {
        RecorderController.watchingLevel.collectLatest { watching ->
            if (!watching) { RecorderController.mutableLevel.value = 0f; return@collectLatest }
            var shown = 0f
            while (true) {
                val r = recorder
                val raw = if (r != null && !paused && !silenced && settings.get(RecordingSettings.waveform))
                    runCatching { AudioLevel.levelOf(r.maxAmplitude, settings.get(RecordingSettings.waveSensitivity)) }.getOrDefault(0f)
                else 0f
                shown = if (raw == 0f && (paused || silenced || r == null)) 0f else AudioLevel.smooth(shown, raw)
                RecorderController.mutableLevel.value = shown
                delay(LEVEL_MS)
            }
        }
    }

    private fun blockMs(f: File): Long = runCatching {
        MediaMetadataRetriever().use { it.setDataSource(f.path); it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() }
    }.getOrElse { f.delete(); 0L }

    private fun limitMs() = settings.get(RecordingSettings.maxHours) * 3_600_000L

    private fun newBlock() = File(dir, "b%05d.m4a".format(nextIdx++))

    private fun startBlock(): Boolean {
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(16000); r.setAudioChannels(1)
            r.setAudioEncodingBitRate(settings.get(RecordingSettings.kbps) * 1000)
            r.setMaxDuration(settings.get(RecordingSettings.blockMinutes) * 60_000)
            r.setOutputFile(newBlock())
            r.setOnInfoListener { m, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED) m.setNextOutputFile(newBlock())
            }
            r.setOnErrorListener { _, _, _ -> onRecorderError() }
            r.prepare(); r.start()
            r.setNextOutputFile(newBlock())
            recorder = r; segStart = SystemClock.elapsedRealtime()
            true
        } catch (e: Exception) { r.release(); false }
    }

    private fun stopBlock() {
        val r = recorder ?: return
        runCatching { r.stop() }   // falha se não gravou nada; o bloco vazio é descartado na junção
        r.release(); recorder = null
        doneMs += SystemClock.elapsedRealtime() - segStart; segStart = 0
    }

    private fun onRecorderError() {
        stopBlock()
        if (settings.get(RecordingSettings.resume)) { mark("Lacuna: gravação interrompida"); lostMic() } else finish()
    }

    /** Tenta voltar a gravar a cada poucos segundos, até o microfone voltar. */
    private fun lostMic() {
        resumeJob = scope.launch {
            do {
                if (!RecordingLimits.hasSpace(StatFs(filesDir.path).availableBytes, settings.get(RecordingSettings.minFreeMb))) { finish(); return@launch }
                delay(3000)
            } while (isActive && !startBlock())
        }
    }

    private fun togglePause() {
        if (!running) return
        if (paused) { paused = false; if (!startBlock()) lostMic() }
        else { paused = true; resumeJob?.cancel(); stopBlock(); mark("Pausa") }
    }

    private fun elapsed() = doneMs + if (segStart > 0) SystemClock.elapsedRealtime() - segStart else 0

    private fun mark(note: String) {
        if (id == 0L) return
        val at = elapsed(); val rid = id
        scope.launch { AppGraph.recordings.addHighlight(Highlight(rid, at, note)) }
        if (note.isEmpty()) buzz()
    }

    private fun tick() {
        val ms = elapsed()
        prefs.edit().putLong("last", System.currentTimeMillis()).apply()
        RecorderController.mutableState.value = RecorderState(true, paused, ms, id, silenced)
        getSystemService(NotificationManager::class.java).notify(NOTIF, notification())
        when (RecordingLimits.level(ms, limitMs(), settings.get(RecordingSettings.warnPercent))) {
            RecordingLimits.Level.STOP -> finish()
            RecordingLimits.Level.WARN -> if (!warned) {
                warned = true; buzz()
                getSystemService(NotificationManager::class.java).notify(NOTIF_WARN, base()
                    .setContentTitle("Gravação perto do limite").setContentText("Você já gravou ${RecordingLimits.format(ms)}. Ela para sozinha em ${RecordingLimits.format(limitMs())}.").build())
            }
            else -> {}
        }
    }

    private fun finish() {
        if (!running) { stopSelf(); return }
        running = false
        ticker?.cancel(); resumeJob?.cancel(); levelJob?.cancel(); RecorderController.mutableLevel.value = 0f; stopBlock()
        runCatching { getSystemService(AudioManager::class.java).unregisterAudioRecordingCallback(callback) }
        wake?.takeIf { it.isHeld }?.release()
        RecorderController.mutableState.value = RecorderState(recordingId = id)
        buzz()
        val rid = id; val blocksDir = dir
        getSystemService(NotificationManager::class.java).notify(NOTIF, base().setContentTitle("Salvando a gravação…").build())
        scope.launch {
            saveRecording(rid, blocksDir)
            prefs.edit().clear().apply()
            RecorderController.mutableState.value = RecorderState()
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
        }
    }

    /** Junta os blocos em [rid] e atualiza a Recording. Os blocos só são apagados se nada se perdeu (ver [MergeResult.canDeleteBlocks]). */
    private suspend fun saveRecording(rid: Long, blocksDir: File) {
        val out = File(filesDir, "audio/rec_$rid.m4a")
        val res = withContext(Dispatchers.IO) { SegmentMerger.merge(blocksDir.listFiles()?.sorted().orEmpty(), out) }
        val rec = AppGraph.recordings.get(rid)
        if (rec != null) {
            if (res.durationMs > 0) {
                AppGraph.recordings.update(rec.copy(durationMs = res.durationMs, audioPath = out.path, status = Status.RECORDED))
                ProcessingQueue.enqueue(this, rid)
            } else AppGraph.recordings.update(rec.copy(status = Status.ERROR,
                error = if (res.skipped > 0) "Parte do áudio não pôde ser juntada; os pedaços foram guardados." else "Nenhum áudio foi gravado."))
        }
        if (res.canDeleteBlocks(rec != null, out.exists())) withContext(Dispatchers.IO) { blocksDir.deleteRecursively() }
    }

    override fun onDestroy() {
        runCatching { recorder?.release() }
        wake?.takeIf { it.isHeld }?.release()
        super.onDestroy()   // sem cancelar o scope de propósito: a junção dos blocos pode estar em andamento
    }

    private fun buzz() {
        if (!settings.get(RecordingSettings.vibrate)) return
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun createChannel() {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Gravação", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null) })
    }

    private fun base(): Notification.Builder {
        val discreet = settings.get(RecordingSettings.discreet)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (discreet) android.R.drawable.ic_dialog_info else android.R.drawable.ic_btn_speak_now)
            .setVisibility(if (discreet) Notification.VISIBILITY_SECRET else Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true).setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
    }

    private fun action(label: String, action: String): Notification.Action = Notification.Action.Builder(null, label,
        PendingIntent.getService(this, action.hashCode(), Intent(this, RecordingService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)).build()

    private fun notification(): Notification {
        val t = RecordingLimits.format(elapsed())
        val title = when { paused -> "Pausado · $t"; silenced -> "Sem áudio · $t"; else -> "Gravando · $t" }
        return base().setContentTitle(title)
            .apply { if (silenced) setContentText("Outro app pode estar usando o microfone. Veja a bateria do Plad nos ajustes do Android.") }
            .addAction(action("Marcar", ACTION_MARK))
            .addAction(action(if (paused) "Continuar" else "Pausar", ACTION_PAUSE))
            .addAction(action("Parar", ACTION_STOP)).build()
    }

    companion object {
        const val EXTRA_SOURCE = "source"
        const val ACTION_STOP = "com.plad.app.STOP"
        const val ACTION_MARK = "com.plad.app.MARK"
        const val ACTION_PAUSE = "com.plad.app.PAUSE"
        private const val CHANNEL = "rec"
        private const val LEVEL_MS = 100L
        private const val NOTIF = 1
        private const val NOTIF_WARN = 2
    }
}
