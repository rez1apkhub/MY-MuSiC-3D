package com.mymusic3d.gl

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

/**
 * OpenGL ES 2.0 scene:
 *  mode 0 = Home hologram
 *  mode 1 = Home vinyl record with the current album on its label
 * Both modes share the same measured Home hero region; there is no separate player page.
 * Distinct scenes, switched immediately. Audio level (0..1) makes the scene pulse.
 */
class SceneRenderer : GLSurfaceView.Renderer {
    @Volatile var mode = 0
    @Volatile var level = 0f
    @Volatile var playing = false

    @Volatile private var pendingCovers: List<Bitmap>? = null
    @Volatile private var pendingLabel: Bitmap? = null
    private var lastCovers: List<Bitmap>? = null
    private var lastLabel: Bitmap? = null
    @Volatile private var target1 = floatArrayOf(0.02f, 0.20f, 0.28f)
    @Volatile private var target2 = floatArrayOf(0.12f, 0.02f, 0.18f)
    private val c1 = floatArrayOf(0.02f, 0.20f, 0.28f)
    private val c2 = floatArrayOf(0.12f, 0.02f, 0.18f)

    @Volatile var spectrum = FloatArray(32)
    @Volatile private var accentRgb = floatArrayOf(0.13f, 0.83f, 0.93f)
    private val barVals = FloatArray(32)
    private val pCount = 32
    private val pSeed = FloatArray(pCount * 4) { Math.random().toFloat() }
    private val pData = FloatArray(pCount * 9)
    private lateinit var cube: Mesh
    private lateinit var particles: Mesh

    fun setCovers(b: List<Bitmap>) { pendingCovers = b }
    fun setLabel(b: Bitmap) { pendingLabel = b }
    fun setHolo(b: Bitmap) { pendingHolo = b }
    fun setColors(accent: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        val s = hsv[1].coerceAtLeast(0.5f)
        fun rgb(h: Float, v: Float): FloatArray {
            val c = Color.HSVToColor(floatArrayOf(h, s, v))
            return floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        }
        accentRgb = floatArrayOf(Color.red(accent) / 255f, Color.green(accent) / 255f, Color.blue(accent) / 255f)
        target1 = rgb(hsv[0], 0.45f)
        target2 = rgb((hsv[0] + 70f) % 360f, 0.22f)
    }

    // ---- GL state ----
    private var prog = 0
    private var aPos = 0; private var aUV = 0; private var aColor = 0
    private var uMVP = 0; private var uTint = 0; private var uTex = 0
    private var uHolo = 0; private var uTime = 0
    private var holoFlag = 0f
    private var holoTex = 0
    @Volatile private var pendingHolo: Bitmap? = null
    private var lastHolo: Bitmap? = null
    private lateinit var holoRing: Mesh
    private lateinit var beams: Mesh
    private lateinit var holoGlow: Mesh
    private var whiteTex = 0
    private var coverTex = IntArray(0)
    private var labelTex = 0

    private class Mesh(data: FloatArray, val drawMode: Int) {
        val count = data.size / 9
        val buf: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }
        fun update(data: FloatArray) { buf.position(0); buf.put(data); buf.position(0) }
    }
    private lateinit var bg: Mesh
    private lateinit var quad: Mesh
    private lateinit var reflect: Mesh
    private lateinit var solid: Mesh
    private lateinit var grooves: Mesh
    private lateinit var label: Mesh
    private lateinit var hole: Mesh
    private lateinit var sheen: Mesh

    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16)
    private val model = FloatArray(16); private val tmp = FloatArray(16); private val plane = FloatArray(16)
    private val idm = FloatArray(16)
    private val bgData = FloatArray(36)
    private data class HeroBounds(val x: Int, val y: Int, val width: Int, val height: Int)
    @Volatile private var heroBounds: HeroBounds? = null
    private var surfaceWidth = 1
    private var surfaceHeight = 1
    private var lastViewport: HeroBounds? = null
    private var aspect = 0.5f
    fun setHeroBounds(x: Int, y: Int, width: Int, height: Int) {
        if (width > 0 && height > 0) heroBounds = HeroBounds(x, y, width, height)
    }
    private var lastNs = System.nanoTime()
    private var time = 0f
    private var spin = 0f; private var spinVel = 0f
    private var ringRot = 0f; private var armAng = -3f

    private val vs = """
        uniform mat4 uMVP; attribute vec4 aPos; attribute vec2 aUV; attribute vec4 aColor;
        varying vec2 vUV; varying vec4 vColor;
        void main(){ gl_Position = uMVP * aPos; vUV = aUV; vColor = aColor; gl_PointSize = 5.0; }
    """.trimIndent()
    private val fs = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif
        uniform sampler2D uTex; uniform vec4 uTint; uniform float uHolo; uniform float uTime;
        varying vec2 vUV; varying vec4 vColor;
        float hash(float n){ return fract(sin(n) * 43758.5453); }
        void main(){
            vec2 uv = vUV;
            float scan = 1.0;
            float band = 0.0;
            if (uHolo > 0.5) {
                scan = 0.93 + 0.07 * sin(uv.y * 290.0 - uTime * 2.0);
                float d = ((1.0 - fract(uTime * 0.2)) - uv.y) * 10.0;
                band = exp(-d * d);
            }
            vec4 c = texture2D(uTex, uv) * vColor * uTint;
            if (uHolo > 0.5) {
                c.rgb = c.rgb * scan + vec3(0.1, 0.55, 0.9) * band * 0.22 * c.a;
                float edge = smoothstep(0.0, 0.06, vUV.x) * (1.0 - smoothstep(0.94, 1.0, vUV.x)) * smoothstep(0.0, 0.04, vUV.y) * (1.0 - smoothstep(0.96, 1.0, vUV.y));
                c.a *= edge;
            }
            gl_FragColor = c;
        }
    """.trimIndent()

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        return s
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, compile(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(prog, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(prog)
        aPos = GLES20.glGetAttribLocation(prog, "aPos"); aUV = GLES20.glGetAttribLocation(prog, "aUV")
        aColor = GLES20.glGetAttribLocation(prog, "aColor")
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP"); uTint = GLES20.glGetUniformLocation(prog, "uTint")
        uTex = GLES20.glGetUniformLocation(prog, "uTex")
        uHolo = GLES20.glGetUniformLocation(prog, "uHolo"); uTime = GLES20.glGetUniformLocation(prog, "uTime")

        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0); whiteTex = t[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, whiteTex)
        val px = ByteBuffer.allocateDirect(4).put(byteArrayOf(-1, -1, -1, -1)); px.position(0)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
        texParams()
        coverTex = IntArray(0); labelTex = 0; holoTex = 0
        pendingCovers = pendingCovers ?: lastCovers
        pendingLabel = pendingLabel ?: lastLabel
        pendingHolo = pendingHolo ?: lastHolo

        buildMeshes()
        Matrix.setIdentityM(idm, 0)
        lastNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        surfaceWidth = w.coerceAtLeast(1)
        surfaceHeight = h.coerceAtLeast(1)
        lastViewport = null
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
    }

    private fun texParams() {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    }

    private fun upload() {
        pendingHolo?.let { b ->
            pendingHolo = null; lastHolo = b
            if (holoTex != 0) GLES20.glDeleteTextures(1, intArrayOf(holoTex), 0)
            val t = IntArray(1)
            GLES20.glGenTextures(1, t, 0); holoTex = t[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, holoTex); texParams()
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
        }
        pendingCovers?.let { list ->
            pendingCovers = null; lastCovers = list
            if (coverTex.isNotEmpty()) GLES20.glDeleteTextures(coverTex.size, coverTex, 0)
            coverTex = IntArray(list.size)
            if (list.isNotEmpty()) GLES20.glGenTextures(list.size, coverTex, 0)
            list.forEachIndexed { i, b ->
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, coverTex[i]); texParams()
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
            }
        }
        pendingLabel?.let { b ->
            pendingLabel = null; lastLabel = b
            if (labelTex != 0) GLES20.glDeleteTextures(1, intArrayOf(labelTex), 0)
            val t = IntArray(1)
            GLES20.glGenTextures(1, t, 0); labelTex = t[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, labelTex); texParams()
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
        }
    }

    // ---------------- Geometry ----------------
    private class VB {
        val l = ArrayList<Float>(4096)
        fun v(x: Float, y: Float, z: Float, u: Float, v: Float, c: FloatArray) {
            l.add(x); l.add(y); l.add(z); l.add(u); l.add(v); l.add(c[0]); l.add(c[1]); l.add(c[2]); l.add(c[3])
        }
        fun arr() = l.toFloatArray()
    }

    private fun addRing(vb: VB, r0: Float, r1: Float, segs: Int, z: Float, uvR: Float, col: (Float, Float) -> FloatArray) {
        fun vert(r: Float, a: Float) {
            val x = r * cos(a); val y = r * sin(a)
            val u = if (uvR > 0f) 0.5f + 0.5f * x / uvR else 0f
            val v = if (uvR > 0f) 0.5f - 0.5f * y / uvR else 0f
            vb.v(x, y, z, u, v, col(a, r))
        }
        for (s in 0 until segs) {
            val a0 = (2.0 * PI * s / segs).toFloat(); val a1 = (2.0 * PI * (s + 1) / segs).toFloat()
            vert(r0, a0); vert(r1, a0); vert(r1, a1)
            vert(r0, a0); vert(r1, a1); vert(r0, a1)
        }
    }

    private fun buildMeshes() {
        val w = floatArrayOf(1f, 1f, 1f, 1f)
        bg = Mesh(FloatArray(36), GLES20.GL_TRIANGLE_STRIP)
        quad = Mesh(floatArrayOf(
            -1f, -1f, 0f, 0f, 1f, 1f, 1f, 1f, 1f,
            1f, -1f, 0f, 1f, 1f, 1f, 1f, 1f, 1f,
            -1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f, 1f,
            1f, 1f, 0f, 1f, 0f, 1f, 1f, 1f, 1f), GLES20.GL_TRIANGLE_STRIP)
        reflect = Mesh(floatArrayOf(
            -1f, -1.04f, 0f, 0f, 1f, 1f, 1f, 1f, 0.42f,
            1f, -1.04f, 0f, 1f, 1f, 1f, 1f, 1f, 0.42f,
            -1f, -3f, 0f, 0f, 0f, 1f, 1f, 1f, 0f,
            1f, -3f, 0f, 1f, 0f, 1f, 1f, 1f, 0f), GLES20.GL_TRIANGLE_STRIP)

        var vb = VB()
        addRing(vb, 0f, 1f, 96, 0f, 0f) { _, _ -> floatArrayOf(0.03f, 0.03f, 0.035f, 1f) }
        solid = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        vb = VB()
        var k = 0
        var r = 0.47f
        while (r < 0.965f) {
            val shade = if (k % 2 == 0) 0.09f else 0.19f
            addRing(vb, r, r + 0.019f, 96, 0.004f, 0f) { a, _ ->
                val c = shade + 0.055f * sin(3f * a + k)
                floatArrayOf(c, c, c * 1.12f, 1f)
            }
            r += 0.019f; k++
        }
        addRing(vb, 0.965f, 0.985f, 96, 0.004f, 0f) { a, _ ->
            val glint = 0.38f + 0.33f * max(0f, cos(a - 0.6f))
            floatArrayOf(glint, glint * 1.08f, glint * 1.22f, 1f)
        }
        addRing(vb, 0.985f, 1f, 96, 0.004f, 0f) { _, _ -> floatArrayOf(0.10f, 0.11f, 0.15f, 1f) }
        grooves = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        vb = VB()
        addRing(vb, 0f, 0.45f, 64, 0.008f, 0.45f) { _, _ -> w }
        label = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        vb = VB()
        addRing(vb, 0f, 0.04f, 24, 0.012f, 0f) { _, _ -> floatArrayOf(0.02f, 0.02f, 0.02f, 1f) }
        hole = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        vb = VB()
        addRing(vb, 0.47f, 0.98f, 96, 0.016f, 0f) { a, _ ->
            val s1 = max(0f, cos(2f * (a - 0.9f))).pow(10)
            floatArrayOf(1f, 1f, 1f, 0.38f * s1)
        }
        sheen = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        // 3D bar (box) used by the circular spectrum visualizer
        vb = VB()
        fun face(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, sh: Float) {
            val col = floatArrayOf(sh, sh, sh, 1f)
            for (p in arrayOf(a, b, c, a, c, d)) vb.v(p[0], p[1], p[2], 0f, 0f, col)
        }
        face(floatArrayOf(-1f, 0f, 1f), floatArrayOf(1f, 0f, 1f), floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f), 0.85f)
        face(floatArrayOf(1f, 0f, -1f), floatArrayOf(-1f, 0f, -1f), floatArrayOf(-1f, 1f, -1f), floatArrayOf(1f, 1f, -1f), 0.5f)
        face(floatArrayOf(-1f, 0f, -1f), floatArrayOf(-1f, 0f, 1f), floatArrayOf(-1f, 1f, 1f), floatArrayOf(-1f, 1f, -1f), 0.65f)
        face(floatArrayOf(1f, 0f, 1f), floatArrayOf(1f, 0f, -1f), floatArrayOf(1f, 1f, -1f), floatArrayOf(1f, 1f, 1f), 0.65f)
        face(floatArrayOf(-1f, 1f, 1f), floatArrayOf(1f, 1f, 1f), floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f), 1f)
        cube = Mesh(vb.arr(), GLES20.GL_TRIANGLES)
        particles = Mesh(FloatArray(pCount * 9), GLES20.GL_POINTS)

        // dashed glowing ring used under the hologram
        vb = VB()
        addRing(vb, 0.95f, 1f, 120, 0f, 0f) { a, _ -> floatArrayOf(1f, 1f, 1f, if (sin(a * 14f) > -0.2f) 1f else 0.15f) }
        holoRing = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        // vertical light rays (cylinder of beams, bright at the bottom, fading upwards)
        vb = VB()
        val strips = 56
        for (i in 0 until strips) {
            val a0 = (2.0 * PI * i / strips).toFloat()
            val a1 = a0 + (2.0 * PI / strips * 0.55).toFloat()
            val base = 0.25f + 0.75f * (((i * 7919) % 13) / 13f)
            val cb = floatArrayOf(1f, 1f, 1f, base)
            val ct = floatArrayOf(1f, 1f, 1f, 0f)
            fun p(a: Float, y: Float, c: FloatArray) = vb.v(sin(a), y, cos(a), 0f, 0f, c)
            p(a0, 0f, cb); p(a1, 0f, cb); p(a1, 1f, ct)
            p(a0, 0f, cb); p(a1, 1f, ct); p(a0, 1f, ct)
        }
        beams = Mesh(vb.arr(), GLES20.GL_TRIANGLES)

        // soft glow disc on the plate
        vb = VB()
        var gr = 0f
        while (gr < 0.999f) {
            addRing(vb, gr, gr + 0.125f, 48, 0f, 0f) { _, rr -> floatArrayOf(1f, 1f, 1f, 0.9f * (1f - rr).coerceAtLeast(0f).pow(1.6f)) }
            gr += 0.125f
        }
        holoGlow = Mesh(vb.arr(), GLES20.GL_TRIANGLES)
    }

    // ---------------- Drawing ----------------
    private fun draw(m: Mesh, mvp: FloatArray, tex: Int, r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f) {
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0)
        GLES20.glUniform4f(uTint, r, g, b, a)
        GLES20.glUniform1f(uHolo, holoFlag)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glUniform1i(uTex, 0)
        m.buf.position(0); GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 36, m.buf)
        m.buf.position(3); GLES20.glVertexAttribPointer(aUV, 2, GLES20.GL_FLOAT, false, 36, m.buf)
        m.buf.position(5); GLES20.glVertexAttribPointer(aColor, 4, GLES20.GL_FLOAT, false, 36, m.buf)
        GLES20.glDrawArrays(m.drawMode, 0, m.count)
    }

    private fun mvpOf(m: FloatArray): FloatArray { Matrix.multiplyMM(tmp, 0, vp, 0, m, 0); return tmp }

    private fun putBg(i: Int, x: Float, y: Float, c: FloatArray) {
        val o = i * 9
        bgData[o] = x; bgData[o + 1] = y; bgData[o + 2] = 0f; bgData[o + 3] = 0f; bgData[o + 4] = 0f
        bgData[o + 5] = c[0]; bgData[o + 6] = c[1]; bgData[o + 7] = c[2]; bgData[o + 8] = 1f
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastNs) / 1e9f).coerceIn(0f, 0.05f)
        lastNs = now; time += dt
        upload()

        val k = min(1f, dt * 2f)
        val t1 = target1; val t2 = target2
        for (i in 0..2) { c1[i] += (t1[i] - c1[i]) * k; c2[i] += (t2[i] - c2[i]) * k }

        val vinyl = mode == 1
        spinVel += ((if (playing) 200f else 0f) - spinVel) * min(1f, dt * 2.5f)
        spin = (spin + spinVel * dt) % 360f
        ringRot += (12f + level * 70f) * dt
        armAng += ((if (playing) -29f else 1f) - armAng) * min(1f, dt * 3f)
        val lvl = level
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(prog)
        GLES20.glUniform1f(uTime, time % 200f)
        GLES20.glEnableVertexAttribArray(aPos); GLES20.glEnableVertexAttribArray(aUV); GLES20.glEnableVertexAttribArray(aColor)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)

        // --- dynamic gradient background ---
        val s = 0.5f + 0.5f * sin(time * 0.35f)
        val top = FloatArray(3) { (c1[it] * (1 - s) + c2[it] * s + lvl * 0.08f).coerceIn(0f, 1f) }
        val bot = FloatArray(3) { (c2[it] * (1 - s) + c1[it] * s) * 0.4f }
        putBg(0, -1f, -1f, bot); putBg(1, 1f, -1f, bot); putBg(2, -1f, 1f, top); putBg(3, 1f, 1f, top)
        bg.update(bgData)
        draw(bg, idm, whiteTex)

        // The Compose hero coordinates are top-left based; OpenGL uses bottom-left.
        // Keep the animated objects strictly in the measured hero, no overlap with
        // the controls, header or bottom navigation, even on small screens.
        val requested = heroBounds ?: return
        val x = requested.x.coerceIn(0, surfaceWidth - 1)
        val topY = requested.y.coerceIn(0, surfaceHeight - 1)
        val width = requested.width.coerceIn(1, surfaceWidth - x)
        val height = requested.height.coerceIn(1, surfaceHeight - topY)
        val viewport = HeroBounds(x, surfaceHeight - topY - height, width, height)
        GLES20.glViewport(viewport.x, viewport.y, viewport.width, viewport.height)
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
        GLES20.glScissor(viewport.x, viewport.y, viewport.width, viewport.height)
        if (viewport != lastViewport) {
            lastViewport = viewport
            aspect = width.toFloat() / height
            Matrix.perspectiveM(proj, 0, 38f, aspect, 1f, 30f)
            Matrix.setLookAtM(view, 0, 0f, 1.75f, 6.8f, 0f, 1.12f, 0f, 0f, 1f, 0f)
            Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        }
        val fit = min(1f, aspect / 1.12f)
        val acc = accentRgb

        // --- hologram-only floating glow particles ---
        if (!vinyl) {
        for (i in 0 until pCount) {
            val sx = pSeed[i * 4]; val sy = pSeed[i * 4 + 1]; val sz = pSeed[i * 4 + 2]; val sp = 0.15f + pSeed[i * 4 + 3] * 0.35f
            val o = i * 9
            pData[o] = (sx * 10f - 5f) + sin(time * 0.4f + sy * 6f) * 0.4f
            pData[o + 1] = ((sy * 8f + time * sp * (1f + lvl * 2f)) % 8f) - 3.5f
            pData[o + 2] = sz * 6f - 3f
            pData[o + 3] = 0f; pData[o + 4] = 0f
            pData[o + 5] = 0.6f + 0.4f * acc[0]; pData[o + 6] = 0.6f + 0.4f * acc[1]; pData[o + 7] = 0.6f + 0.4f * acc[2]
            pData[o + 8] = 0.09f + 0.25f * (0.5f + 0.5f * sin(time * 0.8f + sx * 20f))
        }
        particles.update(pData)
        draw(particles, vp, whiteTex)
        }

        // --- hologram-only 3D circular spectrum bars ---
        if (!vinyl) {
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
            val sp = spectrum
            for (i in 0 until 32) {
                val tgt = if (playing && i < sp.size) sp[i] else 0f
                barVals[i] += (tgt - barVals[i]) * min(1f, dt * 14f)
                val h = (0.035f + barVals[i] * 0.53f) * fit
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, 0f, -0.12f, 0f)
                Matrix.rotateM(model, 0, 360f * i / 32 + time * 5f, 0f, 1f, 0f)
                Matrix.translateM(model, 0, 0f, 0f, 1.9f * fit)
                Matrix.scaleM(model, 0, 0.075f * fit, h, 0.075f * fit)
                val br = 0.5f + 0.5f * barVals[i]
                draw(cube, mvpOf(model), whiteTex, acc[0] * br + 0.1f, acc[1] * br + 0.1f, acc[2] * br + 0.1f, 0.71f)
            }
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        }

        // --- enlarged hologram portrait with gentle parallax instead of edge-on spinning ---
        if (!vinyl && holoTex != 0) {
            val u = fit
            val cy = 1.39f + sin(time * 1.1f) * 0.035f
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE) // additive = glowing light
            // Soft illuminated base, then two fine prismatic rims.
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, 0f, cy - 1.58f * u, 0f)
            Matrix.rotateM(model, 0, -82f, 1f, 0f, 0f)
            Matrix.scaleM(model, 0, 1.85f * u, 1.85f * u, 1f)
            draw(holoGlow, mvpOf(model), whiteTex, acc[0], acc[1], acc[2], 0.26f)
            for (r in 0..1) {
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, 0f, cy - 1.58f * u, 0f)
                Matrix.rotateM(model, 0, -72f, 1f, 0f, 0f)
                Matrix.rotateM(model, 0, (if (r % 2 == 0) 1f else -1f) * time * (25f + 15f * r), 0f, 0f, 1f)
                val rs = (1.42f + 0.36f * r + 0.05f * lvl) * u
                Matrix.scaleM(model, 0, rs, rs, rs)
                draw(holoRing, mvpOf(model), whiteTex, acc[0], acc[1], acc[2], 0.75f - 0.20f * r)
            }
            // photo layers (ghost copies give real depth while it spins)
            holoFlag = 1f
            val photoYaw = sin(time * 0.62f) * 22f
            val facing = cos(photoYaw * PI.toFloat() / 180f)
            val layerZ = floatArrayOf(-0.095f, 0f)
            val layerA = floatArrayOf(0.20f, 1f)
            for (li in layerZ.indices) {
                Matrix.setIdentityM(model, 0)
                Matrix.translateM(model, 0, 0f, cy, 0f)
                Matrix.rotateM(model, 0, photoYaw, 0f, 1f, 0f)
                Matrix.translateM(model, 0, 0f, 0f, layerZ[li])
                val sc = 1.64f * u * (1f + 0.02f * lvl)
                Matrix.scaleM(model, 0, sc, sc, sc)
                val al = layerA[li] * (0.7f + 0.3f * facing)
                draw(quad, mvpOf(model), holoTex, 0.85f, 0.95f, 1f, al)
            }
            holoFlag = 0f
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        }

        // --- distinct 3D vinyl turntable: dark platter, spinning grooves and album label ---
        if (vinyl) {
            val a = fit
            Matrix.setIdentityM(plane, 0)
            Matrix.translateM(plane, 0, -0.20f * a, 1.12f, 0f)
            Matrix.rotateM(plane, 0, -27f, 1f, 0f, 0f)
            Matrix.rotateM(plane, 0, 5f * sin(time * 0.6f), 0f, 1f, 0f)
            Matrix.scaleM(plane, 0, a, a, a)
            val dr = 1.76f

            // Turntable deck and a bevel, clearly separate from the hologram pedestal.
            System.arraycopy(plane, 0, model, 0, 16)
            Matrix.translateM(model, 0, 0.16f, 0f, -0.25f)
            Matrix.scaleM(model, 0, 2.18f, 1.99f, 1f)
            draw(quad, mvpOf(model), whiteTex, 0.23f, 0.29f, 0.39f, 0.94f)
            System.arraycopy(plane, 0, model, 0, 16)
            Matrix.translateM(model, 0, 0.16f, 0f, -0.19f)
            Matrix.scaleM(model, 0, 2.12f, 1.93f, 1f)
            draw(quad, mvpOf(model), whiteTex, 0.055f, 0.075f, 0.12f, 1f)
            for (layer in 4 downTo 0) {
                System.arraycopy(plane, 0, model, 0, 16)
                Matrix.translateM(model, 0, 0f, 0f, -0.03f * layer)
                Matrix.scaleM(model, 0, dr, dr, 1f)
                draw(solid, mvpOf(model), whiteTex, 1f, 1f, 1f, 1f)
            }
            System.arraycopy(plane, 0, model, 0, 16)
            Matrix.scaleM(model, 0, dr, dr, 1f)
            Matrix.rotateM(model, 0, spin, 0f, 0f, 1f)
            draw(grooves, mvpOf(model), whiteTex, 1f, 1f, 1f, 1f)
            draw(label, mvpOf(model), if (labelTex != 0) labelTex else whiteTex, 1f, 1f, 1f, 1f)
            draw(hole, mvpOf(model), whiteTex, 1f, 1f, 1f, 1f)
            System.arraycopy(plane, 0, model, 0, 16)
            Matrix.scaleM(model, 0, dr, dr, 1f)
            draw(sheen, mvpOf(model), whiteTex, 1f, 1f, 1f, 1f)

            // Metallic tonearm, parked at right when paused; swings onto the record on play.
            System.arraycopy(plane, 0, model, 0, 16)
            Matrix.translateM(model, 0, 1.82f, 1.42f, 0.14f)
            Matrix.rotateM(model, 0, armAng, 0f, 0f, 1f)
            val pivot = model.copyOf()
            Matrix.scaleM(model, 0, 0.44f, 0.44f, 1f)
            draw(label, mvpOf(model), whiteTex, 0.78f, 0.80f, 0.90f, 1f)
            System.arraycopy(pivot, 0, model, 0, 16)
            Matrix.translateM(model, 0, 0f, -0.94f, 0f)
            Matrix.scaleM(model, 0, 0.048f, 0.94f, 1f)
            draw(quad, mvpOf(model), whiteTex, 0.78f, 0.84f, 0.94f, 1f)
            System.arraycopy(pivot, 0, model, 0, 16)
            Matrix.translateM(model, 0, 0f, -1.93f, 0.01f)
            Matrix.scaleM(model, 0, 0.095f, 0.17f, 1f)
            draw(quad, mvpOf(model), whiteTex, 0.81f, 0.59f, 0.28f, 1f)
        }
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    }
}
