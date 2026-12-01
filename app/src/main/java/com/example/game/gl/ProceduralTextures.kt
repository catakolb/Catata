package com.example.game.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Fast, memory-lean mobile 60 FPS Procedural Texture Suite:
 * - Crisp 1024px asphalt highway & bright glass skyscraper curtain-walls
 * - 512px architectural concrete Stunt Plaza grid tiles (matching user's screenshots!)
 * - 512px airport runway asphalt, intersection, brick, and hangar metal textures
 * - Hardware 4x Anisotropic Filtering + Mipmaps for sharp visuals with minimal bandwidth
 */
class ProceduralTextures {
    val roadStraight: Int
    val intersection: Int
    val sidewalk: Int
    val stuntPlazaConcrete: Int
    val facadeGlass: Int
    val facadeBrick: Int
    val facadeIndustrial: Int
    val grass: Int
    val water: Int
    val softGlow: Int
    val smokeCloud: Int

    init {
        roadStraight = uploadBitmap(createRoadStraightBitmap(), repeat = true)
        intersection = uploadBitmap(createIntersectionBitmap(), repeat = false)
        sidewalk = uploadBitmap(createSidewalkBitmap(), repeat = true)
        stuntPlazaConcrete = uploadBitmap(createStuntPlazaConcreteBitmap(), repeat = true)
        facadeGlass = uploadBitmap(createGlassTowerFacadeBitmap(), repeat = true)
        facadeBrick = uploadBitmap(createBrickFacadeBitmap(), repeat = true)
        facadeIndustrial = uploadBitmap(createIndustrialFacadeBitmap(), repeat = true)
        grass = uploadBitmap(createGrassBitmap(), repeat = true)
        water = uploadBitmap(createWaterBitmap(), repeat = true)
        softGlow = uploadBitmap(createSoftGlowBitmap(), repeat = false)
        smokeCloud = uploadBitmap(createWispySmokeCloudBitmap(), repeat = false)
    }

    private fun uploadBitmap(bmp: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)

        val maxAniso = FloatArray(1)
        GLES20.glGetFloatv(0x84FF, maxAniso, 0)
        if (maxAniso[0] > 1.0f) {
            GLES20.glTexParameterf(GLES20.GL_TEXTURE_2D, 0x84FE, maxAniso[0].coerceAtMost(4.0f))
        }

        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        bmp.recycle()
        return id
    }

    private fun createRoadStraightBitmap(): Bitmap {
        val sz = 1024
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(36, 40, 48))

        val rng = Random(11)
        val grain = Paint()
        for (i in 0 until 9000) {
            val v = 26 + rng.nextInt(34)
            grain.color = Color.rgb(v, v + 2, v + 5)
            val x = rng.nextInt(sz).toFloat()
            val y = rng.nextInt(sz).toFloat()
            c.drawRect(x, y, x + 2.5f, y + 2.5f, grain)
        }

        // Subtle tire lane tracks
        val trackPaint = Paint().apply { color = Color.argb(38, 12, 14, 18) }
        for (laneCenter in floatArrayOf(0.11f, 0.25f, 0.40f, 0.60f, 0.75f, 0.89f)) {
            val lx = laneCenter * sz
            c.drawRect(lx - 26f, 0f, lx + 26f, sz.toFloat(), trackPaint)
        }

        // Clean concrete gutters & crisp shoulder lines
        val gutterPaint = Paint().apply { color = Color.rgb(88, 96, 108) }
        c.drawRect(0f, 0f, 24f, sz.toFloat(), gutterPaint)
        c.drawRect(sz - 24f, 0f, sz.toFloat(), sz.toFloat(), gutterPaint)

        val edgePaint = Paint().apply { color = Color.rgb(236, 242, 250) }
        c.drawRect(30f, 0f, 40f, sz.toFloat(), edgePaint)
        c.drawRect(sz - 40f, 0f, sz - 30f, sz.toFloat(), edgePaint)

        // Double bright yellow centerline
        val yellow = Paint().apply { color = Color.rgb(252, 204, 34) }
        c.drawRect(sz * 0.5f - 18f, 0f, sz * 0.5f - 6f, sz.toFloat(), yellow)
        c.drawRect(sz * 0.5f + 6f, 0f, sz * 0.5f + 18f, sz.toFloat(), yellow)

        // Crisp 6-lane white dashes
        val whiteDash = Paint().apply { color = Color.rgb(240, 245, 252) }
        for (divFrac in floatArrayOf(0.18f, 0.33f, 0.67f, 0.82f)) {
            val dx = sz * divFrac
            for (y in 24 until sz step 192) {
                c.drawRect(dx - 5f, y.toFloat(), dx + 5f, (y + 88).toFloat(), whiteDash)
            }
        }
        return bmp
    }

    private fun createIntersectionBitmap(): Bitmap {
        val sz = 512
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(36, 40, 48))

        val rng = Random(22)
        val grain = Paint()
        for (i in 0 until 4500) {
            val v = 28 + rng.nextInt(28)
            grain.color = Color.rgb(v, v + 2, v + 5)
            val x = rng.nextInt(sz).toFloat()
            val y = rng.nextInt(sz).toFloat()
            c.drawRect(x, y, x + 2.5f, y + 2.5f, grain)
        }

        val zebra = Paint().apply { color = Color.rgb(236, 242, 250) }
        for (i in 0 until 8) {
            val p = 52f + i * 52f
            c.drawRect(p, 14f, p + 24f, 64f, zebra)
            c.drawRect(p, sz - 64f, p + 24f, sz - 14f, zebra)
            c.drawRect(14f, p, 64f, p + 24f, zebra)
            c.drawRect(sz - 64f, p, sz - 14f, p + 24f, zebra)
        }
        return bmp
    }

    /**
     * Clean bright architectural concrete grid tiles for the Stunt Park Plaza & Airport Apron
     * (directly matching the clean tiled stunt plaza floor in the user's screenshots & video!).
     */
    private fun createStuntPlazaConcreteBitmap(): Bitmap {
        val sz = 512
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(176, 184, 194))

        val rng = Random(301)
        val grit = Paint()
        for (i in 0 until 3200) {
            val v = 160 + rng.nextInt(32)
            grit.color = Color.rgb(v, v + 4, v + 8)
            val x = rng.nextInt(sz).toFloat()
            val y = rng.nextInt(sz).toFloat()
            c.drawRect(x, y, x + 3f, y + 3f, grit)
        }
        val tilePaint = Paint()
        for (row in 0 until 4) {
            for (col in 0 until 4) {
                val shade = 168 + ((row * 13 + col * 23) % 18)
                tilePaint.color = Color.argb(65, shade, shade + 4, shade + 8)
                c.drawRect(col * 128f + 4f, row * 128f + 4f, (col + 1) * 128f - 4f, (row + 1) * 128f - 4f, tilePaint)
            }
        }
        val seam = Paint().apply { color = Color.rgb(92, 100, 112); strokeWidth = 4f }
        val hiSeam = Paint().apply { color = Color.rgb(206, 214, 224); strokeWidth = 2f }
        for (p in 0 until sz step 128) {
            c.drawLine(p.toFloat(), 0f, p.toFloat(), sz.toFloat(), seam)
            c.drawLine(p.toFloat() + 3f, 0f, p.toFloat() + 3f, sz.toFloat(), hiSeam)
            c.drawLine(0f, p.toFloat(), sz.toFloat(), p.toFloat(), seam)
            c.drawLine(0f, p.toFloat() + 3f, sz.toFloat(), p.toFloat() + 3f, hiSeam)
        }
        return bmp
    }

    private fun createSidewalkBitmap(): Bitmap {
        val sz = 256
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(138, 146, 158))
        val seam = Paint().apply { color = Color.rgb(86, 94, 104); strokeWidth = 2.5f }
        for (p in 0 until sz step 64) {
            c.drawLine(p.toFloat(), 0f, p.toFloat(), sz.toFloat(), seam)
            c.drawLine(0f, p.toFloat(), sz.toFloat(), p.toFloat(), seam)
        }
        return bmp
    }

    /**
     * Bright, crisp modern daylight skyscraper glass curtain wall (matching the clean reflective
     * blue-silver towers in the user's screenshots & video!).
     */
    private fun createGlassTowerFacadeBitmap(): Bitmap {
        val sz = 1024
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(34, 48, 66))

        val rng = Random(44)
        val cols = 10
        val rows = 12
        val cw = sz / cols.toFloat()
        val rh = sz / rows.toFloat()

        val spandrel = Paint().apply { color = Color.rgb(52, 68, 88) }
        val spandrelHi = Paint().apply { color = Color.rgb(112, 134, 160) }
        val mullion = Paint().apply { color = Color.rgb(42, 54, 70) }

        for (r in 0 until rows) {
            val y = r * rh
            c.drawRect(0f, y, sz.toFloat(), y + rh * 0.24f, spandrel)
            c.drawRect(0f, y + rh * 0.20f, sz.toFloat(), y + rh * 0.25f, spandrelHi)
            for (col in 0 until cols) {
                val x = col * cw
                val wx0 = x + 6f
                val wy0 = y + rh * 0.26f
                val wx1 = x + cw - 6f
                val wy1 = y + rh - 5f

                val roll = rng.nextFloat()
                val wp = Paint().apply {
                    shader = if (roll < 0.42f) {
                        LinearGradient(
                            wx0, wy0, wx0, wy1,
                            Color.rgb(194, 232, 255), Color.rgb(108, 166, 212),
                            Shader.TileMode.CLAMP
                        )
                    } else if (roll < 0.62f) {
                        LinearGradient(
                            wx0, wy0, wx0, wy1,
                            Color.rgb(255, 236, 186), Color.rgb(184, 152, 108),
                            Shader.TileMode.CLAMP
                        )
                    } else {
                        LinearGradient(
                            wx0, wy0, wx1, wy1,
                            Color.rgb(92, 140, 184), Color.rgb(46, 74, 108),
                            Shader.TileMode.CLAMP
                        )
                    }
                }
                c.drawRect(wx0, wy0, wx1, wy1, wp)
                val refl = Paint().apply { color = Color.argb(65, 220, 245, 255); strokeWidth = 4f }
                c.drawLine(wx0 + 6f, wy1 - 6f, wx1 - 8f, wy0 + 6f, refl)
                c.drawRect(x, y, x + 6f, y + rh, mullion)
            }
        }
        return bmp
    }

    private fun createBrickFacadeBitmap(): Bitmap {
        val sz = 512
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(128, 104, 90))

        val rng = Random(55)
        val cols = 6
        val rows = 6
        val cw = sz / cols.toFloat()
        val rh = sz / rows.toFloat()
        val cornice = Paint().apply { color = Color.rgb(164, 152, 142) }
        val frame = Paint().apply { color = Color.rgb(44, 40, 38) }

        for (r in 0 until rows) {
            val y = r * rh
            c.drawRect(0f, y, sz.toFloat(), y + 10f, cornice)
            for (col in 0 until cols) {
                val x = col * cw
                c.drawRect(x + 12f, y + 18f, x + cw - 12f, y + rh - 10f, frame)
                val lit = rng.nextFloat() < 0.48f
                val wp = Paint().apply {
                    color = if (lit) Color.rgb(255, 232, 168) else Color.rgb(66, 98, 130)
                }
                c.drawRect(x + 17f, y + 23f, x + cw - 17f, y + rh - 15f, wp)
            }
        }
        return bmp
    }

    private fun createIndustrialFacadeBitmap(): Bitmap {
        val sz = 512
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(92, 102, 114))

        val ribDark = Paint().apply { color = Color.rgb(62, 70, 82) }
        val ribLight = Paint().apply { color = Color.rgb(122, 134, 148) }
        for (x in 0 until sz step 16) {
            c.drawRect(x.toFloat(), 0f, (x + 5).toFloat(), sz.toFloat(), ribDark)
            c.drawRect((x + 6).toFloat(), 0f, (x + 10).toFloat(), sz.toFloat(), ribLight)
        }
        val stripeYellow = Paint().apply { color = Color.rgb(245, 174, 34) }
        c.drawRect(0f, sz - 34f, sz.toFloat(), sz - 16f, stripeYellow)
        return bmp
    }

    private fun createGrassBitmap(): Bitmap {
        val sz = 256
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(52, 118, 62))
        val rng = Random(66)
        val p = Paint()
        for (i in 0 until 2800) {
            p.color = Color.rgb(42 + rng.nextInt(30), 96 + rng.nextInt(46), 46 + rng.nextInt(24))
            val x = rng.nextInt(sz).toFloat()
            val y = rng.nextInt(sz).toFloat()
            c.drawRect(x, y, x + 3f, y + 3f, p)
        }
        return bmp
    }

    private fun createWaterBitmap(): Bitmap {
        val sz = 256
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            shader = LinearGradient(
                0f, 0f, sz.toFloat(), sz.toFloat(),
                Color.rgb(18, 108, 168), Color.rgb(34, 164, 218), Shader.TileMode.MIRROR
            )
        }
        c.drawRect(0f, 0f, sz.toFloat(), sz.toFloat(), p)
        return bmp
    }

    private fun createSoftGlowBitmap(): Bitmap {
        val sz = 128
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply {
            shader = RadialGradient(
                sz * 0.5f, sz * 0.5f, sz * 0.5f,
                intArrayOf(
                    Color.argb(255, 255, 255, 255),
                    Color.argb(175, 255, 255, 255),
                    Color.argb(60, 255, 255, 255),
                    Color.argb(0, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(sz * 0.5f, sz * 0.5f, sz * 0.5f, p)
        return bmp
    }

    private fun createWispySmokeCloudBitmap(): Bitmap {
        val sz = 128
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = sz * 0.5f
        val cy = sz * 0.5f
        val rng = Random(909)

        val corePaint = Paint().apply {
            shader = RadialGradient(
                cx, cy, sz * 0.38f,
                intArrayOf(
                    Color.argb(165, 255, 255, 255),
                    Color.argb(100, 245, 252, 255),
                    Color.argb(0, 235, 245, 255)
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(cx, cy, sz * 0.38f, corePaint)

        for (i in 0 until 12) {
            val ang = (i * 2.0 * Math.PI / 12.0).toFloat()
            val dist = sz * (0.12f + rng.nextFloat() * 0.18f)
            val lx = cx + cos(ang) * dist
            val ly = cy + sin(ang) * dist
            val lr = sz * (0.16f + rng.nextFloat() * 0.12f)
            val lp = Paint().apply {
                shader = RadialGradient(
                    lx, ly, lr,
                    intArrayOf(
                        Color.argb(90, 250, 252, 255),
                        Color.argb(0, 240, 248, 255)
                    ),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawCircle(lx, ly, lr, lp)
        }
        return bmp
    }
}
