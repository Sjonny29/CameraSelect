package com.example.cameraselect

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image as MediaImage
import android.media.ImageReader
import android.media.MediaActionSound
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.OrientationEventListener
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.cameraselect.model.FlashMode
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.cameraselect.capture.AeFlashState
import com.example.cameraselect.capture.AffineTransform2D
import com.example.cameraselect.capture.AutoFlashDecision
import com.example.cameraselect.capture.AutoFocusAnalyzer
import com.example.cameraselect.capture.CameraCaptureController
import com.example.cameraselect.capture.CameraCaptureManager
import com.example.cameraselect.capture.CameraCoordinateMapper
import com.example.cameraselect.capture.FlashAeMode
import com.example.cameraselect.capture.FlashDecisionReason
import com.example.cameraselect.capture.FlashLampMode
import com.example.cameraselect.capture.FaceObservation
import com.example.cameraselect.capture.FaceSelectionTracker
import com.example.cameraselect.capture.FaceTrackingSnapshot
import com.example.cameraselect.capture.MeteringRegionPlanner
import com.example.cameraselect.capture.NormalizedPointF
import com.example.cameraselect.capture.NormalizedRectF
import com.example.cameraselect.capture.RearFlashPlanner
import com.example.cameraselect.capture.SensorBounds
import com.example.cameraselect.capture.VideoRatePlan
import com.example.cameraselect.model.AutoFocusMode
import com.example.cameraselect.model.CameraLensInfo
import com.example.cameraselect.model.CaptureMode
import com.example.cameraselect.model.DetectedFaceOverlay
import com.example.cameraselect.model.FocusOverlayState
import com.example.cameraselect.model.LensFacing
import com.example.cameraselect.model.ManualCameraSettings
import com.example.cameraselect.model.ManualCameraValues
import com.example.cameraselect.model.ManualCapabilities
import com.example.cameraselect.model.ManualControlTarget
import com.example.cameraselect.model.PhotoFormat
import com.example.cameraselect.model.TrackedObjectOverlay
import com.example.cameraselect.model.VideoStandard
import com.example.cameraselect.ui.AutoFocusVisualOverlay
import com.example.cameraselect.ui.CameraSettingsDialog
import com.example.cameraselect.ui.pro.ProCameraDock
import com.example.cameraselect.ui.pro.ProControlPanel
import com.example.cameraselect.ui.pro.ProFocusSlider
import com.example.cameraselect.ui.theme.CameraSelectTheme
import com.example.cameraselect.viewmodel.CameraViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.OptIn as KotlinOptIn

class MainActivity : ComponentActivity() {

    /**
     * Handles a hardware volume key press. Returns true when the press was taken
     * as a shutter action, in which case the key event is consumed so the media
     * volume does not change and no volume panel appears.
     */
    private var volumeKeyHandler: (() -> Boolean)? = null

    /** Volume keys whose ACTION_DOWN was already used, so the matching UP is consumed. */
    private val capturedVolumeKeys = mutableSetOf<Int>()

    fun setVolumeKeyHandler(handler: (() -> Boolean)?) {
        volumeKeyHandler = handler
        if (handler == null) {
            capturedVolumeKeys.clear()
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    // Fire once per physical press; auto-repeat while the key is
                    // held down is swallowed instead of filling the buffer.
                    if (event.repeatCount == 0 && volumeKeyHandler?.invoke() == true) {
                        capturedVolumeKeys.add(keyCode)
                    }
                    if (keyCode in capturedVolumeKeys) return true
                }
                KeyEvent.ACTION_UP -> {
                    if (capturedVolumeKeys.remove(keyCode)) return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CameraSelectTheme {
                CameraAppRoot()
            }
        }
    }
}

@KotlinOptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraAppRoot() {
    val permissionsState = rememberMultiplePermissionsState(
        permissions = listOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
    )

    if (permissionsState.allPermissionsGranted) {
        CameraScreen()
    } else {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Camera and Audio permissions are required to use this app.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                Button(onClick = { permissionsState.launchMultiplePermissionRequest() }) {
                    Text("Grant Permissions")
                }
            }
        }
    }
}

@Composable
fun FlashOffCustomIcon(
    isRecording: Boolean,
    modifier: Modifier = Modifier
) {
    val redSlashColor = Color(0xFFFF3B30).copy(alpha = if (isRecording) 0.35f else 1f)
    val whiteTint = Color.White.copy(alpha = if (isRecording) 0.35f else 1f)

    Icon(
        imageVector = Icons.Default.FlashOn,
        contentDescription = "Flash Off",
        tint = whiteTint,
        modifier = modifier.drawWithContent {
            drawContent()
            val strokeWidth = 3.5.dp.toPx()
            drawLine(
                color = Color.Black.copy(alpha = if (isRecording) 0.35f else 0.85f),
                start = Offset(x = size.width * 0.28f, y = size.height * 0.18f),
                end = Offset(x = size.width * 0.72f, y = size.height * 0.82f),
                strokeWidth = strokeWidth + 3.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = redSlashColor,
                start = Offset(x = size.width * 0.28f, y = size.height * 0.18f),
                end = Offset(x = size.width * 0.72f, y = size.height * 0.82f),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    )
}

@Composable
fun OisNotDetectedBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.6f),
        contentColor = Color.White,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = Color(0xFFFF3B30),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "OIS not found",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun AfNotDetectedBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.6f),
        contentColor = Color.White,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = Color(0xFFFF3B30),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "AF not found",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun SimulatedScreenFlashOverlay(
    isScreenFlashActive: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isScreenFlashActive) return
    val context = LocalContext.current
    val activity = context as? Activity

    if (activity != null) {
        DisposableEffect(activity) {
            val window = activity.window
            val params = window.attributes
            val previousBrightness = params.screenBrightness
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            window.attributes = params

            onDispose {
                params.screenBrightness = previousBrightness
                window.attributes = params
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height

                // Calculate border thickness for screen flash frame (~16% of screen dimension)
                val borderHoriz = minOf(w, h) * 0.16f
                val borderVert = borderHoriz
                val cornerRadiusPx = 24.dp.toPx()

                // Frame Path: Outer screen rect minus inner rounded rect
                val framePath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, w, h))
                    addRoundRect(
                        RoundRect(
                            rect = Rect(borderHoriz, borderVert, w - borderHoriz, h - borderVert),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                        )
                    )
                }

                val innerTopLeft = Offset(borderHoriz, borderVert)
                val innerSize = androidx.compose.ui.geometry.Size(w - 2 * borderHoriz, h - 2 * borderVert)
                val innerCornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
                val innerTint = Color.White.copy(alpha = 0.12f)
                val innerBorder = Color.White.copy(alpha = 0.45f)
                val innerStroke = Stroke(width = 2.dp.toPx())

                onDrawBehind {
                    // Draw bright solid white outer illumination frame
                    drawPath(path = framePath, color = Color.White)

                    // Draw translucent inner preview window (12% white tint) so live camera feed remains clearly visible
                    drawRoundRect(
                        color = innerTint,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        cornerRadius = innerCornerRadius
                    )

                    // Inner subtle accent border
                    drawRoundRect(
                        color = innerBorder,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        cornerRadius = innerCornerRadius,
                        style = innerStroke
                    )
                }
            }
    )
}

@Composable
fun CameraScreen(viewModel: CameraViewModel = viewModel()) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val allCameras by viewModel.allCameras.collectAsStateWithLifecycle()
    val activeFacing by viewModel.activeFacing.collectAsStateWithLifecycle()
    val showHiddenFront by viewModel.showHiddenFront.collectAsStateWithLifecycle()
    val showHiddenRear by viewModel.showHiddenRear.collectAsStateWithLifecycle()
    val enabledCameraIds by viewModel.enabledCameraIds.collectAsStateWithLifecycle()
    val selectedCameraId by viewModel.selectedCameraId.collectAsStateWithLifecycle()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()

    val isMirroredFront by viewModel.isMirroredFront.collectAsStateWithLifecycle()
    val isMirroredRear by viewModel.isMirroredRear.collectAsStateWithLifecycle()

    val noCropFront by viewModel.noCropFront.collectAsStateWithLifecycle()
    val noCropRear by viewModel.noCropRear.collectAsStateWithLifecycle()

    val flashMode by viewModel.flashMode.collectAsStateWithLifecycle()
    val photoFormat by viewModel.photoFormat.collectAsStateWithLifecycle()
    val videoStandard by viewModel.videoStandard.collectAsStateWithLifecycle()
    val opticalStabilizationEnabled by viewModel.opticalStabilizationEnabled.collectAsStateWithLifecycle()
    val autoFocusMode by viewModel.autoFocusMode.collectAsStateWithLifecycle()

    val captureMode by viewModel.captureMode.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingDurationSeconds by viewModel.recordingDurationSeconds.collectAsStateWithLifecycle()
    val lastCapturedMediaUri by viewModel.lastCapturedMediaUri.collectAsStateWithLifecycle()
    val isLastCapturedVideo by viewModel.isLastCapturedVideo.collectAsStateWithLifecycle()

    var hasPhysicalFlashForSelectedCamera by remember { mutableStateOf(false) }
    var isScreenFlashForCaptureActive by remember { mutableStateOf(false) }
    var rawUnavailableCameraId by remember { mutableStateOf<String?>(null) }

    // Shared tint for header/camera icons while recording dims them consistently.
    val activeIconTint = if (isRecording) Color.White.copy(alpha = 0.35f) else Color.White

    val buttonRotation = rememberDeviceRotation()
    val captureController = remember { CameraCaptureController() }

    // Pro manual controls. The settings live in the controller so they survive
    // mode switches; the capability/live values come from the open camera.
    val manualSettings = captureController.manualSettingsState.value
    val manualCapabilities = captureController.manualCapabilitiesState.value
    var openProControl by remember { mutableStateOf<ManualControlTarget?>(null) }
    val isProMode = captureMode.isPro
    val isManualExposureActive = isProMode &&
        manualSettings.manualExposure &&
        manualCapabilities.supportsManualSensor &&
        manualSettings.iso != null &&
        manualSettings.shutterNs != null
    // AE OFF and flash precapture metering cannot coexist, so manual exposure
    // permits only the continuous torch.
    val effectiveFlashMode = if (isManualExposureActive) {
        if (flashMode == FlashMode.TORCH) FlashMode.TORCH else FlashMode.OFF
    } else {
        flashMode
    }
    // The flash toggle reflects what the sensor can actually do: AE OFF rules
    // out AUTO/ON flash, while the continuous torch stays available.
    val displayedFlashMode = if (isManualExposureActive) effectiveFlashMode else flashMode
    val configuration = LocalConfiguration.current
    val proVisibleRows = if (configuration.screenHeightDp < 700) 4 else 5

    // Back closes the top-most overlay instead of leaving the camera screen.
    // Registered in reverse priority order: the settings overlay is on top.
    BackHandler(enabled = openProControl != null) { openProControl = null }
    BackHandler(enabled = isSettingsOpen) { viewModel.setSettingsOpen(false) }

    SideEffect {
        if (!captureMode.isPro) openProControl = null
    }

    // A wide pill rotated sideways needs extra headroom so it never sits under the status bar.
    val topControlsPadding = animateDpAsState(
        targetValue = if (isSidewaysRotation(buttonRotation)) 48.dp else 16.dp,
        animationSpec = tween(durationMillis = 300),
        label = "topControlsPadding"
    )

    val isTorchScreenFlashActive = (effectiveFlashMode == FlashMode.TORCH) && !hasPhysicalFlashForSelectedCamera
    val isRecordingScreenFlashActive = isRecording && !hasPhysicalFlashForSelectedCamera && (
        effectiveFlashMode == FlashMode.ON || effectiveFlashMode == FlashMode.TORCH || (effectiveFlashMode == FlashMode.AUTO && captureController.isDarkScene())
    )

    val isScreenFlashActive = isTorchScreenFlashActive ||
                              isRecordingScreenFlashActive ||
                              isScreenFlashForCaptureActive

    val selectedLensSupportsRaw = remember(allCameras, selectedCameraId, rawUnavailableCameraId) {
        selectedCameraId != null &&
            rawUnavailableCameraId != selectedCameraId &&
            allCameras.firstOrNull { it.id == selectedCameraId }?.supportsRaw == true
    }
    val selectedLensSupportsOis = remember(allCameras, selectedCameraId) {
        selectedCameraId?.let { id ->
            allCameras.firstOrNull { it.id == id }?.supportsOpticalStabilization
        } ?: true
    }
    val showOisWarning = opticalStabilizationEnabled &&
        selectedCameraId != null &&
        !selectedLensSupportsOis
    val selectedLensSupportsAf = remember(allCameras, selectedCameraId) {
        selectedCameraId?.let { id ->
            allCameras.firstOrNull { it.id == id }?.supportsAutoFocus
        } ?: true
    }
    val showAfWarning = selectedCameraId != null && !selectedLensSupportsAf
    val isRawCaptureEnabled = captureMode.isPhoto &&
        photoFormat == PhotoFormat.JPEG_PLUS_RAW &&
        selectedLensSupportsRaw

    val currentFacingShowHidden = if (activeFacing == LensFacing.FRONT) showHiddenFront else showHiddenRear
    val currentFacingIsMirrored = if (activeFacing == LensFacing.FRONT) isMirroredFront else isMirroredRear
    val currentFacingNoCrop = if (activeFacing == LensFacing.FRONT) noCropFront else noCropRear

    // Shutter flash visual feedback
    var isShutterFlashVisible by remember { mutableStateOf(false) }
    val shutterFlashAlpha = animateFloatAsState(
        targetValue = if (isShutterFlashVisible) 0.85f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "shutterFlash"
    )

    // System camera shutter and recording sounds
    val mediaActionSound = remember {
        MediaActionSound().apply {
            load(MediaActionSound.SHUTTER_CLICK)
            load(MediaActionSound.START_VIDEO_RECORDING)
            load(MediaActionSound.STOP_VIDEO_RECORDING)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            mediaActionSound.release()
        }
    }

    // Recording duration timer coroutine
    LaunchedEffect(isRecording) {
        if (isRecording) {
            var seconds = 0
            viewModel.setRecordingDurationSeconds(0)
            while (isActive) {
                delay(1000)
                seconds++
                viewModel.setRecordingDurationSeconds(seconds)
            }
        } else {
            viewModel.setRecordingDurationSeconds(0)
        }
    }

    // Load gallery thumbnail bitmap for last captured photo or video
    var thumbnailBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(lastCapturedMediaUri) {
        val uri = lastCapturedMediaUri
        if (uri != null) {
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.loadThumbnail(uri, Size(128, 128), null)
                } catch (e: Exception) {
                    Log.e("CameraScreen", "Could not load thumbnail for $uri", e)
                    null
                }
            }
            if (bitmap != null) {
                thumbnailBitmap = bitmap
            }
        }
    }

    // Filter cameras for zoom selector buttons on preview screen, sorted by focal length ascending
    val availableZoomCameras = remember(allCameras, activeFacing, enabledCameraIds, currentFacingShowHidden) {
        allCameras
            .filter {
                it.lensFacing == activeFacing &&
                enabledCameraIds.contains(it.id) &&
                (!it.isHidden || currentFacingShowHidden)
            }
            .sortedWith(
                compareBy<CameraLensInfo> { it.focalLengthActual }
                    .thenBy { it.focalLengthMm }
                    .thenBy { it.id.toIntOrNull() ?: Int.MAX_VALUE }
                    .thenBy { it.id }
            )
    }

    // Photo Capture action
    val onTakePhoto: () -> Unit = {
        val needsScreenFlash = !hasPhysicalFlashForSelectedCamera && when (effectiveFlashMode) {
            FlashMode.OFF -> false
            FlashMode.ON -> true
            FlashMode.AUTO -> captureController.isDarkScene()
            FlashMode.TORCH -> true
        }

        coroutineScope.launch {
            if (needsScreenFlash) {
                isScreenFlashForCaptureActive = true
                delay(100) // Wait ~100ms for screen luminance to peak
            } else {
                isShutterFlashVisible = true
                coroutineScope.launch {
                    delay(100)
                    isShutterFlashVisible = false
                }
            }

            mediaActionSound.play(MediaActionSound.SHUTTER_CLICK)

            val started = captureController.takePhoto(
                rotationDegrees = buttonRotation.toInt(),
                saveRaw = isRawCaptureEnabled
            ) { jpegUri, rawUri ->
                if (needsScreenFlash) {
                    isScreenFlashForCaptureActive = false
                }
                if (jpegUri != null) {
                    viewModel.setLastCapturedMedia(jpegUri, isVideo = false)
                    val message = when {
                        !isRawCaptureEnabled -> "Photo saved"
                        rawUri != null -> "Photo + RAW saved"
                        else -> "Photo saved (RAW failed)"
                    }
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Failed to capture photo", Toast.LENGTH_SHORT).show()
                }
            }
            if (!started) {
                if (needsScreenFlash) {
                    isScreenFlashForCaptureActive = false
                }
                Toast.makeText(context, "Camera is busy", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Video Recording Start action
    val onStartRecording: () -> Unit = {
        captureController.startRecording(
            rotationDegrees = buttonRotation.toInt(),
            standard = videoStandard,
            onStarted = {
                mediaActionSound.play(MediaActionSound.START_VIDEO_RECORDING)
                viewModel.setIsRecording(true)
            },
            onError = { errorMsg ->
                Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Video Recording Stop action
    val onStopRecording: () -> Unit = {
        mediaActionSound.play(MediaActionSound.STOP_VIDEO_RECORDING)
        captureController.stopRecording { uri ->
            viewModel.setIsRecording(false)
            if (uri != null) {
                viewModel.setLastCapturedMedia(uri, isVideo = true)
                Toast.makeText(context, "Video saved", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Video could not be saved", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Hardware volume keys act as the shutter while the camera screen is shown.
    // rememberUpdatedState keeps the handler pointed at the latest capture lambdas
    // so it never fires against a stale recording state.
    val latestVolumeShutter = rememberUpdatedState<() -> Boolean> {
        if (isSettingsOpen) {
            false
        } else {
            when (captureMode) {
                CaptureMode.PHOTO, CaptureMode.PRO_PHOTO -> onTakePhoto()
                CaptureMode.VIDEO, CaptureMode.PRO_VIDEO ->
                    if (isRecording) onStopRecording() else onStartRecording()
            }
            true
        }
    }
    val hostActivity = context as? MainActivity
    DisposableEffect(hostActivity) {
        hostActivity?.setVolumeKeyHandler { latestVolumeShutter.value() }
        onDispose {
            hostActivity?.setVolumeKeyHandler(null)
        }
    }

    // Leaving the app must finalize a running recording before the camera
    // session is released, otherwise the timer keeps running and the file can
    // be left unfinished.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && viewModel.isRecording.value) {
                onStopRecording()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Gallery / Media Viewer viewer action
    val onOpenGallery: () -> Unit = {
        val uri = lastCapturedMediaUri
        if (uri != null) {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, if (isLastCapturedVideo) "video/*" else "image/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                Log.w("CameraScreen", "Could not view media, opening generic gallery", e)
                try {
                    val fallbackIntent = Intent(Intent.ACTION_VIEW).apply {
                        data = uri
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallbackIntent)
                } catch (_: Exception) {
                    Toast.makeText(context, "Could not launch media player", Toast.LENGTH_SHORT).show()
                }
            }
        } else {
            try {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    type = "image/*"
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "No gallery application found", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Fullscreen Camera Preview
        selectedCameraId?.let { id ->
            Camera2PreviewView(
                cameraId = id,
                isMirrored = currentFacingIsMirrored,
                isNoCrop = currentFacingNoCrop,
                flashMode = flashMode,
                deviceRotationDegrees = buttonRotation.toInt(),
                captureRaw = isRawCaptureEnabled,
                isVideoMode = captureMode.isVideo,
                isProMode = isProMode,
                manualSettings = manualSettings,
                opticalStabilizationEnabled = opticalStabilizationEnabled,
                autoFocusMode = autoFocusMode,
                captureController = captureController,
                onHasFlashChanged = { hasPhysicalFlash ->
                    hasPhysicalFlashForSelectedCamera = hasPhysicalFlash
                },
                onRawUnavailable = { rawUnavailableCameraId = id },
                modifier = Modifier.fillMaxSize()
            )
        } ?: Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("No camera selected", color = Color.White)
        }

        // 2. Simulated Screen Flash Overlay (Snapchat style for cameras without physical flash)
        SimulatedScreenFlashOverlay(
            isScreenFlashActive = isScreenFlashActive,
            modifier = Modifier.fillMaxSize()
        )

        // 3. Shutter Snapshot White Flash Feedback Overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val alpha = shutterFlashAlpha.value
                    if (alpha > 0.01f) {
                        drawRect(Color.White.copy(alpha = alpha))
                    }
                }
        )

        // 4. Pro wheel dismiss layer: tapping the preview closes the expanded wheel.
        if (openProControl != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { openProControl = null }
                    }
            )
        }

        // 5. Top-Left Flash Toggle, optional OIS warning, and (in Pro mode) the
        // photo/video toggle.
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .offset { IntOffset(0, topControlsPadding.value.roundToPx()) }
                .padding(start = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (isManualExposureActive) {
                            viewModel.cycleManualExposureFlashMode()
                        } else {
                            viewModel.cycleFlashMode()
                        }
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .size(56.dp)
                        .rotate(buttonRotation)
                ) {
                    when (displayedFlashMode) {
                        FlashMode.AUTO -> {
                            Icon(
                                imageVector = Icons.Default.FlashAuto,
                                contentDescription = "Flash Auto",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        FlashMode.OFF -> {
                            FlashOffCustomIcon(
                                isRecording = false,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        FlashMode.ON -> {
                            Icon(
                                imageVector = Icons.Default.FlashOn,
                                contentDescription = "Flash On",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        FlashMode.TORCH -> {
                            Icon(
                                imageVector = Icons.Default.Lightbulb,
                                contentDescription = "Torch Light",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                }

                // Hidden while recording so the timer at the top centre stays clear.
                if (isProMode && !isRecording) {
                    ProCaptureModeToggle(
                        isVideo = captureMode.isVideo,
                        onToggle = {
                            viewModel.setCaptureMode(
                                if (captureMode.isVideo) {
                                    CaptureMode.PRO_PHOTO
                                } else {
                                    CaptureMode.PRO_VIDEO
                                }
                            )
                        },
                        modifier = Modifier.rotate(buttonRotation)
                    )
                }
            }

            if (showOisWarning) {
                OisNotDetectedBadge()
            }
            if (showAfWarning) {
                AfNotDetectedBadge()
            }
        }

        // 5. Top-Center Video Recording Timer Badge
        if (isRecording) {
            RecordingTimerBadge(
                durationSeconds = recordingDurationSeconds,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .offset { IntOffset(0, topControlsPadding.value.roundToPx()) }
                    .rotate(buttonRotation)
            )
        }

        // 6. Top-Right Photo Format Selector + Settings (Cogwheel) Icon (Disabled while recording)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .offset { IntOffset(0, topControlsPadding.value.roundToPx()) }
                .padding(end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (captureMode.isPhoto && selectedLensSupportsRaw) {
                PhotoFormatToggle(
                    currentFormat = photoFormat,
                    onToggle = {
                        viewModel.setPhotoFormat(
                            if (photoFormat == PhotoFormat.JPEG_PLUS_RAW) {
                                PhotoFormat.JPEG
                            } else {
                                PhotoFormat.JPEG_PLUS_RAW
                            }
                        )
                    },
                    modifier = Modifier.rotate(buttonRotation)
                )
            }

            IconButton(
                onClick = { if (!isRecording) viewModel.setSettingsOpen(true) },
                enabled = !isRecording,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .size(56.dp)
                    .rotate(buttonRotation)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = if (isRecording) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // 7. Bottom Control Overlays (Zoom Buttons, Mode Switcher, Shutter Controls)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Zoom Lens Selection Buttons (Disabled during video recording)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (camera in availableZoomCameras) {
                    val isSelected = camera.id == selectedCameraId
                    LensZoomButton(
                        label = camera.zoomLabel,
                        isSelected = isSelected,
                        enabled = !isRecording,
                        onClick = { if (!isRecording) viewModel.selectCamera(camera.id) },
                        modifier = Modifier.rotate(buttonRotation)
                    )
                }
            }

            // Mode Selector Pill (PHOTO / VIDEO / PRO) - only displayed when not recording
            if (!isRecording) {
                CaptureModeSelector(
                    currentMode = captureMode,
                    onModeSelected = { mode -> viewModel.setCaptureMode(mode) },
                    modifier = Modifier
                        .padding(bottom = if (isProMode) 10.dp else 16.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Pro manual controls: Focus slider at bottom when open, ProCameraDock at bottom
            if (!isRecording && isProMode) {
                if (openProControl == ManualControlTarget.FOCUS) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        ProFocusSlider(
                            controller = captureController,
                            settings = manualSettings,
                            capabilities = manualCapabilities,
                            rotationDegrees = buttonRotation,
                            onFocusChanged = { targetDioptres ->
                                val current = captureController.manualSettingsState.value
                                captureController.manualSettingsState.value = current.withFocus(targetDioptres)
                            },
                            onAutoToggle = {
                                val current = captureController.manualSettingsState.value
                                captureController.manualSettingsState.value = if (current.manualFocus) {
                                    current.copy(manualFocus = false)
                                } else {
                                    ManualCameraValues.lockFocus(
                                        current,
                                        manualCapabilities,
                                        captureController.liveFocusState.value,
                                        0f
                                    )
                                }
                            },
                            onClose = { openProControl = null }
                        )
                    }
                }

                ProCameraDock(
                    controller = captureController,
                    settings = manualSettings,
                    capabilities = manualCapabilities,
                    openControl = openProControl,
                    onControlClick = { target ->
                        openProControl = if (openProControl == target) null else target
                    },
                    onResetClick = {
                        captureController.manualSettingsState.value = ManualCameraSettings()
                        openProControl = null
                    },
                    rotationDegrees = buttonRotation,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }

            // Main Shutter Controls Row (Gallery Thumbnail | Shutter Button | Camera Flip Switch)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Gallery / Last Captured Media Thumbnail Button
                GalleryThumbnailButton(
                    thumbnailBitmap = thumbnailBitmap,
                    isVideo = isLastCapturedVideo,
                    onClick = onOpenGallery,
                    modifier = Modifier.rotate(buttonRotation)
                )

                // Center: Capture Shutter Button
                CaptureShutterButton(
                    captureMode = captureMode,
                    isRecording = isRecording,
                    onPhotoClick = onTakePhoto,
                    onVideoRecordClick = onStartRecording,
                    onVideoStopClick = onStopRecording,
                    modifier = Modifier.rotate(buttonRotation)
                )

                // Right: Camera Switch / Flip Toggle
                IconButton(
                    onClick = { if (!isRecording) viewModel.toggleActiveFacing() },
                    enabled = !isRecording,
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .size(64.dp)
                        .rotate(buttonRotation)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Switch Camera",
                        tint = activeIconTint,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }
        }

        // Floating Pro Control Panel (ISO / Shutter Speed side menu)
        if (!isRecording && isProMode && (openProControl == ManualControlTarget.ISO || openProControl == ManualControlTarget.SHUTTER)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = 195.dp, end = 16.dp)
            ) {
                ProControlPanel(
                    target = openProControl!!,
                    controller = captureController,
                    settings = manualSettings,
                    capabilities = manualCapabilities,
                    visibleRows = proVisibleRows,
                    rotationDegrees = buttonRotation,
                    onIsoChanged = { iso ->
                        val current = captureController.manualSettingsState.value
                        val base = if (current.manualExposure) {
                            current
                        } else {
                            ManualCameraValues.lockExposure(
                                current,
                                manualCapabilities,
                                captureController.liveIsoState.value,
                                captureController.liveShutterState.value
                            )
                        }
                        captureController.manualSettingsState.value = base.withIso(iso)
                    },
                    onShutterChanged = { shutterNs ->
                        val current = captureController.manualSettingsState.value
                        val base = if (current.manualExposure) {
                            current
                        } else {
                            ManualCameraValues.lockExposure(
                                current,
                                manualCapabilities,
                                captureController.liveIsoState.value,
                                captureController.liveShutterState.value
                            )
                        }
                        captureController.manualSettingsState.value = base.withShutter(shutterNs)
                    },
                    onAutoToggle = {
                        val current = captureController.manualSettingsState.value
                        captureController.manualSettingsState.value =
                            if (current.manualExposure) {
                                current.copy(manualExposure = false)
                            } else {
                                ManualCameraValues.lockExposure(
                                    current,
                                    manualCapabilities,
                                    captureController.liveIsoState.value,
                                    captureController.liveShutterState.value
                                )
                            }
                    },
                    onClose = { openProControl = null }
                )
            }
        }

        // 8. Settings Overlay Dialog
        if (isSettingsOpen) {
            CameraSettingsDialog(
                facing = activeFacing,
                allCameras = allCameras,
                enabledCameraIds = enabledCameraIds,
                showHidden = currentFacingShowHidden,
                isMirrored = currentFacingIsMirrored,
                noCrop = currentFacingNoCrop,
                opticalStabilizationEnabled = opticalStabilizationEnabled,
                autoFocusMode = autoFocusMode,
                videoStandard = videoStandard,
                onToggleShowHidden = { viewModel.toggleShowHidden(activeFacing) },
                onToggleIsMirrored = { viewModel.toggleIsMirrored(activeFacing) },
                onToggleNoCrop = { viewModel.toggleNoCrop(activeFacing) },
                onToggleOpticalStabilization = { viewModel.toggleOpticalStabilization() },
                onAutoFocusModeChange = { viewModel.setAutoFocusMode(it) },
                onVideoStandardChange = { viewModel.setVideoStandard(it) },
                onToggleCameraEnabled = { id -> viewModel.toggleCameraEnabled(id) },
                onDismissRequest = { viewModel.setSettingsOpen(false) },
                rotationAngle = buttonRotation
            )
        }
    }
}

@Composable
fun ProCaptureModeToggle(
    isVideo: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        contentColor = Color.White,
        modifier = modifier.size(56.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // Shows the mode the button switches TO: a camcorder while in
            // photo mode, a camera while in video mode.
            Icon(
                imageVector = if (isVideo) Icons.Default.PhotoCamera else Icons.Default.Videocam,
                contentDescription = if (isVideo) "Switch to photo mode" else "Switch to video mode",
                tint = Color(0xFFFFD700),
                modifier = Modifier.size(44.dp)
            )
        }
    }
}

@Composable
fun CaptureModeSelector(
    currentMode: CaptureMode,
    onModeSelected: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Black.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CaptureModeItem(
                title = "PHOTO",
                isSelected = currentMode == CaptureMode.PHOTO,
                onClick = { onModeSelected(CaptureMode.PHOTO) }
            )
            CaptureModeItem(
                title = "VIDEO",
                isSelected = currentMode == CaptureMode.VIDEO,
                onClick = { onModeSelected(CaptureMode.VIDEO) }
            )
            CaptureModeItem(
                title = "PRO",
                isSelected = currentMode.isPro,
                onClick = {
                    if (!currentMode.isPro) onModeSelected(CaptureMode.PRO_PHOTO)
                }
            )
        }
    }
}

@Composable
private fun CaptureModeItem(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) Color(0xFFFFD700) else Color.Transparent,
        contentColor = if (isSelected) Color.Black else Color.White.copy(alpha = 0.85f),
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

// Unispace Bold (Raymond Larabie / Typodermic) is released under CC0, so it can
// be bundled in the app.
private val UnispaceBold = FontFamily(Font(R.font.unispace_bold, FontWeight.Bold))

@Composable
fun PhotoFormatToggle(
    currentFormat: PhotoFormat,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRawEnabled = currentFormat == PhotoFormat.JPEG_PLUS_RAW

    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.45f),
        contentColor = Color.White,
        modifier = modifier
            .size(56.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = if (isRawEnabled) "JPEG and RAW" else "JPEG"
                stateDescription = if (isRawEnabled) "JPEG and RAW enabled" else "JPEG only"
            }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // The label is treated like an icon, so a large system font scale
            // cannot overflow the circle.
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = LocalDensity.current.density,
                    fontScale = 1f
                )
            ) {
                if (isRawEnabled) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "JPEG",
                            color = Color.White,
                            fontFamily = UnispaceBold,
                            fontSize = 13.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = "RAW",
                            color = Color.White,
                            fontFamily = UnispaceBold,
                            fontSize = 19.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    Text(
                        text = "JPEG",
                        color = Color.White,
                        fontFamily = UnispaceBold,
                        fontSize = 19.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun CaptureShutterButton(
    captureMode: CaptureMode,
    isRecording: Boolean,
    onPhotoClick: () -> Unit,
    onVideoRecordClick: () -> Unit,
    onVideoStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (captureMode) {
        CaptureMode.PHOTO, CaptureMode.PRO_PHOTO -> {
            Box(
                modifier = modifier
                    .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                    .size(80.dp)
                    .border(4.dp, Color.White, CircleShape)
                    .clickable(onClick = onPhotoClick),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .background(Color.White, CircleShape)
                )
            }
        }
        CaptureMode.VIDEO, CaptureMode.PRO_VIDEO -> {
            if (!isRecording) {
                Box(
                    modifier = modifier
                        .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                        .size(80.dp)
                        .border(4.dp, Color.White, CircleShape)
                        .clickable(onClick = onVideoRecordClick),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .background(Color(0xFFE53935), CircleShape)
                    )
                }
            } else {
                val infiniteTransition = rememberInfiniteTransition(label = "pulse")
                val pulseScale = infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.08f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(800, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "recordingPulse"
                )
                Box(
                    modifier = modifier
                        .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                        .layout { measurable, constraints ->
                            val targetSize = (80 * pulseScale.value).dp.roundToPx()
                            val width = targetSize.coerceIn(constraints.minWidth, constraints.maxWidth)
                            val height = targetSize.coerceIn(constraints.minHeight, constraints.maxHeight)
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = width,
                                    maxWidth = width,
                                    minHeight = height,
                                    maxHeight = height
                                )
                            )
                            layout(width, height) {
                                placeable.place(0, 0)
                            }
                        }
                        .border(4.dp, Color(0xFFE53935), CircleShape)
                        .clickable(onClick = onVideoStopClick),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color(0xFFE53935), RoundedCornerShape(8.dp))
                    )
                }
            }
        }
    }
}

@Composable
fun GalleryThumbnailButton(
    thumbnailBitmap: Bitmap?,
    isVideo: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.5f),
        modifier = modifier
            .size(56.dp)
            .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnailBitmap != null) {
                Image(
                    bitmap = thumbnailBitmap.asImageBitmap(),
                    contentDescription = "Last Captured Media",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (isVideo) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = "Gallery",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun RecordingTimerBadge(
    durationSeconds: Int,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "timerDot")
    val dotAlpha = infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .drawBehind {
                        drawCircle(color = Color.Red.copy(alpha = dotAlpha.value))
                    }
            )
            val minutes = durationSeconds / 60
            val seconds = durationSeconds % 60
            Text(
                text = String.format(Locale.US, "%02d:%02d", minutes, seconds),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun LensZoomButton(
    label: String,
    isSelected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (isSelected) Color.White else Color.Black.copy(alpha = if (enabled) 0.45f else 0.2f),
        contentColor = if (isSelected) Color.Black else Color.White.copy(alpha = if (enabled) 1f else 0.4f),
        modifier = modifier.size(if (isSelected) 60.dp else 52.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = if (isSelected) 18.sp else 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun rememberDeviceRotation(): Float {
    val context = LocalContext.current
    var targetAngle by remember { mutableFloatStateOf(0f) }

    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val targetOrientation = when (orientation) {
                    in 45..134 -> 270
                    in 135..224 -> 180
                    in 225..314 -> 90
                    else -> 0
                }
                targetAngle = getTargetRotationAngle(targetAngle, targetOrientation)
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose {
            listener.disable()
        }
    }

    val animatedAngle by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "buttonRotation"
    )

    return animatedAngle
}

private fun isSidewaysRotation(rotationDegrees: Float): Boolean {
    val normalized = ((rotationDegrees % 180f) + 180f) % 180f
    return normalized in 45f..135f
}

private fun getTargetRotationAngle(currentAngle: Float, targetOrientation: Int): Float {
    val target = targetOrientation.toFloat()
    var diff = (target - (currentAngle % 360f)) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return currentAngle + diff
}

private fun applyFlashMode(
    builder: CaptureRequest.Builder,
    flashMode: FlashMode,
    hasFlash: Boolean,
    isStillCapture: Boolean = false,
    autoFlashDark: Boolean = false
) {
    val plan = RearFlashPlanner.plan(
        flashMode = flashMode,
        hasFlash = hasFlash,
        autoFlashDark = autoFlashDark,
        isStillCapture = isStillCapture
    )
    builder.set(
        CaptureRequest.CONTROL_AE_MODE,
        when (plan.aeMode) {
            FlashAeMode.ON -> CaptureRequest.CONTROL_AE_MODE_ON
            FlashAeMode.AUTO_FLASH -> CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
            FlashAeMode.ALWAYS_FLASH -> CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
        }
    )
    builder.set(
        CaptureRequest.FLASH_MODE,
        when (plan.lampMode) {
            FlashLampMode.OFF -> CaptureRequest.FLASH_MODE_OFF
            FlashLampMode.TORCH -> CaptureRequest.FLASH_MODE_TORCH
        }
    )
}

private const val LUMINANCE_SAMPLE_SIZE = 16
private const val LUMINANCE_SAMPLE_INTERVAL_MS = 300L

// OpenCamera uses separate start/done budgets for the AE precapture sequence.
// A single 1.2s budget was too short for many HALs, so the still could fire
// before the flash had been metered (or before the LED was ready). These
// budgets are kept just long enough to cover a slow HAL without letting the
// gap between the preflash and the actual flash grow to multiple seconds.
private const val PRECAPTURE_START_TIMEOUT_MS = 1_000L
private const val PRECAPTURE_DONE_TIMEOUT_MS = 1_500L
// OpenCamera captures as soon as precapture leaves AE_STATE_PRECAPTURE. This
// short guard replaces the old 100ms delay, which added a visible lag before
// every flash photo.
private const val FLASH_SETTLE_DELAY_MS = 25L
private const val FLASH_DECISION_RESUME_DELAY_MS = 500L
private const val AE_STATE_MAX_AGE_MS = 1_500L

private class FocusPointResetKey {
    var initialized = false
    var mode: AutoFocusMode? = null
    var manualFocus = false
}

private class CameraSessionHolder {
    var device: CameraDevice? = null
    var session: CameraCaptureSession? = null
    var previewRequestBuilder: CaptureRequest.Builder? = null
    var hasFlash: Boolean = false
    var flashMode: FlashMode = FlashMode.OFF

    // Optical stabilization is a global preference applied to every request.
    @Volatile var opticalStabilizationEnabled: Boolean = true
    @Volatile var supportsOpticalStabilization: Boolean = false

    // Pro manual exposure / focus state.
    @Volatile var isProMode: Boolean = false
    @Volatile var manualSettings: ManualCameraSettings = ManualCameraSettings()
    @Volatile var manualCapabilities: ManualCapabilities = ManualCapabilities.UNSUPPORTED
    var onManualCapabilitiesChanged: ((ManualCapabilities) -> Unit)? = null
    var onManualValuesChanged: ((Int?, Long?, Float?) -> Unit)? = null
    private var lastManualValuePushMs: Long = 0L
    /** Video mode keeps the original sensor/luma auto-torch detector. */
    @Volatile var isVideoMode: Boolean = false
    @Volatile var isDarkScene: Boolean = false
        private set
    @Volatile private var flashSequenceActive = false
    @Volatile private var latestAeFlashState: AeFlashState = AeFlashState.UNKNOWN
    @Volatile private var latestAeFlashStateTimeMs: Long = 0L
    val autoFlashReason: FlashDecisionReason
        get() = autoFlashDecision.reason
    var onDarkSceneChanged: ((Boolean) -> Unit)? = null
    var isTorchOnDuringRecording: Boolean = false
    private val autoFlashDecision = AutoFlashDecision()
    private var lastLuminanceCheckTime: Long = 0L
    private var luminanceBitmap: Bitmap? = null
    private val luminancePixels = IntArray(LUMINANCE_SAMPLE_SIZE * LUMINANCE_SAMPLE_SIZE)
    var sensorOrientation: Int = 90
    var previewSize: Size? = null
    var previewSurface: Surface? = null
    var surfaceTexture: SurfaceTexture? = null
    var textureView: TextureView? = null
    var viewTransform: Matrix = Matrix()
    var imageReader: ImageReader? = null
    var backgroundThread: HandlerThread? = null
    var backgroundHandler: Handler? = null

    @Volatile var mediaRecorder: MediaRecorder? = null
    @Volatile var currentRecordingPfd: ParcelFileDescriptor? = null
    @Volatile var currentRecordingUri: Uri? = null
    @Volatile var isRecording: Boolean = false
    /** True while the recorder is being prepared, before [isRecording] flips. */
    @Volatile var isStartingRecording: Boolean = false
    var recordingStartTime: Long = 0L
    var videoRequestBuilder: CaptureRequest.Builder? = null

    // Tap-to-focus / tap-to-meter / AutoFocus mode state
    var onFocusStateChanged: ((Boolean) -> Unit)? = null
    var onFocusOverlayChanged: ((FocusOverlayState) -> Unit)? = null
    var onTrackingActiveChanged: ((Boolean) -> Unit)? = null
    @Volatile var autoFocusMode: AutoFocusMode = AutoFocusMode.NORMAL
    var isFrontCamera: Boolean = false
    var supportsAutoFocus: Boolean = false
    var supportsAfRegions: Boolean = false
    var supportsAeRegions: Boolean = false
    var afTriggerSupported: Boolean = false
    var supportedFaceDetectModes: Set<Int> = emptySet()
    var tapAfMode: Int = CaptureRequest.CONTROL_AF_MODE_AUTO
    var continuousAfMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
    var videoAfMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
    var previewAfMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
    var maxAfRegions: Int = 1
    var maxAeRegions: Int = 1
    @Volatile var afRects: List<MeteringRectangle> = emptyList()
    @Volatile var aeRects: List<MeteringRectangle> = emptyList()
    @Volatile var isAfLocked: Boolean = false
    @Volatile var isTapFocusActive: Boolean = false
    @Volatile private var afToken: Int = 0
    @Volatile private var tapTriggerFrameNumber: Long = -1L
    @Volatile private var awaitingTapAfStart: Boolean = false
    private var noHardwareEyesFrameCount: Int = 0
    @Volatile private var hardwareEyesUnavailable: Boolean = false
    private var lastDynamicAfUpdateMs: Long = 0L
    private var lastSentAfNorm: NormalizedRectF? = null

    // Shared face selection/identity policy. Hardware faces and ML Kit fallback
    // observations both feed this tracker, so selection survives detector changes.
    private val faceTracker = FaceSelectionTracker()
    private val faceStateLock = Any()
    private var lastFaceObservations: List<FaceObservation> = emptyList()
    private var lastFaceSource: String = "hw"
    private var lastFaceUpdateMs: Long = 0L
    private var lastFaceClearRequestMs: Long = 0L
    private val lastFaceOverlayFaces = mutableListOf<DetectedFaceOverlay>()

    // Focus hold while a selected target is temporarily absent. When the lens
    // supports manual focus distance, the last focused distance is frozen with
    // AF_MODE_OFF. Otherwise the last AF region is left untouched and target-driven
    // region updates stop, which is the strongest generic Camera2 fallback.
    private val focusHoldLock = Any()
    @Volatile private var trackingFocusHold: Boolean = false
    private var heldFocusDistance: Float? = null
    @Volatile private var lastFocusedDistance: Float? = null

    val analyzer: AutoFocusAnalyzer = AutoFocusAnalyzer { update ->
        handleVisionUpdate(update)
    }

    var context: Context? = null
    var cameraId: String = ""
    var characteristics: CameraCharacteristics? = null

    @Volatile var isClosed: Boolean = false
    @Volatile var isOpening: Boolean = false

    var supportsRaw: Boolean = false
    var rawCaptureEnabled: Boolean = false
    var rawInSession: Boolean = false
    var rawImageReader: ImageReader? = null
    var onRawUnavailable: (() -> Unit)? = null

    private val pendingPhotoLock = Any()
    private var pendingPhoto: PendingPhotoCapture? = null
    private var rawReconfigurePending: Boolean = false

    private class PendingPhotoCapture(
        val wantsRaw: Boolean,
        val mirrored: Boolean,
        val jpegOrientation: Int,
        val onFinished: (Uri?, Uri?) -> Unit
    ) {
        var jpegDone: Boolean = false
        var jpegUri: Uri? = null
        var rawDone: Boolean = !wantsRaw
        var rawUri: Uri? = null
        var rawResult: TotalCaptureResult? = null
        var rawImage: MediaImage? = null
        var timeoutToken: Any? = null
    }

    fun onPreviewStarted(nowMs: Long = SystemClock.elapsedRealtime()) {
        autoFlashDecision.onPreviewStarted(nowMs)
        flashSequenceActive = false
        latestAeFlashState = AeFlashState.UNKNOWN
        latestAeFlashStateTimeMs = 0L
        isDarkScene = false
    }

    /**
     * Freezes the dark-scene detector while the precapture/flash sequence is
     * running: the preflash and the LED make the preview look much brighter
     * than the scene, which would otherwise flip the verdict mid-capture.
     */
    fun beginFlashSequence() {
        flashSequenceActive = true
    }

    fun endFlashSequence() {
        if (!flashSequenceActive) return
        val handler = backgroundHandler
        if (handler != null) {
            handler.postDelayed(
                { flashSequenceActive = false },
                FLASH_DECISION_RESUME_DELAY_MS
            )
        } else {
            flashSequenceActive = false
        }
    }

    /**
     * Shutter-time check. The detector already folds in the HAL veto/confirm,
     * but a fresh CONVERGED result can still override a latched dark verdict
     * (unless the sensor says the scene is very dark).
     */
    fun shouldFireAutoFlash(): Boolean {
        if (flashMode != FlashMode.AUTO) return false
        if (!isDarkScene) return false
        val latest = freshAeFlashState(SystemClock.elapsedRealtime())
        if (latest == AeFlashState.CONVERGED &&
            autoFlashDecision.reason != FlashDecisionReason.VERY_DARK
        ) {
            Log.d(
                "CameraFlash",
                "AUTO shutter vetoed: HAL converged, reason=${autoFlashDecision.reason}"
            )
            return false
        }
        return true
    }

    private fun freshAeFlashState(now: Long): AeFlashState =
        if (now - latestAeFlashStateTimeMs <= AE_STATE_MAX_AGE_MS) {
            latestAeFlashState
        } else {
            AeFlashState.UNKNOWN
        }

    private fun checkFrameLuminance(now: Long) {
        if (now - lastLuminanceCheckTime < LUMINANCE_SAMPLE_INTERVAL_MS) return
        lastLuminanceCheckTime = now
        val view = textureView ?: return
        try {
            val bitmap = luminanceBitmap ?: Bitmap.createBitmap(
                LUMINANCE_SAMPLE_SIZE,
                LUMINANCE_SAMPLE_SIZE,
                Bitmap.Config.ARGB_8888
            ).also { luminanceBitmap = it }
            view.getBitmap(bitmap)
            bitmap.getPixels(
                luminancePixels,
                0,
                LUMINANCE_SAMPLE_SIZE,
                0,
                0,
                LUMINANCE_SAMPLE_SIZE,
                LUMINANCE_SAMPLE_SIZE
            )
            var totalLuminance = 0.0
            for (p in luminancePixels) {
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                totalLuminance += (0.299 * r + 0.587 * g + 0.114 * b)
            }
            autoFlashDecision.onPreviewLuma(
                now,
                (totalLuminance / luminancePixels.size).toFloat()
            )
        } catch (_: Exception) {}
    }

    fun updateAEState(result: TotalCaptureResult) {
        val now = SystemClock.elapsedRealtime()
        val aeState = result.get(CaptureResult.CONTROL_AE_STATE)
        val flashState = when (aeState) {
            CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED -> AeFlashState.REQUIRED
            CaptureResult.CONTROL_AE_STATE_CONVERGED -> AeFlashState.CONVERGED
            else -> AeFlashState.UNKNOWN
        }
        latestAeFlashState = flashState
        latestAeFlashStateTimeMs = now

        if (isProMode) publishManualValues(result, now)

        if (flashSequenceActive) return

        // With AE off the ISO/exposure in the result are the values we set, so
        // they say nothing about scene brightness and must not drive flash logic.
        if (isManualExposureActive()) {
            updateDarkScene(false)
            return
        }

        checkFrameLuminance(now)

        val newDarkScene = autoFlashDecision.update(
            nowMs = now,
            iso = result.get(CaptureResult.SENSOR_SENSITIVITY),
            exposureTimeNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
            aeFlashState = flashState,
            hasHardwareFlash = hasFlash,
            // Video's plain-AE CONVERGED state must not suppress the auto-torch.
            useHalVeto = !isVideoMode && !isRecording
        )
        updateDarkScene(newDarkScene, flashState)
    }

    private fun updateDarkScene(dark: Boolean, flashState: AeFlashState? = null) {
        if (dark == isDarkScene) return
        isDarkScene = dark
        if (flashState != null) {
            Log.d(
                "CameraFlash",
                "dark=$dark reason=${autoFlashDecision.reason} ae=$flashState"
            )
        }
        val ctx = context
        if (ctx != null) {
            ContextCompat.getMainExecutor(ctx).execute {
                onDarkSceneChanged?.invoke(dark)
            }
        } else {
            onDarkSceneChanged?.invoke(dark)
        }
    }

    /**
     * Streams the metered ISO/shutter/focus to the Pro dock. Throttled so a
     * fast preview cannot flood the Compose UI with result callbacks.
     */
    private fun publishManualValues(result: TotalCaptureResult, now: Long) {
        if (now - lastManualValuePushMs < 120L) return
        val callback = onManualValuesChanged ?: return
        lastManualValuePushMs = now

        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)
        val shutterNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
        val focusDioptres = result.get(CaptureResult.LENS_FOCUS_DISTANCE)

        val ctx = context
        if (ctx != null) {
            ContextCompat.getMainExecutor(ctx).execute {
                callback(iso, shutterNs, focusDioptres)
            }
        } else {
            callback(iso, shutterNs, focusDioptres)
        }
    }

    fun isManualExposureActive(): Boolean =
        isProMode &&
            manualSettings.manualExposure &&
            manualCapabilities.supportsManualSensor &&
            manualSettings.iso != null &&
            manualSettings.shutterNs != null

    fun isManualFocusActive(): Boolean =
        isProMode &&
            manualSettings.manualFocus &&
            manualCapabilities.supportsManualFocus &&
            manualSettings.focusDioptres != null

    /**
     * Single place that decides AE, flash and AF for a request. Used by the
     * preview, the still capture, session restarts and flash updates so manual
     * settings can never be lost on one code path.
     */
    fun applyRequestSettings(
        builder: CaptureRequest.Builder,
        isStillCapture: Boolean = false,
        autoFlashDark: Boolean = false
    ) {
        if (isManualExposureActive()) {
            val iso = manualCapabilities.isoRange?.let {
                (manualSettings.iso ?: 100).coerceIn(it)
            } ?: (manualSettings.iso ?: 100)
            val requestedExposure = manualSettings.shutterNs ?: 33_333_333L
            val exposureNs = manualCapabilities.exposureRangeNs?.let {
                requestedExposure.coerceIn(it)
            } ?: requestedExposure
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureNs)
            // Keep the frame duration at least as long as the exposure so long
            // exposures are not truncated by the preview frame rate.
            builder.set(CaptureRequest.SENSOR_FRAME_DURATION, maxOf(exposureNs, 33_333_333L))
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (flashMode == FlashMode.TORCH) {
                    CaptureRequest.FLASH_MODE_TORCH
                } else {
                    CaptureRequest.FLASH_MODE_OFF
                }
            )
        } else {
            applyFlashMode(builder, flashMode, hasFlash, isStillCapture, autoFlashDark)
        }

        if (isManualFocusActive()) {
            val maxFocus = manualCapabilities.minimumFocusDistance ?: 0f
            val focus = (manualSettings.focusDioptres ?: 0f).coerceIn(0f, maxFocus)
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, focus)
            if (supportsAeRegions) {
                builder.set(
                    CaptureRequest.CONTROL_AE_REGIONS,
                    aeRects.takeIf { it.isNotEmpty() }?.toTypedArray()
                        ?: CameraCoordinateMapper.ZERO_METERING_REGION
                )
            }
        } else {
            applyFocusMetering(builder)
        }

        applyOpticalStabilization(builder)
    }

    /**
     * Applies the OIS preference. Lenses that do not advertise optical
     * stabilization ignore the setting instead of receiving an unsupported key.
     * Android requires video (electronic) stabilization to be off while OIS is
     * on, so enabling OIS explicitly turns EIS off.
     */
    private fun applyOpticalStabilization(builder: CaptureRequest.Builder) {
        if (!supportsOpticalStabilization) return
        if (opticalStabilizationEnabled) {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
            )
            builder.set(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        } else {
            builder.set(
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF
            )
        }
    }

    /**
     * Pushes the OIS preference into the live session without restarting the
     * camera. Called from the view's update block and safe to call repeatedly.
     */
    fun updateOpticalStabilization(enabled: Boolean) {
        if (opticalStabilizationEnabled == enabled) return
        opticalStabilizationEnabled = enabled
        if (isClosed || !supportsOpticalStabilization) return

        val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder) ?: return
        val sess = session ?: return

        try {
            applyOpticalStabilization(builder)
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = isRecording),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Error updating optical stabilization", e)
        }
    }

    /**
     * Pushes Pro settings into a live preview. Called from the view's update
     * block; early-returns unless something actually changed so ordinary
     * recompositions do not re-send the repeating request.
     */
    fun updateManualMode(proModeActive: Boolean, settings: ManualCameraSettings) {
        if (isProMode == proModeActive && manualSettings == settings) return
        isProMode = proModeActive
        manualSettings = settings
        if (isManualFocusActive()) {
            // Manual focus always wins over a tracking hold.
            setTrackingFocusHold(false)
        }

        if (isClosed || isRecording) return
        val builder = previewRequestBuilder ?: return
        val sess = session ?: return
        try {
            applyRequestSettings(builder, isStillCapture = false)
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = false),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Error applying manual camera settings", e)
        }
    }

    fun configureFocusCapabilities(chars: CameraCharacteristics) {
        val modes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toSet() ?: emptySet()
        isFrontCamera = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT

        supportsAutoFocus = modes.any {
            it == CaptureRequest.CONTROL_AF_MODE_AUTO ||
                it == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE ||
                it == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
        }
        afTriggerSupported = supportsAutoFocus

        tapAfMode = when {
            CaptureRequest.CONTROL_AF_MODE_AUTO in modes -> CaptureRequest.CONTROL_AF_MODE_AUTO
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE in modes -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO in modes -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            else -> CaptureRequest.CONTROL_AF_MODE_OFF
        }
        continuousAfMode = when {
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE in modes -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO in modes -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            CaptureRequest.CONTROL_AF_MODE_AUTO in modes -> CaptureRequest.CONTROL_AF_MODE_AUTO
            else -> CaptureRequest.CONTROL_AF_MODE_OFF
        }
        videoAfMode = when {
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO in modes -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            else -> continuousAfMode
        }

        maxAfRegions = (chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0).coerceAtLeast(0)
        maxAeRegions = (chars.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0).coerceAtLeast(0)
        supportsAfRegions = supportsAutoFocus && maxAfRegions > 0
        supportsAeRegions = maxAeRegions > 0

        supportedFaceDetectModes = chars
            .get(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
            ?.toSet()
            ?: emptySet()
        noHardwareEyesFrameCount = 0
        hardwareEyesUnavailable = false
        syncAnalyzerHardwareCapabilities()

        previewAfMode = continuousAfMode
    }

    private fun syncAnalyzerHardwareCapabilities() {
        val hasHardwareFaces =
            CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL in supportedFaceDetectModes ||
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE in supportedFaceDetectModes
        val hasHardwareEyes =
            !hardwareEyesUnavailable &&
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL in supportedFaceDetectModes
        analyzer.setHardwareCapabilities(
            providesFaces = hasHardwareFaces,
            providesEyes = hasHardwareEyes
        )
    }

    private fun desiredFaceDetectMode(): Int {
        if (isManualFocusActive()) return CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF
        if (autoFocusMode != AutoFocusMode.FACE_DETECTION &&
            autoFocusMode != AutoFocusMode.EYE_TRACKING
        ) {
            return CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF
        }
        return when {
            CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL in supportedFaceDetectModes ->
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL
            CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE in supportedFaceDetectModes ->
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
            else -> CaptureRequest.STATISTICS_FACE_DETECT_MODE_OFF
        }
    }

    fun updateAutoFocusMode(mode: AutoFocusMode) {
        if (autoFocusMode == mode) return
        autoFocusMode = mode
        analyzer.setMode(mode)
        lastSentAfNorm = null
        noHardwareEyesFrameCount = 0
        hardwareEyesUnavailable = false
        syncAnalyzerHardwareCapabilities()

        afToken++
        val wasTapActive = isTapFocusActive
        isTapFocusActive = false
        isAfLocked = false
        awaitingTapAfStart = false
        tapTriggerFrameNumber = -1L
        setTrackingFocusHold(false)
        synchronized(faceStateLock) {
            faceTracker.reset()
            lastFaceObservations = emptyList()
            lastFaceUpdateMs = 0L
            lastFaceOverlayFaces.clear()
        }
        afRects = emptyList()
        aeRects = emptyList()

        notifyFocusState(false)
        publishFocusOverlay(FocusOverlayState.EMPTY)
        notifyTrackingActive(false)

        if (isClosed || isManualFocusActive()) return
        val sess = session ?: return
        val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder) ?: return
        try {
            if (supportsAutoFocus) {
                previewAfMode = if (isRecording) videoAfMode else continuousAfMode
                applyFocusMetering(builder)
                if (wasTapActive && afTriggerSupported) {
                    builder.set(
                        CaptureRequest.CONTROL_AF_TRIGGER,
                        CaptureRequest.CONTROL_AF_TRIGGER_CANCEL
                    )
                    sess.capture(builder.build(), null, backgroundHandler)
                    builder.set(
                        CaptureRequest.CONTROL_AF_TRIGGER,
                        CaptureRequest.CONTROL_AF_TRIGGER_IDLE
                    )
                }
            } else {
                applyFocusMetering(builder)
            }
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = isRecording),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Failed to update autofocus mode", e)
        }
    }

    fun clearObjectTracking() {
        analyzer.clearObjectTracking()
        setTrackingFocusHold(false)
        lastSentAfNorm = null
        notifyTrackingActive(false)
        publishFocusOverlay(FocusOverlayState.EMPTY)
        val handler = backgroundHandler
        if (handler != null) {
            handler.post {
                if (!isClosed) clearDynamicFocusRegions()
            }
        } else {
            clearDynamicFocusRegions()
        }
    }

    fun clearFaceSelection() {
        val now = SystemClock.elapsedRealtime()
        val snapshot = synchronized(faceStateLock) {
            faceTracker.clearSelection()
            faceTracker.snapshot(now)
        }
        applyFaceSnapshot(snapshot, now, forceRegionUpdate = true)
    }

    fun applyFocusMetering(builder: CaptureRequest.Builder) {
        val hold = trackingFocusHold
        val heldDistance = synchronized(focusHoldLock) {
            if (hold) heldFocusDistance else null
        }
        if (supportsAutoFocus) {
            if (hold && heldDistance != null) {
                // Freeze the lens at the last well-focused distance. This is an
                // internal hold only; the user's manual-focus setting is unchanged.
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, heldDistance)
            } else {
                builder.set(CaptureRequest.CONTROL_AF_MODE, previewAfMode)
            }
        }
        // Keep the last target regions during a hold. When the lens cannot freeze a
        // focus distance, target-region updates stop and leaving the last AF request
        // untouched is the closest generic approximation of holding focus. Clearing
        // regions here would let continuous AF fall back to the whole frame.
        if (supportsAfRegions) {
            val regions = afRects.takeIf { it.isNotEmpty() }?.toTypedArray()
                ?: CameraCoordinateMapper.ZERO_METERING_REGION
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, regions)
        }
        if (supportsAeRegions) {
            val regions = aeRects.takeIf { it.isNotEmpty() }?.toTypedArray()
                ?: CameraCoordinateMapper.ZERO_METERING_REGION
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, regions)
        }
        val fdMode = desiredFaceDetectMode()
        if (fdMode in supportedFaceDetectModes) {
            builder.set(CaptureRequest.STATISTICS_FACE_DETECT_MODE, fdMode)
        }
    }

    fun createRepeatingCallback(forRecording: Boolean): CameraCaptureSession.CaptureCallback =
        object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult
            ) {
                super.onCaptureCompleted(session, request, result)
                updateAEState(result)
                updateAFState(result)
                if (forRecording && isRecording && hasFlash && flashMode == FlashMode.AUTO) {
                    videoRequestBuilder?.let { enableRecordingTorchIfDark(session, it) }
                }
            }
        }

    fun updateAFState(result: TotalCaptureResult) {
        if (!supportsAutoFocus) return
        if (isManualFocusActive()) return

        val afState = result.get(CaptureResult.CONTROL_AF_STATE)
        val afMode = result.get(CaptureResult.CONTROL_AF_MODE)

        if (afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
            afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED
        ) {
            val distance = result.get(CaptureResult.LENS_FOCUS_DISTANCE)
            if (distance != null && distance.isFinite() && distance >= 0f) {
                lastFocusedDistance = distance
            }
        }

        if (isTapFocusActive) {
            if (awaitingTapAfStart) return
            if (tapTriggerFrameNumber > 0L && result.frameNumber < tapTriggerFrameNumber) return

            val locked = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                (afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED &&
                    afMode != CaptureRequest.CONTROL_AF_MODE_AUTO)

            if (locked) {
                if (!isAfLocked) {
                    isAfLocked = true
                    notifyFocusState(true)
                    val token = afToken
                    backgroundHandler?.postDelayed({
                        if (token == afToken && isTapFocusActive) {
                            resetToContinuousFocus()
                        }
                    }, 3000)
                }
            } else if (afState == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED) {
                isAfLocked = false
                notifyFocusState(false)
                val token = afToken
                backgroundHandler?.postDelayed({
                    if (token == afToken && isTapFocusActive) {
                        resetToContinuousFocus()
                    }
                }, 800)
            }
            return
        }

        val passiveLocked = afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED ||
            afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED
        isAfLocked = passiveLocked

        if (autoFocusMode == AutoFocusMode.FACE_DETECTION ||
            autoFocusMode == AutoFocusMode.EYE_TRACKING
        ) {
            handleHardwareFaces(result)
        }
    }

    private fun handleHardwareFaces(result: TotalCaptureResult) {
        val hasHardwareFaces =
            CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL in supportedFaceDetectModes ||
                CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE in supportedFaceDetectModes
        if (!hasHardwareFaces) return

        val faces = result.get(CaptureResult.STATISTICS_FACES)
            ?.filter { it.bounds.width() > 0 && it.bounds.height() > 0 }
            ?: emptyList()
        val now = SystemClock.elapsedRealtime()

        if (autoFocusMode == AutoFocusMode.EYE_TRACKING && faces.isNotEmpty()) {
            val anyValidEye = faces.any { face ->
                isEyePointInsideBounds(face.leftEyePosition, face.bounds) ||
                    isEyePointInsideBounds(face.rightEyePosition, face.bounds)
            }
            if (!anyValidEye) {
                noHardwareEyesFrameCount++
                if (noHardwareEyesFrameCount >= 4 && !hardwareEyesUnavailable) {
                    hardwareEyesUnavailable = true
                    syncAnalyzerHardwareCapabilities()
                }
                if (hardwareEyesUnavailable) {
                    // ML Kit fallback drives the overlay and eye AF regions.
                    return
                }
            } else {
                noHardwareEyesFrameCount = 0
                if (hardwareEyesUnavailable) {
                    hardwareEyesUnavailable = false
                    syncAnalyzerHardwareCapabilities()
                }
            }
        }

        val mapper = buildCoordinateMapper()
        val observations = if (mapper == null) {
            emptyList()
        } else {
            faces.mapNotNull { face ->
                val b = face.bounds
                val normBounds = mapper.sensorBoundsToViewNormRect(b.left, b.top, b.right, b.bottom)
                    ?: return@mapNotNull null
                val leftEye = if (isEyePointInsideBounds(face.leftEyePosition, b)) {
                    face.leftEyePosition?.let { mapper.sensorPointToViewNorm(it.x.toFloat(), it.y.toFloat()) }
                } else null
                val rightEye = if (isEyePointInsideBounds(face.rightEyePosition, b)) {
                    face.rightEyePosition?.let { mapper.sensorPointToViewNorm(it.x.toFloat(), it.y.toFloat()) }
                } else null
                FaceObservation(
                    detectorId = face.id,
                    bounds = normBounds,
                    leftEye = leftEye,
                    rightEye = rightEye
                )
            }
        }
        applyFaceObservations(observations, "hw", now)
    }

    private fun isEyePointInsideBounds(point: android.graphics.Point?, bounds: android.graphics.Rect): Boolean {
        if (point == null) return false
        if (point.x == -1000 && point.y == -1000) return false
        val padX = (bounds.width() * 0.12f).toInt()
        val padY = (bounds.height() * 0.12f).toInt()
        return point.x >= bounds.left - padX &&
            point.x <= bounds.right + padX &&
            point.y >= bounds.top - padY &&
            point.y <= bounds.bottom + padY
    }

    private fun applyFaceObservations(
        observations: List<FaceObservation>,
        source: String,
        nowMs: Long
    ) {
        val snapshot = synchronized(faceStateLock) {
            lastFaceObservations = observations
            lastFaceSource = source
            lastFaceUpdateMs = nowMs
            faceTracker.update(observations, nowMs, source)
        }
        applyFaceSnapshot(snapshot, nowMs, forceRegionUpdate = false)
    }

    private fun applyFaceSnapshot(
        snapshot: FaceTrackingSnapshot,
        nowMs: Long,
        forceRegionUpdate: Boolean
    ) {
        if (isClosed || isManualFocusActive()) return
        val mode = autoFocusMode
        if (mode != AutoFocusMode.FACE_DETECTION && mode != AutoFocusMode.EYE_TRACKING) return

        val overlays = snapshot.faces.map { face ->
            DetectedFaceOverlay(
                id = face.id,
                bounds = face.bounds,
                leftEye = face.leftEye,
                rightEye = face.rightEye,
                isPrimary = face.isPrimary,
                isSelected = face.isSelected
            )
        }
        synchronized(faceStateLock) {
            lastFaceOverlayFaces.clear()
            lastFaceOverlayFaces.addAll(overlays)
        }

        val visibleSelected = snapshot.faces.filter { it.isSelected }
        val anySelection = snapshot.selectedCount > 0
        val activeFaces = when {
            anySelection -> visibleSelected
            snapshot.faces.isNotEmpty() -> snapshot.faces.filter { it.isPrimary }
            else -> emptyList()
        }
        val holdFocus = anySelection && visibleSelected.isEmpty() && snapshot.missingSelectedCount > 0

        var activeEye: NormalizedPointF? = null
        var secondaryEye: NormalizedPointF? = null
        if (mode == AutoFocusMode.EYE_TRACKING && activeFaces.isNotEmpty()) {
            val primaryFace = activeFaces.firstOrNull { it.isPrimary } ?: activeFaces.first()
            val chosen = chooseFaceEye(primaryFace)
            activeEye = chosen
            secondaryEye = when {
                chosen == null || chosen === primaryFace.leftEye -> primaryFace.rightEye
                else -> primaryFace.leftEye
            }
        }

        val overlay = FocusOverlayState(
            faces = overlays,
            activeEye = activeEye,
            secondaryEye = secondaryEye,
            isAfLocked = isAfLocked,
            selectedFaceCount = snapshot.selectedCount,
            missingSelectedFaceCount = snapshot.missingSelectedCount,
            isHoldingFocus = holdFocus
        )
        publishFocusOverlay(overlay)

        if (holdFocus) {
            // A selected face is temporarily undetected. Do not hand focus to an
            // unselected face; retain the last focus distance until it returns.
            setTrackingFocusHold(true)
            return
        }

        val wasHoldingFocus = trackingFocusHold
        setTrackingFocusHold(false)
        if (activeFaces.isEmpty()) {
            // Either there are no faces, or every selected face has exceeded the
            // retention window. In both cases unselected faces must not steal focus.
            if ((wasHoldingFocus || nowMs - lastFaceClearRequestMs >= 250L) &&
                (lastSentAfNorm != null || afRects.isNotEmpty() || aeRects.isNotEmpty() ||
                    wasHoldingFocus)
            ) {
                lastFaceClearRequestMs = nowMs
                runOnCameraThread {
                    if (!isClosed && autoFocusMode == mode && !isManualFocusActive() && !isTapFocusActive) {
                        clearDynamicFocusRegions()
                    }
                }
            }
            return
        }

        val afTargets = mutableListOf<NormalizedRectF>()
        val aeTargets = mutableListOf<NormalizedRectF>()
        for (face in activeFaces) {
            aeTargets += face.bounds
            if (mode == AutoFocusMode.EYE_TRACKING) {
                val eye = chooseFaceEye(face)
                if (eye != null) {
                    afTargets += eyeFocusRect(face, eye)
                } else {
                    afTargets += face.bounds
                }
            } else {
                afTargets += face.bounds
            }
        }
        // Releasing a hold that used AF_MODE_OFF must always push a fresh request,
        // even when the returning face produced the same meter rectangles as before.
        updateMultiZoneFocusRegions(
            afTargets,
            aeTargets,
            mode,
            nowMs,
            forceRegionUpdate || wasHoldingFocus
        )
    }

    private fun chooseFaceEye(face: com.example.cameraselect.capture.TrackedFace): NormalizedPointF? {
        val left = face.leftEye
        val right = face.rightEye
        if (left == null) return right
        if (right == null) return left
        val dLeft = kotlin.math.hypot(left.x - 0.5f, left.y - 0.5f)
        val dRight = kotlin.math.hypot(right.x - 0.5f, right.y - 0.5f)
        return if (dLeft <= dRight) left else right
    }

    private fun eyeFocusRect(
        face: com.example.cameraselect.capture.TrackedFace,
        eye: NormalizedPointF
    ): NormalizedRectF {
        val halfW = maxOf(face.bounds.width * 0.16f, 0.045f)
        val halfH = maxOf(face.bounds.height * 0.13f, 0.045f)
        return NormalizedRectF(
            left = (eye.x - halfW).coerceIn(0f, 1f),
            top = (eye.y - halfH).coerceIn(0f, 1f),
            right = (eye.x + halfW).coerceIn(0f, 1f),
            bottom = (eye.y + halfH).coerceIn(0f, 1f)
        )
    }

    private fun updateMultiZoneFocusRegions(
        afTargetsNorm: List<NormalizedRectF>,
        aeTargetsNorm: List<NormalizedRectF>,
        expectedMode: AutoFocusMode,
        nowMs: Long,
        force: Boolean
    ) {
        val mapper = buildCoordinateMapper() ?: return
        val active = characteristics?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val afPlan = if (supportsAfRegions) {
            MeteringRegionPlanner.plan(afTargetsNorm, maxAfRegions)
        } else emptyList()
        val aePlan = if (supportsAeRegions) {
            MeteringRegionPlanner.plan(aeTargetsNorm, maxAeRegions)
        } else emptyList()

        val newAf = afPlan.mapNotNull { norm ->
            mapper.viewNormRectToSensorBounds(norm)?.let { sensor ->
                CameraCoordinateMapper.createMeteringRectangle(active, sensor)
            }
        }
        val newAe = aePlan.mapNotNull { norm ->
            mapper.viewNormRectToSensorBounds(norm)?.let { sensor ->
                CameraCoordinateMapper.createMeteringRectangle(active, sensor)
            }
        }

        val changed = !meteringListsEquivalent(afRects, newAf) ||
            !meteringListsEquivalent(aeRects, newAe)
        if (!changed && !force) return
        if (!force && nowMs - lastDynamicAfUpdateMs < 70L) return

        lastDynamicAfUpdateMs = nowMs
        lastSentAfNorm = afTargetsNorm.firstOrNull() ?: aeTargetsNorm.firstOrNull()
        afRects = newAf
        aeRects = newAe

        runOnCameraThread {
            if (isClosed || autoFocusMode != expectedMode || isManualFocusActive() ||
                isTapFocusActive || trackingFocusHold
            ) {
                return@runOnCameraThread
            }
            val sess = session ?: return@runOnCameraThread
            val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder)
                ?: return@runOnCameraThread
            try {
                if (supportsAutoFocus) {
                    previewAfMode = if (isRecording) videoAfMode else continuousAfMode
                }
                applyFocusMetering(builder)
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
                sess.setRepeatingRequest(
                    builder.build(),
                    createRepeatingCallback(forRecording = isRecording),
                    backgroundHandler
                )
            } catch (e: Exception) {
                Log.e("Camera2Preview", "Failed to update face focus regions", e)
            }
        }
    }

    private fun meteringListsEquivalent(
        a: List<MeteringRectangle>,
        b: List<MeteringRectangle>
    ): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (a[i].rect != b[i].rect || a[i].meteringWeight != b[i].meteringWeight) return false
        }
        return true
    }

    private fun runOnCameraThread(block: () -> Unit) {
        val handler = backgroundHandler
        if (handler != null) handler.post(block) else block()
    }

    /**
     * Enables or disables the internal focus hold. Enabling freezes the last focused
     * lens distance when the lens supports manual focus; otherwise target-driven
     * region updates simply stop and the last AF region is left intact.
     */
    private fun setTrackingFocusHold(enabled: Boolean) {
        var frozeDistance = false
        synchronized(focusHoldLock) {
            if (enabled == trackingFocusHold) return
            if (enabled) {
                val distance = lastFocusedDistance?.takeIf {
                    manualCapabilities.supportsManualFocus && it.isFinite() && it >= 0f
                }
                heldFocusDistance = distance
                trackingFocusHold = true
                frozeDistance = distance != null
            } else {
                val wasFrozen = heldFocusDistance != null
                trackingFocusHold = false
                heldFocusDistance = null
                lastSentAfNorm = null
                frozeDistance = wasFrozen
            }
        }
        // Without a freezable lens distance the hold deliberately leaves the last
        // repeating request (and therefore the last target AF state) untouched.
        if (enabled && frozeDistance) {
            runOnCameraThread {
                if (isClosed || isManualFocusActive() || isTapFocusActive || !trackingFocusHold) {
                    return@runOnCameraThread
                }
                val sess = session ?: return@runOnCameraThread
                val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder)
                    ?: return@runOnCameraThread
                try {
                    if (supportsAutoFocus) {
                        previewAfMode = if (isRecording) videoAfMode else continuousAfMode
                    }
                    applyFocusMetering(builder)
                    builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
                    sess.setRepeatingRequest(
                        builder.build(),
                        createRepeatingCallback(forRecording = isRecording),
                        backgroundHandler
                    )
                } catch (e: Exception) {
                    Log.e("Camera2Preview", "Failed to hold tracked focus", e)
                }
            }
        }
    }

    private fun handleVisionUpdate(update: AutoFocusAnalyzer.FocusVisionUpdate) {
        if (isClosed || update.mode != autoFocusMode || isManualFocusActive()) return

        // Face modes share one selection and multi-zone metering pipeline for both
        // hardware detection and the ML Kit fallback.
        if (update.mode == AutoFocusMode.FACE_DETECTION || update.mode == AutoFocusMode.EYE_TRACKING) {
            val now = SystemClock.elapsedRealtime()
            val observations = update.faces.map { face ->
                FaceObservation(face.id, face.bounds, face.leftEye, face.rightEye)
            }
            applyFaceObservations(observations, "ml", now)
            return
        }

        if (update.targetLost) {
            setTrackingFocusHold(false)
            notifyTrackingActive(false)
            publishFocusOverlay(FocusOverlayState.EMPTY)
            runOnCameraThread {
                if (!isClosed && autoFocusMode == update.mode) clearDynamicFocusRegions()
            }
            return
        }

        val tracked = update.trackedObject
        val searching = tracked?.isSearching == true
        if (searching) {
            setTrackingFocusHold(true)
        } else if (update.targetAfRect != null) {
            setTrackingFocusHold(false)
        }
        val overlay = FocusOverlayState(
            faces = update.faces,
            activeEye = update.activeEye,
            secondaryEye = update.secondaryEye,
            candidateObjects = update.candidateObjects,
            trackedObject = tracked,
            isAfLocked = isAfLocked,
            isHoldingFocus = searching
        )
        notifyTrackingActive(tracked != null)
        publishFocusOverlay(overlay)

        if (searching) {
            // Keep the target identity and focus hold, but stop target-region updates
            // until the tracker reports a confirmed visible match again.
            return
        }

        val targetNorm = update.targetAfRect
        if (targetNorm != null) {
            val mapper = buildCoordinateMapper() ?: return
            val afBounds = mapper.viewNormRectToSensorBounds(targetNorm) ?: return
            val aeBounds = (update.targetAeRect ?: targetNorm)
                .let { mapper.viewNormRectToSensorBounds(it) }
                ?: afBounds
            runOnCameraThread {
                if (!isClosed && update.mode == autoFocusMode && !isManualFocusActive() &&
                    !isTapFocusActive && !trackingFocusHold
                ) {
                    maybeUpdateDynamicFocusRegions(afBounds, aeBounds, targetNorm)
                }
            }
        } else if (lastSentAfNorm != null) {
            runOnCameraThread {
                if (!isClosed && update.mode == autoFocusMode && !isTapFocusActive) {
                    clearDynamicFocusRegions()
                }
            }
        }
    }

    private fun maybeUpdateDynamicFocusRegions(
        afSensor: SensorBounds,
        aeSensor: SensorBounds,
        normRect: NormalizedRectF
    ) {
        if (trackingFocusHold) return
        val active = characteristics?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val sess = session ?: return
        val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder) ?: return

        val now = SystemClock.elapsedRealtime()
        val prev = lastSentAfNorm
        val movedEnough = prev == null ||
            kotlin.math.abs(normRect.centerX - prev.centerX) >= 0.012f ||
            kotlin.math.abs(normRect.centerY - prev.centerY) >= 0.012f ||
            kotlin.math.abs(normRect.width - prev.width) >= 0.04f
        val timeOk = (now - lastDynamicAfUpdateMs) >= 70L
        if (prev != null && (!movedEnough || !timeOk)) return

        lastDynamicAfUpdateMs = now
        lastSentAfNorm = normRect
        afRects = listOf(CameraCoordinateMapper.createMeteringRectangle(active, afSensor))
        aeRects = listOf(CameraCoordinateMapper.createMeteringRectangle(active, aeSensor))

        try {
            if (supportsAutoFocus) {
                previewAfMode = if (isRecording) videoAfMode else continuousAfMode
            }
            applyFocusMetering(builder)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = isRecording),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Failed to update dynamic focus regions", e)
        }
    }

    private fun clearDynamicFocusRegions() {
        lastSentAfNorm = null
        afRects = emptyList()
        aeRects = emptyList()
        val sess = session ?: return
        val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder) ?: return
        try {
            if (supportsAutoFocus) {
                previewAfMode = if (isRecording) videoAfMode else continuousAfMode
            }
            applyFocusMetering(builder)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = isRecording),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Failed to clear dynamic focus regions", e)
        }
    }

    private fun notifyFocusState(locked: Boolean) {
        val ctx = context
        if (ctx != null) {
            ContextCompat.getMainExecutor(ctx).execute { onFocusStateChanged?.invoke(locked) }
        } else {
            onFocusStateChanged?.invoke(locked)
        }
    }

    private fun publishFocusOverlay(state: FocusOverlayState) {
        val ctx = context
        if (ctx != null) {
            ContextCompat.getMainExecutor(ctx).execute { onFocusOverlayChanged?.invoke(state) }
        } else {
            onFocusOverlayChanged?.invoke(state)
        }
    }

    private fun notifyTrackingActive(active: Boolean) {
        val ctx = context
        if (ctx != null) {
            ContextCompat.getMainExecutor(ctx).execute { onTrackingActiveChanged?.invoke(active) }
        } else {
            onTrackingActiveChanged?.invoke(active)
        }
    }

    private fun buildCoordinateMapper(): CameraCoordinateMapper? {
        val view = textureView ?: return null
        val chars = characteristics ?: return null
        val active = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return null
        val prev = previewSize ?: return null
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) return null

        val stMatrix = FloatArray(16)
        try {
            surfaceTexture?.getTransformMatrix(stMatrix)
        } catch (_: Exception) {}

        return CameraCoordinateMapper(
            viewWidth = width,
            viewHeight = height,
            viewTransform = AffineTransform2D.fromAndroidMatrix(viewTransform),
            surfaceTextureMatrix = stMatrix,
            sensorOrientation = sensorOrientation,
            isFrontCamera = isFrontCamera,
            activeArray = SensorBounds(active),
            previewWidth = prev.width,
            previewHeight = prev.height
        )
    }

    /**
     * Applies AF + AE metering (or object/face/eye selection) at the tapped point.
     * Returns false when the tap falls outside the visible preview (e.g. letterbox
     * bars in no-crop mode) or while manual focus is active.
     */
    private fun toggleFaceSelectionAt(normX: Float, normY: Float): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (!faceTracker.toggleSelectionAt(normX, normY, now)) return false

        // Selecting a face replaces any in-progress point-tap AF lock.
        isTapFocusActive = false
        awaitingTapAfStart = false
        tapTriggerFrameNumber = -1L
        isAfLocked = false
        afToken++
        lastSentAfNorm = null
        notifyFocusState(false)

        val snapshot = faceTracker.snapshot(now)
        applyFaceSnapshot(snapshot, now, forceRegionUpdate = true)
        return true
    }

    fun tapToFocus(tapX: Float, tapY: Float): Boolean {
        if (isManualFocusActive()) return false
        val view = textureView ?: return false
        val chars = characteristics ?: return false
        val active = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return false
        val mapper = buildCoordinateMapper() ?: return false
        val sensorPoint = mapper.viewPointToSensor(tapX, tapY) ?: return false
        if (!supportsAutoFocus && !supportsAeRegions && autoFocusMode != AutoFocusMode.OBJECT_DETECTION) {
            return false
        }

        val normX = (tapX / view.width.toFloat()).coerceIn(0f, 1f)
        val normY = (tapY / view.height.toFloat()).coerceIn(0f, 1f)

        if (autoFocusMode == AutoFocusMode.OBJECT_DETECTION) {
            setTrackingFocusHold(false)
            val initialBox = analyzer.requestObjectTrackAt(normX, normY)
            val afBounds = mapper.viewNormRectToSensorBounds(initialBox)
            if (afBounds != null) {
                afRects = listOf(CameraCoordinateMapper.createMeteringRectangle(active, afBounds))
                aeRects = afRects
            } else {
                val shortSide = minOf(active.width(), active.height())
                val afHalf = (shortSide * 0.08f).toInt().coerceAtLeast(1)
                afRects = listOf(
                    CameraCoordinateMapper.createMeteringRectangle(
                        active, sensorPoint.first, sensorPoint.second, afHalf
                    )
                )
                aeRects = afRects
            }
            val wasTapActive = isTapFocusActive
            isTapFocusActive = false
            isAfLocked = false
            awaitingTapAfStart = false
            tapTriggerFrameNumber = -1L
            lastSentAfNorm = initialBox
            lastDynamicAfUpdateMs = SystemClock.elapsedRealtime()
            afToken++

            notifyFocusState(false)
            notifyTrackingActive(true)
            publishFocusOverlay(
                FocusOverlayState(
                    trackedObject = TrackedObjectOverlay(
                        bounds = initialBox,
                        isActiveTarget = true,
                        isFocused = false,
                        isSearching = false
                    ),
                    isAfLocked = false
                )
            )

            val builder = if (isRecording) videoRequestBuilder else previewRequestBuilder
            val sess = session
            if (builder != null && sess != null) {
                try {
                    if (supportsAutoFocus) {
                        previewAfMode = if (isRecording) videoAfMode else continuousAfMode
                        applyFocusMetering(builder)
                        if (wasTapActive && afTriggerSupported) {
                            builder.set(
                                CaptureRequest.CONTROL_AF_TRIGGER,
                                CaptureRequest.CONTROL_AF_TRIGGER_CANCEL
                            )
                            sess.capture(builder.build(), null, backgroundHandler)
                        }
                        builder.set(
                            CaptureRequest.CONTROL_AF_TRIGGER,
                            CaptureRequest.CONTROL_AF_TRIGGER_IDLE
                        )
                    } else {
                        applyFocusMetering(builder)
                    }
                    sess.setRepeatingRequest(
                        builder.build(),
                        createRepeatingCallback(forRecording = isRecording),
                        backgroundHandler
                    )
                } catch (e: Exception) {
                    Log.e("Camera2Preview", "Failed to start object tracking AF", e)
                }
            }
            return true
        }

        if (autoFocusMode == AutoFocusMode.FACE_DETECTION ||
            autoFocusMode == AutoFocusMode.EYE_TRACKING
        ) {
            if (toggleFaceSelectionAt(normX, normY)) return true
            // With at least one selected face, an empty-space tap must not pull
            // focus or exposure away from the selection.
            if (faceTracker.hasSelection) return true
        }

        setTrackingFocusHold(false)
        val shortSide = minOf(active.width(), active.height())
        val afHalf = (shortSide * 0.06f).toInt().coerceAtLeast(1)
        val aeHalf = (shortSide * 0.12f).toInt().coerceAtLeast(1)

        afRects = listOf(
            CameraCoordinateMapper.createMeteringRectangle(
                active, sensorPoint.first, sensorPoint.second, afHalf
            )
        )
        aeRects = listOf(
            CameraCoordinateMapper.createMeteringRectangle(
                active, sensorPoint.first, sensorPoint.second, aeHalf
            )
        )
        isAfLocked = false
        isTapFocusActive = supportsAutoFocus
        awaitingTapAfStart = supportsAutoFocus && afTriggerSupported
        tapTriggerFrameNumber = -1L
        afToken++
        val token = afToken

        notifyFocusState(false)

        val builder = if (isRecording) videoRequestBuilder else previewRequestBuilder
        val sess = session
        if (builder != null && sess != null) {
            try {
                if (supportsAutoFocus) {
                    previewAfMode = tapAfMode
                    applyFocusMetering(builder)
                    if (afTriggerSupported) {
                        builder.set(
                            CaptureRequest.CONTROL_AF_TRIGGER,
                            CaptureRequest.CONTROL_AF_TRIGGER_START
                        )
                        sess.capture(
                            builder.build(),
                            object : CameraCaptureSession.CaptureCallback() {
                                override fun onCaptureStarted(
                                    session: CameraCaptureSession,
                                    request: CaptureRequest,
                                    timestamp: Long,
                                    frameNumber: Long
                                ) {
                                    if (token == afToken) {
                                        tapTriggerFrameNumber = frameNumber
                                        awaitingTapAfStart = false
                                    }
                                }

                                override fun onCaptureFailed(
                                    session: CameraCaptureSession,
                                    request: CaptureRequest,
                                    failure: CaptureFailure
                                ) {
                                    if (token == afToken) {
                                        awaitingTapAfStart = false
                                    }
                                }
                            },
                            backgroundHandler
                        )
                        builder.set(
                            CaptureRequest.CONTROL_AF_TRIGGER,
                            CaptureRequest.CONTROL_AF_TRIGGER_IDLE
                        )
                    }
                } else {
                    applyFocusMetering(builder)
                }

                sess.setRepeatingRequest(
                    builder.build(),
                    createRepeatingCallback(forRecording = isRecording),
                    backgroundHandler
                )
            } catch (e: Exception) {
                awaitingTapAfStart = false
                Log.e("Camera2Preview", "Failed to apply tap to focus", e)
            }

            // Safety net: if AF never reports a lock, fall back to continuous AF.
            if (supportsAutoFocus) {
                backgroundHandler?.postDelayed({
                    if (token == afToken && isTapFocusActive && !isAfLocked) {
                        resetToContinuousFocus()
                    }
                }, 2500)
            } else if (supportsAeRegions) {
                backgroundHandler?.postDelayed({
                    if (token == afToken && !isTapFocusActive) {
                        clearDynamicFocusRegions()
                    }
                }, 3000)
            }
        }

        return true
    }

    private fun resetToContinuousFocus() {
        isTapFocusActive = false
        isAfLocked = false
        awaitingTapAfStart = false
        tapTriggerFrameNumber = -1L

        val sess = session ?: return
        val builder = (if (isRecording) videoRequestBuilder else previewRequestBuilder) ?: return
        try {
            if (supportsAutoFocus) {
                previewAfMode = if (isRecording) videoAfMode else continuousAfMode
                applyFocusMetering(builder)
                if (afTriggerSupported) {
                    builder.set(
                        CaptureRequest.CONTROL_AF_TRIGGER,
                        CaptureRequest.CONTROL_AF_TRIGGER_CANCEL
                    )
                    sess.capture(builder.build(), null, backgroundHandler)
                    builder.set(
                        CaptureRequest.CONTROL_AF_TRIGGER,
                        CaptureRequest.CONTROL_AF_TRIGGER_IDLE
                    )
                }
            } else {
                applyFocusMetering(builder)
            }
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = isRecording),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Failed to return to continuous focus", e)
        }

        notifyFocusState(false)
    }

    fun onJpegImageCaptured(bytes: ByteArray) {
        val pending = synchronized(pendingPhotoLock) { pendingPhoto } ?: return
        val ctx = context
        val uri = if (ctx != null) {
            CameraCaptureManager.saveJpegToMediaStore(ctx, bytes, pending.mirrored, pending.jpegOrientation)
        } else {
            null
        }
        synchronized(pendingPhotoLock) {
            if (pendingPhoto !== pending || pending.jpegDone) return
            pending.jpegDone = true
            pending.jpegUri = uri
            finishPendingIfCompleteLocked(pending)
        }
    }

    private fun finishPendingIfCompleteLocked(pending: PendingPhotoCapture) {
        if (!pending.jpegDone || (pending.wantsRaw && !pending.rawDone)) return
        if (pendingPhoto === pending) {
            pendingPhoto = null
        }
        pending.rawImage?.close()
        pending.rawImage = null
        pending.rawResult = null

        val jpegUri = pending.jpegUri
        val rawUri = pending.rawUri
        val callback = pending.onFinished
        val ctx = context
        if (ctx != null) {
            ContextCompat.getMainExecutor(ctx).execute { callback(jpegUri, rawUri) }
        } else {
            callback(jpegUri, rawUri)
        }

        endFlashSequence()

        if (rawReconfigurePending) {
            rawReconfigurePending = false
            if (ctx != null) {
                ContextCompat.getMainExecutor(ctx).execute { restartPreviewSession() }
            } else {
                restartPreviewSession()
            }
        }
    }

    private fun onStillCaptureCompleted(result: TotalCaptureResult, pending: PendingPhotoCapture) {
        synchronized(pendingPhotoLock) {
            if (pendingPhoto !== pending || !pending.wantsRaw || pending.rawDone) return
            pending.rawResult = result
        }
        finishRawIfReady()
    }

    private fun onRawImageAvailable(reader: ImageReader) {
        val image = try {
            reader.acquireNextImage()
        } catch (_: Exception) {
            null
        } ?: return

        val accepted = synchronized(pendingPhotoLock) {
            val pending = pendingPhoto
            if (pending == null || !pending.wantsRaw || pending.rawDone) {
                false
            } else {
                pending.rawImage?.close()
                pending.rawImage = image
                true
            }
        }

        if (!accepted) {
            image.close()
            return
        }
        finishRawIfReady()
    }

    private fun finishRawIfReady() {
        var pending: PendingPhotoCapture? = null
        var captureResult: TotalCaptureResult? = null
        var rawImage: MediaImage? = null

        synchronized(pendingPhotoLock) {
            val current = pendingPhoto ?: return
            if (!current.wantsRaw || current.rawDone) return
            val result = current.rawResult ?: return
            val image = current.rawImage ?: return
            val timestamp = result.get(CaptureResult.SENSOR_TIMESTAMP)
            if (timestamp != null && image.timestamp != timestamp) {
                // Buffer belongs to a different capture; wait for the matching one.
                image.close()
                current.rawImage = null
                return
            }
            current.rawResult = null
            current.rawImage = null
            pending = current
            captureResult = result
            rawImage = image
        }

        val captured = pending ?: return
        val result = captureResult ?: return
        val image = rawImage ?: return
        val ctx = context
        val chars = characteristics
        val uri = try {
            if (ctx != null && chars != null) {
                CameraCaptureManager.saveDngToMediaStore(ctx, chars, result, image, captured.jpegOrientation)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Failed to write RAW photo", e)
            null
        } finally {
            image.close()
        }

        synchronized(pendingPhotoLock) {
            if (pendingPhoto !== captured || captured.rawDone) return
            captured.rawDone = true
            captured.rawUri = uri
            finishPendingIfCompleteLocked(captured)
        }
    }

    fun ensureRawReader(): ImageReader? {
        rawImageReader?.let { return it }
        if (!supportsRaw) return null
        val chars = characteristics ?: return null
        val handler = backgroundHandler ?: return null
        val size = CameraCaptureManager.chooseRawCaptureSize(chars) ?: return null
        return try {
            ImageReader.newInstance(size.width, size.height, ImageFormat.RAW_SENSOR, 2).also { reader ->
                reader.setOnImageAvailableListener({ ir -> onRawImageAvailable(ir) }, handler)
                rawImageReader = reader
            }
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Could not create RAW ImageReader", e)
            null
        }
    }

    fun updateRawCaptureEnabled(enabled: Boolean) {
        val effective = supportsRaw && enabled
        if (effective && ensureRawReader() == null) {
            if (rawCaptureEnabled) {
                rawCaptureEnabled = false
                rawInSession = false
                onRawUnavailable?.invoke()
                if (device != null && !isRecording && !isClosed) {
                    restartPreviewSession()
                }
            }
            return
        }
        if (rawCaptureEnabled == effective) return
        rawCaptureEnabled = effective
        rawInSession = false
        if (device != null && !isRecording && !isClosed) {
            val captureInFlight = synchronized(pendingPhotoLock) {
                if (pendingPhoto != null) {
                    rawReconfigurePending = true
                    true
                } else {
                    false
                }
            }
            if (!captureInFlight) {
                restartPreviewSession()
            }
        }
    }

    fun handleSessionConfigureFailed(): Boolean {
        if (!rawCaptureEnabled && !rawInSession && rawImageReader == null) {
            return false
        }
        rawCaptureEnabled = false
        rawInSession = false
        try { rawImageReader?.close() } catch (_: Exception) {}
        rawImageReader = null
        onRawUnavailable?.invoke()
        if (device != null && !isClosed) {
            restartPreviewSession()
        }
        return true
    }

    private fun releaseRawReader() {
        try { rawImageReader?.close() } catch (_: Exception) {}
        rawImageReader = null
    }

    private fun scheduleCaptureTimeouts(pending: PendingPhotoCapture, extraMs: Long = 0L) {
        val handler = backgroundHandler ?: return
        val token = Any()
        pending.timeoutToken = token

        // RAW buffer comes from the same capture; give up on it shortly after the shot.
        handler.postDelayed({
            synchronized(pendingPhotoLock) {
                if (pendingPhoto !== pending || pending.timeoutToken !== token) return@postDelayed
                if (!pending.rawDone) {
                    pending.rawImage?.close()
                    pending.rawImage = null
                    pending.rawResult = null
                    pending.rawDone = true
                }
                if (pending.jpegDone) {
                    finishPendingIfCompleteLocked(pending)
                }
            }
        }, 3000 + extraMs)

        // Safety net so a missing frame can never leave the shutter permanently busy.
        handler.postDelayed({
            synchronized(pendingPhotoLock) {
                if (pendingPhoto !== pending || pending.timeoutToken !== token) return@postDelayed
                pending.rawImage?.close()
                pending.rawImage = null
                pending.rawResult = null
                pending.rawDone = true
                if (!pending.jpegDone) {
                    pending.jpegDone = true
                    pending.jpegUri = null
                }
                finishPendingIfCompleteLocked(pending)
            }
        }, 10000 + extraMs)
    }

    fun updateFlash(mode: FlashMode) {
        // Recomposition calls this on every frame; a no-op unless the mode
        // actually changed.
        if (flashMode == mode) return
        flashMode = mode
        if (isClosed) return
        if (isRecording) {
            val recBuilder = videoRequestBuilder ?: return
            val sess = session ?: return
            if (hasFlash) {
                if (flashMode == FlashMode.TORCH) {
                    recBuilder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    recBuilder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                    isTorchOnDuringRecording = true
                } else {
                    recBuilder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    recBuilder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                    isTorchOnDuringRecording = false
                }
                try {
                    sess.setRepeatingRequest(
                        recBuilder.build(),
                        createRepeatingCallback(forRecording = true),
                        backgroundHandler
                    )
                } catch (e: Exception) {
                    Log.e("Camera2Preview", "Error updating flash mode during recording", e)
                }
            }
            return
        }

        val builder = previewRequestBuilder ?: return
        val sess = session ?: return
        try {
            applyRequestSettings(builder, isStillCapture = false)
            sess.setRepeatingRequest(
                builder.build(),
                createRepeatingCallback(forRecording = false),
                backgroundHandler
            )
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Error updating flash mode", e)
        }
    }

    fun takePhoto(
        isMirrored: Boolean,
        deviceRotationDegrees: Int,
        saveRaw: Boolean,
        onCaptured: (Uri?, Uri?) -> Unit
    ): Boolean {
        val dev = device
        val sess = session
        val reader = imageReader
        val chars = characteristics
        val ctx = context
        val manualExposure = isManualExposureActive()
        val autoFlashAtShutter = if (manualExposure) false else shouldFireAutoFlash()
        val flashPlan = RearFlashPlanner.plan(
            flashMode = flashMode,
            hasFlash = hasFlash,
            autoFlashDark = autoFlashAtShutter,
            isStillCapture = true
        )
        Log.d(
            "CameraFlash",
            "shutter mode=$flashMode dark=$isDarkScene reason=$autoFlashReason " +
                "ae=$latestAeFlashState autoFlash=$autoFlashAtShutter " +
                "manual=$manualExposure precapture=${flashPlan.needsPrecapture}"
        )

        // For front-facing cameras, the preview is inherently mirrored by the
        // TextureView.  The isMirrored flag controls an *additional* flip in the
        // preview (via configureTransform).  The raw JPEG from the sensor, however,
        // is never mirrored, so we must invert the flag for front cameras so the
        // saved image matches what the user sees in the preview.
        val isFrontCamera = chars?.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
        val captureMirrored = if (isFrontCamera) !isMirrored else isMirrored
        val jpegOrientation = if (chars != null) {
            CameraCaptureManager.computeJpegOrientation(chars, deviceRotationDegrees)
        } else {
            0
        }
        val rawReader = if (saveRaw && rawCaptureEnabled && rawInSession) ensureRawReader() else null

        val pending = PendingPhotoCapture(
            wantsRaw = rawReader != null,
            mirrored = captureMirrored,
            jpegOrientation = jpegOrientation,
            onFinished = onCaptured
        )

        synchronized(pendingPhotoLock) {
            if (pendingPhoto != null) return false
            pendingPhoto = pending
        }
        scheduleCaptureTimeouts(
            pending,
            extraMs = if (manualExposure) (manualSettings.shutterNs ?: 0L) / 1_000_000L else 0L
        )

        if (dev != null && sess != null && reader != null && chars != null && ctx != null) {
            val doStillCapture = {
                try {
                    val captureBuilder = dev.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
                    captureBuilder.addTarget(reader.surface)
                    rawReader?.let { captureBuilder.addTarget(it.surface) }
                    applyRequestSettings(
                        captureBuilder,
                        isStillCapture = true,
                        autoFlashDark = autoFlashAtShutter
                    )
                    captureBuilder.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation)
                    captureBuilder.set(CaptureRequest.JPEG_QUALITY, 95.toByte())

                    sess.capture(captureBuilder.build(), object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            super.onCaptureCompleted(session, request, result)
                            onStillCaptureCompleted(result, pending)
                            if (!manualExposure && hasFlash && (flashMode == FlashMode.ON || autoFlashAtShutter)) {
                                try {
                                    val cancelBuilder = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                        previewSurface?.let { addTarget(it) }
                                        applyRequestSettings(this, isStillCapture = false)
                                        set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_CANCEL)
                                    }
                                    session.capture(cancelBuilder.build(), null, backgroundHandler)
                                } catch (e: Exception) {
                                    Log.w("Camera2Preview", "Failed to cancel AE precapture trigger", e)
                                }
                            }
                        }
                    }, backgroundHandler)
                } catch (e: Exception) {
                    Log.e("Camera2Preview", "Failed to capture still photo with ImageReader, trying fallback", e)
                    fallbackCaptureFromBitmap(captureMirrored, jpegOrientation, pending)
                }
            }

            if (!manualExposure && hasFlash && (flashMode == FlashMode.ON || autoFlashAtShutter)) {
                beginFlashSequence()
            }

            // Run the AE precapture trigger when using the hardware flash in
            // ON, or in AUTO with a dark verdict. RearFlashPlanner is the
            // single source of truth for whether a capture needs it.
            val needsPrecapture =
                !manualExposure && flashPlan.needsPrecapture && previewSurface != null
            if (needsPrecapture) {
                try {
                    val precaptureBuilder = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        previewSurface?.let { addTarget(it) }
                        applyRequestSettings(
                            this,
                            isStillCapture = true,
                            autoFlashDark = autoFlashAtShutter
                        )
                        set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER, CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START)
                    }
                    val precaptureStartedAt = SystemClock.elapsedRealtime()
                    var finished = false
                    var sawPrecapture = false
                    var completedFrames = 0
                    var startTimedOut = false
                    var waitingDone = false
                    var startTimeoutToken: Runnable? = null
                    var doneTimeoutToken: Runnable? = null

                    val finishPrecapture: (String) -> Unit = { why ->
                        if (!finished) {
                            finished = true
                            startTimeoutToken?.let { backgroundHandler?.removeCallbacks(it) }
                            doneTimeoutToken?.let { backgroundHandler?.removeCallbacks(it) }
                            Log.d(
                                "CameraFlash",
                                "precapture finished ($why) after " +
                                    "${SystemClock.elapsedRealtime() - precaptureStartedAt}ms " +
                                    "frames=$completedFrames sawPrecapture=$sawPrecapture"
                            )
                            // The delayed timeout can outlive the session (e.g.
                            // the user switches lens right after the shutter).
                            val handler = backgroundHandler
                            if (handler != null) {
                                handler.postDelayed({
                                    if (!isClosed && session === sess) {
                                        doStillCapture()
                                    } else {
                                        endFlashSequence()
                                    }
                                }, FLASH_SETTLE_DELAY_MS)
                            } else if (!isClosed && session === sess) {
                                doStillCapture()
                            } else {
                                endFlashSequence()
                            }
                        }
                    }

                    // Mirrors OpenCamera: wait for CONTROL_AE_STATE_PRECAPTURE
                    // first, then wait for the HAL to leave that state. A
                    // FLASH_REQUIRED/CONVERGED result before the preflash has
                    // even started is not enough, and capturing while the
                    // preflash is still being metered is what produced dim
                    // flash photos on some HALs.
                    val enterWaitingDone: (String) -> Unit = { why ->
                        if (!waitingDone) {
                            waitingDone = true
                            Log.d(
                                "CameraFlash",
                                "precapture waiting-done ($why) after " +
                                    "${SystemClock.elapsedRealtime() - precaptureStartedAt}ms"
                            )
                            val doneTimeout = Runnable {
                                Log.w(
                                    "CameraFlash",
                                    "precapture done timeout after " +
                                        "${SystemClock.elapsedRealtime() - precaptureStartedAt}ms"
                                )
                                finishPrecapture("done-timeout")
                            }
                            doneTimeoutToken = doneTimeout
                            backgroundHandler?.postDelayed(doneTimeout, PRECAPTURE_DONE_TIMEOUT_MS)
                        }
                    }

                    val startTimeout = Runnable {
                        startTimedOut = true
                        Log.w(
                            "CameraFlash",
                            "precapture start timeout after " +
                                "${SystemClock.elapsedRealtime() - precaptureStartedAt}ms"
                        )
                        enterWaitingDone("start-timeout")
                    }
                    sess.capture(precaptureBuilder.build(), object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            super.onCaptureCompleted(session, request, result)
                            completedFrames++
                            val aeState = result.get(CaptureResult.CONTROL_AE_STATE)
                            if (aeState == CaptureResult.CONTROL_AE_STATE_PRECAPTURE) {
                                sawPrecapture = true
                            }
                            if (!waitingDone) {
                                if (aeState == CaptureResult.CONTROL_AE_STATE_PRECAPTURE) {
                                    enterWaitingDone("precapture")
                                } else if (startTimedOut) {
                                    enterWaitingDone("start-timeout")
                                }
                            }
                            if (waitingDone &&
                                aeState != CaptureResult.CONTROL_AE_STATE_PRECAPTURE
                            ) {
                                finishPrecapture("ae-settled ae=$aeState")
                            }
                        }

                        override fun onCaptureFailed(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            failure: CaptureFailure
                        ) {
                            super.onCaptureFailed(session, request, failure)
                            finishPrecapture("capture-failed")
                        }
                    }, backgroundHandler)

                    // Schedule after the capture call so a synchronous failure
                    // does not leave a timeout that could fire a second still.
                    if (!finished) {
                        startTimeoutToken = startTimeout
                        backgroundHandler?.postDelayed(startTimeout, PRECAPTURE_START_TIMEOUT_MS)
                    }
                } catch (e: Exception) {
                    Log.e("Camera2Preview", "Error starting AE precapture trigger, proceeding with direct capture", e)
                    doStillCapture()
                }
            } else {
                doStillCapture()
            }
        } else {
            fallbackCaptureFromBitmap(captureMirrored, jpegOrientation, pending)
        }
        return true
    }

    private fun fallbackCaptureFromBitmap(
        captureMirrored: Boolean,
        jpegOrientation: Int,
        pending: PendingPhotoCapture
    ) {
        val ctx = context
        val bitmap = textureView?.bitmap
        val handler = backgroundHandler
        if (ctx == null || bitmap == null || handler == null) {
            completeFallback(pending, null)
            return
        }
        handler.post {
            val uri = CameraCaptureManager.saveBitmapToMediaStore(ctx, bitmap, captureMirrored, jpegOrientation)
            completeFallback(pending, uri)
        }
    }

    private fun completeFallback(pending: PendingPhotoCapture, uri: Uri?) {
        synchronized(pendingPhotoLock) {
            if (pendingPhoto !== pending) return
            pending.rawImage?.close()
            pending.rawImage = null
            pending.rawResult = null
            pending.rawDone = true
            pending.rawUri = null
            pending.jpegDone = true
            pending.jpegUri = uri
            finishPendingIfCompleteLocked(pending)
        }
    }

    fun startRecording(
        deviceRotationDegrees: Int,
        standard: VideoStandard,
        onStarted: () -> Unit,
        onError: (String) -> Unit
    ) {
        val dev = device
        val chars = characteristics
        val ctx = context
        val prevSurface = previewSurface

        if (isRecording || isStartingRecording || dev == null || chars == null || ctx == null || prevSurface == null) {
            onError("Camera not ready for recording")
            return
        }

        isStartingRecording = true

        // Preparing the MediaRecorder touches MediaStore and the codec stack,
        // which is far too slow for the UI thread. Doing it on the camera
        // background thread keeps the preview smooth while the encoder warms
        // up, so the first second of the clip does not stutter.
        val prepare = Runnable {
            if (isClosed) {
                isStartingRecording = false
                ContextCompat.getMainExecutor(ctx).execute { onError("Camera is not available") }
                return@Runnable
            }

            val videoUriPair = CameraCaptureManager.createVideoUri(ctx)
            if (videoUriPair == null) {
                isStartingRecording = false
                ContextCompat.getMainExecutor(ctx).execute { onError("Could not prepare video storage") }
                return@Runnable
            }
            val (videoUri, pfd) = videoUriPair

            val videoSize = CameraCaptureManager.chooseOptimalVideoSize(chars)
            val ratePlan = CameraCaptureManager.resolveVideoRatePlan(chars, videoSize, standard)
            val recorder = CameraCaptureManager.prepareMediaRecorder(
                ctx,
                pfd,
                chars,
                videoSize,
                deviceRotationDegrees,
                frameRate = ratePlan.framesPerSecond
            )
            if (recorder == null) {
                try { pfd.close() } catch (_: Exception) {}
                CameraCaptureManager.discardVideo(ctx, videoUri)
                isStartingRecording = false
                ContextCompat.getMainExecutor(ctx).execute { onError("Could not prepare video recorder") }
                return@Runnable
            }

            currentRecordingUri = videoUri
            currentRecordingPfd = pfd
            mediaRecorder = recorder

            ContextCompat.getMainExecutor(ctx).execute {
                if (isClosed || !isStartingRecording) {
                    cleanUpFailedRecording()
                    return@execute
                }

                try {
                    session?.close()
                    session = null

                    val outputs = listOf(
                        OutputConfiguration(prevSurface),
                        OutputConfiguration(recorder.surface)
                    )

                    val sessionConfig = SessionConfiguration(
                        SessionConfiguration.SESSION_REGULAR,
                        outputs,
                        ContextCompat.getMainExecutor(ctx),
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(newSession: CameraCaptureSession) {
                                if (isClosed || !isStartingRecording) {
                                    newSession.close()
                                    cleanUpFailedRecording()
                                    restartPreviewSession()
                                    return
                                }
                                session = newSession
                                try {
                                    val recordBuilder = dev.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
                                    recordBuilder.addTarget(prevSurface)
                                    recordBuilder.addTarget(recorder.surface)
                                    videoRequestBuilder = recordBuilder

                                    if (supportsAutoFocus && !isTapFocusActive) {
                                        previewAfMode = videoAfMode
                                    }

                                    // Decide the torch before the first frame so the
                                    // AUTO detector cannot re-send the repeating
                                    // request (and skip frames) during the first
                                    // second of the clip.
                                    isTorchOnDuringRecording = resolveStartTorch()
                                    applyVideoRequestSettings(recordBuilder, ratePlan, standard)

                                    // Start the encoder before frames are routed to
                                    // its surface. Otherwise early frames queue on
                                    // the recorder surface and the first second
                                    // plays back unevenly.
                                    recorder.start()
                                    newSession.setRepeatingRequest(
                                        recordBuilder.build(),
                                        createRepeatingCallback(forRecording = true),
                                        backgroundHandler
                                    )
                                    isRecording = true
                                    isStartingRecording = false
                                    recordingStartTime = SystemClock.elapsedRealtime()
                                    onStarted()
                                } catch (e: Exception) {
                                    Log.e("Camera2Preview", "Failed to start media recorder", e)
                                    onError("Failed to start recorder: ${e.message}")
                                    cleanUpFailedRecording()
                                    restartPreviewSession()
                                }
                            }

                            override fun onConfigureFailed(failedSession: CameraCaptureSession) {
                                onError("Video session configuration failed")
                                cleanUpFailedRecording()
                                restartPreviewSession()
                            }
                        }
                    )
                    dev.createCaptureSession(sessionConfig)
                } catch (e: Exception) {
                    Log.e("Camera2Preview", "Failed to create video capture session", e)
                    onError("Failed to start video: ${e.message}")
                    cleanUpFailedRecording()
                    restartPreviewSession()
                }
            }
        }

        val handler = backgroundHandler
        if (handler != null) handler.post(prepare) else prepare.run()
    }

    /** Torch state the recording request starts with, decided from the already
     *  measured preview scene so it does not change under the first frames. */
    private fun resolveStartTorch(): Boolean {
        if (!hasFlash) return false
        return when (flashMode) {
            FlashMode.TORCH -> true
            FlashMode.AUTO -> isDarkScene
            FlashMode.ON, FlashMode.OFF -> false
        }
    }

    /**
     * Applies Pro manual exposure/focus plus the selected broadcast standard to
     * the recording request. Auto exposure uses CONTROL_AE_TARGET_FPS_RANGE;
     * manual exposure paces frames with SENSOR_FRAME_DURATION instead.
     */
    fun applyVideoRequestSettings(
        builder: CaptureRequest.Builder,
        ratePlan: VideoRatePlan,
        standard: VideoStandard
    ) {
        val torch = isTorchOnDuringRecording

        if (isManualExposureActive()) {
            val iso = manualCapabilities.isoRange?.let {
                (manualSettings.iso ?: 100).coerceIn(it)
            } ?: (manualSettings.iso ?: 100)
            val requestedExposure = manualSettings.shutterNs ?: 33_333_333L
            val exposureNs = manualCapabilities.exposureRangeNs?.let {
                requestedExposure.coerceIn(it)
            } ?: requestedExposure
            val frameDuration = maxOf(
                exposureNs,
                1_000_000_000L / ratePlan.framesPerSecond.coerceAtLeast(1)
            )

            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureNs)
            builder.set(CaptureRequest.SENSOR_FRAME_DURATION, frameDuration)
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (torch) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
            )
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (torch) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
            )
            ratePlan.aeFpsRange?.let { range ->
                builder.set(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    android.util.Range(range.first, range.last)
                )
            }
        }

        applyAntiBanding(builder, standard)
        applyOpticalStabilization(builder)

        if (isManualFocusActive()) {
            val maxFocus = manualCapabilities.minimumFocusDistance ?: 0f
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            builder.set(
                CaptureRequest.LENS_FOCUS_DISTANCE,
                (manualSettings.focusDioptres ?: 0f).coerceIn(0f, maxFocus)
            )
            if (supportsAeRegions) {
                builder.set(
                    CaptureRequest.CONTROL_AE_REGIONS,
                    aeRects.takeIf { it.isNotEmpty() }?.toTypedArray()
                        ?: CameraCoordinateMapper.ZERO_METERING_REGION
                )
            }
        } else {
            applyFocusMetering(builder)
        }
    }

    /**
     * Best-effort flicker reduction: 50 Hz for PAL, 60 Hz for NTSC. Devices
     * that only advertise AUTO/OFF simply keep their default.
     */
    private fun applyAntiBanding(builder: CaptureRequest.Builder, standard: VideoStandard) {
        val available = characteristics
            ?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES)
            ?: return
        val desired = if (standard == VideoStandard.PAL) {
            CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_50HZ
        } else {
            CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_60HZ
        }
        if (available.contains(desired)) {
            builder.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, desired)
        }
    }

    /**
     * Turns the recording torch on once the scene has been measured as dark.
     * It is deliberately never switched off while recording: the torch itself
     * brightens the preview, which would otherwise make the detector flip back
     * and strobe the torch.
     */
    private fun enableRecordingTorchIfDark(
        session: CameraCaptureSession,
        recordBuilder: CaptureRequest.Builder
    ) {
        if (isTorchOnDuringRecording || !isDarkScene) return
        isTorchOnDuringRecording = true
        recordBuilder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
        try {
            session.setRepeatingRequest(
                recordBuilder.build(),
                createRepeatingCallback(forRecording = true),
                backgroundHandler
            )
        } catch (e: Exception) {
            isTorchOnDuringRecording = false
            recordBuilder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            Log.e("Camera2Preview", "Failed to enable torch during video recording", e)
        }
    }

    private fun cleanUpFailedRecording() {
        isRecording = false
        isStartingRecording = false
        isTorchOnDuringRecording = false
        videoRequestBuilder = null

        // Detach the recorder synchronously so a retry cannot see a half-open
        // one, but release it on the same background thread that prepared it.
        val recorder = mediaRecorder
        val pfd = currentRecordingPfd
        val uri = currentRecordingUri
        val ctx = context
        mediaRecorder = null
        currentRecordingPfd = null
        currentRecordingUri = null

        val teardown = Runnable {
            try { recorder?.reset() } catch (_: Exception) {}
            try { recorder?.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
            if (uri != null && ctx != null) {
                CameraCaptureManager.discardVideo(ctx, uri)
            }
        }
        val handler = backgroundHandler
        if (handler != null) handler.post(teardown) else teardown.run()
    }

    fun stopRecording(onFinished: (Uri?) -> Unit) {
        if (!isRecording) {
            // A start that is still warming up must not flip into recording
            // after the caller asked to stop (for example when backgrounding).
            if (isStartingRecording) {
                isStartingRecording = false
                cleanUpFailedRecording()
                restartPreviewSession()
            } else {
                onFinished(null)
            }
            return
        }

        val ctx = context
        val recorder = mediaRecorder
        val pfd = currentRecordingPfd
        val uri = currentRecordingUri

        isRecording = false
        isStartingRecording = false
        isTorchOnDuringRecording = false

        // Detach synchronously: a concurrent close() must not discard the file
        // that this stop is about to finalize.
        mediaRecorder = null
        currentRecordingPfd = null
        currentRecordingUri = null

        videoRequestBuilder = null
        if (supportsAutoFocus) {
            previewAfMode = continuousAfMode
        }
        isTapFocusActive = false
        isAfLocked = false

        val finish = Runnable {
            val elapsed = SystemClock.elapsedRealtime() - recordingStartTime
            if (elapsed < 1200) {
                try {
                    Thread.sleep(1200 - elapsed)
                } catch (_: InterruptedException) {}
            }

            var success = false
            try {
                recorder?.stop()
                success = true
            } catch (e: Exception) {
                Log.e("Camera2Preview", "MediaRecorder.stop() failed", e)
            } finally {
                try { recorder?.reset() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                mediaRecorder = null
                try { pfd?.close() } catch (_: Exception) {}
                currentRecordingPfd = null
            }

            if (success && uri != null && ctx != null) {
                CameraCaptureManager.finalizeVideo(ctx, uri)
                ContextCompat.getMainExecutor(ctx).execute {
                    onFinished(uri)
                }
            } else {
                if (uri != null && ctx != null) {
                    CameraCaptureManager.discardVideo(ctx, uri)
                }
                if (ctx != null) {
                    ContextCompat.getMainExecutor(ctx).execute {
                        onFinished(null)
                    }
                }
            }

            restartPreviewSession()
        }

        val handler = backgroundHandler
        if (handler != null) handler.post(finish) else finish.run()
    }

    fun restartPreviewSession() {
        val dev = device ?: return
        val ctx = context ?: return
        val prevSurface = previewSurface ?: return
        if (isClosed) return

        try {
            session?.close()
            session = null

            val previewBuilder = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            previewBuilder.addTarget(prevSurface)
            applyRequestSettings(previewBuilder, isStillCapture = false)
            previewRequestBuilder = previewBuilder

            val rawReader = if (rawCaptureEnabled) ensureRawReader() else null
            if (rawCaptureEnabled && rawReader == null) {
                rawCaptureEnabled = false
                onRawUnavailable?.invoke()
            }
            rawInSession = rawReader != null

            val outputConfigs = mutableListOf(OutputConfiguration(prevSurface))
            imageReader?.let {
                outputConfigs.add(OutputConfiguration(it.surface))
            }
            rawReader?.let {
                outputConfigs.add(OutputConfiguration(it.surface))
            }

            val sessionConfig = SessionConfiguration(
                SessionConfiguration.SESSION_REGULAR,
                outputConfigs,
                ContextCompat.getMainExecutor(ctx),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(newSession: CameraCaptureSession) {
                        if (isClosed) {
                            newSession.close()
                            return
                        }
                        try {
                            newSession.setRepeatingRequest(
                                previewBuilder.build(),
                                createRepeatingCallback(forRecording = false),
                                backgroundHandler
                            )
                            session = newSession
                            if (!rawCaptureEnabled) {
                                releaseRawReader()
                            }
                        } catch (e: Exception) {
                            Log.e("Camera2Preview", "Failed to restart preview repeating request", e)
                        }
                    }

                    override fun onConfigureFailed(failedSession: CameraCaptureSession) {
                        Log.e("Camera2Preview", "Failed to restart preview session")
                        if (!handleSessionConfigureFailed()) {
                            Log.e("Camera2Preview", "Preview session could not be restored")
                        }
                    }
                }
            )
            dev.createCaptureSession(sessionConfig)
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Failed to restart preview session", e)
        }
    }

    fun close() {
        isClosed = true
        isOpening = false
        isStartingRecording = false

        // Take the recorder off the holder synchronously, then release it on
        // the camera background thread that prepared it.
        val recorder = mediaRecorder
        val pfd = currentRecordingPfd
        val uri = currentRecordingUri
        val ctx = context
        val wasRecording = isRecording
        mediaRecorder = null
        currentRecordingPfd = null
        currentRecordingUri = null
        isRecording = false
        isTorchOnDuringRecording = false
        videoRequestBuilder = null

        if (recorder != null || pfd != null || uri != null) {
            val teardown = Runnable {
                var stopped = false
                if (wasRecording) {
                    try {
                        recorder?.stop()
                        stopped = true
                    } catch (e: Exception) {
                        Log.e("Camera2Preview", "MediaRecorder.stop() failed during close", e)
                    }
                }
                try { recorder?.reset() } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
                if (uri != null && ctx != null) {
                    if (wasRecording && stopped) {
                        CameraCaptureManager.finalizeVideo(ctx, uri)
                    } else {
                        CameraCaptureManager.discardVideo(ctx, uri)
                    }
                }
            }
            val handler = backgroundHandler
            if (handler != null) handler.post(teardown) else teardown.run()
        }

        try {
            session?.close()
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Error closing capture session", e)
        } finally {
            session = null
            previewRequestBuilder = null
        }

        try {
            device?.close()
        } catch (e: Exception) {
            Log.e("Camera2Preview", "Error closing camera device", e)
        } finally {
            device = null
        }

        try {
            imageReader?.close()
        } catch (_: Exception) {}
        imageReader = null
        releaseRawReader()

        synchronized(pendingPhotoLock) {
            pendingPhoto?.let { pending ->
                pending.rawImage?.close()
                pending.rawImage = null
                pending.rawResult = null
                pending.rawDone = true
                pending.jpegDone = true
                finishPendingIfCompleteLocked(pending)
            }
        }

        try {
            backgroundThread?.quitSafely()
        } catch (_: Exception) {}
        backgroundThread = null
        backgroundHandler = null

        analyzer.close()

        afToken++
        setTrackingFocusHold(false)
        faceTracker.reset()
        lastFaceObservations = emptyList()
        lastFocusedDistance = null
        afRects = emptyList()
        aeRects = emptyList()
        lastSentAfNorm = null
        awaitingTapAfStart = false
        tapTriggerFrameNumber = -1L
        isTapFocusActive = false
        isAfLocked = false
        videoRequestBuilder = null
        surfaceTexture = null
        viewTransform.reset()
        textureView = null
        luminanceBitmap = null
        previewSurface = null
    }
}

@SuppressLint("MissingPermission")
@Composable
fun Camera2PreviewView(
    cameraId: String,
    isMirrored: Boolean,
    isNoCrop: Boolean,
    flashMode: FlashMode,
    deviceRotationDegrees: Int = 0,
    captureRaw: Boolean = false,
    isVideoMode: Boolean = false,
    isProMode: Boolean = false,
    manualSettings: ManualCameraSettings = ManualCameraSettings(),
    opticalStabilizationEnabled: Boolean = true,
    autoFocusMode: AutoFocusMode = AutoFocusMode.NORMAL,
    captureController: CameraCaptureController,
    onHasFlashChanged: (Boolean) -> Unit = {},
    onRawUnavailable: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cameraManager = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }

    val hasFlash = remember(cameraId) {
        try {
            val characteristics = cameraManager.getCameraCharacteristics(cameraId)
            characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } catch (_: Exception) {
            false
        }
    }

    SideEffect {
        onHasFlashChanged(hasFlash)
    }

    // Recreate the camera session after the app returns from the background.
    // Without this, a surface that was destroyed while away leaves the holder
    // permanently closed and the preview stuck on its last frame.
    val lifecycleOwner = LocalLifecycleOwner.current
    var sessionGeneration by remember(cameraId, isNoCrop) { mutableIntStateOf(0) }
    var previewStartedOnce by remember(cameraId, isNoCrop) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, cameraId, isNoCrop) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                if (previewStartedOnce) {
                    sessionGeneration++
                } else {
                    previewStartedOnce = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    key(cameraId, isNoCrop, sessionGeneration) {
        val holder = remember(cameraId, isNoCrop) { CameraSessionHolder() }
        // Guards against a surface callback firing on a holder that was closed
        // while the app was in the background. Regenerating the key builds a
        // fresh holder and TextureView instead of reusing the dead one.
        var reopenRequested by remember(holder) { mutableStateOf(false) }

        fun openOrRecreate(
            textureView: TextureView,
            surface: SurfaceTexture,
            width: Int,
            height: Int
        ) {
            if (holder.isClosed) {
                if (!reopenRequested) {
                    reopenRequested = true
                    sessionGeneration++
                }
                return
            }
            openCameraSession(
                context, cameraManager, cameraId, isMirrored, isNoCrop, flashMode,
                captureRaw, opticalStabilizationEnabled, textureView, surface, width, height, holder,
                deviceRotationDegrees
            )
        }

        SideEffect {
            holder.isVideoMode = isVideoMode
            holder.updateManualMode(isProMode, manualSettings)
            holder.updateAutoFocusMode(autoFocusMode)
        }

        DisposableEffect(holder, isMirrored) {
            holder.onDarkSceneChanged = { dark ->
                captureController.isDarkSceneState.value = dark
            }
            captureController.isDarkSceneState.value = holder.isDarkScene
            captureController.takePhotoAction = { rotationDegrees, saveRaw, onCaptured ->
                holder.takePhoto(isMirrored, rotationDegrees, saveRaw, onCaptured)
            }
            holder.onRawUnavailable = onRawUnavailable
            holder.onManualCapabilitiesChanged = { capabilities ->
                captureController.manualCapabilitiesState.value = capabilities
                // A different lens can have tighter ISO/shutter/focus ranges,
                // so keep the retained settings inside the new limits.
                captureController.manualSettingsState.value = ManualCameraValues.normalize(
                    captureController.manualSettingsState.value,
                    capabilities
                )
            }
            holder.onManualValuesChanged = { iso, shutter, focus ->
                captureController.liveIsoState.value = iso
                captureController.liveShutterState.value = shutter
                captureController.liveFocusState.value = focus
            }
            captureController.startRecordingAction = { rotationDegrees, standard, onStarted, onError ->
                holder.startRecording(rotationDegrees, standard, onStarted, onError)
            }
            captureController.stopRecordingAction = { onFinished ->
                holder.stopRecording(onFinished)
            }
            captureController.isDarkSceneAction = {
                holder.isDarkScene
            }
            holder.onFocusStateChanged = { locked ->
                captureController.isFocusLockedState.value = locked
            }
            holder.onFocusOverlayChanged = { overlay ->
                captureController.focusOverlayState.value = overlay
            }
            holder.onTrackingActiveChanged = { active ->
                captureController.isTrackingObjectState.value = active
            }
            captureController.tapToFocusAction = { x, y -> holder.tapToFocus(x, y) }
            captureController.clearObjectTrackingAction = { holder.clearObjectTracking() }
            captureController.clearFaceSelectionAction = { holder.clearFaceSelection() }
            onDispose {
                holder.onDarkSceneChanged = null
                holder.onFocusStateChanged = null
                holder.onFocusOverlayChanged = null
                holder.onTrackingActiveChanged = null
                holder.onManualCapabilitiesChanged = null
                holder.onManualValuesChanged = null
                captureController.takePhotoAction = null
                captureController.startRecordingAction = null
                captureController.stopRecordingAction = null
                captureController.isDarkSceneAction = null
                captureController.tapToFocusAction = null
                captureController.clearObjectTrackingAction = null
                captureController.clearFaceSelectionAction = null
                captureController.isFocusLockedState.value = false
                captureController.isTrackingObjectState.value = false
                captureController.focusOverlayState.value = FocusOverlayState.EMPTY
            }
        }

        var focusPoint by remember(cameraId, isNoCrop) { mutableStateOf<Offset?>(null) }
        var focusTick by remember(cameraId, isNoCrop) { mutableStateOf(0) }
        val ringScale = remember(cameraId, isNoCrop) { Animatable(1f) }
        val ringAlpha = remember(cameraId, isNoCrop) { Animatable(0f) }
        val view = LocalView.current
        val isManualFocus = isProMode &&
            manualSettings.manualFocus &&
            captureController.manualCapabilitiesState.value.supportsManualFocus &&
            manualSettings.focusDioptres != null

        val resetKey = remember { FocusPointResetKey() }
        SideEffect {
            if (!resetKey.initialized ||
                resetKey.mode != autoFocusMode ||
                resetKey.manualFocus != isManualFocus
            ) {
                resetKey.initialized = true
                resetKey.mode = autoFocusMode
                resetKey.manualFocus = isManualFocus
                if (autoFocusMode == AutoFocusMode.OBJECT_DETECTION || isManualFocus) {
                    focusPoint = null
                }
            }
        }

        LaunchedEffect(focusTick) {
            if (focusTick == 0) return@LaunchedEffect
            ringScale.snapTo(1.35f)
            ringAlpha.snapTo(1f)
            ringScale.animateTo(1f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
            delay(1300)
            ringAlpha.animateTo(0f, tween(durationMillis = 420))
            focusPoint = null
        }

        Box(modifier = modifier) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                                openOrRecreate(this@apply, surface, width, height)
                            }

                            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                                holder.previewSize?.let { previewSize ->
                                    holder.viewTransform = configureTransform(isMirrored, isNoCrop, this@apply, width, height, previewSize, holder.sensorOrientation, deviceRotationDegrees)
                                }
                            }

                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                holder.close()
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                if (isAvailable && width > 0 && height > 0) {
                                    holder.analyzer.maybeCaptureAndAnalyze(width, height) { bmp ->
                                        getBitmap(bmp)
                                    }
                                }
                            }
                        }

                        if (isAvailable && width > 0 && height > 0) {
                            val surface = surfaceTexture
                            if (surface != null) {
                                openOrRecreate(this, surface, width, height)
                            }
                        }
                    }
                },
                update = { textureView ->
                    if (textureView.width > 0 && textureView.height > 0) {
                        holder.previewSize?.let { previewSize ->
                            holder.viewTransform = configureTransform(isMirrored, isNoCrop, textureView, textureView.width, textureView.height, previewSize, holder.sensorOrientation, deviceRotationDegrees)
                        }
                        holder.updateFlash(flashMode)
                        holder.updateOpticalStabilization(opticalStabilizationEnabled)
                        holder.updateAutoFocusMode(autoFocusMode)
                        holder.onRawUnavailable = onRawUnavailable
                        holder.updateRawCaptureEnabled(captureRaw)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Transparent tap layer for tap-to-focus / tap-to-track. Controls are drawn above it,
            // so taps on the UI never reach this layer.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(holder) {
                        detectTapGestures { offset ->
                            captureController.isFocusLockedState.value = false
                            if (holder.tapToFocus(offset.x, offset.y)) {
                                if (holder.autoFocusMode != AutoFocusMode.OBJECT_DETECTION) {
                                    focusPoint = offset
                                    focusTick++
                                }
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                        }
                    }
            )

            AutoFocusVisualOverlay(
                mode = autoFocusMode,
                overlayState = captureController.focusOverlayState.value,
                isManualFocus = isManualFocus,
                tapPoint = focusPoint,
                isFocusLocked = captureController.isFocusLockedState,
                ringScale = ringScale,
                ringAlpha = ringAlpha,
                onClearObjectTracking = { captureController.clearObjectTracking() },
                onClearFaceSelection = { captureController.clearFaceSelection() },
                modifier = Modifier.fillMaxSize(),
                buttonRotation = deviceRotationDegrees.toFloat()
            )
        }

        DisposableEffect(cameraId, isNoCrop) {
            onDispose {
                holder.close()
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun openCameraSession(
    context: Context,
    cameraManager: CameraManager,
    cameraId: String,
    isMirrored: Boolean,
    isNoCrop: Boolean,
    flashMode: FlashMode,
    captureRaw: Boolean,
    opticalStabilizationEnabled: Boolean,
    textureView: TextureView,
    surfaceTexture: SurfaceTexture,
    width: Int,
    height: Int,
    holder: CameraSessionHolder,
    deviceRotationDegrees: Int = 0
) {
    if (holder.isClosed || holder.isOpening || holder.device != null) return
    holder.isOpening = true
    holder.context = context
    holder.cameraId = cameraId
    holder.flashMode = flashMode
    holder.textureView = textureView
    holder.surfaceTexture = surfaceTexture

    try {
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        holder.characteristics = characteristics
        holder.opticalStabilizationEnabled = opticalStabilizationEnabled
        holder.supportsOpticalStabilization =
            characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                ?.contains(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        holder.configureFocusCapabilities(characteristics)
        holder.manualCapabilities = CameraCaptureManager.readManualCapabilities(characteristics)
        holder.onManualCapabilitiesChanged?.invoke(holder.manualCapabilities)

        val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        holder.hasFlash = hasFlash
        holder.supportsRaw = CameraCaptureManager.supportsRawCapture(characteristics)
        holder.rawCaptureEnabled = captureRaw && holder.supportsRaw

        val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        holder.sensorOrientation = sensorOrientation

        val previewSize = chooseOptimalPreviewSize(cameraManager, cameraId, width, height, isNoCrop)
        holder.previewSize = previewSize
        surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)

        holder.viewTransform = configureTransform(isMirrored, isNoCrop, textureView, width, height, previewSize, sensorOrientation, deviceRotationDegrees)

        val previewSurface = Surface(surfaceTexture)
        holder.previewSurface = previewSurface

        val bgThread = HandlerThread("CameraBackground").apply { start() }
        val bgHandler = Handler(bgThread.looper)
        holder.backgroundThread = bgThread
        holder.backgroundHandler = bgHandler

        val captureSize = CameraCaptureManager.chooseOptimalCaptureSize(characteristics, previewSize)
        val reader = try {
            ImageReader.newInstance(captureSize.width, captureSize.height, ImageFormat.JPEG, 2).apply {
                setOnImageAvailableListener({ ir ->
                    val image = ir.acquireLatestImage() ?: return@setOnImageAvailableListener
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        holder.onJpegImageCaptured(bytes)
                    } finally {
                        image.close()
                    }
                }, bgHandler)
            }
        } catch (e: Exception) {
            Log.w("Camera2Preview", "Could not create ImageReader for camera $cameraId", e)
            null
        }
        holder.imageReader = reader

        val rawReader = if (holder.rawCaptureEnabled) holder.ensureRawReader() else null
        holder.rawCaptureEnabled = rawReader != null
        holder.rawInSession = rawReader != null

        cameraManager.openCamera(
            cameraId,
            ContextCompat.getMainExecutor(context),
            object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    holder.isOpening = false
                    if (holder.isClosed) {
                        camera.close()
                        return
                    }
                    holder.device = camera

                    try {
                        val requestBuilder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                        requestBuilder.addTarget(previewSurface)

                        holder.applyRequestSettings(requestBuilder, isStillCapture = false)
                        holder.previewRequestBuilder = requestBuilder

                        val outputConfigs = mutableListOf(OutputConfiguration(previewSurface))
                        reader?.let {
                            outputConfigs.add(OutputConfiguration(it.surface))
                        }
                        rawReader?.let {
                            outputConfigs.add(OutputConfiguration(it.surface))
                        }

                        val sessionConfig = SessionConfiguration(
                            SessionConfiguration.SESSION_REGULAR,
                            outputConfigs,
                            ContextCompat.getMainExecutor(context),
                            object : CameraCaptureSession.StateCallback() {
                                override fun onConfigured(session: CameraCaptureSession) {
                                    if (holder.isClosed) {
                                        session.close()
                                        return
                                    }
                                    try {
                                        holder.onPreviewStarted()
                                        session.setRepeatingRequest(
                                            requestBuilder.build(),
                                            holder.createRepeatingCallback(forRecording = false),
                                            bgHandler
                                        )
                                        holder.session = session
                                    } catch (e: Exception) {
                                        Log.e("Camera2Preview", "Failed to start repeating request for camera $cameraId", e)
                                    }
                                }

                                override fun onConfigureFailed(session: CameraCaptureSession) {
                                    Log.e("Camera2Preview", "Session configuration failed for camera $cameraId")
                                    if (holder.rawCaptureEnabled) {
                                        Toast.makeText(context, "RAW is not available for this lens — retrying with JPEG", Toast.LENGTH_SHORT).show()
                                        holder.handleSessionConfigureFailed()
                                    } else {
                                        Toast.makeText(context, "Camera session failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                        camera.createCaptureSession(sessionConfig)
                    } catch (e: Exception) {
                        Log.e("Camera2Preview", "Failed to create capture session for camera $cameraId", e)
                    }
                }

                override fun onDisconnected(camera: CameraDevice) {
                    holder.isOpening = false
                    camera.close()
                    if (holder.device == camera) {
                        holder.device = null
                    }
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    holder.isOpening = false
                    camera.close()
                    if (holder.device == camera) {
                        holder.device = null
                    }
                    Toast.makeText(context, "Camera error $error", Toast.LENGTH_SHORT).show()
                }
            }
        )
    } catch (e: Exception) {
        holder.isOpening = false
        Log.e("Camera2Preview", "Failed to open camera $cameraId", e)
    }
}

private fun configureTransform(
    isMirrored: Boolean,
    isNoCrop: Boolean,
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    previewSize: Size,
    sensorOrientation: Int = 90,
    deviceRotationDegrees: Int = 0
): Matrix {
    if (viewWidth <= 0 || viewHeight <= 0 || previewSize.width <= 0 || previewSize.height <= 0) {
        return Matrix()
    }

    val isPortrait = viewHeight > viewWidth

    val bufferW = maxOf(previewSize.width, previewSize.height).toFloat()
    val bufferH = minOf(previewSize.width, previewSize.height).toFloat()

    val isRotated90or270 = (sensorOrientation == 90 || sensorOrientation == 270)

    val orientedWidth: Float
    val orientedHeight: Float

    if (isPortrait) {
        if (isRotated90or270) {
            orientedWidth = bufferH
            orientedHeight = bufferW
        } else {
            orientedWidth = bufferW
            orientedHeight = bufferH
        }
    } else {
        if (isRotated90or270) {
            orientedWidth = bufferW
            orientedHeight = bufferH
        } else {
            orientedWidth = bufferH
            orientedHeight = bufferW
        }
    }

    val scaleS = if (isNoCrop) {
        minOf(
            viewWidth.toFloat() / orientedWidth,
            viewHeight.toFloat() / orientedHeight
        )
    } else {
        maxOf(
            viewWidth.toFloat() / orientedWidth,
            viewHeight.toFloat() / orientedHeight
        )
    }

    val scaleX = (orientedWidth * scaleS) / viewWidth.toFloat()
    val scaleY = (orientedHeight * scaleS) / viewHeight.toFloat()

    val centerX = viewWidth / 2f
    val centerY = viewHeight / 2f

    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, centerX, centerY)

    if (isMirrored) {
        val normalizedRotation = ((deviceRotationDegrees % 360) + 360) % 360
        val isLandscape = normalizedRotation == 90 || normalizedRotation == 270
        if (isLandscape) {
            matrix.postScale(1f, -1f, centerX, centerY)
        } else {
            matrix.postScale(-1f, 1f, centerX, centerY)
        }
    }

    textureView.setTransform(matrix)
    return matrix
}

private fun chooseOptimalPreviewSize(
    cameraManager: CameraManager,
    cameraId: String,
    width: Int,
    height: Int,
    isNoCrop: Boolean
): Size {
    return try {
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val choices = map?.getOutputSizes(SurfaceTexture::class.java)

        if (choices.isNullOrEmpty()) {
            return Size(1920, 1080)
        }

        val targetArea = if (width > 0 && height > 0) width * height else 1920 * 1080

        if (isNoCrop) {
            val activeArray = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            val pixelArray = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val sensorW = activeArray?.width() ?: pixelArray?.width ?: 0
            val sensorH = activeArray?.height() ?: pixelArray?.height ?: 0

            val sensorRatio = if (sensorW > 0 && sensorH > 0) {
                maxOf(sensorW, sensorH).toFloat() / minOf(sensorW, sensorH).toFloat()
            } else {
                16f / 9f
            }

            val matchingRatioChoices = choices.filter { size ->
                val sizeRatio = maxOf(size.width, size.height).toFloat() / minOf(size.width, size.height).toFloat()
                kotlin.math.abs(sizeRatio - sensorRatio) < 0.08f
            }

            if (matchingRatioChoices.isNotEmpty()) {
                matchingRatioChoices.minByOrNull { size ->
                    kotlin.math.abs(size.width * size.height - targetArea)
                } ?: matchingRatioChoices[0]
            } else {
                choices.minByOrNull { size ->
                    val sizeRatio = maxOf(size.width, size.height).toFloat() / minOf(size.width, size.height).toFloat()
                    kotlin.math.abs(sizeRatio - sensorRatio)
                } ?: choices[0]
            }
        } else {
            choices.minByOrNull { size ->
                kotlin.math.abs(size.width * size.height - targetArea)
            } ?: choices[0]
        }
    } catch (_: Exception) {
        Size(1920, 1080)
    }
}
