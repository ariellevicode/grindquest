package app.grindquest.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.grindquest.common.grind
import app.grindquest.ui.Bars
import app.grindquest.ui.LocalFonts
import app.grindquest.ui.ScanScreen
import app.grindquest.ui.ScanSheet
import app.grindquest.ui.fontsFrom
import app.grindquest.ui.themeOf
import java.util.concurrent.Executors

/** Looks for a barcode with the camera, and hands its number back. */
class ScanActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var allowed by mutableStateOf(true)
    private var hasLight by mutableStateOf(false)
    private var light by mutableStateOf(false)
    private var found by mutableStateOf<String?>(null)
    private val camera by lazy { LifecycleCameraController(this) }
    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> allowed = yes; if (yes) look() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val look = grind.quest.today().look
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            if (themeOf(look).darkBottom) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val fonts = fontsFrom(assets)
        setContent {
            val haptics = LocalHapticFeedback.current
            LaunchedEffect(found) {
                val code = found ?: return@LaunchedEffect
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                setResult(RESULT_OK, Intent().putExtra(CODE, code))
                finish()
            }
            val sheet = ScanSheet(allowed, light.takeIf { hasLight }, { light = it; camera.enableTorch(it) }, ::openSettings, ::finish)
            CompositionLocalProvider(LocalFonts provides fonts) {
                ScanScreen(look, sheet, Bars(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())) {
                    if (allowed) AndroidView({ PreviewView(it).apply { controller = camera } }, Modifier.fillMaxSize())
                }
            }
        }
        if (mayLook()) look() else ask.launch(Manifest.permission.CAMERA)
    }

    private fun mayLook() = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun look() {
        val reader = BarcodeReader()
        var bytes = ByteArray(0)
        camera.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        camera.imageAnalysisBackpressureStrategy = ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
        // Enough to tell the thin lines apart, and still quick to read.
        camera.imageAnalysisResolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()
        camera.setImageAnalysisAnalyzer(worker) { image ->
            image.use {
                val plane = it.planes[0]
                if (bytes.size < plane.rowStride * it.height) bytes = ByteArray(plane.rowStride * it.height)
                plane.buffer.get(bytes, 0, plane.buffer.remaining())
                reader.see(bytes, plane.rowStride, it.width, it.height)?.let { code -> runOnUiThread { found = code } }
            }
        }
        camera.initializationFuture.addListener({
            if (!camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) && camera.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) camera.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
            camera.bindToLifecycle(this)
        }, ContextCompat.getMainExecutor(this))
        hasLight = packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    }

    override fun onResume() {
        super.onResume()
        // Back from the settings, where it may have been allowed.
        if (!allowed && mayLook()) { allowed = true; look() }
    }

    override fun onDestroy() {
        super.onDestroy()
        worker.shutdown()
    }

    private fun openSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
    }

    companion object { const val CODE = "code" }
}
