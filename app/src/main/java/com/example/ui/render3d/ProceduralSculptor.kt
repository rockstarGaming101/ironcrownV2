package com.example.ui.render3d

import android.opengl.EGL14
import android.opengl.EGLContext
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.*

data class LoftRing(
    val offset: Float,
    val rx: Float,
    val rz: Float,
    val offsetY: Float = 0f,
    val offsetZ: Float = 0f,
    val pinchTop: Float = 1f
)

data class SculptedRing(
    val offset: Float,
    val rx: Float,
    val rz: Float,
    val offsetY: Float = 0f,
    val offsetZ: Float = 0f,
    val pinchTop: Float = 1f,
    val cleftTop: Float = 0f,
    val cleftBottom: Float = 0f,
    val ridgeSide: Float = 0f,
    val aoShade: Float = 1f
)

data class SpineRing(
    val px: Float,
    val py: Float,
    val pz: Float,
    val rx: Float,
    val rz: Float,
    val pinchDorsal: Float = 1f,
    val cleftDorsal: Float = 0f,
    val cleftVentral: Float = 0f,
    val aoShade: Float = 1f
)

data class SpineShellRing(
    val x: Float,
    val cy: Float,
    val ry: Float,
    val rz: Float,
    val ao: Float = 1f
)

fun hasValidGlContext(): Boolean =
    EGL14.eglGetCurrentContext() != EGL14.EGL_NO_CONTEXT

fun isSameValidGlContext(ownerContext: EGLContext?): Boolean {
    if (ownerContext == null || ownerContext == EGL14.EGL_NO_CONTEXT) return false
    val cur = EGL14.eglGetCurrentContext()
    return cur != EGL14.EGL_NO_CONTEXT && cur == ownerContext
}

data class MeshHandle(
    var vaoId: Int,
    var vboId: Int,
    var indexCount: Int
) {
    private var ownerContext: EGLContext =
        if (vaoId != 0) EGL14.eglGetCurrentContext() else EGL14.EGL_NO_CONTEXT

    fun populateFrom(other: MeshHandle) {
        vaoId = other.vaoId
        vboId = other.vboId
        indexCount = other.indexCount
        ownerContext = other.ownerContext
    }

    fun release() {
        if (isSameValidGlContext(ownerContext)) {
            if (vboId != 0 && GLES30.glIsBuffer(vboId)) {
                GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
            }
            if (vaoId != 0 && GLES30.glIsVertexArray(vaoId)) {
                GLES30.glDeleteVertexArrays(1, intArrayOf(vaoId), 0)
            }
        }
        vboId = 0
        vaoId = 0
        indexCount = 0
        ownerContext = EGL14.EGL_NO_CONTEXT
    }

    companion object {
        fun empty(): MeshHandle = MeshHandle(0, 0, 0)
    }
}

class SculptMeshBuilder {
    private val vertices = ArrayList<Float>(1024)
    private var curR = 1f
    private var curG = 1f
    private var curB = 1f
    private var curLayer = PbrMaterialBank.MAT_STONE

    fun setMaterial(r: Float, g: Float, b: Float, matLayer: Float) {
        curR = r; curG = g; curB = b; curLayer = matLayer
    }

    fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float, ao: Float = 1f) {
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        vertices.add(x); vertices.add(y); vertices.add(z)
        vertices.add(nx / len); vertices.add(ny / len); vertices.add(nz / len)
        vertices.add(u); vertices.add(v)
        vertices.add(curR * ao); vertices.add(curG * ao); vertices.add(curB * ao)
        vertices.add(curLayer)
    }

    private fun emitTriangle(
        ax: Float, ay: Float, az: Float, anx: Float, any: Float, anz: Float, au: Float, av: Float, aAo: Float,
        bx: Float, by: Float, bz: Float, bnx: Float, bny: Float, bnz: Float, bu: Float, bv: Float, bAo: Float,
        cx: Float, cy: Float, cz: Float, cnx: Float, cny: Float, cnz: Float, cu: Float, cv: Float, cAo: Float,
        enforceOutward: Boolean = false
    ) {
        var flip = false
        if (enforceOutward) {
            val e1x = bx - ax; val e1y = by - ay; val e1z = bz - az
            val e2x = cx - ax; val e2y = cy - ay; val e2z = cz - az
            val fnx = e1y * e2z - e1z * e2y
            val fny = e1z * e2x - e1x * e2z
            val fnz = e1x * e2y - e1y * e2x
            val avgNx = anx + bnx + cnx
            val avgNy = any + bny + cny
            val avgNz = anz + bnz + cnz
            if (fnx * avgNx + fny * avgNy + fnz * avgNz < 0f) {
                flip = true
            }
        }
        if (!flip) {
            addVertex(ax, ay, az, anx, any, anz, au, av, aAo)
            addVertex(bx, by, bz, bnx, bny, bnz, bu, bv, bAo)
            addVertex(cx, cy, cz, cnx, cny, cnz, cu, cv, cAo)
        } else {
            addVertex(ax, ay, az, anx, any, anz, au, av, aAo)
            addVertex(cx, cy, cz, cnx, cny, cnz, cu, cv, cAo)
            addVertex(bx, by, bz, bnx, bny, bnz, bu, bv, bAo)
        }
    }

    private fun emitTriangle(
        ax: Float, ay: Float, az: Float, anx: Float, any: Float, anz: Float, au: Float, av: Float,
        bx: Float, by: Float, bz: Float, bnx: Float, bny: Float, bnz: Float, bu: Float, bv: Float,
        cx: Float, cy: Float, cz: Float, cnx: Float, cny: Float, cnz: Float, cu: Float, cv: Float,
        enforceOutward: Boolean = false
    ) {
        emitTriangle(ax, ay, az, anx, any, anz, au, av, 1f, bx, by, bz, bnx, bny, bnz, bu, bv, 1f, cx, cy, cz, cnx, cny, cnz, cu, cv, 1f, enforceOutward)
    }

    fun addSmoothLoft(
        cx: Float,
        cy: Float,
        cz: Float,
        rings: List<LoftRing>,
        sides: Int = 14,
        capBottom: Boolean = true,
        capTop: Boolean = true,
        axisAlongX: Boolean = false,
        uvTileU: Float = 1f,
        uvTileV: Float = 1f
    ) {
        val sculpted = rings.map {
            SculptedRing(it.offset, it.rx, it.rz, it.offsetY, it.offsetZ, it.pinchTop)
        }
        addSculptedLoft(cx, cy, cz, sculpted, sides, capBottom, capTop, axisAlongX, uvTileU, uvTileV)
    }

    fun addSculptedLoft(
        cx: Float,
        cy: Float,
        cz: Float,
        rings: List<SculptedRing>,
        sides: Int = 18,
        capBottom: Boolean = true,
        capTop: Boolean = true,
        axisAlongX: Boolean = false,
        uvTileU: Float = 1f,
        uvTileV: Float = 1f,
        radialOffsetFn: ((ringIdx: Int, theta: Float) -> Float)? = null,
        aoFn: ((ringIdx: Int, theta: Float) -> Float)? = null
    ) {
        if (rings.size < 2) return
        val rows = rings.size
        val cols = sides + 1
        val px = Array(rows) { FloatArray(cols) }
        val py = Array(rows) { FloatArray(cols) }
        val pz = Array(rows) { FloatArray(cols) }
        val pAo = Array(rows) { FloatArray(cols) }

        for (i in 0 until rows) {
            val r = rings[i]
            for (j in 0 until cols) {
                val theta = (j.toFloat() / sides) * (2f * PI.toFloat())
                val ct = cos(theta)
                val st = sin(theta)
                val radialAdd = radialOffsetFn?.invoke(i, theta) ?: 0f
                val aoMul = aoFn?.invoke(i, theta) ?: 1f
                pAo[i][j] = (r.aoShade * aoMul).coerceIn(0.28f, 1.05f)

                if (!axisAlongX) {
                    val topFactor = if (ct > 0f) r.pinchTop else 1f
                    val cleft = -r.cleftTop * exp(-theta.let { val d = atan2(st, ct); d * d } * 9f) -
                        r.cleftBottom * exp(-atan2(-st, -ct).let { it * it } * 9f)
                    val sideBulge = r.ridgeSide * st * st
                    val rxEff = (r.rx * topFactor + cleft + radialAdd).coerceAtLeast(0.002f)
                    val rzEff = (r.rz + sideBulge + radialAdd).coerceAtLeast(0.002f)
                    px[i][j] = cx + r.offsetY + rxEff * ct
                    py[i][j] = cy + r.offset
                    pz[i][j] = cz + r.offsetZ + rzEff * st
                } else {
                    val topFactor = if (ct > 0f) r.pinchTop else 1f
                    val angSigned = atan2(st, ct)
                    val angBot = atan2(-st, -ct)
                    val cleft = -r.cleftTop * exp(-(angSigned * angSigned) * 8f) -
                        r.cleftBottom * exp(-(angBot * angBot) * 8f)
                    val sideBulge = r.ridgeSide * st * st
                    val rxEff = (r.rx * topFactor + cleft + radialAdd).coerceAtLeast(0.002f)
                    val rzEff = (r.rz + sideBulge + radialAdd).coerceAtLeast(0.002f)
                    px[i][j] = cx + r.offset
                    py[i][j] = cy + r.offsetY + rxEff * ct
                    pz[i][j] = cz + r.offsetZ + rzEff * st
                }
            }
        }

        val pnx = Array(rows) { FloatArray(cols) }
        val pny = Array(rows) { FloatArray(cols) }
        val pnz = Array(rows) { FloatArray(cols) }
        computeGridNormals(rows, sides, cols, px, py, pz, pnx, pny, pnz, rings, axisAlongX)

        for (i in 0 until rows - 1) {
            val v0 = (i.toFloat() / (rows - 1)) * uvTileV
            val v1 = ((i + 1).toFloat() / (rows - 1)) * uvTileV
            for (j in 0 until sides) {
                val u0 = (j.toFloat() / sides) * uvTileU
                val u1 = ((j + 1).toFloat() / sides) * uvTileU
                emitTriangle(
                    px[i][j], py[i][j], pz[i][j], pnx[i][j], pny[i][j], pnz[i][j], u0, v0, pAo[i][j],
                    px[i][j + 1], py[i][j + 1], pz[i][j + 1], pnx[i][j + 1], pny[i][j + 1], pnz[i][j + 1], u1, v0, pAo[i][j + 1],
                    px[i + 1][j + 1], py[i + 1][j + 1], pz[i + 1][j + 1], pnx[i + 1][j + 1], pny[i + 1][j + 1], pnz[i + 1][j + 1], u1, v1, pAo[i + 1][j + 1],
                    enforceOutward = true
                )
                emitTriangle(
                    px[i][j], py[i][j], pz[i][j], pnx[i][j], pny[i][j], pnz[i][j], u0, v0, pAo[i][j],
                    px[i + 1][j + 1], py[i + 1][j + 1], pz[i + 1][j + 1], pnx[i + 1][j + 1], pny[i + 1][j + 1], pnz[i + 1][j + 1], u1, v1, pAo[i + 1][j + 1],
                    px[i + 1][j], py[i + 1][j], pz[i + 1][j], pnx[i + 1][j], pny[i + 1][j], pnz[i + 1][j], u0, v1, pAo[i + 1][j],
                    enforceOutward = true
                )
            }
        }

        if (capBottom && (rings.first().rx > 0.008f || rings.first().rz > 0.008f)) {
            val r = rings.first()
            val (bcx, bcy, bcz) = if (!axisAlongX) Triple(cx + r.offsetY, cy + r.offset, cz + r.offsetZ)
            else Triple(cx + r.offset, cy + r.offsetY, cz + r.offsetZ)
            val (bnx, bny, bnz) = if (!axisAlongX) Triple(0f, -1f, 0f) else Triple(-1f, 0f, 0f)
            for (j in 0 until sides) {
                emitTriangle(
                    bcx, bcy, bcz, bnx, bny, bnz, 0.5f, 0.5f, r.aoShade,
                    px[0][j], py[0][j], pz[0][j], bnx, bny, bnz, 0f, 0f, pAo[0][j],
                    px[0][j + 1], py[0][j + 1], pz[0][j + 1], bnx, bny, bnz, 1f, 0f, pAo[0][j + 1],
                    enforceOutward = true
                )
            }
        }

        if (capTop && (rings.last().rx > 0.008f || rings.last().rz > 0.008f)) {
            val r = rings.last()
            val last = rows - 1
            val (tcx, tcy, tcz) = if (!axisAlongX) Triple(cx + r.offsetY, cy + r.offset, cz + r.offsetZ)
            else Triple(cx + r.offset, cy + r.offsetY, cz + r.offsetZ)
            val (tnx, tny, tnz) = if (!axisAlongX) Triple(0f, 1f, 0f) else Triple(1f, 0f, 0f)
            for (j in 0 until sides) {
                emitTriangle(
                    tcx, tcy, tcz, tnx, tny, tnz, 0.5f, 0.5f, r.aoShade,
                    px[last][j + 1], py[last][j + 1], pz[last][j + 1], tnx, tny, tnz, 1f, 0f, pAo[last][j + 1],
                    px[last][j], py[last][j], pz[last][j], tnx, tny, tnz, 0f, 0f, pAo[last][j],
                    enforceOutward = true
                )
            }
        }
    }

    /**
     * Spine-aligned procedural loft: each ring cross-section is oriented perpendicular to the 3D curve tangent,
     * eliminating wedge skewing on curved horse necks, downward-angled equine skulls, hocked hindlegs, and plumes.
     */
    fun addLoftAlongSpine(
        rings: List<SpineRing>,
        sides: Int = 18,
        capStart: Boolean = true,
        capEnd: Boolean = true,
        uvTileU: Float = 1f,
        uvTileV: Float = 1f,
        rightHintX: Float = 0f,
        rightHintY: Float = 0f,
        rightHintZ: Float = 1f,
        radialOffsetFn: ((ringIdx: Int, theta: Float) -> Float)? = null,
        aoFn: ((ringIdx: Int, theta: Float) -> Float)? = null
    ) {
        if (rings.size < 2) return
        val rows = rings.size
        val cols = sides + 1
        val px = Array(rows) { FloatArray(cols) }
        val py = Array(rows) { FloatArray(cols) }
        val pz = Array(rows) { FloatArray(cols) }
        val pAo = Array(rows) { FloatArray(cols) }
        val centerX = FloatArray(rows)
        val centerY = FloatArray(rows)
        val centerZ = FloatArray(rows)

        for (i in 0 until rows) {
            val prev = rings[(i - 1).coerceAtLeast(0)]
            val next = rings[(i + 1).coerceAtMost(rows - 1)]
            var tx = next.px - prev.px
            var ty = next.py - prev.py
            var tz = next.pz - prev.pz
            val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f)
            tx /= tLen; ty /= tLen; tz /= tLen

            // Project hint onto plane perpendicular to T to get local right axis
            val dotH = rightHintX * tx + rightHintY * ty + rightHintZ * tz
            var rxA = rightHintX - tx * dotH
            var ryA = rightHintY - ty * dotH
            var rzA = rightHintZ - tz * dotH
            var rLen = sqrt(rxA * rxA + ryA * ryA + rzA * rzA)
            if (rLen < 1e-4f) {
                val altX = if (abs(ty) < 0.9f) 0f else 1f
                val altY = if (abs(ty) < 0.9f) 1f else 0f
                rxA = altY * tz - 0f * ty
                ryA = 0f * tx - altX * tz
                rzA = altX * ty - altY * tx
                rLen = sqrt(rxA * rxA + ryA * ryA + rzA * rzA).coerceAtLeast(1e-5f)
            }
            rxA /= rLen; ryA /= rLen; rzA /= rLen

            // U_dorsal = R x T
            val uxA = ryA * tz - rzA * ty
            val uyA = rzA * tx - rxA * tz
            val uzA = rxA * ty - ryA * tx

            val r = rings[i]
            centerX[i] = r.px; centerY[i] = r.py; centerZ[i] = r.pz

            for (j in 0 until cols) {
                val theta = (j.toFloat() / sides) * (2f * PI.toFloat())
                val ct = cos(theta)
                val st = sin(theta)
                val angSigned = atan2(st, ct)
                val angBot = atan2(-st, -ct)
                val topFactor = if (ct > 0f) r.pinchDorsal else 1f
                val cleft = -r.cleftDorsal * exp(-(angSigned * angSigned) * 8f) -
                    r.cleftVentral * exp(-(angBot * angBot) * 8f)
                val disp = radialOffsetFn?.invoke(i, theta) ?: 0f
                val aoMul = aoFn?.invoke(i, theta) ?: 1f
                pAo[i][j] = (r.aoShade * aoMul).coerceIn(0.28f, 1.05f)

                val dR = (r.rx * topFactor + cleft + disp).coerceAtLeast(0.002f) * ct
                val sR = (r.rz + disp).coerceAtLeast(0.002f) * st
                px[i][j] = r.px + uxA * dR + rxA * sR
                py[i][j] = r.py + uyA * dR + ryA * sR
                pz[i][j] = r.pz + uzA * dR + rzA * sR
            }
        }

        val pnx = Array(rows) { FloatArray(cols) }
        val pny = Array(rows) { FloatArray(cols) }
        val pnz = Array(rows) { FloatArray(cols) }
        for (i in 0 until rows) {
            val iPrev = (i - 1).coerceAtLeast(0)
            val iNext = (i + 1).coerceAtMost(rows - 1)
            for (j in 0 until cols) {
                val jPrev = if (j == 0) sides - 1 else j - 1
                val jNext = if (j == sides) 1 else j + 1
                val dvx = px[iNext][j] - px[iPrev][j]
                val dvy = py[iNext][j] - py[iPrev][j]
                val dvz = pz[iNext][j] - pz[iPrev][j]
                val dux = px[i][jNext] - px[i][jPrev]
                val duy = py[i][jNext] - py[i][jPrev]
                val duz = pz[i][jNext] - pz[i][jPrev]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                val outX = px[i][j] - centerX[i]
                val outY = py[i][j] - centerY[i]
                val outZ = pz[i][j] - centerZ[i]
                if (nx * outX + ny * outY + nz * outZ < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                }
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                if (nLen > 1e-5f) {
                    pnx[i][j] = nx / nLen; pny[i][j] = ny / nLen; pnz[i][j] = nz / nLen
                } else {
                    val oLen = sqrt(outX * outX + outY * outY + outZ * outZ).coerceAtLeast(1e-5f)
                    pnx[i][j] = outX / oLen; pny[i][j] = outY / oLen; pnz[i][j] = outZ / oLen
                }
            }
        }

        for (i in 0 until rows - 1) {
            val v0 = (i.toFloat() / (rows - 1)) * uvTileV
            val v1 = ((i + 1).toFloat() / (rows - 1)) * uvTileV
            for (j in 0 until sides) {
                val u0 = (j.toFloat() / sides) * uvTileU
                val u1 = ((j + 1).toFloat() / sides) * uvTileU
                emitTriangle(
                    px[i][j], py[i][j], pz[i][j], pnx[i][j], pny[i][j], pnz[i][j], u0, v0, pAo[i][j],
                    px[i][j + 1], py[i][j + 1], pz[i][j + 1], pnx[i][j + 1], pny[i][j + 1], pnz[i][j + 1], u1, v0, pAo[i][j + 1],
                    px[i + 1][j + 1], py[i + 1][j + 1], pz[i + 1][j + 1], pnx[i + 1][j + 1], pny[i + 1][j + 1], pnz[i + 1][j + 1], u1, v1, pAo[i + 1][j + 1],
                    enforceOutward = true
                )
                emitTriangle(
                    px[i][j], py[i][j], pz[i][j], pnx[i][j], pny[i][j], pnz[i][j], u0, v0, pAo[i][j],
                    px[i + 1][j + 1], py[i + 1][j + 1], pz[i + 1][j + 1], pnx[i + 1][j + 1], pny[i + 1][j + 1], pnz[i + 1][j + 1], u1, v1, pAo[i + 1][j + 1],
                    px[i + 1][j], py[i + 1][j], pz[i + 1][j], pnx[i + 1][j], pny[i + 1][j], pnz[i + 1][j], u0, v1, pAo[i + 1][j],
                    enforceOutward = true
                )
            }
        }

        if (capStart && (rings.first().rx > 0.008f || rings.first().rz > 0.008f)) {
            val r0 = rings.first(); val r1 = rings[1]
            val tnx = r0.px - r1.px; val tny = r0.py - r1.py; val tnz = r0.pz - r1.pz
            for (j in 0 until sides) {
                emitTriangle(
                    r0.px, r0.py, r0.pz, tnx, tny, tnz, 0.5f, 0.5f, r0.aoShade,
                    px[0][j], py[0][j], pz[0][j], tnx, tny, tnz, 0f, 0f, pAo[0][j],
                    px[0][j + 1], py[0][j + 1], pz[0][j + 1], tnx, tny, tnz, 1f, 0f, pAo[0][j + 1],
                    enforceOutward = true
                )
            }
        }

        if (capEnd && (rings.last().rx > 0.008f || rings.last().rz > 0.008f)) {
            val last = rows - 1
            val rN = rings[last]; val rPrev = rings[last - 1]
            val tnx = rN.px - rPrev.px; val tny = rN.py - rPrev.py; val tnz = rN.pz - rPrev.pz
            for (j in 0 until sides) {
                emitTriangle(
                    rN.px, rN.py, rN.pz, tnx, tny, tnz, 0.5f, 0.5f, rN.aoShade,
                    px[last][j + 1], py[last][j + 1], pz[last][j + 1], tnx, tny, tnz, 1f, 0f, pAo[last][j + 1],
                    px[last][j], py[last][j], pz[last][j], tnx, tny, tnz, 0f, 0f, pAo[last][j],
                    enforceOutward = true
                )
            }
        }
    }

    private fun computeGridNormals(
        rows: Int, sides: Int, cols: Int,
        px: Array<FloatArray>, py: Array<FloatArray>, pz: Array<FloatArray>,
        pnx: Array<FloatArray>, pny: Array<FloatArray>, pnz: Array<FloatArray>,
        rings: List<SculptedRing>, axisAlongX: Boolean
    ) {
        for (i in 0 until rows) {
            val iPrev = (i - 1).coerceAtLeast(0)
            val iNext = (i + 1).coerceAtMost(rows - 1)
            val r = rings[i]
            var cAvgX = 0f; var cAvgY = 0f; var cAvgZ = 0f
            for (j in 0 until sides) {
                cAvgX += px[i][j]; cAvgY += py[i][j]; cAvgZ += pz[i][j]
            }
            cAvgX /= sides; cAvgY /= sides; cAvgZ /= sides

            for (j in 0 until cols) {
                val jPrev = if (j == 0) sides - 1 else j - 1
                val jNext = if (j == sides) 1 else j + 1
                val dvx = px[iNext][j] - px[iPrev][j]
                val dvy = py[iNext][j] - py[iPrev][j]
                val dvz = pz[iNext][j] - pz[iPrev][j]
                val dux = px[i][jNext] - px[i][jPrev]
                val duy = py[i][jNext] - py[i][jPrev]
                val duz = pz[i][jNext] - pz[i][jPrev]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                val outX = px[i][j] - cAvgX
                val outY = py[i][j] - cAvgY
                val outZ = pz[i][j] - cAvgZ
                if (nx * outX + ny * outY + nz * outZ < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                }
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                if (nLen > 1e-5f) {
                    pnx[i][j] = nx / nLen; pny[i][j] = ny / nLen; pnz[i][j] = nz / nLen
                } else {
                    val oLen = sqrt(outX * outX + outY * outY + outZ * outZ).coerceAtLeast(1e-5f)
                    if (oLen > 1e-4f) {
                        pnx[i][j] = outX / oLen; pny[i][j] = outY / oLen; pnz[i][j] = outZ / oLen
                    } else {
                        pnx[i][j] = if (axisAlongX) (if (i == 0) -1f else 1f) else 0f
                        pny[i][j] = if (!axisAlongX) (if (i == 0) -1f else 1f) else 0f
                        pnz[i][j] = 0f
                    }
                }
            }
        }
        val unused = rings.size
    }

    fun addEllipsoid(
        cx: Float,
        cy: Float,
        cz: Float,
        rx: Float,
        ry: Float,
        rz: Float,
        stacks: Int = 8,
        slices: Int = 14
    ) {
        val rings = ArrayList<LoftRing>(stacks + 1)
        for (i in 0..stacks) {
            val phi = -PI.toFloat() * 0.5f + (i.toFloat() / stacks) * PI.toFloat()
            val y = sin(phi) * ry
            val radScale = cos(phi).coerceAtLeast(0.002f)
            rings.add(LoftRing(offset = y, rx = rx * radScale, rz = rz * radScale))
        }
        addSmoothLoft(cx, cy, cz, rings, sides = slices, capBottom = false, capTop = false)
    }

    fun addCurvedShell(
        cx: Float,
        cy: Float,
        cz: Float,
        radius: Float,
        arcRad: Float,
        centerAngleRad: Float,
        height: Float,
        thickness: Float,
        topScale: Float = 1f,
        bottomScale: Float = 1f,
        segments: Int = 8,
        tiltRad: Float = 0f,
        rzRadius: Float = radius,
        axisAlongX: Boolean = false,
        uvTileU: Float = 1f,
        uvTileV: Float = 1f
    ) {
        val halfT = thickness * 0.5f
        val halfH = height * 0.5f

        if (!axisAlongX) {
            val zTilt = sin(tiltRad) * halfH
            val yTilt = cos(tiltRad) * halfH
            val outRx = radius + halfT
            val inRx = (radius - halfT).coerceAtLeast(0.015f)
            val outRz = rzRadius + halfT
            val inRz = (rzRadius - halfT).coerceAtLeast(0.015f)

            for (i in 0 until segments) {
                val a0 = centerAngleRad - arcRad * 0.5f + (i.toFloat() / segments) * arcRad
                val a1 = centerAngleRad - arcRad * 0.5f + ((i + 1).toFloat() / segments) * arcRad
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val u0 = (i.toFloat() / segments) * uvTileU
                val u1 = ((i + 1).toFloat() / segments) * uvTileU

                val n0x = c0 / outRx.coerceAtLeast(0.02f); val n0z = s0 / outRz.coerceAtLeast(0.02f)
                val n1x = c1 / outRx.coerceAtLeast(0.02f); val n1z = s1 / outRz.coerceAtLeast(0.02f)

                val ob0x = cx + c0 * outRx * bottomScale; val ob0z = cz + s0 * outRz * bottomScale - zTilt
                val ob1x = cx + c1 * outRx * bottomScale; val ob1z = cz + s1 * outRz * bottomScale - zTilt
                val ot0x = cx + c0 * outRx * topScale; val ot0z = cz + s0 * outRz * topScale + zTilt
                val ot1x = cx + c1 * outRx * topScale; val ot1z = cz + s1 * outRz * topScale + zTilt
                emitTriangle(
                    ob0x, cy - yTilt, ob0z, n0x, 0f, n0z, u0, 0f, 0.94f,
                    ot1x, cy + yTilt, ot1z, n1x, 0f, n1z, u1, uvTileV, 1.0f,
                    ob1x, cy - yTilt, ob1z, n1x, 0f, n1z, u1, 0f, 0.94f,
                    enforceOutward = true
                )
                emitTriangle(
                    ob0x, cy - yTilt, ob0z, n0x, 0f, n0z, u0, 0f, 0.94f,
                    ot0x, cy + yTilt, ot0z, n0x, 0f, n0z, u0, uvTileV, 1.0f,
                    ot1x, cy + yTilt, ot1z, n1x, 0f, n1z, u1, uvTileV, 1.0f,
                    enforceOutward = true
                )

                val ib0x = cx + c0 * inRx * bottomScale; val ib0z = cz + s0 * inRz * bottomScale - zTilt
                val ib1x = cx + c1 * inRx * bottomScale; val ib1z = cz + s1 * inRz * bottomScale - zTilt
                val it0x = cx + c0 * inRx * topScale; val it0z = cz + s0 * inRz * topScale + zTilt
                val it1x = cx + c1 * inRx * topScale; val it1z = cz + s1 * inRz * topScale + zTilt
                emitTriangle(
                    ib0x, cy - yTilt, ib0z, -n0x, 0f, -n0z, u0, 0f, 0.72f,
                    ib1x, cy - yTilt, ib1z, -n1x, 0f, -n1z, u1, 0f, 0.72f,
                    it1x, cy + yTilt, it1z, -n1x, 0f, -n1z, u1, uvTileV, 0.78f,
                    enforceOutward = true
                )
                emitTriangle(
                    ib0x, cy - yTilt, ib0z, -n0x, 0f, -n0z, u0, 0f, 0.72f,
                    it1x, cy + yTilt, it1z, -n1x, 0f, -n1z, u1, uvTileV, 0.78f,
                    it0x, cy + yTilt, it0z, -n0x, 0f, -n0z, u0, uvTileV, 0.78f,
                    enforceOutward = true
                )

                emitTriangle(
                    ot0x, cy + yTilt, ot0z, 0f, 1f, 0f, u0, 0f, 0.96f,
                    it1x, cy + yTilt, it1z, 0f, 1f, 0f, u1, 1f, 0.88f,
                    ot1x, cy + yTilt, ot1z, 0f, 1f, 0f, u1, 0f, 0.96f,
                    enforceOutward = true
                )
                emitTriangle(
                    ot0x, cy + yTilt, ot0z, 0f, 1f, 0f, u0, 0f, 0.96f,
                    it0x, cy + yTilt, it0z, 0f, 1f, 0f, u0, 1f, 0.88f,
                    it1x, cy + yTilt, it1z, 0f, 1f, 0f, u1, 1f, 0.88f,
                    enforceOutward = true
                )
                emitTriangle(
                    ob0x, cy - yTilt, ob0z, 0f, -1f, 0f, u0, 0f, 0.84f,
                    ob1x, cy - yTilt, ob1z, 0f, -1f, 0f, u1, 0f, 0.84f,
                    ib1x, cy - yTilt, ib1z, 0f, -1f, 0f, u1, 1f, 0.78f,
                    enforceOutward = true
                )
                emitTriangle(
                    ob0x, cy - yTilt, ob0z, 0f, -1f, 0f, u0, 0f, 0.84f,
                    ib1x, cy - yTilt, ib1z, 0f, -1f, 0f, u1, 1f, 0.78f,
                    ib0x, cy - yTilt, ib0z, 0f, -1f, 0f, u0, 1f, 0.78f,
                    enforceOutward = true
                )
                if (i == 0 && arcRad < 6.1f) {
                    emitTriangle(ob0x, cy - yTilt, ob0z, s0, 0f, -c0, 0f, 0f, 0.85f, ib0x, cy - yTilt, ib0z, s0, 0f, -c0, 1f, 0f, 0.85f, it0x, cy + yTilt, it0z, s0, 0f, -c0, 1f, 1f, 0.88f, true)
                    emitTriangle(ob0x, cy - yTilt, ob0z, s0, 0f, -c0, 0f, 0f, 0.85f, it0x, cy + yTilt, it0z, s0, 0f, -c0, 1f, 1f, 0.88f, ot0x, cy + yTilt, ot0z, s0, 0f, -c0, 0f, 1f, 0.88f, true)
                }
                if (i == segments - 1 && arcRad < 6.1f) {
                    emitTriangle(ob1x, cy - yTilt, ob1z, -s1, 0f, c1, 0f, 0f, 0.85f, ot1x, cy + yTilt, ot1z, -s1, 0f, c1, 0f, 1f, 0.88f, it1x, cy + yTilt, it1z, -s1, 0f, c1, 1f, 1f, 0.88f, true)
                    emitTriangle(ob1x, cy - yTilt, ob1z, -s1, 0f, c1, 0f, 0f, 0.85f, it1x, cy + yTilt, it1z, -s1, 0f, c1, 1f, 1f, 0.88f, ib1x, cy - yTilt, ib1z, -s1, 0f, c1, 1f, 0f, 0.85f, true)
                }
            }
        } else {
            val outRy = radius + halfT
            val inRy = (radius - halfT).coerceAtLeast(0.015f)
            val outRz = rzRadius + halfT
            val inRz = (rzRadius - halfT).coerceAtLeast(0.015f)
            val x0 = cx - halfH
            val x1 = cx + halfH
            val yTiltShift = sin(tiltRad) * halfH

            for (i in 0 until segments) {
                val a0 = centerAngleRad - arcRad * 0.5f + (i.toFloat() / segments) * arcRad
                val a1 = centerAngleRad - arcRad * 0.5f + ((i + 1).toFloat() / segments) * arcRad
                val c0 = cos(a0); val s0 = sin(a0)
                val c1 = cos(a1); val s1 = sin(a1)
                val u0 = (i.toFloat() / segments) * uvTileU
                val u1 = ((i + 1).toFloat() / segments) * uvTileU

                val n0y = c0 / outRy.coerceAtLeast(0.02f); val n0z = s0 / outRz.coerceAtLeast(0.02f)
                val n1y = c1 / outRy.coerceAtLeast(0.02f); val n1z = s1 / outRz.coerceAtLeast(0.02f)

                val ob0y = cy - yTiltShift + c0 * outRy * bottomScale; val ob0z = cz + s0 * outRz * bottomScale
                val ob1y = cy - yTiltShift + c1 * outRy * bottomScale; val ob1z = cz + s1 * outRz * bottomScale
                val ot0y = cy + yTiltShift + c0 * outRy * topScale; val ot0z = cz + s0 * outRz * topScale
                val ot1y = cy + yTiltShift + c1 * outRy * topScale; val ot1z = cz + s1 * outRz * topScale
                emitTriangle(
                    x0, ob0y, ob0z, 0f, n0y, n0z, u0, 0f, 0.96f,
                    x1, ot1y, ot1z, 0f, n1y, n1z, u1, uvTileV, 1.0f,
                    x0, ob1y, ob1z, 0f, n1y, n1z, u1, 0f, 0.96f,
                    enforceOutward = true
                )
                emitTriangle(
                    x0, ob0y, ob0z, 0f, n0y, n0z, u0, 0f, 0.96f,
                    x1, ot0y, ot0z, 0f, n0y, n0z, u0, uvTileV, 1.0f,
                    x1, ot1y, ot1z, 0f, n1y, n1z, u1, uvTileV, 1.0f,
                    enforceOutward = true
                )

                val ib0y = cy - yTiltShift + c0 * inRy * bottomScale; val ib0z = cz + s0 * inRz * bottomScale
                val ib1y = cy - yTiltShift + c1 * inRy * bottomScale; val ib1z = cz + s1 * inRz * bottomScale
                val it0y = cy + yTiltShift + c0 * inRy * topScale; val it0z = cz + s0 * inRz * topScale
                val it1y = cy + yTiltShift + c1 * inRy * topScale; val it1z = cz + s1 * inRz * topScale
                emitTriangle(
                    x0, ib0y, ib0z, 0f, -n0y, -n0z, u0, 0f, 0.72f,
                    x0, ib1y, ib1z, 0f, -n1y, -n1z, u1, 0f, 0.72f,
                    x1, it1y, it1z, 0f, -n1y, -n1z, u1, uvTileV, 0.78f,
                    enforceOutward = true
                )
                emitTriangle(
                    x0, ib0y, ib0z, 0f, -n0y, -n0z, u0, 0f, 0.72f,
                    x1, it1y, it1z, 0f, -n1y, -n1z, u1, uvTileV, 0.78f,
                    x1, it0y, it0z, 0f, -n0y, -n0z, u0, uvTileV, 0.78f,
                    enforceOutward = true
                )

                emitTriangle(x1, ot0y, ot0z, 1f, 0f, 0f, u0, 0f, 0.92f, x1, it1y, it1z, 1f, 0f, 0f, u1, 1f, 0.85f, x1, ot1y, ot1z, 1f, 0f, 0f, u1, 0f, 0.92f, true)
                emitTriangle(x1, ot0y, ot0z, 1f, 0f, 0f, u0, 0f, 0.92f, x1, it0y, it0z, 1f, 0f, 0f, u0, 1f, 0.85f, x1, it1y, it1z, 1f, 0f, 0f, u1, 1f, 0.85f, true)
                emitTriangle(x0, ob0y, ob0z, -1f, 0f, 0f, u0, 0f, 0.86f, x0, ob1y, ob1z, -1f, 0f, 0f, u1, 0f, 0.86f, x0, ib1y, ib1z, -1f, 0f, 0f, u1, 1f, 0.80f, true)
                emitTriangle(x0, ob0y, ob0z, -1f, 0f, 0f, u0, 0f, 0.86f, x0, ib1y, ib1z, -1f, 0f, 0f, u1, 1f, 0.80f, x0, ib0y, ib0z, -1f, 0f, 0f, u0, 1f, 0.80f, true)

                if (i == 0 && arcRad < 6.1f) {
                    emitTriangle(x0, ob0y, ob0z, 0f, s0, -c0, 0f, 0f, 0.86f, x0, ib0y, ib0z, 0f, s0, -c0, 1f, 0f, 0.86f, x1, it0y, it0z, 0f, s0, -c0, 1f, 1f, 0.88f, true)
                    emitTriangle(x0, ob0y, ob0z, 0f, s0, -c0, 0f, 0f, 0.86f, x1, it0y, it0z, 0f, s0, -c0, 1f, 1f, 0.88f, x1, ot0y, ot0z, 0f, s0, -c0, 0f, 1f, 0.88f, true)
                }
                if (i == segments - 1 && arcRad < 6.1f) {
                    emitTriangle(x0, ob1y, ob1z, 0f, -s1, c1, 0f, 0f, 0.86f, x1, ot1y, ot1z, 0f, -s1, c1, 0f, 1f, 0.88f, x1, it1y, it1z, 0f, -s1, c1, 1f, 1f, 0.88f, true)
                    emitTriangle(x0, ob1y, ob1z, 0f, -s1, c1, 0f, 0f, 0.86f, x1, it1y, it1z, 0f, -s1, c1, 1f, 1f, 0.88f, x0, ib1y, ib1z, 0f, -s1, c1, 1f, 0f, 0.86f, true)
                }
            }
        }
    }

    /**
     * Multi-ring contoured shell draped over the horizontal +X equine spine (0 = +Y dorsal crest, +-PI/2 = +-Z flanks).
     * Creates seamless saddle pads, contoured cantle/pommel war saddles, split heraldic caparisons, and chest peytrals.
     */
    fun addHorseDrapeShell(
        rings: List<SpineShellRing>,
        centerAngleRad: Float,
        arcRad: Float,
        thickness: Float,
        segments: Int = 18,
        uvTileU: Float = 1.6f,
        uvTileV: Float = 1.4f,
        radialOffsetFn: ((ringIdx: Int, angle: Float) -> Float)? = null
    ) {
        if (rings.size < 2) return
        val rows = rings.size
        val cols = segments + 1
        val halfT = thickness * 0.5f

        val ox = Array(rows) { FloatArray(cols) }
        val oy = Array(rows) { FloatArray(cols) }
        val oz = Array(rows) { FloatArray(cols) }
        val ix = Array(rows) { FloatArray(cols) }
        val iy = Array(rows) { FloatArray(cols) }
        val iz = Array(rows) { FloatArray(cols) }
        val aoArr = Array(rows) { FloatArray(cols) }

        for (i in 0 until rows) {
            val r = rings[i]
            for (j in 0 until cols) {
                val u = j.toFloat() / segments
                val a = centerAngleRad - arcRad * 0.5f + u * arcRad
                val ca = cos(a); val sa = sin(a)
                val extra = radialOffsetFn?.invoke(i, a) ?: 0f
                val outRy = (r.ry + extra + halfT).coerceAtLeast(0.02f)
                val outRz = (r.rz + extra + halfT).coerceAtLeast(0.02f)
                val inRy = (r.ry + extra - halfT).coerceAtLeast(0.01f)
                val inRz = (r.rz + extra - halfT).coerceAtLeast(0.01f)
                ox[i][j] = r.x
                oy[i][j] = r.cy + ca * outRy
                oz[i][j] = sa * outRz
                ix[i][j] = r.x
                iy[i][j] = r.cy + ca * inRy
                iz[i][j] = sa * inRz
                aoArr[i][j] = r.ao
            }
        }

        val onx = Array(rows) { FloatArray(cols) }
        val ony = Array(rows) { FloatArray(cols) }
        val onz = Array(rows) { FloatArray(cols) }
        for (i in 0 until rows) {
            val ip = (i - 1).coerceAtLeast(0)
            val inx = (i + 1).coerceAtMost(rows - 1)
            val r = rings[i]
            for (j in 0 until cols) {
                val jp = (j - 1).coerceAtLeast(0)
                val jn = (j + 1).coerceAtMost(segments)
                val dux = ox[i][jn] - ox[i][jp]; val duy = oy[i][jn] - oy[i][jp]; val duz = oz[i][jn] - oz[i][jp]
                val dvx = ox[inx][j] - ox[ip][j]; val dvy = oy[inx][j] - oy[ip][j]; val dvz = oz[inx][j] - oz[ip][j]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                val outY = oy[i][j] - r.cy
                val outZ = oz[i][j]
                if (ny * outY + nz * outZ < 0f) {
                    nx = -nx; ny = -ny; nz = -nz
                }
                val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
                onx[i][j] = nx / l; ony[i][j] = ny / l; onz[i][j] = nz / l
            }
        }

        for (i in 0 until rows - 1) {
            val v0 = (i.toFloat() / (rows - 1)) * uvTileV
            val v1 = ((i + 1).toFloat() / (rows - 1)) * uvTileV
            for (j in 0 until segments) {
                val u0 = (j.toFloat() / segments) * uvTileU
                val u1 = ((j + 1).toFloat() / segments) * uvTileU
                emitTriangle(
                    ox[i][j], oy[i][j], oz[i][j], onx[i][j], ony[i][j], onz[i][j], u0, v0, aoArr[i][j],
                    ox[i][j + 1], oy[i][j + 1], oz[i][j + 1], onx[i][j + 1], ony[i][j + 1], onz[i][j + 1], u1, v0, aoArr[i][j + 1],
                    ox[i + 1][j + 1], oy[i + 1][j + 1], oz[i + 1][j + 1], onx[i + 1][j + 1], ony[i + 1][j + 1], onz[i + 1][j + 1], u1, v1, aoArr[i + 1][j + 1],
                    enforceOutward = true
                )
                emitTriangle(
                    ox[i][j], oy[i][j], oz[i][j], onx[i][j], ony[i][j], onz[i][j], u0, v0, aoArr[i][j],
                    ox[i + 1][j + 1], oy[i + 1][j + 1], oz[i + 1][j + 1], onx[i + 1][j + 1], ony[i + 1][j + 1], onz[i + 1][j + 1], u1, v1, aoArr[i + 1][j + 1],
                    ox[i + 1][j], oy[i + 1][j], oz[i + 1][j], onx[i + 1][j], ony[i + 1][j], onz[i + 1][j], u0, v1, aoArr[i + 1][j],
                    enforceOutward = true
                )

                emitTriangle(
                    ix[i][j], iy[i][j], iz[i][j], -onx[i][j], -ony[i][j], -onz[i][j], u0, v0, aoArr[i][j] * 0.72f,
                    ix[i + 1][j + 1], iy[i + 1][j + 1], iz[i + 1][j + 1], -onx[i + 1][j + 1], -ony[i + 1][j + 1], -onz[i + 1][j + 1], u1, v1, aoArr[i + 1][j + 1] * 0.72f,
                    ix[i][j + 1], iy[i][j + 1], iz[i][j + 1], -onx[i][j + 1], -ony[i][j + 1], -onz[i][j + 1], u1, v0, aoArr[i][j + 1] * 0.72f,
                    enforceOutward = true
                )
                emitTriangle(
                    ix[i][j], iy[i][j], iz[i][j], -onx[i][j], -ony[i][j], -onz[i][j], u0, v0, aoArr[i][j] * 0.72f,
                    ix[i + 1][j], iy[i + 1][j], iz[i + 1][j], -onx[i + 1][j], -ony[i + 1][j], -onz[i + 1][j], u0, v1, aoArr[i + 1][j] * 0.72f,
                    ix[i + 1][j + 1], iy[i + 1][j + 1], iz[i + 1][j + 1], -onx[i + 1][j + 1], -ony[i + 1][j + 1], -onz[i + 1][j + 1], u1, v1, aoArr[i + 1][j + 1] * 0.72f,
                    enforceOutward = true
                )
            }
        }

        // Closed edge bevels around all 4 shell boundaries
        for (j in 0 until segments) {
            val u0 = j.toFloat() / segments; val u1 = (j + 1).toFloat() / segments
            emitTriangle(ox[0][j], oy[0][j], oz[0][j], -1f, 0f, 0f, u0, 0f, 0.86f, ox[0][j + 1], oy[0][j + 1], oz[0][j + 1], -1f, 0f, 0f, u1, 0f, 0.86f, ix[0][j + 1], iy[0][j + 1], iz[0][j + 1], -1f, 0f, 0f, u1, 1f, 0.80f, true)
            emitTriangle(ox[0][j], oy[0][j], oz[0][j], -1f, 0f, 0f, u0, 0f, 0.86f, ix[0][j + 1], iy[0][j + 1], iz[0][j + 1], -1f, 0f, 0f, u1, 1f, 0.80f, ix[0][j], iy[0][j], iz[0][j], -1f, 0f, 0f, u0, 1f, 0.80f, true)
            val l = rows - 1
            emitTriangle(ox[l][j], oy[l][j], oz[l][j], 1f, 0f, 0f, u0, 0f, 0.86f, ix[l][j + 1], iy[l][j + 1], iz[l][j + 1], 1f, 0f, 0f, u1, 1f, 0.80f, ox[l][j + 1], oy[l][j + 1], oz[l][j + 1], 1f, 0f, 0f, u1, 0f, 0.86f, true)
            emitTriangle(ox[l][j], oy[l][j], oz[l][j], 1f, 0f, 0f, u0, 0f, 0.86f, ix[l][j], iy[l][j], iz[l][j], 1f, 0f, 0f, u0, 1f, 0.80f, ix[l][j + 1], iy[l][j + 1], iz[l][j + 1], 1f, 0f, 0f, u1, 1f, 0.80f, true)
        }
        val aStart = centerAngleRad - arcRad * 0.5f
        val aEnd = centerAngleRad + arcRad * 0.5f
        val sNy = -sin(aStart); val sNz = cos(aStart)
        val eNy = sin(aEnd); val eNz = -cos(aEnd)
        for (i in 0 until rows - 1) {
            emitTriangle(ox[i][0], oy[i][0], oz[i][0], 0f, -sNy, -sNz, 0f, 0f, 0.86f, ix[i][0], iy[i][0], iz[i][0], 0f, -sNy, -sNz, 1f, 0f, 0.82f, ix[i + 1][0], iy[i + 1][0], iz[i + 1][0], 0f, -sNy, -sNz, 1f, 1f, 0.82f, true)
            emitTriangle(ox[i][0], oy[i][0], oz[i][0], 0f, -sNy, -sNz, 0f, 0f, 0.86f, ix[i + 1][0], iy[i + 1][0], iz[i + 1][0], 0f, -sNy, -sNz, 1f, 1f, 0.82f, ox[i + 1][0], oy[i + 1][0], oz[i + 1][0], 0f, -sNy, -sNz, 0f, 1f, 0.86f, true)
            val rs = segments
            emitTriangle(ox[i][rs], oy[i][rs], oz[i][rs], 0f, -eNy, -eNz, 0f, 0f, 0.86f, ox[i + 1][rs], oy[i + 1][rs], oz[i + 1][rs], 0f, -eNy, -eNz, 0f, 1f, 0.86f, ix[i + 1][rs], iy[i + 1][rs], iz[i + 1][rs], 0f, -eNy, -eNz, 1f, 1f, 0.82f, true)
            emitTriangle(ox[i][rs], oy[i][rs], oz[i][rs], 0f, -eNy, -eNz, 0f, 0f, 0.86f, ix[i + 1][rs], iy[i + 1][rs], iz[i + 1][rs], 0f, -eNy, -eNz, 1f, 1f, 0.82f, ix[i][rs], iy[i][rs], iz[i][rs], 0f, -eNy, -eNz, 1f, 0f, 0.82f, true)
        }
    }

    fun addDiamondBlade(
        cx: Float,
        baseY: Float,
        cz: Float,
        baseWidth: Float,
        tipWidth: Float,
        thickness: Float,
        length: Float,
        tipPointLength: Float
    ) {
        val midY = baseY + (length - tipPointLength)
        val tipY = baseY + length
        val bw = baseWidth * 0.5f
        val tw = tipWidth * 0.5f
        val ht = thickness * 0.5f
        val tt = ht * 0.6f

        fun quad(
            x0: Float, y0: Float, z0: Float,
            x1: Float, y1: Float, z1: Float,
            x2: Float, y2: Float, z2: Float,
            x3: Float, y3: Float, z3: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            emitTriangle(x0, y0, z0, nx, ny, nz, 0f, 0f, x1, y1, z1, nx, ny, nz, 1f, 0f, x2, y2, z2, nx, ny, nz, 1f, 1f, true)
            emitTriangle(x0, y0, z0, nx, ny, nz, 0f, 0f, x2, y2, z2, nx, ny, nz, 1f, 1f, x3, y3, z3, nx, ny, nz, 0f, 1f, true)
        }

        quad(cx - bw, baseY, cz, cx, baseY, cz + ht, cx, midY, cz + tt, cx - tw, midY, cz, -0.4f, 0f, 0.9f)
        quad(cx, baseY, cz + ht, cx + bw, baseY, cz, cx + tw, midY, cz, cx, midY, cz + tt, 0.4f, 0f, 0.9f)
        quad(cx + bw, baseY, cz, cx, baseY, cz - ht, cx, midY, cz - tt, cx + tw, midY, cz, 0.4f, 0f, -0.9f)
        quad(cx, baseY, cz - ht, cx - bw, baseY, cz, cx - tw, midY, cz, cx, midY, cz - tt, -0.4f, 0f, -0.9f)

        emitTriangle(cx - tw, midY, cz, -0.35f, 0.25f, 0.9f, 0f, 0f, cx, midY, cz + tt, -0.1f, 0.25f, 0.95f, 1f, 0f, cx, tipY, cz, 0f, 0.4f, 0.9f, 0.5f, 1f, true)
        emitTriangle(cx, midY, cz + tt, 0.1f, 0.25f, 0.95f, 0f, 0f, cx + tw, midY, cz, 0.35f, 0.25f, 0.9f, 1f, 0f, cx, tipY, cz, 0f, 0.4f, 0.9f, 0.5f, 1f, true)
        emitTriangle(cx + tw, midY, cz, 0.35f, 0.25f, -0.9f, 0f, 0f, cx, midY, cz - tt, 0.1f, 0.25f, -0.95f, 1f, 0f, cx, tipY, cz, 0f, 0.4f, -0.9f, 0.5f, 1f, true)
        emitTriangle(cx, midY, cz - tt, -0.1f, 0.25f, -0.95f, 0f, 0f, cx - tw, midY, cz, -0.35f, 0.25f, -0.9f, 1f, 0f, cx, tipY, cz, 0f, 0.4f, -0.9f, 0.5f, 1f, true)
    }

    fun addBox(
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float,
        topScaleX: Float = 1f,
        topScaleZ: Float = 1f,
        uvScale: Float = 1f
    ) {
        val bx = hx; val tx = hx * topScaleX
        val bz = hz; val tz = hz * topScaleZ
        val y0 = cy - hy; val y1 = cy + hy

        fun q(
            ax: Float, ay: Float, az: Float,
            bxp: Float, byp: Float, bzp: Float,
            cxp: Float, cyp: Float, czp: Float,
            dxp: Float, dyp: Float, dzp: Float,
            nx: Float, ny: Float, nz: Float
        ) {
            emitTriangle(ax, ay, az, nx, ny, nz, 0f, 0f, bxp, byp, bzp, nx, ny, nz, uvScale, 0f, cxp, cyp, czp, nx, ny, nz, uvScale, uvScale, true)
            emitTriangle(ax, ay, az, nx, ny, nz, 0f, 0f, cxp, cyp, czp, nx, ny, nz, uvScale, uvScale, dxp, dyp, dzp, nx, ny, nz, 0f, uvScale, true)
        }

        q(cx - bx, y0, cz + bz, cx + bx, y0, cz + bz, cx + tx, y1, cz + tz, cx - tx, y1, cz + tz, 0f, 0.1f, 1f)
        q(cx + bx, y0, cz - bz, cx - bx, y0, cz - bz, cx - tx, y1, cz - tz, cx + tx, y1, cz - tz, 0f, 0.1f, -1f)
        q(cx + bx, y0, cz + bz, cx + bx, y0, cz - bz, cx + tx, y1, cz - tz, cx + tx, y1, cz + tz, 1f, 0.1f, 0f)
        q(cx - bx, y0, cz - bz, cx - bx, y0, cz + bz, cx - tx, y1, cz + tz, cx - tx, y1, cz - tz, -1f, 0.1f, 0f)
        q(cx - tx, y1, cz + tz, cx + tx, y1, cz + tz, cx + tx, y1, cz - tz, cx - tx, y1, cz - tz, 0f, 1f, 0f)
        q(cx - bx, y0, cz - bz, cx + bx, y0, cz - bz, cx + bx, y0, cz + bz, cx - bx, y0, cz + bz, 0f, -1f, 0f)
    }

    /**
     * Embossed circular armor medallion / rosette boss oriented along surface normal (nx, ny, nz).
     */
    fun addMedallion(
        cx: Float,
        cy: Float,
        cz: Float,
        nx: Float,
        ny: Float,
        nz: Float,
        radius: Float,
        depth: Float,
        sides: Int = 10
    ) {
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        val fnx = nx / nLen; val fny = ny / nLen; val fnz = nz / nLen
        val refX = if (abs(fny) < 0.9f) 0f else 1f
        val refY = if (abs(fny) < 0.9f) 1f else 0f
        val tx0 = refY * fnz - 0f * fny
        val ty0 = 0f * fnx - refX * fnz
        val tz0 = refX * fny - refY * fnx
        val tLen = sqrt(tx0 * tx0 + ty0 * ty0 + tz0 * tz0).coerceAtLeast(1e-5f)
        val ux = tx0 / tLen; val uy = ty0 / tLen; val uz = tz0 / tLen
        val vx = fny * uz - fnz * uy
        val vy = fnz * ux - fnx * uz
        val vz = fnx * uy - fny * ux

        val tipX = cx + fnx * depth
        val tipY = cy + fny * depth
        val tipZ = cz + fnz * depth
        val midD = depth * 0.68f
        val midR = radius * 0.80f

        for (i in 0 until sides) {
            val a0 = (i.toFloat() / sides) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / sides) * (2f * PI.toFloat())
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            val r0x = ux * c0 + vx * s0; val r0y = uy * c0 + vy * s0; val r0z = uz * c0 + vz * s0
            val r1x = ux * c1 + vx * s1; val r1y = uy * c1 + vy * s1; val r1z = uz * c1 + vz * s1

            val b0x = cx + r0x * radius; val b0y = cy + r0y * radius; val b0z = cz + r0z * radius
            val b1x = cx + r1x * radius; val b1y = cy + r1y * radius; val b1z = cz + r1z * radius
            val m0x = cx + r0x * midR + fnx * midD; val m0y = cy + r0y * midR + fny * midD; val m0z = cz + r0z * midR + fnz * midD
            val m1x = cx + r1x * midR + fnx * midD; val m1y = cy + r1y * midR + fny * midD; val m1z = cz + r1z * midR + fnz * midD

            val sn0x = r0x * 0.8f + fnx * 0.6f; val sn0y = r0y * 0.8f + fny * 0.6f; val sn0z = r0z * 0.8f + fnz * 0.6f
            val sn1x = r1x * 0.8f + fnx * 0.6f; val sn1y = r1y * 0.8f + fny * 0.6f; val sn1z = r1z * 0.8f + fnz * 0.6f

            emitTriangle(
                b0x, b0y, b0z, sn0x, sn0y, sn0z, 0f, 0f,
                b1x, b1y, b1z, sn1x, sn1y, sn1z, 1f, 0f,
                m1x, m1y, m1z, sn1x, sn1y, sn1z, 1f, 0.7f,
                enforceOutward = true
            )
            emitTriangle(
                b0x, b0y, b0z, sn0x, sn0y, sn0z, 0f, 0f,
                m1x, m1y, m1z, sn1x, sn1y, sn1z, 1f, 0.7f,
                m0x, m0y, m0z, sn0x, sn0y, sn0z, 0f, 0.7f,
                enforceOutward = true
            )
            emitTriangle(
                m0x, m0y, m0z, sn0x, sn0y, sn0z, 0f, 0.7f,
                m1x, m1y, m1z, sn1x, sn1y, sn1z, 1f, 0.7f,
                tipX, tipY, tipZ, fnx, fny, fnz, 0.5f, 1f,
                enforceOutward = true
            )
        }
    }

    /**
     * Slanted rectangular armor plate / cloth tail rotated around X (lean in Z) and Z (pitch in X).
     */
    fun addSlantedPlate(
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float,
        pitchZRad: Float = 0f,
        rollXRad: Float = 0f,
        yawYRad: Float = 0f,
        uvScale: Float = 1f
    ) {
        val cp = cos(pitchZRad); val sp = sin(pitchZRad)
        val cr = cos(rollXRad); val sr = sin(rollXRad)
        val cyw = cos(yawYRad); val syw = sin(yawYRad)

        fun rot(lx: Float, ly: Float, lz: Float): Triple<Float, Float, Float> {
            val y1 = ly * cr - lz * sr
            val z1 = ly * sr + lz * cr
            val x2 = lx * cp - y1 * sp
            val y2 = lx * sp + y1 * cp
            val x3 = x2 * cyw + z1 * syw
            val z3 = -x2 * syw + z1 * cyw
            return Triple(cx + x3, cy + y2, cz + z3)
        }
        fun rotN(nx: Float, ny: Float, nz: Float): Triple<Float, Float, Float> {
            val y1 = ny * cr - nz * sr
            val z1 = ny * sr + nz * cr
            val x2 = nx * cp - y1 * sp
            val y2 = nx * sp + y1 * cp
            val x3 = x2 * cyw + z1 * syw
            val z3 = -x2 * syw + z1 * cyw
            return Triple(x3, y2, z3)
        }
        fun q(p0: Triple<Float, Float, Float>, p1: Triple<Float, Float, Float>, p2: Triple<Float, Float, Float>, p3: Triple<Float, Float, Float>, n: Triple<Float, Float, Float>) {
            emitTriangle(p0.first, p0.second, p0.third, n.first, n.second, n.third, 0f, 0f,
                p1.first, p1.second, p1.third, n.first, n.second, n.third, uvScale, 0f,
                p2.first, p2.second, p2.third, n.first, n.second, n.third, uvScale, uvScale, true)
            emitTriangle(p0.first, p0.second, p0.third, n.first, n.second, n.third, 0f, 0f,
                p2.first, p2.second, p2.third, n.first, n.second, n.third, uvScale, uvScale,
                p3.first, p3.second, p3.third, n.first, n.second, n.third, 0f, uvScale, true)
        }

        val p000 = rot(-hx, -hy, -hz); val p100 = rot(hx, -hy, -hz)
        val p110 = rot(hx, hy, -hz); val p010 = rot(-hx, hy, -hz)
        val p001 = rot(-hx, -hy, hz); val p101 = rot(hx, -hy, hz)
        val p111 = rot(hx, hy, hz); val p011 = rot(-hx, hy, hz)

        q(p001, p101, p111, p011, rotN(0f, 0f, 1f))
        q(p100, p000, p010, p110, rotN(0f, 0f, -1f))
        q(p101, p100, p110, p111, rotN(1f, 0f, 0f))
        q(p000, p001, p011, p010, rotN(-1f, 0f, 0f))
        q(p011, p111, p110, p010, rotN(0f, 1f, 0f))
        q(p000, p100, p101, p001, rotN(0f, -1f, 0f))
    }

    fun addAlphaCard(
        cx: Float,
        cy: Float,
        cz: Float,
        width: Float,
        height: Float,
        yawRad: Float,
        tiltRad: Float = 0f
    ) {
        val hw = width * 0.5f
        val hh = height * 0.5f
        val cyaw = cos(yawRad)
        val syaw = sin(yawRad)
        val ny = sin(tiltRad)
        val nx = -syaw
        val nz = cyaw

        val x0 = cx - hw * cyaw; val z0 = cz - hw * syaw; val y0 = cy - hh
        val x1 = cx + hw * cyaw; val z1 = cz + hw * syaw; val y1 = cy - hh
        val x2 = cx + hw * cyaw; val z2 = cz + hw * syaw; val y2 = cy + hh
        val x3 = cx - hw * cyaw; val z3 = cz - hw * syaw; val y3 = cy + hh

        addVertex(x0, y0, z0, nx, 0.55f + ny * 0.2f, nz, 0f, 1f)
        addVertex(x1, y1, z1, nx, 0.55f + ny * 0.2f, nz, 1f, 1f)
        addVertex(x2, y2, z2, nx, 0.72f + ny * 0.2f, nz, 1f, 0f)

        addVertex(x0, y0, z0, nx, 0.55f + ny * 0.2f, nz, 0f, 1f)
        addVertex(x2, y2, z2, nx, 0.72f + ny * 0.2f, nz, 1f, 0f)
        addVertex(x3, y3, z3, nx, 0.72f + ny * 0.2f, nz, 0f, 0f)
    }

    fun buildVertexArray(): FloatArray {
        if (vertices.isEmpty()) return FloatArray(0)
        val arr = FloatArray(vertices.size)
        for (i in vertices.indices) arr[i] = vertices[i]
        return arr
    }

    fun buildAndUpload(): MeshHandle = uploadMeshArray(buildVertexArray())

    companion object {
        fun uploadMeshArray(arr: FloatArray): MeshHandle {
            if (arr.isEmpty()) return MeshHandle(0, 0, 0)
            val strideBytes = 12 * 4
            val vao = IntArray(1)
            GLES30.glGenVertexArrays(1, vao, 0)
            val (vboId, floatCount) = MedievalShaders.uploadStaticFloatBuffer(arr)

            GLES30.glBindVertexArray(vao[0])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, strideBytes, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, strideBytes, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, strideBytes, 24)
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 3, GLES30.GL_FLOAT, false, strideBytes, 32)
            GLES30.glEnableVertexAttribArray(4)
            GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, strideBytes, 44)
            GLES30.glBindVertexArray(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)

            return MeshHandle(vao[0], vboId, floatCount / 12)
        }
    }
}

class InstanceBatch(initialCapacity: Int = 512) {
    private var data = FloatArray(initialCapacity * 24)
    private var buffer: FloatBuffer = ByteBuffer.allocateDirect(data.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var vboId: Int = 0
    private var vboCapacityFloats: Int = 0
    private var ownerContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var uploadedForFrame = false
    var count: Int = 0
        private set

    fun resetGl() {
        vboId = 0
        vboCapacityFloats = 0
        ownerContext = EGL14.EGL_NO_CONTEXT
        uploadedForFrame = false
    }

    fun clear() {
        count = 0
        uploadedForFrame = false
    }

    fun add(
        tx: Float, ty: Float, tz: Float,
        yawRad: Float = 0f,
        pitchRad: Float = 0f,
        rollRad: Float = 0f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
        tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f, tintBlend: Float = 0f,
        hitFlash: Float = 0f, rimGlow: Float = 0f, windPhase: Float = 0f, alphaFlag: Float = 0f
    ) {
        val needed = (count + 1) * 24
        if (needed > data.size) {
            val newCap = max(data.size * 2, needed)
            data = data.copyOf(newCap)
            buffer = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        }
        val base = count * 24
        WorldMath.setModelMatrix(data, base, tx, ty, tz, yawRad, pitchRad, rollRad, sx, sy, sz)
        data[base + 16] = tintR
        data[base + 17] = tintG
        data[base + 18] = tintB
        data[base + 19] = tintBlend
        data[base + 20] = hitFlash
        data[base + 21] = rimGlow
        data[base + 22] = windPhase
        data[base + 23] = alphaFlag
        count++
    }

    fun addMatrix(
        modelMat: FloatArray,
        tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f, tintBlend: Float = 0f,
        hitFlash: Float = 0f, rimGlow: Float = 0f, windPhase: Float = 0f, alphaFlag: Float = 0f
    ) {
        val needed = (count + 1) * 24
        if (needed > data.size) {
            val newCap = max(data.size * 2, needed)
            data = data.copyOf(newCap)
            buffer = ByteBuffer.allocateDirect(newCap * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        }
        val base = count * 24
        modelMat.copyInto(data, base, 0, 16)
        data[base + 16] = tintR
        data[base + 17] = tintG
        data[base + 18] = tintB
        data[base + 19] = tintBlend
        data[base + 20] = hitFlash
        data[base + 21] = rimGlow
        data[base + 22] = windPhase
        data[base + 23] = alphaFlag
        count++
    }

    fun drawInstanced(mesh: MeshHandle, includeColorAndFx: Boolean = true) {
        if (count == 0 || mesh.vaoId == 0 || mesh.indexCount <= 0) return
        if (vboId != 0 && !isSameValidGlContext(ownerContext)) {
            vboId = 0
            vboCapacityFloats = 0
            ownerContext = EGL14.EGL_NO_CONTEXT
            uploadedForFrame = false
        }
        if (vboId == 0) {
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0)
            vboId = ids[0]
            if (vboId == 0) return
            vboCapacityFloats = 0
            ownerContext = EGL14.eglGetCurrentContext()
            uploadedForFrame = false
        }
        val floatCount = count * 24

        GLES30.glBindVertexArray(mesh.vaoId)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        if (!uploadedForFrame) {
            buffer.clear()
            buffer.put(data, 0, floatCount)
            buffer.position(0)
            // Orphan the GL_STREAM_DRAW storage before writing so tiled mobile GPUs never stall
            // waiting on the previous frame's in-flight draw of this VBO.
            val capBytes = data.size * 4
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, capBytes, null, GLES30.GL_STREAM_DRAW)
            vboCapacityFloats = data.size
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatCount * 4, buffer)
            uploadedForFrame = true
        }

        val stride = 24 * 4
        for (col in 0 until 4) {
            val loc = 5 + col
            GLES30.glEnableVertexAttribArray(loc)
            GLES30.glVertexAttribPointer(loc, 4, GLES30.GL_FLOAT, false, stride, col * 16)
            GLES30.glVertexAttribDivisor(loc, 1)
        }
        if (includeColorAndFx) {
            GLES30.glEnableVertexAttribArray(9)
            GLES30.glVertexAttribPointer(9, 4, GLES30.GL_FLOAT, false, stride, 64)
            GLES30.glVertexAttribDivisor(9, 1)
        }
        GLES30.glEnableVertexAttribArray(10)
        GLES30.glVertexAttribPointer(10, 4, GLES30.GL_FLOAT, false, stride, 80)
        GLES30.glVertexAttribDivisor(10, 1)

        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, mesh.indexCount, count)

        for (loc in 5..10) {
            GLES30.glVertexAttribDivisor(loc, 0)
            GLES30.glDisableVertexAttribArray(loc)
        }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        if (vboId != 0) {
            if (isSameValidGlContext(ownerContext) && GLES30.glIsBuffer(vboId)) {
                GLES30.glDeleteBuffers(1, intArrayOf(vboId), 0)
            }
            vboId = 0
        }
        vboCapacityFloats = 0
        ownerContext = EGL14.EGL_NO_CONTEXT
    }
}

class ShadowMapFbo(requestedSize: Int = 1024) {
    val fboId: Int
    val depthTexId: Int
    val size: Int
    val isValid: Boolean
    private var released = false
    private val ownerContext: EGLContext = EGL14.EGL_NO_CONTEXT.let { EGL14.eglGetCurrentContext() }

    init {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        fboId = fbos[0]
        depthTexId = texs[0]

        val maxTexBuf = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexBuf, 0)
        val maxTex = if (maxTexBuf[0] > 0) maxTexBuf[0] else 2048
        var chosenSize = requestedSize.coerceAtMost(maxTex)
        var ok = attachDepthFormat(chosenSize, GLES30.GL_DEPTH_COMPONENT24, GLES30.GL_UNSIGNED_INT)
        if (!ok) {
            ok = attachDepthFormat(chosenSize, GLES30.GL_DEPTH_COMPONENT16, GLES30.GL_UNSIGNED_SHORT)
        }
        if (!ok && chosenSize > 2048) {
            chosenSize = 2048
            ok = attachDepthFormat(chosenSize, GLES30.GL_DEPTH_COMPONENT24, GLES30.GL_UNSIGNED_INT)
            if (!ok) {
                ok = attachDepthFormat(chosenSize, GLES30.GL_DEPTH_COMPONENT16, GLES30.GL_UNSIGNED_SHORT)
            }
        }
        if (!ok && chosenSize > 1024) {
            chosenSize = 1024
            ok = attachDepthFormat(chosenSize, GLES30.GL_DEPTH_COMPONENT24, GLES30.GL_UNSIGNED_INT)
            if (!ok) {
                ok = attachDepthFormat(chosenSize, GLES30.GL_DEPTH_COMPONENT16, GLES30.GL_UNSIGNED_SHORT)
            }
        }
        size = chosenSize
        isValid = ok
        if (!ok) {
            Log.w("ShadowMapFbo", "Depth FBO incomplete; running without shadow pass")
            val farBuf = ByteBuffer.allocateDirect(2).order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                put(0xFFFF.toShort())
                position(0)
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT16,
                1, 1, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_SHORT, farBuf
            )
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    private fun attachDepthFormat(texSize: Int, internalFormat: Int, type: Int): Boolean {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTexId)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, internalFormat,
            texSize, texSize, 0, GLES30.GL_DEPTH_COMPONENT, type, null
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboId)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, depthTexId, 0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glReadBuffer(GLES30.GL_NONE)
        return GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
    }

    fun release() {
        if (released) return
        released = true
        if (!isSameValidGlContext(ownerContext)) return
        if (fboId != 0 && GLES30.glIsFramebuffer(fboId)) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
        }
        if (depthTexId != 0 && GLES30.glIsTexture(depthTexId)) {
            GLES30.glDeleteTextures(1, intArrayOf(depthTexId), 0)
        }
    }
}

class AdrenoMsaaConfigChooser : GLSurfaceView.EGLConfigChooser {
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
        val candidates = listOf(
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24,
                EGL10.EGL_RENDERABLE_TYPE, 0x0040,
                EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24,
                EGL10.EGL_RENDERABLE_TYPE, 0x0040,
                EGL10.EGL_SAMPLE_BUFFERS, 1,
                EGL10.EGL_SAMPLES, 2,
                EGL10.EGL_NONE
            ),
            intArrayOf(
                EGL10.EGL_RED_SIZE, 8,
                EGL10.EGL_GREEN_SIZE, 8,
                EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_ALPHA_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16,
                EGL10.EGL_RENDERABLE_TYPE, 0x0004,
                EGL10.EGL_NONE
            ),
            intArrayOf(EGL10.EGL_NONE)
        )
        val numCfg = IntArray(1)
        val configs = arrayOfNulls<EGLConfig>(1)
        for (spec in candidates) {
            if (egl.eglChooseConfig(display, spec, configs, 1, numCfg) && numCfg[0] > 0 && configs[0] != null) {
                return configs[0]!!
            }
        }
        throw IllegalStateException("No matching EGLConfig found")
    }
}

fun SurfaceHolder.lock60HzFrameRate() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        try {
            val s: Surface = surface
            if (s.isValid) {
                s.setFrameRate(
                    60f,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                )
            }
        } catch (_: Throwable) {
        }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        try {
            val s: Surface = surface
            if (s.isValid) {
                s.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
            }
        } catch (_: Throwable) {
        }
    }
}
