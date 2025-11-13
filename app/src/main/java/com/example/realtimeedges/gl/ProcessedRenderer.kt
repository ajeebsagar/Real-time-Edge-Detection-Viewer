package com.example.realtimeedges.gl

import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ProcessedRenderer : GLSurfaceView.Renderer {
	private var program = 0
	private var positionHandle = 0
	private var texCoordHandle = 0
	private var textureHandle = 0
	private var textureId = 0

	private val quadCoords: FloatBuffer
	private val quadTexCoords: FloatBuffer

	private val pendingBitmap = AtomicReference<Bitmap?>()

	init {
		val coords = floatArrayOf(
			-1f, -1f,
			1f, -1f,
			-1f, 1f,
			1f, 1f
		)
		val tex = floatArrayOf(
			0f, 1f,
			1f, 1f,
			0f, 0f,
			1f, 0f
		)
		quadCoords = ByteBuffer.allocateDirect(coords.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(coords)
		quadCoords.position(0)
		quadTexCoords = ByteBuffer.allocateDirect(tex.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(tex)
		quadTexCoords.position(0)
	}

	override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
		val vsh = """
			attribute vec2 aPosition;
			attribute vec2 aTexCoord;
			varying vec2 vTexCoord;
			void main() {
				vTexCoord = aTexCoord;
				gl_Position = vec4(aPosition, 0.0, 1.0);
			}
		""".trimIndent()
		val fsh = """
			precision mediump float;
			varying vec2 vTexCoord;
			uniform sampler2D uTexture;
			void main() {
				gl_FragColor = texture2D(uTexture, vTexCoord);
			}
		""".trimIndent()
		val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsh)
		val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsh)
		program = GLES20.glCreateProgram()
		GLES20.glAttachShader(program, vs)
		GLES20.glAttachShader(program, fs)
		GLES20.glLinkProgram(program)
		val linkStatus = IntArray(1)
		GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
		if (linkStatus[0] == 0) {
			throw RuntimeException("Program link failed: " + GLES20.glGetProgramInfoLog(program))
		}
		positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
		texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
		textureHandle = GLES20.glGetUniformLocation(program, "uTexture")

		val textures = IntArray(1)
		GLES20.glGenTextures(1, textures, 0)
		textureId = textures[0]
		GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
		GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
		GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
		GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
		GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
	}

	override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
		GLES20.glViewport(0, 0, width, height)
	}

	override fun onDrawFrame(gl: GL10?) {
		val bmp = pendingBitmap.getAndSet(null)
		if (bmp != null) {
			GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
			GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)
			bmp.recycle()
		}
		GLES20.glClearColor(0f, 0f, 0f, 1f)
		GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
		GLES20.glUseProgram(program)
		GLES20.glEnableVertexAttribArray(positionHandle)
		GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, quadCoords)
		GLES20.glEnableVertexAttribArray(texCoordHandle)
		GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, quadTexCoords)
		GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
		GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
		GLES20.glUniform1i(textureHandle, 0)
		GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
		GLES20.glDisableVertexAttribArray(positionHandle)
		GLES20.glDisableVertexAttribArray(texCoordHandle)
	}

	private fun compileShader(type: Int, src: String): Int {
		val shader = GLES20.glCreateShader(type)
		GLES20.glShaderSource(shader, src)
		GLES20.glCompileShader(shader)
		val compiled = IntArray(1)
		GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
		if (compiled[0] == 0) {
			val log = GLES20.glGetShaderInfoLog(shader)
			GLES20.glDeleteShader(shader)
			throw RuntimeException("Shader compile failed: $log")
		}
		return shader
	}

	fun updateBitmap(bitmap: Bitmap) {
		// Pass ownership to GL thread; it will recycle after upload
		pendingBitmap.set(bitmap.copy(Bitmap.Config.ARGB_8888, false))
	}
}


