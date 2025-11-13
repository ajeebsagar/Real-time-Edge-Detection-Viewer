package com.example.realtimeedges.gl

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import android.util.AttributeSet

class ProcessedGLSurfaceView @JvmOverloads constructor(
	context: Context, attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

	private val renderer: ProcessedRenderer

	init {
		setEGLContextClientVersion(2)
		renderer = ProcessedRenderer()
		setRenderer(renderer)
		renderMode = RENDERMODE_WHEN_DIRTY
	}

	fun updateBitmapFrame(bitmap: Bitmap) {
		renderer.updateBitmap(bitmap)
		requestRender()
	}
}


