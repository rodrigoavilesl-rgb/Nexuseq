package cl.nexus.eq.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import cl.nexus.eq.ui.totalGainDb

/**
 * Engancha un DynamicsProcessing a cada sesión de audio abierta por una app permitida
 * y lo mantiene sincronizado con [SystemEqBridge].
 */
class SystemEqService : Service() {
    private class Fx(val dp: DynamicsProcessing, val virt: Virtualizer?, val bass: BassBoost?)
    private val sessions = LinkedHashMap<Int, Fx>()
    private val listener: () -> Unit = { reapplyAll() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SystemEqBridge.addListener(listener)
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

    private fun attach(session: Int) {
        if (session <= 0 || sessions.containsKey(session)) return
        val dp = runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0, true, MBC_BANDS, true, BandMapper.BANDS, true,
            ).build()
            DynamicsProcessing(0, session, config)
        }.onFailure { SystemEqBridge.log("no se pudo crear el efecto en la sesión $session: ${it.javaClass.simpleName} ${it.message}") }
            .getOrNull() ?: return
        val virt = runCatching { Virtualizer(0, session) }.getOrNull()
        val bass = runCatching { BassBoost(0, session) }.getOrNull()
        val fx = Fx(dp, virt, bass)
        sessions[session] = fx
        if (!apply(fx)) discard(session) else {
            SystemEqBridge.log("enganchada la sesión $session · estéreo=${if (virt != null) "sí" else "no"} bass=${if (bass != null) "sí" else "no"}")
        }
        SystemEqBridge.publishSessionCount(sessions.size)
    }

    private fun detach(session: Int) {
        sessions.remove(session)?.let { release(it) }
        SystemEqBridge.publishSessionCount(sessions.size)
    }

    private fun release(fx: Fx) {
        runCatching { fx.virt?.release() }
        runCatching { fx.bass?.release() }
        runCatching { fx.dp.release() }
    }

    private fun discard(session: Int) = detach(session)

    private fun reapplyAll() {
        for ((id, fx) in sessions.entries.toList()) if (!apply(fx)) discard(id)
    }

    /** Devuelve false si la sesión ya no es válida. */
    private fun apply(fx: Fx): Boolean {
        applyEffects(fx)
        return applyDp(fx.dp)
    }

    /** Virtualizer y BassBoost son opcionales: en muchos equipos no soportan Bluetooth. */
    private fun applyEffects(fx: Fx) {
        val space = SystemEqBridge.spaceStrength
        val bass = SystemEqBridge.bassStrength
        fx.virt?.let { v ->
            runCatching {
                if (space > 0 && v.strengthSupported) v.setStrength(space.toShort())
                v.enabled = space > 0
            }.onFailure { SystemEqBridge.log("estéreo no disponible: ${it.javaClass.simpleName}") }
        }
        fx.bass?.let { b ->
            runCatching {
                if (bass > 0 && b.strengthSupported) b.setStrength(bass.toShort())
                b.enabled = bass > 0
            }.onFailure { SystemEqBridge.log("bass boost no disponible: ${it.javaClass.simpleName}") }
        }
    }

    private fun applyDp(dp: DynamicsProcessing): Boolean = try {
        val s = SystemEqBridge.snapshot
        val gains = BandMapper.gainsDb(s.filters)
        dp.setInputGainAllChannelsTo(totalGainDb(s.preampDb, s.ampDb).toFloat())

        val eq = DynamicsProcessing.Eq(true, true, BandMapper.BANDS)
        for (i in 0 until BandMapper.BANDS) {
            val band = eq.getBand(i)
            band.cutoffFrequency = BandMapper.EDGES[i].toFloat()
            band.gain = gains[i].toFloat().coerceIn(-15f, 15f)
        }
        dp.setPostEqAllChannelsTo(eq)

        // Compresor suave solo cuando se usa el amplificador: doma picos antes del limitador.
        val comp = s.ampDb > 0.0
        val mbc = DynamicsProcessing.Mbc(true, comp, MBC_BANDS)
        val cutoffs = floatArrayOf(250f, 2500f, 20000f)
        for (i in 0 until MBC_BANDS) {
            mbc.setBand(
                i,
                DynamicsProcessing.MbcBand(comp, cutoffs[i], 10f, 120f, 2f, -20f, 6f, -90f, 1f, 0f, 0f),
            )
        }
        dp.setMbcAllChannelsTo(mbc)

        dp.setLimiterAllChannelsTo(
            DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f),
        )
        dp.enabled = true
        true
    } catch (_: RuntimeException) {
        false
    }

    override fun onDestroy() {
        SystemEqBridge.removeListener(listener)
        sessions.values.forEach { release(it) }
        sessions.clear()
        SystemEqBridge.publishSessionCount(0)
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "NEXUS.EQ", NotificationManager.IMPORTANCE_LOW))
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NEXUS.EQ activo")
            .setContentText("Ecualizador de sistema")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    companion object {
        const val ACTION_ATTACH = "cl.nexus.eq.ATTACH"
        const val ACTION_DETACH = "cl.nexus.eq.DETACH"
        const val EXTRA_SESSION = "session"
        private const val CHANNEL_ID = "nexus_eq_system"
        private const val NOTIF_ID = 42
        private const val MBC_BANDS = 3
    }
}
