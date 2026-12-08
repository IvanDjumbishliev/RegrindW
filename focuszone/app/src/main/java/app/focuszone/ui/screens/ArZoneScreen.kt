package app.focuszone.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.TrackingState
import com.google.android.filament.MaterialInstance
import io.github.sceneview.NodeScope
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Size as NodeSize
import app.focuszone.ui.FocusViewModel
import app.focuszone.core.ZoneBoundary
import app.focuszone.ui.components.InfoPill
import app.focuszone.ui.components.PrimaryAction
import app.focuszone.ui.components.SecondaryAction
import app.focuszone.ui.theme.FocusBlue
import app.focuszone.ui.theme.FocusBlueBright
import app.focuszone.ui.theme.FocusCyan
import app.focuszone.ui.theme.FocusText
import app.focuszone.ui.theme.FocusTextFaint
import app.focuszone.ui.theme.FocusTextMuted
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ZONE_WIDTH = ZoneBoundary.WIDTH
private const val ZONE_DEPTH = ZoneBoundary.DEPTH
private const val ZONE_HEIGHT = ZoneBoundary.HEIGHT

@Composable
fun ArZoneScreen(
    viewModel: FocusViewModel,
    sessionId: String,
    editing: Boolean,
    onConfirm: () -> Unit,
) {
    BackHandler(enabled = editing) { viewModel.cancelSession() }
    val context = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraDenied by remember { mutableStateOf(false) }
    var arFailure by remember { mutableStateOf<String?>(null) }
    var anchor by remember { mutableStateOf<Anchor?>(null) }
    var tracking by remember { mutableStateOf(false) }
    var wasInside by remember { mutableStateOf(false) }
    var zoneScale by remember { mutableFloatStateOf(1f) }
    var zoneRotation by remember { mutableFloatStateOf(0f) }
    var downX by remember { mutableFloatStateOf(0f) }
    var downY by remember { mutableFloatStateOf(0f) }
    var lastSpan by remember { mutableFloatStateOf(0f) }
    var lastAngle by remember { mutableFloatStateOf(0f) }
    var moved by remember { mutableStateOf(false) }
    var multiTouch by remember { mutableStateOf(false) }
    var lastAnchorMoveAt by remember { mutableLongStateOf(0L) }
    val density = LocalDensity.current
    val touchSlop = with(density) { 10.dp.toPx() }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraGranted = granted
        cameraDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
        when (ArCoreApk.getInstance().checkAvailability(context)) {
            ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE ->
                arFailure = "This device does not support ARCore."
            else -> Unit
        }
    }

    val currentAnchorForDisposal = anchor
    DisposableEffect(currentAnchorForDisposal) {
        onDispose { currentAnchorForDisposal?.detach() }
    }
    DisposableEffect(sessionId) {
        onDispose { viewModel.observeZone(sessionId, null) }
    }

    var pendingTap by remember { mutableStateOf<Offset?>(null) }

    fun requestPlacement(x: Float, y: Float) {
        pendingTap = Offset(x, y)
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF05070B))) {
        val failure = arFailure
        if (failure != null || cameraDenied || !cameraGranted) {
            if (!editing) return@Box
            ArFallback(
                title = when {
                    failure != null -> "AR isn't available"
                    cameraDenied -> "Camera permission needed"
                    else -> "Camera permission needed"
                },
                body = when {
                    failure != null -> "$failure You can still run a timer-only focus session with face-down detection."
                    else -> "The focus zone uses the camera only to find a flat surface. No photos or video are stored or uploaded."
                },
                primaryLabel = if (failure == null) "Allow camera" else "Continue without AR",
                onPrimary = {
                    if (failure == null) {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    } else {
                        viewModel.beginWithoutAr()
                    }
                },
                secondaryLabel = "Continue without AR",
                onSecondary = { viewModel.beginWithoutAr() },
                onCancel = viewModel::cancelSession,
            )
        } else {
            ARSceneView(
                modifier = Modifier.fillMaxSize(),
                planeFindingMode = Config.PlaneFindingMode.HORIZONTAL,
                sessionConfiguration = { _, config ->
                    config.lightEstimationMode = Config.LightEstimationMode.AMBIENT_INTENSITY
                    config.focusMode = Config.FocusMode.AUTO
                },
                onSessionFailed = { error ->
                    viewModel.observeZone(sessionId, null)
                    arFailure = error.message ?: "ARCore could not start."
                },
                onSessionPaused = {
                    wasInside = false
                    viewModel.observeZone(sessionId, null)
                },
                onSessionUpdated = { _, frame ->
                    val cameraTracking = frame.camera.trackingState == TrackingState.TRACKING &&
                        frame.timestamp != 0L
                    if (editing && cameraTracking) {
                        val tap = pendingTap
                        pendingTap = null
                        if (tap != null) {
                            val hit = frame.hitTest(tap.x, tap.y).firstOrNull { result ->
                                val plane = result.trackable as? Plane
                                plane != null &&
                                    plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                                    plane.trackingState == TrackingState.TRACKING &&
                                    plane.isPoseInPolygon(result.hitPose)
                            }
                            hit?.let { runCatching { it.createAnchor() }.getOrNull() }?.let {
                                anchor?.detach()
                                anchor = it
                            }
                        }
                    }
                    val currentAnchor = anchor
                    tracking = cameraTracking && currentAnchor?.trackingState == TrackingState.TRACKING
                    if (!editing) {
                        val inside = if (tracking && currentAnchor != null) {
                            val halfAngle = Math.toRadians(zoneRotation.toDouble()) / 2.0
                            val rotation = Pose.makeRotation(0f, sin(halfAngle).toFloat(), 0f, cos(halfAngle).toFloat())
                            val local = currentAnchor.pose.compose(rotation).inverse().compose(frame.camera.pose)
                            ZoneBoundary.contains(local.tx(), local.ty(), local.tz(), zoneScale, wasInside)
                        } else null
                        wasInside = inside == true
                        viewModel.observeZone(sessionId, inside)
                    }
                },
                onTouchEvent = touch@{ event, _ ->
                    if (!editing) return@touch true
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            downX = event.x
                            downY = event.y
                            lastSpan = 0f
                            lastAngle = 0f
                            moved = false
                            multiTouch = false
                        }
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            multiTouch = true
                            lastSpan = spanOf(event)
                            lastAngle = angleOf(event)
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (event.pointerCount >= 2) {
                                multiTouch = true
                                val span = spanOf(event)
                                val angle = angleOf(event)
                                if (lastSpan > 0f) {
                                    zoneScale = (zoneScale * (span / lastSpan))
                                        .coerceIn(ZoneBoundary.MIN_SCALE, ZoneBoundary.MAX_SCALE)
                                    zoneRotation += angle - lastAngle
                                }
                                lastSpan = span
                                lastAngle = angle
                            } else if (anchor != null) {
                                val dx = event.x - downX
                                val dy = event.y - downY
                                if (hypot(dx, dy) > touchSlop) moved = true
                                val now = SystemClock.elapsedRealtime()
                                if (moved && now - lastAnchorMoveAt > 120L) {
                                    lastAnchorMoveAt = now
                                    requestPlacement(event.x, event.y)
                                }
                            }
                        }
                        MotionEvent.ACTION_POINTER_UP -> {
                            lastSpan = 0f
                            lastAngle = 0f
                        }
                        MotionEvent.ACTION_UP -> {
                            val dx = event.x - downX
                            val dy = event.y - downY
                            if (!moved && !multiTouch && hypot(dx, dy) < touchSlop) {
                                requestPlacement(event.x, event.y)
                            }
                        }
                    }
                    true
                },
            ) {
                val fillMaterial = remember(materialLoader) {
                    materialLoader.createColorInstance(
                        color = Color(0x331D5BFF),
                        metallic = 0f,
                        roughness = 0.42f,
                        reflectance = 0.15f,
                    )
                }
                val edgeMaterial = remember(materialLoader) {
                    materialLoader.createUnlitColorInstance(Color(0xFF4D8DFF))
                }
                val glowMaterial = remember(materialLoader) {
                    materialLoader.createUnlitColorInstance(Color(0xCC7FE9FF))
                }
                val pulseTransition = rememberInfiniteTransition(label = "zone-pulse")
                val pulse by pulseTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.025f,
                    animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
                    label = "pulse-scale",
                )

                anchor?.let { currentAnchor ->
                    AnchorNode(anchor = currentAnchor) {
                        Node(
                            rotation = Rotation(y = zoneRotation),
                            scale = Scale(zoneScale),
                        ) {
                            FocusZoneGeometry(
                                fill = fillMaterial,
                                edge = edgeMaterial,
                                glow = glowMaterial,
                                pulse = pulse,
                            )
                        }
                    }
                }
            }

            if (!editing) return@Box

            // Top scrim and controls.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xCC05070B), Color(0x0005070B)),
                        ),
                    ),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .background(Color(0xCC121722), CircleShape)
                            .border(1.dp, Color(0x22FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        TextButton(onClick = viewModel::cancelSession) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = FocusText)
                        }
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "STEP 1 OF 2",
                            color = FocusBlueBright,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.8.sp,
                        )
                        Text(
                            text = "Place the zone",
                            color = FocusText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    InfoPill(text = "AR", tint = FocusCyan)
                }

                Spacer(Modifier.weight(1f))

                if (anchor == null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            modifier = Modifier
                                .background(Color(0xCC121722), RoundedCornerShape(20.dp))
                                .border(1.dp, Color(0x22386FFF), RoundedCornerShape(20.dp))
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Rounded.ViewInAr,
                                contentDescription = null,
                                tint = FocusBlueBright,
                                modifier = Modifier.size(26.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Move slowly and tap a flat surface",
                                color = FocusText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "A glowing rectangle will anchor to the real world.",
                                color = FocusTextMuted,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArControl(
                            icon = Icons.Rounded.Remove,
                            label = "Smaller",
                            onClick = { zoneScale = (zoneScale - 0.12f).coerceAtLeast(ZoneBoundary.MIN_SCALE) },
                        )
                        ArControl(
                            icon = Icons.Rounded.Add,
                            label = "Bigger",
                            onClick = { zoneScale = (zoneScale + 0.12f).coerceAtMost(ZoneBoundary.MAX_SCALE) },
                        )
                        ArControl(
                            icon = Icons.Rounded.RotateRight,
                            label = "Rotate",
                            onClick = { zoneRotation += 15f },
                        )
                        ArControl(
                            icon = Icons.Rounded.Refresh,
                            label = "Reset",
                            onClick = {
                                pendingTap = null
                                anchor?.detach()
                                anchor = null
                                zoneScale = 1f
                                zoneRotation = 0f
                            },
                        )                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "${(ZONE_WIDTH * zoneScale * 100).roundToInt()} × " +
                            "${(ZONE_DEPTH * zoneScale * 100).roundToInt()} × " +
                            "${(ZONE_HEIGHT * zoneScale * 100).roundToInt()} cm\n" +
                            "Drag to move · pinch to resize · twist to rotate",
                        color = FocusTextFaint,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(14.dp))
                }

                Column(Modifier.padding(horizontal = 20.dp)) {
                    PrimaryAction(
                        text = when {
                            anchor == null -> "Tap a surface to place the zone"
                            !tracking -> "Waiting for tracking"
                            else -> "Confirm zone placement"
                        },
                        icon = Icons.Rounded.Check,
                        enabled = tracking,
                        onClick = onConfirm,
                    )
                    Spacer(Modifier.height(8.dp))
                    SecondaryAction(
                        text = "Continue without AR",
                        icon = Icons.Rounded.CameraAlt,
                        onClick = viewModel::beginWithoutAr,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun RowScope.ArControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .background(Color(0xCC121722), RoundedCornerShape(16.dp))
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TextButton(onClick = onClick, modifier = Modifier.size(38.dp)) {
            Icon(icon, contentDescription = label, tint = FocusBlueBright, modifier = Modifier.size(20.dp))
        }
        Text(label, color = FocusTextFaint, fontSize = 9.sp)
    }
}

@Composable
private fun ArFallback(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(92.dp)
                .background(Color(0x1F2F6BFF), CircleShape)
                .border(1.dp, Color(0x44386FFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.CameraAlt,
                contentDescription = null,
                tint = FocusBlueBright,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = title,
            color = FocusText,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = body,
            color = FocusTextMuted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(30.dp))
        PrimaryAction(text = primaryLabel, onClick = onPrimary)
        Spacer(Modifier.height(10.dp))
        SecondaryAction(text = secondaryLabel, onClick = onSecondary)
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onCancel) {
            Text("Cancel session", color = FocusTextFaint, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NodeScope.FocusZoneGeometry(
    fill: MaterialInstance,
    edge: MaterialInstance,
    glow: MaterialInstance,
    pulse: Float,
) {
    // Translucent floor.
    PlaneNode(
        size = NodeSize(ZONE_WIDTH, ZONE_DEPTH),
        normal = Direction(y = 1f),
        materialInstance = fill,
        position = Position(y = 0.002f),
    )
    // Edge rails.
    CubeNode(
        size = NodeSize(ZONE_WIDTH, 0.004f, 0.018f),
        materialInstance = edge,
        position = Position(z = ZONE_DEPTH / 2f, y = 0.006f),
    )
    CubeNode(
        size = NodeSize(ZONE_WIDTH, 0.004f, 0.018f),
        materialInstance = edge,
        position = Position(z = -ZONE_DEPTH / 2f, y = 0.006f),
    )
    CubeNode(
        size = NodeSize(0.018f, 0.004f, ZONE_DEPTH),
        materialInstance = edge,
        position = Position(x = ZONE_WIDTH / 2f, y = 0.006f),
    )
    CubeNode(
        size = NodeSize(0.018f, 0.004f, ZONE_DEPTH),
        materialInstance = edge,
        position = Position(x = -ZONE_WIDTH / 2f, y = 0.006f),
    )
    // Corner posts.
    listOf(
        1f to 1f,
        1f to -1f,
        -1f to 1f,
        -1f to -1f,
    ).forEach { (sx, sz) ->
        CubeNode(
            size = NodeSize(0.006f, ZONE_HEIGHT, 0.006f),
            materialInstance = glow,
            position = Position(
                x = sx * ZONE_WIDTH / 2f,
                y = ZONE_HEIGHT / 2,
                z = sz * ZONE_DEPTH / 2f,
            ),
        )
    }
    listOf(-1f, 1f).forEach { side ->
        CubeNode(
            size = NodeSize(ZONE_WIDTH, 0.003f, 0.003f),
            materialInstance = glow,
            position = Position(y = ZONE_HEIGHT, z = side * ZONE_DEPTH / 2),
        )
        CubeNode(
            size = NodeSize(0.003f, 0.003f, ZONE_DEPTH),
            materialInstance = glow,
            position = Position(x = side * ZONE_WIDTH / 2, y = ZONE_HEIGHT),
        )
    }
    // Grid floor.
    for (step in -3..3) {
        val x = step * (ZONE_WIDTH / 7f)
        CubeNode(
            size = NodeSize(0.0035f, 0.001f, ZONE_DEPTH),
            materialInstance = edge,
            position = Position(x = x, y = 0.0035f),
        )
    }
    for (step in -2..2) {
        val z = step * (ZONE_DEPTH / 5f)
        CubeNode(
            size = NodeSize(ZONE_WIDTH, 0.001f, 0.0035f),
            materialInstance = edge,
            position = Position(z = z, y = 0.0035f),
        )
    }
    // Center beacon ring.
    TorusNode(
        majorRadius = 0.065f,
        minorRadius = 0.002f,
        materialInstance = glow,
        position = Position(y = 0.008f),
        scale = Scale(pulse),
    )
    // Floating lock.
    CubeNode(
        size = NodeSize(0.105f, 0.075f, 0.032f),
        materialInstance = edge,
        position = Position(y = 0.13f),
    )
    TorusNode(
        majorRadius = 0.048f,
        minorRadius = 0.008f,
        materialInstance = glow,
        rotation = Rotation(x = 90f),
        position = Position(y = 0.19f),
    )
}

private fun spanOf(event: MotionEvent): Float {
    if (event.pointerCount < 2) return 0f
    return hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
}

private fun angleOf(event: MotionEvent): Float {
    if (event.pointerCount < 2) return 0f
    return Math.toDegrees(
        atan2(
            (event.getY(1) - event.getY(0)).toDouble(),
            (event.getX(1) - event.getX(0)).toDouble(),
        ),
    ).toFloat()
}
