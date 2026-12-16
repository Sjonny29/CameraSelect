package com.example.cameraselect.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cameraselect.capture.NormalizedPointF
import com.example.cameraselect.capture.NormalizedRectF
import com.example.cameraselect.model.AutoFocusMode
import com.example.cameraselect.model.FocusOverlayState

private val FocusYellow = Color(0xFFFFD700)
private val CandidateDashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)

@Composable
fun AutoFocusVisualOverlay(
    mode: AutoFocusMode,
    overlayState: FocusOverlayState,
    isManualFocus: Boolean,
    tapPoint: Offset?,
    isFocusLocked: State<Boolean>,
    ringScale: Animatable<Float, AnimationVector1D>,
    ringAlpha: Animatable<Float, AnimationVector1D>,
    onClearObjectTracking: () -> Unit,
    onClearFaceSelection: () -> Unit = {},
    modifier: Modifier = Modifier,
    buttonRotation: Float = 0f
) {
    if (isManualFocus) return

    Box(modifier = modifier.drawBehind {
            when (mode) {
                AutoFocusMode.NORMAL -> {
                    tapPoint?.let { point ->
                        drawTapFocusRing(
                            point = point,
                            isLocked = isFocusLocked.value,
                            scale = ringScale.value,
                            alpha = ringAlpha.value
                        )
                    }
                }

                AutoFocusMode.FACE_DETECTION -> {
                    for (face in overlayState.faces) {
                        val color = when {
                            face.isSelected && face.isPrimary -> FocusYellow
                            face.isSelected -> FocusYellow.copy(alpha = 0.85f)
                            face.isPrimary -> Color.White
                            else -> Color.White.copy(alpha = 0.40f)
                        }
                        drawCornerBrackets(
                            normRect = face.bounds,
                            color = color,
                            strokeWidth = when {
                                face.isSelected && face.isPrimary -> 2.8.dp.toPx()
                                face.isSelected -> 2.2.dp.toPx()
                                face.isPrimary -> 2.2.dp.toPx()
                                else -> 1.4.dp.toPx()
                            },
                            cornerFraction = 0.20f
                        )
                        if (face.isSelected) {
                            drawSelectionBadge(face.bounds, color)
                        }
                    }
                    tapPoint?.let { point ->
                        drawTapFocusRing(
                            point = point,
                            isLocked = isFocusLocked.value,
                            scale = ringScale.value,
                            alpha = ringAlpha.value
                        )
                    }
                }

                AutoFocusMode.EYE_TRACKING -> {
                    for (face in overlayState.faces) {
                        val color = when {
                            face.isSelected && face.isPrimary -> FocusYellow
                            face.isSelected -> FocusYellow.copy(alpha = 0.85f)
                            else -> Color.White.copy(alpha = if (face.isPrimary) 0.45f else 0.25f)
                        }
                        drawCornerBrackets(
                            normRect = face.bounds,
                            color = color,
                            strokeWidth = if (face.isSelected) 2.2.dp.toPx() else 1.4.dp.toPx(),
                            cornerFraction = 0.16f
                        )
                        if (face.isSelected) {
                            drawSelectionBadge(face.bounds, color)
                        }
                    }
                    overlayState.secondaryEye?.let { eye ->
                        drawEyeReticle(
                            eye = eye,
                            color = Color.White.copy(alpha = 0.55f),
                            radiusPx = 12.dp.toPx(),
                            isPrimary = false
                        )
                    }
                    overlayState.activeEye?.let { eye ->
                        val selectedPrimary = overlayState.faces.any { it.isSelected && it.isPrimary }
                        drawEyeReticle(
                            eye = eye,
                            color = if (overlayState.isAfLocked || selectedPrimary) FocusYellow else Color.White,
                            radiusPx = 16.dp.toPx(),
                            isPrimary = true
                        )
                    }
                    tapPoint?.let { point ->
                        drawTapFocusRing(
                            point = point,
                            isLocked = isFocusLocked.value,
                            scale = ringScale.value,
                            alpha = ringAlpha.value
                        )
                    }
                }

                AutoFocusMode.OBJECT_DETECTION -> {
                    val tracked = overlayState.trackedObject
                    if (tracked == null) {
                        for (candidate in overlayState.candidateObjects) {
                            drawCandidateObjectBox(candidate.bounds)
                        }
                    } else if (!tracked.isSearching) {
                        val color = when {
                            overlayState.isAfLocked || tracked.isFocused -> FocusYellow
                            else -> Color.White
                        }
                        drawTrackedObjectBox(
                            normRect = tracked.bounds,
                            color = color,
                            isSearching = false
                        )
                    }
                }
            }
        }) {

        if (mode == AutoFocusMode.OBJECT_DETECTION && overlayState.trackedObject != null) {
            Surface(
                onClick = onClearObjectTracking,
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.65f),
                contentColor = FocusYellow,
                border = BorderStroke(1.dp, FocusYellow.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp)
                    .rotate(buttonRotation)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = FocusYellow,
                        modifier = Modifier.size(16.dp)
                    )
                    val tracked = overlayState.trackedObject
                    Text(
                        text = if (tracked.isSearching) {
                            tracked.label?.let { "Searching for $it…" } ?: "Searching for object…"
                        } else {
                            tracked.label?.let { "Tracking $it" } ?: "Tracking object"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear tracked object",
                        tint = FocusYellow,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if ((mode == AutoFocusMode.FACE_DETECTION || mode == AutoFocusMode.EYE_TRACKING) &&
            overlayState.selectedFaceCount > 0
        ) {
            val count = overlayState.selectedFaceCount
            val searching = overlayState.missingSelectedFaceCount > 0
            Surface(
                onClick = onClearFaceSelection,
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.65f),
                contentColor = FocusYellow,
                border = BorderStroke(1.dp, FocusYellow.copy(alpha = 0.6f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp)
                    .rotate(buttonRotation)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = FocusYellow,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = buildString {
                            append(if (count == 1) "1 face selected" else "$count faces selected")
                            if (searching) append(" • searching")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear face selection",
                        tint = FocusYellow,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawSelectionBadge(normRect: NormalizedRectF, color: Color) {
    val cx = (normRect.right.coerceIn(0f, 1f) * size.width - 2.dp.toPx())
        .coerceIn(10.dp.toPx(), size.width - 10.dp.toPx())
    val cy = (normRect.top.coerceIn(0f, 1f) * size.height + 2.dp.toPx())
        .coerceIn(10.dp.toPx(), size.height - 10.dp.toPx())
    val center = Offset(cx, cy)
    drawCircle(Color.Black.copy(alpha = 0.65f), radius = 9.dp.toPx(), center = center)
    drawCircle(color, radius = 9.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
    val check = 4.dp.toPx()
    drawLine(
        color,
        Offset(cx - check, cy),
        Offset(cx - check * 0.15f, cy + check * 0.75f),
        1.8.dp.toPx(),
        StrokeCap.Round
    )
    drawLine(
        color,
        Offset(cx - check * 0.15f, cy + check * 0.75f),
        Offset(cx + check, cy - check * 0.65f),
        1.8.dp.toPx(),
        StrokeCap.Round
    )
}

private fun DrawScope.drawTapFocusRing(
    point: Offset,
    isLocked: Boolean,
    scale: Float,
    alpha: Float
) {
    if (alpha <= 0.01f) return
    val ringColor = if (isLocked) FocusYellow else Color.White
    val radius = 34.dp.toPx() * scale
    val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())
    val topLeft = Offset(point.x - radius, point.y - radius)
    val ringSize = Size(radius * 2f, radius * 2f)

    drawRoundRect(
        color = Color.Black.copy(alpha = alpha * 0.35f),
        topLeft = topLeft,
        size = ringSize,
        cornerRadius = corner,
        style = Stroke(width = 5.dp.toPx())
    )
    drawRoundRect(
        color = ringColor.copy(alpha = alpha),
        topLeft = topLeft,
        size = ringSize,
        cornerRadius = corner,
        style = Stroke(width = 2.dp.toPx())
    )
    drawCircle(
        color = ringColor.copy(alpha = alpha * 0.9f),
        radius = 2.dp.toPx(),
        center = point
    )
}

private fun DrawScope.drawCornerBrackets(
    normRect: NormalizedRectF,
    color: Color,
    strokeWidth: Float,
    cornerFraction: Float
) {
    val left = normRect.left.coerceIn(0f, 1f) * size.width
    val top = normRect.top.coerceIn(0f, 1f) * size.height
    val right = normRect.right.coerceIn(0f, 1f) * size.width
    val bottom = normRect.bottom.coerceIn(0f, 1f) * size.height
    val w = (right - left).coerceAtLeast(8f)
    val h = (bottom - top).coerceAtLeast(8f)
    val len = (minOf(w, h) * cornerFraction).coerceIn(8.dp.toPx(), 28.dp.toPx())

    val shadow = Color.Black.copy(alpha = color.alpha * 0.4f)
    for (pass in 0..1) {
        val c = if (pass == 0) shadow else color
        val sw = if (pass == 0) strokeWidth + 2.dp.toPx() else strokeWidth

        // Top-left
        drawLine(c, Offset(left, top), Offset(left + len, top), sw, StrokeCap.Round)
        drawLine(c, Offset(left, top), Offset(left, top + len), sw, StrokeCap.Round)
        // Top-right
        drawLine(c, Offset(right - len, top), Offset(right, top), sw, StrokeCap.Round)
        drawLine(c, Offset(right, top), Offset(right, top + len), sw, StrokeCap.Round)
        // Bottom-left
        drawLine(c, Offset(left, bottom - len), Offset(left, bottom), sw, StrokeCap.Round)
        drawLine(c, Offset(left, bottom), Offset(left + len, bottom), sw, StrokeCap.Round)
        // Bottom-right
        drawLine(c, Offset(right - len, bottom), Offset(right, bottom), sw, StrokeCap.Round)
        drawLine(c, Offset(right, bottom - len), Offset(right, bottom), sw, StrokeCap.Round)
    }
}

private fun DrawScope.drawEyeReticle(
    eye: NormalizedPointF,
    color: Color,
    radiusPx: Float,
    isPrimary: Boolean
) {
    val cx = eye.x.coerceIn(0f, 1f) * size.width
    val cy = eye.y.coerceIn(0f, 1f) * size.height
    val center = Offset(cx, cy)

    drawCircle(
        color = Color.Black.copy(alpha = color.alpha * 0.4f),
        radius = radiusPx,
        center = center,
        style = Stroke(width = 4.dp.toPx())
    )
    drawCircle(
        color = color,
        radius = radiusPx,
        center = center,
        style = Stroke(width = if (isPrimary) 2.dp.toPx() else 1.3.dp.toPx())
    )
    if (isPrimary) {
        val tick = radiusPx * 0.45f
        drawLine(color, Offset(cx - radiusPx - tick * 0.5f, cy), Offset(cx - radiusPx + tick * 0.4f, cy), 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(cx + radiusPx - tick * 0.4f, cy), Offset(cx + radiusPx + tick * 0.5f, cy), 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(cx, cy - radiusPx - tick * 0.5f), Offset(cx, cy - radiusPx + tick * 0.4f), 2.dp.toPx(), StrokeCap.Round)
        drawLine(color, Offset(cx, cy + radiusPx - tick * 0.4f), Offset(cx, cy + radiusPx + tick * 0.5f), 2.dp.toPx(), StrokeCap.Round)
        drawCircle(color = color, radius = 2.dp.toPx(), center = center)
    }
}

private fun DrawScope.drawCandidateObjectBox(normRect: NormalizedRectF) {
    val left = normRect.left.coerceIn(0f, 1f) * size.width
    val top = normRect.top.coerceIn(0f, 1f) * size.height
    val right = normRect.right.coerceIn(0f, 1f) * size.width
    val bottom = normRect.bottom.coerceIn(0f, 1f) * size.height
    drawRoundRect(
        color = Color.White.copy(alpha = 0.45f),
        topLeft = Offset(left, top),
        size = Size((right - left).coerceAtLeast(4f), (bottom - top).coerceAtLeast(4f)),
        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
        style = Stroke(
            width = 1.5.dp.toPx(),
            pathEffect = CandidateDashEffect
        )
    )
}

private fun DrawScope.drawTrackedObjectBox(
    normRect: NormalizedRectF,
    color: Color,
    isSearching: Boolean
) {
    val left = normRect.left.coerceIn(0f, 1f) * size.width
    val top = normRect.top.coerceIn(0f, 1f) * size.height
    val right = normRect.right.coerceIn(0f, 1f) * size.width
    val bottom = normRect.bottom.coerceIn(0f, 1f) * size.height
    val w = (right - left).coerceAtLeast(16f)
    val h = (bottom - top).coerceAtLeast(16f)

    drawRoundRect(
        color = color.copy(alpha = if (isSearching) 0.25f else 0.45f),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
        style = Stroke(width = 1.2.dp.toPx())
    )
    drawCornerBrackets(
        normRect = normRect,
        color = color,
        strokeWidth = 2.8.dp.toPx(),
        cornerFraction = 0.24f
    )
    val cx = (left + right) * 0.5f
    val cy = (top + bottom) * 0.5f
    val cross = 6.dp.toPx()
    drawLine(color, Offset(cx - cross, cy), Offset(cx + cross, cy), 1.6.dp.toPx(), StrokeCap.Round)
    drawLine(color, Offset(cx, cy - cross), Offset(cx, cy + cross), 1.6.dp.toPx(), StrokeCap.Round)
}
