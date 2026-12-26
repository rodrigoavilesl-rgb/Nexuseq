package cl.nexus.eq

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.system.Route
import cl.nexus.eq.system.RouteKind
import cl.nexus.eq.system.SoundRepo
import cl.nexus.eq.system.SystemEqBridge
import cl.nexus.eq.system.SystemEqService
import cl.nexus.eq.ui.EqViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Pruebas en Android real (emulador): motor de sistema, reproductor Hi-Res y capturas de cada pantalla. */
@UnstableApi
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context = ins.targetContext

    @Before fun grant() {
        for (p in listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) runCatching { ins.uiAutomation.grantRuntimePermission(ctx.packageName, p) }
        ins.runOnMainSync { SoundRepo.init(ctx); SoundRepo.toStage(SoundRepo.FULL) }
    }

    private fun waitFor(what: String, ms: Long = 12000, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!ok()) { if (System.currentTimeMillis() > end) throw AssertionError("$what · último evento: ${SystemEqBridge.lastEvent}"); Thread.sleep(100) }
    }

    /** La nave se anima sin parar, así que nunca hay «reposo»: ActivityScenario se quedaría esperando. */
    private inner class Screen(i: Intent) : AutoCloseable {
        @Volatile var a: MainActivity? = null
        private val cb = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(x: Activity) { if (x is MainActivity) a = x }
            override fun onActivityCreated(x: Activity, b: Bundle?) = Unit
            override fun onActivityStarted(x: Activity) = Unit
            override fun onActivityPaused(x: Activity) = Unit
            override fun onActivityStopped(x: Activity) = Unit
            override fun onActivitySaveInstanceState(x: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(x: Activity) { if (x === a) a = null }
        }
        init {
            (ctx.applicationContext as Application).registerActivityLifecycleCallbacks(cb)
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            waitFor("la pantalla no abrió", 40000) { a != null }
        }
        fun onActivity(f: (MainActivity) -> Unit) {
            val l = CountDownLatch(1); var err: Throwable? = null
            Handler(Looper.getMainLooper()).post { try { f(a!!) } catch (t: Throwable) { err = t }; l.countDown() }
            assertTrue("hilo principal bloqueado", l.await(20, TimeUnit.SECONDS)); err?.let { throw it }
        }
        override fun close() {
            onActivity { it.finish() }; waitFor("no cerró") { a == null }
            (ctx.applicationContext as Application).unregisterActivityLifecycleCallbacks(cb)
        }
    }

    private fun shot(name: String) {
        val b = ins.uiAutomation.takeScreenshot() ?: return
        val dir = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Riff sintético: bombo, bajo, acorde distorsionado y platillo. */
    private fun riff(sec: Int, fs: Int): DoubleArray {
        val r = java.util.Random(5); val beat = fs * 60 / 150
        return DoubleArray(sec * fs) { i ->
            val t = i.toDouble() / fs; val b = i % beat; val tb = b.toDouble() / fs
            val kick = sin(2 * PI * (50 * tb + 6 * (1 - exp(-tb * 30)))) * exp(-tb * 9)
            val root = listOf(82.4, 82.4, 98.0, 110.0)[(i / beat / 2) % 4]
            val saw = (1..18).sumOf { k -> sin(2 * PI * root * k * t) / k + 0.7 * sin(2 * PI * root * 1.5 * k * t) / k }
            val hat = r.nextGaussian() * exp(-((i % (beat / 2)).toDouble() / fs) * 45)
            0.45 * kick + 0.16 * kotlin.math.tanh(saw * 1.6) + 0.10 * hat
        }
    }

    private fun wav24(f: File, x: DoubleArray, fs: Int) {
        val data = x.size * 6
        val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(fs).putInt(fs * 6).putShort(6).putShort(24)
        b.put("data".toByteArray()).putInt(data)
        for (v in x) { val s = (v.coerceIn(-1.0, 1.0) * 8388607).toInt(); repeat(2) { b.put(s.toByte()).put((s shr 8).toByte()).put((s shr 16).toByte()) } }
        f.writeBytes(b.array())
    }

    @Test fun systemEngine_accepts96Bands_onALiveSession() {
        val fs = 48000
        val pcm = riff(4, fs).let { x -> ShortArray(x.size) { (x[it] * 30000).toInt().toShort() } }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(fs).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(pcm.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        track.write(pcm, 0, pcm.size); track.setLoopPoints(0, pcm.size, -1); track.play()
        // Igual que cuando Spotify abre «Ecualizador»: la actividad recibe su sesión.
        val panel = Intent(ctx, MainActivity::class.java).setAction(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, track.audioSessionId).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, "com.spotify.music")
        Screen(panel).use { sc ->
            waitFor("sin enganche") { SystemEqBridge.sessionCount == 1 }
            assertTrue("bandas ${SystemEqBridge.engineBands}", SystemEqBridge.engineBands >= 93)
            sc.onActivity { a ->
                val vm = ViewModelProvider(a)[EqViewModel::class.java]
                for (p in Presets.all) vm.selectPreset(p)
                vm.setAdaptive(true); vm.setAmp(6.0); vm.compare(true); vm.compare(false)
                vm.setAmp(0.0); vm.selectPreset(Presets.byId("death_metal")!!)
            }
            Thread.sleep(3500)
            assertEquals("el motor rechazó un cambio: ${SystemEqBridge.lastEvent}", 1, SystemEqBridge.sessionCount)
            shot("1-nave-enlazada")
            sc.onActivity { val vm = ViewModelProvider(it)[EqViewModel::class.java]; vm.setParty(true); vm.setClean(2) }
            Thread.sleep(1500); shot("1-fiesta-limpieza"); assertEquals("${SystemEqBridge.lastEvent}", 1, SystemEqBridge.sessionCount); assertEquals(60, SystemEqBridge.sound.boost)
            sc.onActivity { val vm = ViewModelProvider(it)[EqViewModel::class.java]; vm.setParty(false); vm.setClean(0) }
            // Encendido por pasos: cada etapa cambia lo que suena.
            sc.onActivity { ViewModelProvider(it)[EqViewModel::class.java].shutDown() }
            Thread.sleep(1500); shot("2-puente-apagada")
            assertTrue(SystemEqBridge.sound.bypass)
            sc.onActivity { ViewModelProvider(it)[EqViewModel::class.java].ignite() }
            Thread.sleep(2900); shot("2-puente-encendiendo")
            waitFor("no terminó de encender") { SoundRepo.powered && !SystemEqBridge.sound.bypass }
            Thread.sleep(2500); shot("2-puente-encendida")
            sc.onActivity { ViewModelProvider(it)[EqViewModel::class.java].runCheck() }
            var done = false
            waitFor("la prueba de oído no terminó", 40000) { sc.onActivity { done = ViewModelProvider(it)[EqViewModel::class.java].check.done }; done }
            assertEquals(1, SystemEqBridge.sessionCount); assertTrue(SystemEqBridge.sound.filters.any { it.gainDb != 0.0 })
            // Avisos de Spotify: canción en pantalla y sonido fijo por artista, que entra y sale solo.
            fun song(t: String, ar: String) = ctx.sendBroadcast(Intent("com.spotify.music.metadatachanged").setPackage(ctx.packageName).putExtra("id", t).putExtra("track", t).putExtra("artist", ar).putExtra("length", 240000).putExtra("playing", true))
            fun preset(): String { var p = ""; sc.onActivity { p = ViewModelProvider(it)[EqViewModel::class.java].s.presetId }; return p }
            song("Tema uno", "Banda A"); waitFor("no llegó el aviso de Spotify") { SoundRepo.artist == "Banda A" }
            sc.onActivity { val vm = ViewModelProvider(it)[EqViewModel::class.java]; vm.pinArtist(true); vm.selectPreset(Presets.byId("doom")!!) }
            song("Tema dos", "Banda B"); waitFor("no volvió al sonido del parlante") { preset() == "death_metal" }
            song("Una canción de nombre largo", "Banda A"); waitFor("no puso el sonido del artista") { preset() == "doom" }
            Thread.sleep(1500); shot("8-spotify")
            sc.onActivity { ViewModelProvider(it)[EqViewModel::class.java].pinArtist(false) }; assertEquals("death_metal", preset())
            // Notificación: las tres teclas.
            fun tap(a: String) = ctx.startService(Intent(ctx, SystemEqService::class.java).setAction(a))
            tap(SystemEqService.ACTION_CLEAN); waitFor("limpieza") { SystemEqBridge.sound.clean == 1 }
            tap(SystemEqService.ACTION_NEXT); waitFor("otro sonido") { preset() == "rock" }
            ins.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS); Thread.sleep(3000); shot("8-notificacion")
            ins.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); Thread.sleep(1000)
            tap(SystemEqService.ACTION_POWER); waitFor("apagar") { SystemEqBridge.sound.bypass }
            tap(SystemEqService.ACTION_POWER); waitFor("encender") { SoundRepo.powered }
            sc.onActivity { val vm = ViewModelProvider(it)[EqViewModel::class.java]; vm.setClean(0); vm.selectPreset(Presets.byId("death_metal")!!) }
            val seen = ArrayList<FloatArray>()
            waitFor("el espectro no llega") { seen.add(sc.a!!.tap.levels); sc.a!!.tap.live && seen.size > 25 }
            val moving = (0 until 24).count { b -> seen.maxOf { it[b] } - seen.minOf { it[b] } > 0.05f }
            assertTrue("el vitral no se mueve: $moving bandas", moving >= 6)
        }
        ctx.startService(Intent(ctx, SystemEqService::class.java).setAction(SystemEqService.ACTION_DETACH).putExtra(SystemEqService.EXTRA_SESSION, track.audioSessionId))
        waitFor("no soltó la sesión") { SystemEqBridge.sessionCount == 0 }
        track.release()
    }

    @Test fun hiResFile_runsThroughTheDac_andScreensRender() {
        val f = File(ctx.cacheDir, "Riff de prueba.wav"); wav24(f, riff(40, 96000), 96000)
        Screen(Intent(ctx, MainActivity::class.java)).use { sc ->
            lateinit var vm: EqViewModel
            sc.onActivity { a -> vm = ViewModelProvider(a)[EqViewModel::class.java]; vm.selectPreset(Presets.byId("thrash")!!); vm.playFiles(listOf(Uri.fromFile(f))) }
            waitFor("no procesó audio") { vm.engine.hires.peak > 0.05f }
            assertEquals("96 kHz · 24 bit  →  192 kHz · float 32", vm.engine.hires.format.replace("float 32  →", "24 bit  →"))
            assertTrue(vm.engine.hires.peak <= 0.892f)
            fun pos(): Long { var p = 0L; sc.onActivity { p = vm.engine.player.currentPosition }; return p }
            waitFor("no avanza", 30000) { pos() > 1500 }
            var p0 = 0L; sc.onActivity { p0 = vm.engine.player.currentPosition }
            Thread.sleep(3000)
            var p1 = 0L; sc.onActivity { p1 = vm.engine.player.currentPosition }
            assertTrue("avance ${p1 - p0} ms", p1 - p0 in 2000..4500)
            shot("2-nave-archivo")
            sc.onActivity { vm.setDac(vm.s.dac.copy(oversample = 1, tube = 0.4, crossfeed = 0.3)) }
            Thread.sleep(2500)
            var p2 = 0L; sc.onActivity { p2 = vm.engine.player.currentPosition }
            assertTrue("tras cambiar DAC: $p1 → $p2", p2 > p1); assertTrue(vm.engine.hires.format.contains("→  96 kHz"))
        }
        for ((i, n) in listOf(1 to "3-sonidos", 2 to "4-forja", 3 to "5-organo", 5 to "7-taller")) {
            Screen(Intent(ctx, MainActivity::class.java).putExtra("tab", i)).use { sc ->
                sc.onActivity { a -> val vm = ViewModelProvider(a)[EqViewModel::class.java]; if (i == 3) listOf(3.0, 4.5, 2.0, -3.0, -1.5, 0.0, 1.0, 2.5, 3.5, 2.0).forEachIndexed { b, v -> vm.setBand(b, v) } }
                Thread.sleep(3200); shot(n)
                if (i == 2) for (k in 1..2) { ins.uiAutomation.executeShellCommand("input swipe 540 1900 540 500 700").close(); Thread.sleep(2500); shot("$n-$k") }
            }
        }
    }

    @Test fun speakerChange_swapsTheSound_andCalibrationFailsGracefully() {
        Screen(Intent(ctx, MainActivity::class.java).putExtra("tab", 4)).use { sc ->
            lateinit var vm: EqViewModel
            val phone = Route(RouteKind.PHONE, "x")
            sc.onActivity { a ->
                vm = ViewModelProvider(a)[EqViewModel::class.java]
                SoundRepo.arrive(phone); vm.selectPreset(Presets.byId("doom")!!)
                SoundRepo.arrive(Route(RouteKind.BLUETOOTH, "AIWA AWS244BT")); SoundRepo.arrive(Route(RouteKind.BLUETOOTH, "BLIK-BASS400"))
                SoundRepo.arrive(Route(RouteKind.BLUETOOTH, "Mifa_A90"))
            }
            sc.onActivity {
                assertEquals("thrash", vm.s.presetId); assertTrue(vm.speaker.guard)
                assertEquals(Presets.byId("thrash")!!.filters.size + 2, SystemEqBridge.sound.filters.size)
                vm.setTreble(1.5)
                SoundRepo.arrive(phone); assertEquals("doom", vm.s.presetId)
                SoundRepo.arrive(Route(RouteKind.BLUETOOTH, "Mifa_A90")); assertEquals(1.5, vm.s.treble, 0.0)
            }
            Thread.sleep(3000); shot("6-parlantes")
            // Emulador sin parlante ni micrófono reales: debe explicar el problema, no caerse.
            sc.onActivity { vm.measure() }
            Thread.sleep(2500); shot("6-parlantes-midiendo")
            waitFor("la medición no terminó", 40000) { !vm.calib.busy }
            File(ctx.getExternalFilesDir(null), "shots/calib.txt").writeText("tomas=${vm.calib.takes.size} mensaje=${vm.calib.message}")
            assertTrue(vm.calib.message != null || vm.calib.takes.isNotEmpty())
            sc.onActivity { SoundRepo.editSpeaker { it.copy(calibration = listOf(cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.PEAKING, 900.0, -2.5, 1.5), cl.nexus.eq.dsp.FilterSpec(cl.nexus.eq.dsp.FilterType.PEAKING, 3600.0, 2.2, 1.5))) } }
            Thread.sleep(1500); ins.uiAutomation.executeShellCommand("input swipe 540 1900 540 600 700").close(); Thread.sleep(2500); shot("6-parlantes-2")
        }
        Screen(Intent(ctx, MainActivity::class.java).putExtra("gate", 0.35f)).use { Thread.sleep(3500); shot("0-puertas") }
    }
}
