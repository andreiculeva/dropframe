package io.github.andreiculeva.dropframe.gl

import android.opengl.GLES30 as GL

/**
 * Where the places are built: a picture with depth and four samples per pixel, resolved into a
 * texture that the scene's own shader then lights the air of. The blocks have no buffers of
 * their own; solid.glsl works every corner out from its number.
 */
internal class Stage(private val w: Int, private val h: Int) {
    private val picture = IntArray(1)
    private val frames = IntArray(2)
    private val stores = IntArray(2)

    init {
        GL.glGenTextures(1, picture, 0)
        GL.glBindTexture(GL.GL_TEXTURE_2D, picture[0])
        // The two bits of alpha are enough for where the blocks are, edges included
        GL.glTexStorage2D(GL.GL_TEXTURE_2D, 1, GL.GL_RGB10_A2, w, h)
        VisualEngine.smoothClamped()
        GL.glGenFramebuffers(2, frames, 0)
        GL.glGenRenderbuffers(2, stores, 0)
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, frames[0])
        GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, stores[0])
        GL.glRenderbufferStorageMultisample(GL.GL_RENDERBUFFER, 4, GL.GL_RGB10_A2, w, h)
        GL.glFramebufferRenderbuffer(GL.GL_FRAMEBUFFER, GL.GL_COLOR_ATTACHMENT0, GL.GL_RENDERBUFFER, stores[0])
        GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, stores[1])
        GL.glRenderbufferStorageMultisample(GL.GL_RENDERBUFFER, 4, GL.GL_DEPTH_COMPONENT24, w, h)
        GL.glFramebufferRenderbuffer(GL.GL_FRAMEBUFFER, GL.GL_DEPTH_ATTACHMENT, GL.GL_RENDERBUFFER, stores[1])
        check(GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER) == GL.GL_FRAMEBUFFER_COMPLETE) { "Stage $w x $h incomplete" }
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, frames[1])
        GL.glFramebufferTexture2D(GL.GL_FRAMEBUFFER, GL.GL_COLOR_ATTACHMENT0, GL.GL_TEXTURE_2D, picture[0], 0)
        check(GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER) == GL.GL_FRAMEBUFFER_COMPLETE) { "Stage picture $w x $h incomplete" }
    }

    /** Draws [count] blocks with the program that [setup] puts in place, and returns the texture. */
    inline fun draw(count: Int, setup: () -> Unit): Int {
        begin()
        setup()
        GL.glDrawArraysInstanced(GL.GL_TRIANGLES, 0, 36, count)
        return finish()
    }

    fun begin() {
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, frames[0])
        GL.glViewport(0, 0, w, h)
        GL.glClearColor(0f, 0f, 0f, 0f)
        GL.glClearDepthf(1f)
        GL.glDepthMask(true)
        GL.glClear(GL.GL_COLOR_BUFFER_BIT or GL.GL_DEPTH_BUFFER_BIT)
        GL.glEnable(GL.GL_DEPTH_TEST)
        GL.glDepthFunc(GL.GL_LESS)
        GL.glEnable(GL.GL_CULL_FACE)
        GL.glCullFace(GL.GL_BACK)
    }

    fun finish(): Int {
        GL.glDisable(GL.GL_DEPTH_TEST)
        GL.glDisable(GL.GL_CULL_FACE)
        GL.glBindFramebuffer(GL.GL_READ_FRAMEBUFFER, frames[0])
        GL.glBindFramebuffer(GL.GL_DRAW_FRAMEBUFFER, frames[1])
        GL.glInvalidateFramebuffer(GL.GL_DRAW_FRAMEBUFFER, 1, intArrayOf(GL.GL_COLOR_ATTACHMENT0), 0)
        GL.glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL.GL_COLOR_BUFFER_BIT, GL.GL_NEAREST)
        GL.glInvalidateFramebuffer(GL.GL_READ_FRAMEBUFFER, 2, intArrayOf(GL.GL_COLOR_ATTACHMENT0, GL.GL_DEPTH_ATTACHMENT), 0)
        return picture[0]
    }

    fun free() {
        GL.glDeleteTextures(1, picture, 0)
        GL.glDeleteFramebuffers(2, frames, 0)
        GL.glDeleteRenderbuffers(2, stores, 0)
    }
}
