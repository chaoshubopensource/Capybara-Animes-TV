package com.capybara.animes

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.media3.common.Player
import io.github.peerless2012.ass.Ass
import io.github.peerless2012.ass.AssRender
import io.github.peerless2012.ass.AssTex
import io.github.peerless2012.ass.AssTrack
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/** Motor libass (um só no app). Tudo que é nativo roda numa linha de execução própria. */
object AssEngine {
    val thread = Executors.newSingleThreadExecutor()
    private var ass: Ass? = null

    fun get(ctx: Context): Ass = ass ?: Ass().also { a ->
        // Trebuchet MS: a fonte das legendas da Crunchyroll (a mesma do site)
        ctx.assets.list("fonts")?.forEach { f -> a.addFont(f, ctx.assets.open("fonts/$f").use { it.readBytes() }) }
        ass = a
    }

    val available: Boolean by lazy { runCatching { System.loadLibrary("asskt") }.isSuccess }
}

/** Desenha a legenda .ass por cima do vídeo, com estilos, posições e karaokê. */
class AssView(context: Context) : View(context) {
    var player: Player? = null
    var zoom = false
    var on = false
    var onFrame: () -> Unit = {}

    private var track: AssTrack? = null
    private var render: AssRender? = null
    private var shownData: String? = null
    private var images: List<AssTex> = emptyList()
    private var scaleDraw = 1f
    private var left0 = 0f
    private var top0 = 0f
    @Volatile private var busy = false
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun load(data: String?) {
        if (data === shownData) return
        shownData = data
        images = emptyList()
        invalidate()
        val ctx = context.applicationContext
        AssEngine.thread.execute {
            track = null
            render = null
            if (data != null) runCatching {
                val ass = AssEngine.get(ctx)
                val t = ass.createTrack()
                t.readBuffer(data.toByteArray())
                track = t
                render = ass.createRender().also { it.setTrack(t) }
            }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            frame()
            postDelayed(this, 33)
        }
    }

    private fun frame() {
        val p = player ?: return
        val vw = p.videoSize.width
        val vh = p.videoSize.height
        if (busy || !on || shownData == null || vw <= 0 || vh <= 0 || width <= 0 || height <= 0) return
        val sx = width.toFloat() / vw
        val sy = height.toFloat() / vh
        val s = if (zoom) max(sx, sy) else min(sx, sy)
        val w = vw * s
        val h = vh * s
        // desenha na resolução da tela (até 1080p); roda em outra linha, não trava o vídeo
        val fh = min(h, 1080f)
        val k = h / fh
        val fw = (w / k).toInt()
        val x = (width - w) / 2
        val y = (height - h) / 2
        val time = p.currentPosition
        busy = true
        AssEngine.thread.execute {
            val r = render
            val result = runCatching {
                r?.setStorageSize(vw, vh)
                r?.setFrameSize(fw, fh.toInt())
                r?.renderFrame(time, true)
            }.getOrNull()
            post {
                busy = false
                if (r != null && (result == null || result.changed != 0)) {
                    images = result?.images?.toList() ?: emptyList()
                    scaleDraw = k
                    left0 = x
                    top0 = y
                    invalidate()
                    onFrame()
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (!on) return
        canvas.translate(left0, top0)
        canvas.scale(scaleDraw, scaleDraw)
        images.forEach {
            val c = it.color
            val rgb = c ushr 8
            val a = 255 - (c and 0xFF)
            paint.color = (a shl 24) or rgb
            canvas.drawBitmap(it.bitmap, it.x.toFloat(), it.y.toFloat(), paint)
        }
    }
}

/** troca só o visual das falas (fonte, cor, contorno); posição, itálico, placas e karaokê ficam */
fun crunchyroll(ass: String): String {
    val py = Regex("(?m)^PlayResY\\s*:\\s*(\\d+)").find(ass)?.groupValues?.get(1)?.toIntOrNull() ?: 288
    val k = py / 288.0
    val other = Regex("(?i)sign|song|karaoke|romaji|title|credit|^(op|ed)\\b")
    return ass.replace(Regex("(?m)^Style:[ \t]*([^\r\n]*)")) { m ->
        val f = m.groupValues[1].split(",").toMutableList()
        // 18 = alinhamento: 2 é embaixo (falas), 8 é em cima
        if (f.size < 23 || f[18].trim() !in listOf("2", "8") || other.containsMatchIn(f[0])) return@replace m.value
        f[1] = "Trebuchet MS"
        f[2] = (19 * k).toInt().toString()
        f[3] = "&H00FFFFFF"
        f[5] = "&H00000000"
        f[6] = "&H80000000"
        f[7] = "-1"
        f[15] = "1"
        f[16] = (1.3 * k).toString()
        f[17] = (0.6 * k).toString()
        "Style: " + f.joinToString(",")
    }
}
