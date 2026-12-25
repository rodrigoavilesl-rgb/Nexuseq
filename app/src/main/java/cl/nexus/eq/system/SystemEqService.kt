package cl.nexus.eq.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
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
import cl.nexus.eq.ui.EqSettings
import kotlin.math.abs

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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!SystemEqBridge.ready) {
            // Spotify despertó al servicio sin que se abriera la app: se recupera el último ajuste guardado.
            val s = EqSettings.fromJson(getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(EqSettings.KEY, null))
            SystemEqBridge.update(s.sound(), s.space * 10, s.bassBoost * 10)
        }
        readVolume()
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volumeObserver)
        SystemEqBridge.addListener(listener)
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
        val dp = DynamicsProcessing(0, session, config)
        val fx = Fx(dp, map, runCatching { Virtualizer(0, session) }.getOrNull(), runCatching { BassBoost(0, session) }.getOrNull())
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
        for ((id, fx) in sessions.entries.toList()) if (!apply(fx)) detach(id)
    }

    /** Devuelve false si la sesión ya no es válida. */
    private fun apply(fx: Fx): Boolean {
        val bypass = SystemEqBridge.sound.bypass
        val space = if (bypass) 0 else SystemEqBridge.spaceStrength
        val bass = if (bypass) 0 else SystemEqBridge.bassStrength
        fx.virt?.let { v -> runCatching { if (space > 0 && v.strengthSupported) v.setStrength(space.toShort()); v.enabled = space > 0 } }
        fx.bass?.let { b -> runCatching { if (bass > 0 && b.strengthSupported) b.setStrength(bass.toShort()); b.enabled = bass > 0 } }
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
        if (prev == null || prev.compress != plan.compress || prev.thresholdDb != plan.thresholdDb || prev.limiterDb != plan.limiterDb) {
            val mbc = DynamicsProcessing.Mbc(true, plan.compress, MBC_CUTS.size)
            for (i in MBC_CUTS.indices) mbc.setBand(
                i,
                DynamicsProcessing.MbcBand(
                    plan.compress, MBC_CUTS[i], 15f, 180f, plan.ratio.toFloat(), plan.thresholdDb.toFloat(), 8f, -90f, 1f, 0f, plan.makeupDb.toFloat(),
                ),
            )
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
        SystemEqBridge.removeListener(listener)
        sessions.values.forEach { release(it) }
        sessions.clear()
        publish()
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Motor de sonido", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NEXUS.EQ activo")
            .setContentText("Procesando el audio de tu app de música")
            .setSmallIcon(R.drawable.ic_stat_nexus)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIF_ID, notif)
    }

    companion object {
        const val ACTION_ATTACH = "cl.nexus.eq.ATTACH"
        const val ACTION_DETACH = "cl.nexus.eq.DETACH"
        const val EXTRA_SESSION = "session"
        const val PREFS = "nexus_eq"
        private const val CHANNEL_ID = "nexus_eq_system"
        private const val NOTIF_ID = 42
        private val MBC_CUTS = floatArrayOf(120f, 800f, 5000f, 20000f)
        private val EXTERNAL = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, 26, // 26 = TYPE_BLE_HEADSET (API 31)
        )
    }
}
