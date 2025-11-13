package com.example.realtimeedges

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.widget.Button
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.realtimeedges.gl.ProcessedGLSurfaceView
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

	private lateinit var textureView: TextureView
	private lateinit var glSurfaceView: ProcessedGLSurfaceView
	private lateinit var toggleBtn: Button
	private lateinit var fpsText: TextView

	private var cameraDevice: CameraDevice? = null
	private var captureSession: CameraCaptureSession? = null
	private lateinit var cameraManager: CameraManager
	private var backgroundThread: HandlerThread? = null
	private var backgroundHandler: Handler? = null
	private var previewSize = Size(1280, 720)

	@Volatile private var processMode = 1 // 0=grayscale, 1=canny
	@Volatile private var running = false

	private var lastFpsTime = 0L
	private var frameCount = 0

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(R.layout.activity_main)
		textureView = findViewById(R.id.textureView)
		glSurfaceView = findViewById(R.id.glSurface)
		toggleBtn = findViewById(R.id.toggleBtn)
		fpsText = findViewById(R.id.fpsText)
		cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager

		toggleBtn.setOnClickListener {
			processMode = if (processMode == 0) 1 else 0
		}

		textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
			override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
				openCamera()
			}
			override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
			override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
				closeCamera()
				return true
			}
			override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
		}
	}

	override fun onResume() {
		super.onResume()
		startBackgroundThread()
		if (textureView.isAvailable) {
			openCamera()
		}
		running = true
		startProcessingLoop()
	}

	override fun onPause() {
		running = false
		closeCamera()
		stopBackgroundThread()
		super.onPause()
	}

	private fun checkPermission(): Boolean {
		return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
	}

	private fun requestPermission() {
		ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
	}

	override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults)
		if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
			openCamera()
		}
	}

	private fun openCamera() {
		if (!checkPermission()) {
			requestPermission()
			return
		}
		try {
			val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
				val chars = cameraManager.getCameraCharacteristics(id)
				val facing = chars.get(CameraCharacteristics.LENS_FACING)
				facing == CameraCharacteristics.LENS_FACING_BACK
			} ?: cameraManager.cameraIdList.first()
			val characteristics = cameraManager.getCameraCharacteristics(cameraId)
			val configs = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
			val sizes = configs?.getOutputSizes(SurfaceTexture::class.java)
			if (!sizes.isNullOrEmpty()) {
				previewSize = sizes.minBy { it.width * it.height } // choose a smallish size for perf
			}
			if (Build.VERSION.SDK_INT >= 28) {
				cameraManager.openCamera(cameraId, stateCallback, backgroundHandler!!)
			} else {
				cameraManager.openCamera(cameraId, stateCallback, backgroundHandler)
			}
		} catch (e: Exception) {
			e.printStackTrace()
		}
	}

	private val stateCallback = object : CameraDevice.StateCallback() {
		override fun onOpened(device: CameraDevice) {
			cameraDevice = device
			startPreview()
		}
		override fun onDisconnected(device: CameraDevice) {
			device.close()
			cameraDevice = null
		}
		override fun onError(device: CameraDevice, error: Int) {
			device.close()
			cameraDevice = null
		}
	}

	private fun startPreview() {
		val device = cameraDevice ?: return
		val texture = textureView.surfaceTexture ?: return
		texture.setDefaultBufferSize(previewSize.width, previewSize.height)
		val surface = Surface(texture)
		try {
			val requestBuilder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
			requestBuilder.addTarget(surface)
			device.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
				override fun onConfigured(session: CameraCaptureSession) {
					captureSession = session
					requestBuilder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
					val request = requestBuilder.build()
					session.setRepeatingRequest(request, null, backgroundHandler)
				}
				override fun onConfigureFailed(session: CameraCaptureSession) {}
			}, backgroundHandler)
		} catch (e: Exception) {
			e.printStackTrace()
		}
	}

	private fun closeCamera() {
		try {
			captureSession?.close()
			captureSession = null
			cameraDevice?.close()
			cameraDevice = null
		} catch (_: Exception) { }
	}

	private fun startBackgroundThread() {
		backgroundThread = HandlerThread("CameraBackground").also { it.start() }
		backgroundHandler = Handler(backgroundThread!!.looper)
	}

	private fun stopBackgroundThread() {
		backgroundThread?.quitSafely()
		try {
			backgroundThread?.join()
		} catch (_: InterruptedException) { }
		backgroundThread = null
		backgroundHandler = null
	}

	private fun startProcessingLoop() {
		Thread {
			lastFpsTime = System.currentTimeMillis()
			frameCount = 0
			while (running) {
				val bmp = textureView.bitmap ?: continue
				val scaled = Bitmap.createScaledBitmap(bmp, (bmp.width * 0.5f).roundToInt(), (bmp.height * 0.5f).roundToInt(), true)
				bmp.recycle()
				val processed = NativeLib.processFrameBitmap(scaled, processMode) ?: scaled
				if (processed != scaled) {
					scaled.recycle()
				}
				glSurfaceView.post {
					glSurfaceView.updateBitmapFrame(processed)
				}
				frameCount++
				val now = System.currentTimeMillis()
				if (now - lastFpsTime >= 1000L) {
					val fps = frameCount
					frameCount = 0
					lastFpsTime = now
					fpsText.post { fpsText.text = "FPS: $fps  ${processed.width}x${processed.height}" }
				}
			}
		}.start()
	}
}


