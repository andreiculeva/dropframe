package io.github.andreiculeva.dropframe.gl

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30 as GL
import io.github.andreiculeva.dropframe.engine.CityPose
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Midtown Manhattan, from the city's own 3D model: some 7,800 buildings with their real outlines,
 * setbacks and spires. The file lists walls (two ends, bottom and top) and roofs (an outline cut
 * into triangles), sorted into tiles of 250 metres so that those out of sight can be skipped.
 * See tools/city in the repository for how it is made.
 */
internal class City(assets: AssetManager) {
    private class Tile(val x: Float, val z: Float, val top: Float, val walls: Int, val roofs: Int) { var at = 0; var count = 0 }

    private val tiles: List<Tile>
    private val vao = IntArray(2)
    private val buffers = IntArray(2)
    private val textures = IntArray(3)

    init {
        val raw = assets.open("models/city.bin").use { it.readBytes() }
        val b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        check(raw[0] == 'C'.code.toByte() && raw[3] == 'Y'.code.toByte()) { "Not a city" }
        val walls = b.getInt(4)
        val corners = b.getInt(16)
        val triangles = b.getInt(20)
        tiles = List(b.getInt(12)) { i ->
            val p = HEADER + i * TILE
            Tile(b.getShort(p).toFloat(), b.getShort(p + 2).toFloat(), b.getShort(p + 12).toInt().and(0xFFFF).toFloat(), b.getInt(p + 4), b.getInt(p + 8))
        }
        var wall = HEADER + tiles.size * TILE
        var roof = wall + walls * WALL
        val v = ByteBuffer.allocateDirect((walls * 4 + corners) * CORNER).order(ByteOrder.nativeOrder())
        val index = ByteBuffer.allocateDirect((walls * 6 + triangles * 3) * 4).order(ByteOrder.nativeOrder())
        fun u8(at: Int) = raw[at].toInt() and 0xFF
        var n = 0
        fun corner(x: Int, y: Int, z: Int, house: Int, across: Int, storey: Int, nx: Int, ny: Int, nz: Int, style: Int, sky: Int, height: Int) {
            v.putShort(x.toShort()).putShort(y.toShort()).putShort(z.toShort()).putShort(house.toShort())
            v.putShort(across.toShort()).putShort(storey.toShort())
            v.put(nx.toByte()).put(ny.toByte()).put(nz.toByte()).put(style.toByte())
            v.put(sky.toByte()).put(height.toByte()).put(0).put(0)
            n++
        }
        var drawn = 0
        for (t in tiles) {
            t.at = drawn
            repeat(t.walls) {
                val x0 = b.getShort(wall).toInt(); val z0 = b.getShort(wall + 2).toInt()
                val x1 = b.getShort(wall + 4).toInt(); val z1 = b.getShort(wall + 6).toInt()
                val y0 = b.getShort(wall + 8).toInt() and 0xFFFF; val y1 = b.getShort(wall + 10).toInt() and 0xFFFF
                val house = b.getShort(wall + 12).toInt()
                val windows = u8(wall + 14) * 64
                val style = u8(wall + 15)
                val height = min(255, (b.getShort(wall + 16).toInt() and 0xFFFF) / 20)
                val dx = (x1 - x0).toFloat(); val dz = (z1 - z0).toFloat()
                val l = 127f / sqrt(dx * dx + dz * dz).coerceAtLeast(1f)
                val nx = (dz * l).roundToInt(); val nz = (-dx * l).roundToInt()
                val low = (y0 * 6.4f / STOREY[style]).roundToInt(); val high = (y1 * 6.4f / STOREY[style]).roundToInt()
                val a = n
                corner(x0, y0, z0, house, 0, low, nx, 0, nz, style, u8(wall + 18), height)
                corner(x1, y0, z1, house, windows, low, nx, 0, nz, style, u8(wall + 19), height)
                corner(x1, y1, z1, house, windows, high, nx, 0, nz, style, u8(wall + 20), height)
                corner(x0, y1, z0, house, 0, high, nx, 0, nz, style, u8(wall + 21), height)
                index.putInt(a).putInt(a + 2).putInt(a + 1).putInt(a).putInt(a + 3).putInt(a + 2)
                drawn += 6
                wall += WALL
            }
            repeat(t.roofs) {
                val y = b.getShort(roof).toInt()
                val house = b.getShort(roof + 2).toInt()
                val height = min(255, (b.getShort(roof + 4).toInt() and 0xFFFF) / 20)
                val style = u8(roof + 6) + 4
                val points = u8(roof + 7)
                val m = (u8(roof + 8) + 256 * u8(roof + 9)) * 3
                roof += 10
                val a = n
                for (i in 0 until points) {
                    val x = b.getShort(roof + i * 4).toInt(); val z = b.getShort(roof + i * 4 + 2).toInt()
                    corner(x, y, z, house, ((x + 20000) * 0.8f).roundToInt(), ((z + 20000) * 0.8f).roundToInt(), 0, 127, 0, style, u8(roof + points * 4 + i), height)
                }
                roof += points * 5
                for (i in 0 until m) index.putInt(a + u8(roof + i))
                drawn += m
                roof += m
            }
            t.count = drawn - t.at
        }
        v.flip(); index.flip()
        GL.glGenVertexArrays(2, vao, 0)
        GL.glBindVertexArray(vao[0])
        GL.glGenBuffers(2, buffers, 0)
        GL.glBindBuffer(GL.GL_ARRAY_BUFFER, buffers[0])
        GL.glBufferData(GL.GL_ARRAY_BUFFER, v.remaining(), v, GL.GL_STATIC_DRAW)
        GL.glVertexAttribPointer(0, 4, GL.GL_SHORT, false, CORNER, 0)
        GL.glVertexAttribPointer(1, 2, GL.GL_UNSIGNED_SHORT, false, CORNER, 8)
        GL.glVertexAttribPointer(2, 4, GL.GL_BYTE, false, CORNER, 12)
        GL.glVertexAttribPointer(3, 4, GL.GL_UNSIGNED_BYTE, true, CORNER, 16)
        for (i in 0..3) GL.glEnableVertexAttribArray(i)
        GL.glBindBuffer(GL.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        GL.glBufferData(GL.GL_ELEMENT_ARRAY_BUFFER, index.remaining(), index, GL.GL_STATIC_DRAW)
        GL.glBindVertexArray(0)
        GL.glBindBuffer(GL.GL_ARRAY_BUFFER, 0)

        // Seen at a flat angle a wall needs more than the usual filter to keep its windows
        val fine = (GL.glGetString(GL.GL_EXTENSIONS) ?: "").contains("GL_EXT_texture_filter_anisotropic")
        GL.glGenTextures(3, textures, 0)
        val kinds = GL.GL_TEXTURE_2D_ARRAY
        GL.glBindTexture(kinds, textures[0])
        GL.glTexStorage3D(kinds, 10, GL.GL_SRGB8_ALPHA8, 512, 512, 5)
        GL.glTexSubImage3D(kinds, 0, 0, 0, 0, 512, 512, 5, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, pixels(assets, "facade", 512, 2560))
        GL.glGenerateMipmap(kinds)
        GL.glTexParameteri(kinds, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR_MIPMAP_LINEAR)
        GL.glTexParameteri(kinds, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR)
        if (fine) GL.glTexParameterf(kinds, MAX_ANISOTROPY, 8f)
        GL.glBindTexture(kinds, 0)

        GL.glBindTexture(GL.GL_TEXTURE_2D, textures[1])
        GL.glTexStorage2D(GL.GL_TEXTURE_2D, 9, GL.GL_SRGB8_ALPHA8, 256, 256)
        GL.glTexSubImage2D(GL.GL_TEXTURE_2D, 0, 0, 0, 256, 256, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, pixels(assets, "lamps", 256, 256))
        GL.glGenerateMipmap(GL.GL_TEXTURE_2D)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR_MIPMAP_LINEAR)
        GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_NEAREST)
        if (fine) GL.glTexParameterf(GL.GL_TEXTURE_2D, MAX_ANISOTROPY, 4f)

        GL.glBindTexture(GL.GL_TEXTURE_2D, textures[2])
        GL.glTexStorage2D(GL.GL_TEXTURE_2D, 1, GL.GL_RGBA8, MAP_W, MAP_H)
        GL.glTexSubImage2D(GL.GL_TEXTURE_2D, 0, 0, 0, MAP_W, MAP_H, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, pixels(assets, "streets", MAP_W, MAP_H))
        VisualEngine.smoothClamped()
    }

    private fun pixels(assets: AssetManager, name: String, w: Int, h: Int): ByteBuffer {
        val o = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val b = assets.open("models/$name.webp").use { BitmapFactory.decodeStream(it, null, o) }
        check(b != null && b.width == w && b.height == h) { "Picture $name is not $w x $h" }
        val out = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        b.copyPixelsToBuffer(out)
        b.recycle()
        out.rewind()
        return out
    }

    /** Hands the camera to a program. */
    fun look(at: (String) -> Int, p: CityPose) {
        GL.glUniform3fv(at("uEye"), 1, p.eye, 0)
        GL.glUniform3fv(at("uRight"), 1, p.right, 0)
        GL.glUniform3fv(at("uUp"), 1, p.up, 0)
        GL.glUniform3fv(at("uAhead"), 1, p.ahead, 0)
        GL.glUniform1f(at("uLensLen"), p.lens)
    }

    /** Draws the houses with the program in use. [vx] and [vy] are half the size of the picture on the lens. */
    fun houses(at: (String) -> Int, p: CityPose, vx: Float, vy: Float) {
        look(at, p)
        GL.glActiveTexture(GL.GL_TEXTURE1)
        GL.glBindTexture(GL.GL_TEXTURE_2D, textures[1])
        GL.glActiveTexture(GL.GL_TEXTURE0)
        GL.glBindTexture(GL.GL_TEXTURE_2D_ARRAY, textures[0])
        GL.glUniform1i(at("uWalls"), 0)
        GL.glUniform1i(at("uLamps"), 1)
        GL.glBindVertexArray(vao[0])
        // The world is left-handed, so what is counter-clockwise on paper is clockwise here
        GL.glFrontFace(GL.GL_CW)
        val sx = vx / p.lens; val sy = vy / p.lens
        val kx = hypot(1f, sx); val ky = hypot(1f, sy)
        // Down between the towers the far end of the city is out of sight, so less of it is drawn
        val high = ((p.eye[1] - 90f) / 170f).coerceIn(0f, 1f)
        val reach = NEAR + (REACH - NEAR) * high * high * (3f - 2f * high)
        GL.glUniform1f(at("uReach"), reach)
        // The district stands nine times, so that the city goes on until the haze takes over: once as
        // it is, and around it with lower houses, across the rivers and further up and down the island
        for (gx in -1..1) for (gz in -1..1) for ((i, t) in tiles.withIndex()) {
            val tall = if (gx == 0 && gz == 0) 1f else 0.6f
            if (i == 0) GL.glUniform3f(at("uShift"), gx * AREA_X, gz * AREA_Z, tall)
            val dx = t.x + 125f + gx * AREA_X - p.eye[0]; val dy = t.top * tall * 0.5f - p.eye[1]; val dz = t.z + 125f + gz * AREA_Z - p.eye[2]
            if (dx * dx + dz * dz > reach * reach) continue
            val half = t.top * tall * 0.5f
            val r = sqrt(2f * 140f * 140f + half * half) + 20f
            val z = dx * p.ahead[0] + dy * p.ahead[1] + dz * p.ahead[2]
            if (z < -r) continue
            if (abs(dx * p.right[0] + dy * p.right[1] + dz * p.right[2]) - z * sx > r * kx) continue
            if (abs(dx * p.up[0] + dy * p.up[1] + dz * p.up[2]) - z * sy > r * ky) continue
            GL.glDrawElements(GL.GL_TRIANGLES, t.count, GL.GL_UNSIGNED_INT, t.at * 4)
        }
        GL.glFrontFace(GL.GL_CCW)
        GL.glBindTexture(GL.GL_TEXTURE_2D_ARRAY, 0)
    }

    /** The streets, the rivers and the far banks: one large square. */
    fun streets(at: (String) -> Int, p: CityPose) {
        look(at, p)
        GL.glActiveTexture(GL.GL_TEXTURE0)
        GL.glBindTexture(GL.GL_TEXTURE_2D, textures[2])
        GL.glUniform1i(at("uStreets"), 0)
        GL.glDisable(GL.GL_CULL_FACE)
        GL.glBindVertexArray(vao[1])
        GL.glDrawArrays(GL.GL_TRIANGLES, 0, 6)
    }

    fun free() {
        GL.glDeleteTextures(3, textures, 0)
        GL.glDeleteBuffers(2, buffers, 0)
        GL.glDeleteVertexArrays(2, vao, 0)
    }

    private companion object {
        const val HEADER = 32
        const val TILE = 16
        const val WALL = 22
        const val CORNER = 20
        const val MAP_W = 1066
        const val MAP_H = 1233
        const val MAX_ANISOTROPY = 0x84FE
        /** The size of the district with a river next to it, and how far houses are drawn, in metres; the size is also in ground.frag. */
        const val AREA_X = 3560f
        const val AREA_Z = 3700f
        const val REACH = 4480f
        const val NEAR = 2500f
        /** Height of a storey by facade style, in metres. */
        val STOREY = floatArrayOf(3.4f, 3.9f, 4.0f, 3.8f)
    }
}
