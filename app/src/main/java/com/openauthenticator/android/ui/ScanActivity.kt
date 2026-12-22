package com.openauthenticator.android.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Size
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.openauthenticator.android.App
import com.openauthenticator.android.R
import com.openauthenticator.android.data.ImportExport
import com.openauthenticator.android.model.TokenRecord
import java.util.concurrent.atomic.AtomicBoolean

class ScanActivity : AppCompatActivity() {

    private val app: App get() = application as App

    private lateinit var textureView: TextureView
    private lateinit var hintView: TextView

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var previewSize: Size? = null
    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null
    private var cameraId: String? = null
    private var afMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
    private var lastDecodeAt: Long = 0L
    private val handled = AtomicBoolean(false)
    private val reader = MultiFormatReader()
    private val mainHandler = Handler(android.os.Looper.getMainLooper())

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startCameraIfReady()
            } else {
                hintView.text = I18n.t("未授予相机权限，可从图库选择二维码")
            }
        }

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) decodeFromGallery(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        I18n.setLanguage(app.settings.language, this)

        val context = this
        val root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }

        textureView = TextureView(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    startCameraIfReady()
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    previewSize?.let { configureTransform(width, height, it) }
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
        root.addView(textureView)

        root.addView(ViewfinderOverlay(context), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(context, 16f), Ui.dp(context, 26f), Ui.dp(context, 20f), 0)
        }
        val close = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = Ui.ripple(Ui.circle(context, 0x66000000), 0x33FFFFFF)
            setPadding(Ui.dp(context, 9f), Ui.dp(context, 9f), Ui.dp(context, 9f), Ui.dp(context, 9f))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(context, 40f), Ui.dp(context, 40f))
            setOnClickListener { finish() }
        }
        topBar.addView(close)
        topBar.addView(Ui.text(context, I18n.t("扫描令牌"), 20f, Color.WHITE, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = Ui.dp(context, 14f)
            }
        })
        root.addView(topBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        val bottom = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(context, 24f), 0, Ui.dp(context, 24f), Ui.dp(context, 44f))
        }
        hintView = Ui.text(context, I18n.t("使用相机扫描二维码"), 13f, 0xCCFFFFFF.toInt()).apply {
            gravity = Gravity.CENTER
        }
        bottom.addView(hintView)
        val galleryButton = Ui.text(context, I18n.t("从图库选择二维码"), 14f, Color.WHITE, medium = true).apply {
            gravity = Gravity.CENTER
            background = Ui.ripple(Ui.rounded(context, 0x33FFFFFF, 22f), 0x44FFFFFF)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(context, 44f)).apply {
                topMargin = Ui.dp(context, 14f)
            }
            setPadding(Ui.dp(context, 22f), 0, Ui.dp(context, 22f), 0)
            setOnClickListener { galleryLauncher.launch("image/*") }
        }
        bottom.addView(galleryButton)
        root.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        setContentView(root)
        configureReader()
    }

    override fun onResume() {
        super.onResume()
        startBackgroundThread()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            if (textureView.isAvailable) startCameraIfReady()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onPause() {
        closeCamera()
        stopBackgroundThread()
        super.onPause()
    }

    private fun configureReader() {
        val hints = HashMap<DecodeHintType, Any>()
        hints[DecodeHintType.POSSIBLE_FORMATS] = listOf(BarcodeFormat.QR_CODE)
        hints[DecodeHintType.TRY_HARDER] = true
        hints[DecodeHintType.CHARACTER_SET] = "UTF-8"
        reader.setHints(hints)
    }

    private fun startBackgroundThread() {
        if (backgroundThread != null) return
        backgroundThread = HandlerThread("camera-bg").also { it.start() }
        backgroundHandler = Handler(backgroundThread!!.looper)
    }

    private fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        try {
            backgroundThread?.join(500)
        } catch (_: Throwable) {
        }
        backgroundThread = null
        backgroundHandler = null
    }

    private fun startCameraIfReady() {
        if (cameraDevice != null || !textureView.isAvailable) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        try {
            openCamera()
        } catch (_: Throwable) {
            hintView.text = I18n.t("无法打开相机，可从图库选择二维码")
        }
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        val manager = getSystemService(CameraManager::class.java) ?: return
        val id = pickBackCamera(manager) ?: return
        cameraId = id
        val characteristics = manager.getCameraCharacteristics(id)
        val configs = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return
        val sizes = configs.getOutputSizes(SurfaceTexture::class.java) ?: return
        if (sizes.isEmpty()) return
        val chosen = choosePreviewSize(sizes)
        previewSize = chosen
        val afModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        afMode = if (afModes != null && afModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)) {
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
        } else {
            CaptureRequest.CONTROL_AF_MODE_AUTO
        }
        imageReader = ImageReader.newInstance(chosen.width, chosen.height, android.graphics.ImageFormat.YUV_420_888, 2).apply {
            setOnImageAvailableListener({ reader ->
                val image = try {
                    reader.acquireLatestImage()
                } catch (_: Throwable) {
                    null
                } ?: return@setOnImageAvailableListener
                try {
                    processImage(image)
                } catch (_: Throwable) {
                } finally {
                    image.close()
                }
            }, backgroundHandler)
        }
        manager.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                cameraDevice = camera
                createSession(camera)
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
                cameraDevice = null
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                cameraDevice = null
            }
        }, backgroundHandler)
    }

    private fun pickBackCamera(manager: CameraManager): String? {
        return try {
            val ids = manager.cameraIdList
            ids.firstOrNull { id ->
                val facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
                facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: ids.firstOrNull()
        } catch (_: Throwable) {
            null
        }
    }

    private fun choosePreviewSize(sizes: Array<Size>): Size {
        return sizes.filter { it.width <= 1920 && it.height <= 1080 && it.width >= 640 }
            .minByOrNull { size ->
                val ratioDiff = kotlin.math.abs(size.width.toFloat() / size.height - 16f / 9f)
                ratioDiff * 1000 + kotlin.math.abs(size.width - 1280) / 100f
            } ?: sizes.minByOrNull { it.width.toLong() * it.height } ?: sizes[0]
    }

    private fun createSession(camera: CameraDevice) {
        val texture = textureView.surfaceTexture ?: return
        val size = previewSize ?: return
        val reader = imageReader ?: return
        texture.setDefaultBufferSize(size.width, size.height)
        val previewSurface = Surface(texture)
        val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
        builder.addTarget(previewSurface)
        builder.addTarget(reader.surface)
        builder.set(CaptureRequest.CONTROL_AF_MODE, afMode)
        try {
            camera.createCaptureSession(listOf(previewSurface, reader.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (cameraDevice == null) return
                    captureSession = session
                    try {
                        session.setRepeatingRequest(builder.build(), null, backgroundHandler)
                    } catch (_: Throwable) {
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) = Unit
            }, backgroundHandler)
        } catch (_: Throwable) {
        }
    }

    private fun closeCamera() {
        try {
            captureSession?.close()
        } catch (_: Throwable) {
        }
        captureSession = null
        try {
            cameraDevice?.close()
        } catch (_: Throwable) {
        }
        cameraDevice = null
        try {
            imageReader?.close()
        } catch (_: Throwable) {
        }
        imageReader = null
    }

    private fun processImage(image: Image) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastDecodeAt < 220 || handled.get()) return
        lastDecodeAt = now
        val width = image.width
        val height = image.height
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val data = ByteArray(width * height)
        if (plane.pixelStride == 1 && rowStride == width) {
            buffer.position(0)
            val length = minOf(buffer.remaining(), data.size)
            buffer.get(data, 0, length)
        } else {
            val row = ByteArray(rowStride)
            for (y in 0 until height) {
                val rowStart = y * rowStride
                if (rowStart >= buffer.limit()) break
                buffer.position(rowStart)
                val length = minOf(rowStride, buffer.limit() - rowStart)
                buffer.get(row, 0, length)
                System.arraycopy(row, 0, data, y * width, minOf(width, length))
            }
        }
        val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
        decodeBitmap(BinaryBitmap(HybridBinarizer(source)))
    }

    private fun decodeBitmap(bitmap: BinaryBitmap) {
        val result = try {
            reader.decodeWithState(bitmap)
        } catch (_: Throwable) {
            null
        } finally {
            reader.reset()
        }
        if (result != null) {
            onCodeFound(result.text)
        }
    }

    private fun onCodeFound(text: String) {
        if (!handled.compareAndSet(false, true)) return
        runOnUiThread {
            val records = ImportExport.createTokensFromScannedValue(text)
            if (records.isEmpty()) {
                Ui.toast(this, I18n.t("无效的令牌内容"))
                mainHandler.postDelayed({ handled.set(false) }, 1200)
                return@runOnUiThread
            }
            applyRecords(records)
        }
    }

    private fun decodeFromGallery(uri: Uri) {
        try {
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            var bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            if (bitmap == null) {
                Ui.toast(this, I18n.t("无效的令牌内容"))
                return
            }
            val maxSide = maxOf(bitmap.width, bitmap.height)
            if (maxSide > 1600) {
                val scale = 1600f / maxSide
                val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
            }
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            val result = try {
                reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
            } catch (_: Throwable) {
                null
            } finally {
                reader.reset()
            }
            if (result == null) {
                Ui.toast(this, I18n.t("无效的令牌内容"))
                return
            }
            val records = ImportExport.createTokensFromScannedValue(result.text)
            if (records.isEmpty()) {
                Ui.toast(this, I18n.t("无效的令牌内容"))
                return
            }
            handled.set(true)
            applyRecords(records)
        } catch (_: Throwable) {
            Ui.toast(this, I18n.t("无效的令牌内容"))
        }
    }

    private fun applyRecords(records: List<TokenRecord>) {
        val current = app.tokenStore.load()
        val merged = ImportExport.mergeImportedTokens(records, current)
        if (!app.tokenStore.save(merged.tokens)) {
            Ui.toast(this, I18n.t("保存失败，请重试"))
            handled.set(false)
            return
        }
        val parts = ArrayList<String>()
        if (merged.added > 0) parts.add(I18n.t("导入成功：{0} 个").replace("{0}", merged.added.toString()))
        if (merged.updated > 0) parts.add(I18n.t("已更新 {0} 个令牌").replace("{0}", merged.updated.toString()))
        if (parts.isEmpty()) parts.add(I18n.t("令牌已存在"))
        Ui.toast(this, parts.joinToString(I18n.t("，")))
        setResult(RESULT_OK)
        finish()
    }

    @Suppress("DEPRECATION")
    private fun configureTransform(viewWidth: Int, viewHeight: Int, size: Size) {
        try {
            val rotation = windowManager.defaultDisplay.rotation
            val matrix = Matrix()
            val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
            val bufferRect = RectF(0f, 0f, size.height.toFloat(), size.width.toFloat())
            val centerX = viewRect.centerX()
            val centerY = viewRect.centerY()
            if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
                bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
                matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
                val scale = maxOf(viewHeight.toFloat() / size.height, viewWidth.toFloat() / size.width)
                matrix.postScale(scale, scale, centerX, centerY)
                matrix.postRotate(90f * (rotation - 2), centerX, centerY)
                textureView.setTransform(matrix)
            }
        } catch (_: Throwable) {
        }
    }

    private inner class ViewfinderOverlay(context: Context) : View(context) {
        private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Theme.accent
            strokeWidth = Ui.dp(context, 2.5f).toFloat()
        }
        private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }
        private val holeRect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val side = minOf(width, height) * 0.68f
            val left = (width - side) / 2f
            val top = (height - side) / 2f
            holeRect.set(left, top, left + side, top + side)
            val radius = Ui.dp(context, 22f).toFloat()
            canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
            canvas.drawRect(0f, 0f, width.toFloat(), top, dimPaint)
            canvas.drawRect(0f, top + side, width.toFloat(), height.toFloat(), dimPaint)
            canvas.drawRect(0f, top, left, top + side, dimPaint)
            canvas.drawRect(left + side, top, width.toFloat(), top + side, dimPaint)
            canvas.drawRoundRect(holeRect, radius, radius, clearPaint)
            canvas.restore()
            canvas.drawRoundRect(holeRect, radius, radius, strokePaint)
        }
    }
}
