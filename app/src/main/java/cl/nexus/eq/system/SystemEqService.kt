package cl.nexus.eq.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import cl.nexus.eq.MainActivity
import cl.nexus.eq.R
import cl.nexus.eq.nowplaying.SpotifyLink
import kotlin.math.abs

/** Parte del plan que gobierna compresor y limitador. */
private fun EnginePlan.dynamics() = listOf(compress, thresholdDb, ratio, makeupDb, limiterDb, lowThresholdDb)

/** Engancha un DynamicsProcessing a cada sesión de audio que abre Spotify (u otra app permitida) y lo mantiene al día. */
class SystemEqService : Service() {
    private class Fx(val dp: DynamicsProcessing, val map: BandMapper, val virt: Virtualizer?, val bass: BassBoost?) {
        var lastGains: DoubleArray? = null
        var lastPlan: EnginePlan? = null
    }

    private val sessions = LinkedHashMap<Int, Fx>()
    private val main = Handler(Looper.getMainLooper())
    private var queued = false
    private val applyNow = Runnable { queued = false; reapplyAll() }

    /** Al arrastrar un control llegan decenas de cambios por segundo: se agrupan cada 40 ms. */
    private val listener: () -> Unit = { if (!queued) { queued = true; main.postDelayed(applyNow, 40) } }

    private val volumeObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val before = SystemEqBridge.attenuationDb
            readVolume()
            if (SystemEqBridge.sound.adaptive && abs(before - SystemEqBridge.attenuationDb) >= 0.5) listener()
        }
    }

    /** Texto que ya muestra la notificación: solo se reemite si cambió. */
    private var shown: List<String>? = null
    private val refresh: () -> Unit = { if (shown != null && notice() != shown) getSystemService(NotificationManager::class.java).notify(NOTIF_ID, build()) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Aunque Spotify despierte al servicio con la app cerrada, aquí se recupera el sonido del parlante conectado.
        SoundRepo.init(this)
        readVolume()
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        SystemEqBridge.addListener(listener)
        SoundRepo.addListener(refresh)
    }

    private fun readVolume() {
        val am = getSystemService(AudioManager::class.java)
        val type = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
            it.type in EXTERNAL
        }?.type ?: AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        val idx = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val db = runCatching {
            val top = am.getStreamVolumeDb(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), type)
            (top - am.getStreamVolumeDb(AudioManager.STREAM_MUSIC, idx, type)).toDouble()
        }.getOrDefault(0.0)
        SystemEqBridge.attenuationDb = if (db.isFinite()) db.coerceIn(0.0, 60.0) else 60.0
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        val session = intent?.getIntExtra(EXTRA_SESSION, -1) ?: -1
        when (intent?.action) {
            ACTION_ATTACH -> attach(session)
            ACTION_DETACH -> detach(session)
            ACTION_POWER -> SoundRepo.toStage(if (SoundRepo.powered) 0 else SoundRepo.FULL)
            ACTION_NEXT -> SoundRepo.nextQuick()
            ACTION_CLEAN -> SoundRepo.editSpeaker { it.copy(clean = (it.clean + 1).coerceAtMost(SoundEngine.MAX_CLEAN)) }
        }
        if (sessions.isEmpty()) stopSelf()
        return START_NOT_STICKY
    }

    private fun create(session: Int, bands: Int): Fx? = runCatching {
        val map = BandMapper(bands)
        val n = map.edges.size
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, false, 0, true, MBC_CUTS.size, true, n, true,
        ).setPreferredFrameDuration(BandMapper.FRAME_MS).build()
        // Prioridad alta: si otra versión de NEXUS.EQ quedó instalada, manda esta y no se procesa dos veces.
        val dp = DynamicsProcessing(PRIORITY, session, config)
        val fx = Fx(dp, map, runCatching { Virtualizer(PRIORITY, session) }.getOrNull(), runCatching { BassBoost(PRIORITY, session) }.getOrNull())
        if (!apply(fx) || !accepted(fx)) { release(fx); error("motor rechazó $n bandas") }
        fx
    }.onFailure { SystemEqBridge.log("sesión $session · $bands bandas: ${it.javaClass.simpleName} ${it.message}") }.getOrNull()

    /** Relee del motor una banda grave y la última: algunos fabricantes aceptan la orden y la ignoran. */
    private fun accepted(fx: Fx): Boolean = runCatching {
        listOf(2, fx.map.edges.size - 1).all { i ->
            abs(fx.dp.getPostEqBandByChannelIndex(0, i).cutoffFrequency - fx.map.edges[i]) < 1.0
        }
    }.getOrDefault(false)

    private fun attach(session: Int) {
        if (session <= 0 || sessions.containsKey(session)) return
        val fx = BandMapper.TIERS.toList().firstNotNullOfOrNull { create(session, it) } ?: return
        sessions[session] = fx
        publish()
        SystemEqBridge.engineBands = fx.map.edges.size
        SystemEqBridge.log("sesión $session enganchada con ${fx.map.edges.size} bandas · estéreo ${if (fx.virt != null) "sí" else "no"}")
    }

    private fun detach(session: Int) {
        sessions.remove(session)?.let { release(it) }
        publish()
    }

    private fun publish() = SystemEqBridge.publishSessions(sessions.keys)

    private fun release(fx: Fx) {
        runCatching { fx.virt?.release() }
        runCatching { fx.bass?.release() }
        runCatching { fx.dp.release() }
    }

    private fun reapplyAll() {
        readVolume()
        for ((id, fx) in sessions.entries.toList()) if (!apply(fx)) detach(id)
    }

    /** Devuelve false si la sesión ya no es válida. */
    private fun apply(fx: Fx): Boolean {
        val bypass = SystemEqBridge.sound.bypass
        val space = if (bypass) 0 else SystemEqBridge.spaceStrength
        fx.virt?.let { v -> runCatching { if (space > 0 && v.strengthSupported) v.setStrength(space.toShort()); v.enabled = space > 0 } }
        // El BassBoost de Android queda siempre apagado: el refuerzo grave va dentro del ecualizador, con su margen descontado.
        fx.bass?.let { b -> runCatching { b.enabled = false } }
        return applyDp(fx)
    }

    private fun applyDp(fx: Fx): Boolean = try {
        val dp = fx.dp
        val plan = SoundEngine.plan(SystemEqBridge.sound, SystemEqBridge.attenuationDb)
        val gains = fx.map.gainsDb(plan.filters)
        val old = fx.lastGains
        val rising = fx.lastPlan?.let { plan.inputGainDb > it.inputGainDb } ?: true
        // Si va a subir el volumen de entrada, primero se acomodan las bandas (y al revés): evita un golpe de nivel.
        if (!rising) dp.setInputGainAllChannelsTo(plan.inputGainDb.toFloat())
        if (old == null) {
            val eq = DynamicsProcessing.Eq(true, true, gains.size)
            for (i in gains.indices) eq.setBand(i, DynamicsProcessing.EqBand(true, fx.map.edges[i].toFloat(), gains[i].toFloat()))
            dp.setPostEqAllChannelsTo(eq)
        } else {
            for (i in gains.indices) if (abs(gains[i] - old[i]) > 0.01) {
                dp.setPostEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, fx.map.edges[i].toFloat(), gains[i].toFloat()))
            }
        }
        if (rising) dp.setInputGainAllChannelsTo(plan.inputGainDb.toFloat())

        val prev = fx.lastPlan
        if (prev == null || prev.dynamics() != plan.dynamics()) {
            val mbc = DynamicsProcessing.Mbc(true, plan.compress || plan.lowThresholdDb != null, MBC_CUTS.size)
            for (i in MBC_CUTS.indices) {
                val low = if (i == 0) plan.lowThresholdDb else null
                val makeup = if (plan.compress) plan.makeupDb.toFloat() else 0f
                mbc.setBand(i, when {
                    low != null -> DynamicsProcessing.MbcBand(true, MBC_CUTS[i], 10f, 140f, 5f, (if (plan.compress) minOf(low, plan.thresholdDb) else low).toFloat(), 6f, -90f, 1f, 0f, makeup)
                    plan.compress -> DynamicsProcessing.MbcBand(true, MBC_CUTS[i], 15f, 180f, plan.ratio.toFloat(), plan.thresholdDb.toFloat(), 8f, -90f, 1f, 0f, makeup)
                    else -> DynamicsProcessing.MbcBand(true, MBC_CUTS[i], 15f, 180f, 1f, 0f, 0f, -90f, 1f, 0f, 0f)
                })
            }
            dp.setMbcAllChannelsTo(mbc)
            dp.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 90f, 10f, plan.limiterDb.toFloat(), 0f))
        }
        dp.enabled = true
        fx.lastGains = gains
        fx.lastPlan = plan
        true
    } catch (_: RuntimeException) {
        false
    }

    override fun onDestroy() {
        main.removeCallbacks(applyNow)
        contentResolver.unregisterContentObserver(volumeObserver)
        SystemEqBridge.removeListener(listener); SoundRepo.removeListener(refresh)
        sessions.values.forEach { release(it) }
        sessions.clear()
        publish()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Motor de sonido", NotificationManager.IMPORTANCE_LOW))
        val notif = build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, notif)
    }

    private fun notice(): List<String> {
        val t = SpotifyLink.track; val on = SoundRepo.powered; val sp = SoundRepo.speaker
        return listOf(
            if (t != null) listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" · ") else "NEXUS.EQ",
            if (on) "${SoundRepo.settings.presetName} en ${sp.name}" + (if (sp.clean > 0) " · limpieza ${sp.clean}" else "") else "Apagado: suena el original",
            if (on) "Apagar" else "Encender",
        )
    }

    private fun act(code: Int, action: String) = PendingIntent.getService(this, code, Intent(this, SystemEqService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Todo lo del día a día se maneja desde aquí, sin salir de Spotify. */
    private fun build(): android.app.Notification {
        val n = notice(); shown = n
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(n[0])
            .setContentText(n[1])
            .setSmallIcon(R.drawable.ic_stat_nexus)
            .setContentIntent(open)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .addAction(0, n[2], act(1, ACTION_POWER))
            .apply { if (SoundRepo.powered) { addAction(0, "Otro sonido", act(2, ACTION_NEXT)); addAction(0, "¿Satura?", act(3, ACTION_CLEAN)) } }
            .build()
    }

    companion object {
        const val ACTION_ATTACH = "cl.nexus.eq.ATTACH"
        const val ACTION_DETACH = "cl.nexus.eq.DETACH"
        const val ACTION_POWER = "cl.nexus.eq.POWER"
        const val ACTION_NEXT = "cl.nexus.eq.NEXT"
        const val ACTION_CLEAN = "cl.nexus.eq.CLEAN"
        const val EXTRA_SESSION = "session"
        const val PREFS = "nexus_eq"
        private const val CHANNEL_ID = "nexus_eq_system"
        private const val NOTIF_ID = 42
        private const val PRIORITY = 100
        private val MBC_CUTS = floatArrayOf(120f, 800f, 5000f, 20000f)
        private val EXTERNAL = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, 26, // 26 = TYPE_BLE_HEADSET (API 31)
        )
    }
}
