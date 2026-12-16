package com.example.cameraselect.capture

import android.graphics.Matrix
import android.graphics.Rect
import android.hardware.camera2.params.MeteringRectangle
import kotlin.math.abs

/**
 * Pure 2D affine matrix `x' = a*x + b*y + tx`, `y' = c*x + d*y + ty`.
 * Kept free of `android.graphics.Matrix` math so coordinate mapping can be
 * thoroughly verified in JVM unit tests.
 */
data class AffineTransform2D(
    val a: Float,
    val b: Float,
    val tx: Float,
    val c: Float,
    val d: Float,
    val ty: Float
) {
    fun mapPoint(x: Float, y: Float): Pair<Float, Float> =
        (a * x + b * y + tx) to (c * x + d * y + ty)

    fun invert(): AffineTransform2D? {
        val det = a * d - b * c
        if (abs(det) < 1e-8f) return null
        val invDet = 1f / det
        val ia = d * invDet
        val ib = -b * invDet
        val ic = -c * invDet
        val id = a * invDet
        val itx = -(ia * tx + ib * ty)
        val ity = -(ic * tx + id * ty)
        return AffineTransform2D(ia, ib, itx, ic, id, ity)
    }

    companion object {
        val IDENTITY = AffineTransform2D(1f, 0f, 0f, 0f, 1f, 0f)

        fun fromAndroidMatrix(matrix: Matrix): AffineTransform2D {
            val values = FloatArray(9)
            matrix.getValues(values)
            return AffineTransform2D(
                a = values[0],
                b = values[1],
                tx = values[2],
                c = values[3],
                d = values[4],
                ty = values[5]
            )
        }

        /**
         * Extracts the 2D affine portion of a 4x4 column-major OpenGL
         * `SurfaceTexture.getTransformMatrix` array.
         */
        fun fromSurfaceTextureMatrix(m16: FloatArray): AffineTransform2D? {
            if (m16.size < 16 || m16.all { it == 0f }) return null
            return AffineTransform2D(
                a = m16[0],
                b = m16[4],
                tx = m16[12],
                c = m16[1],
                d = m16[5],
                ty = m16[13]
            )
        }
    }
}

data class NormalizedRectF(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(x: Float, y: Float, padding: Float = 0f): Boolean =
        x >= left - padding && x <= right + padding &&
            y >= top - padding && y <= bottom + padding
}

data class NormalizedPointF(
    val x: Float,
    val y: Float
)

data class SensorBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)

    constructor(rect: Rect) : this(rect.left, rect.top, rect.right, rect.bottom)
}

/**
 * Bidirectional coordinate mapper between TextureView pixel/normalized coordinates
 * and Camera2 `SENSOR_INFO_ACTIVE_ARRAY_SIZE` coordinates.
 *
 * Accounts for:
 * - `viewTransform` (aspect-fill / letterbox scale + user mirror flip)
 * - `SurfaceTexture.getTransformMatrix` GL coordinate origin (`t_gl = 1 - y_view`)
 *   with an analytical orientation/facing fallback
 * - Camera2 HAL center-crop between `activeArray` and `previewSize`
 */
class CameraCoordinateMapper(
    val viewWidth: Int,
    val viewHeight: Int,
    val viewTransform: AffineTransform2D,
    val surfaceTextureMatrix: FloatArray?,
    val sensorOrientation: Int,
    val isFrontCamera: Boolean,
    val activeArray: SensorBounds,
    val previewWidth: Int,
    val previewHeight: Int
) {
    private val viewTransformInverse: AffineTransform2D? = viewTransform.invert()
    private val stAffine: AffineTransform2D? = surfaceTextureMatrix?.let {
        AffineTransform2D.fromSurfaceTextureMatrix(it)
    }
    private val stAffineInverse: AffineTransform2D? = stAffine?.invert()

    // Visible portion of the sensor active array corresponding to the preview stream aspect ratio.
    val visibleLeft: Float
    val visibleTop: Float
    val visibleWidth: Float
    val visibleHeight: Float

    init {
        val sensorW = activeArray.width.toFloat()
        val sensorH = activeArray.height.toFloat()
        val sensorAspect = sensorW / sensorH
        val pW = maxOf(previewWidth, previewHeight).coerceAtLeast(1).toFloat()
        val pH = minOf(previewWidth, previewHeight).coerceAtLeast(1).toFloat()
        val previewAspect = pW / pH

        if (previewAspect > sensorAspect) {
            visibleWidth = sensorW
            visibleHeight = sensorW / previewAspect
            visibleLeft = activeArray.left.toFloat()
            visibleTop = activeArray.top + (sensorH - visibleHeight) * 0.5f
        } else {
            visibleHeight = sensorH
            visibleWidth = sensorH * previewAspect
            visibleLeft = activeArray.left + (sensorW - visibleWidth) * 0.5f
            visibleTop = activeArray.top.toFloat()
        }
    }

    /**
     * Maps a tap in TextureView pixels `(viewX, viewY)` into sensor active-array
     * coordinates `(sensorX, sensorY)`, or `null` if the tap falls outside the
     * active preview area (such as letterbox bars in no-crop mode).
     */
    fun viewPointToSensor(viewX: Float, viewY: Float): Pair<Float, Float>? {
        if (viewWidth <= 0 || viewHeight <= 0) return null
        val inv = viewTransformInverse ?: return null
        val (untransformedX, untransformedY) = inv.mapPoint(viewX, viewY)
        val xNorm = untransformedX / viewWidth.toFloat()
        val yNorm = untransformedY / viewHeight.toFloat()
        if (xNorm < 0f || xNorm > 1f || yNorm < 0f || yNorm > 1f) return null

        val (uBuf, vBuf) = viewNormToBufferUv(xNorm, yNorm)
        val sx = (visibleLeft + uBuf.coerceIn(0f, 1f) * visibleWidth)
            .coerceIn(activeArray.left.toFloat(), activeArray.right.toFloat())
        val sy = (visibleTop + vBuf.coerceIn(0f, 1f) * visibleHeight)
            .coerceIn(activeArray.top.toFloat(), activeArray.bottom.toFloat())
        return sx to sy
    }

    /**
     * Maps normalized preview overlay coordinates `(normX, normY)` in `[0..1] x [0..1]`
     * into sensor active-array coordinates.
     */
    fun viewNormPointToSensor(normX: Float, normY: Float): Pair<Float, Float>? {
        if (viewWidth <= 0 || viewHeight <= 0) return null
        return viewPointToSensor(normX * viewWidth, normY * viewHeight)
    }

    /**
     * Maps a normalized view rectangle in `[0..1] x [0..1]` to an integer sensor
     * rectangle `[left, top, right, bottom]` inside `activeArray`.
     */
    fun viewNormRectToSensorBounds(rect: NormalizedRectF): SensorBounds? {
        val p1 = viewNormPointToSensor(rect.left.coerceIn(0f, 1f), rect.top.coerceIn(0f, 1f))
            ?: return null
        val p2 = viewNormPointToSensor(rect.right.coerceIn(0f, 1f), rect.bottom.coerceIn(0f, 1f))
            ?: return null

        val left = minOf(p1.first, p2.first).toInt().coerceIn(activeArray.left, activeArray.right - 1)
        val top = minOf(p1.second, p2.second).toInt().coerceIn(activeArray.top, activeArray.bottom - 1)
        val right = maxOf(p1.first, p2.first).toInt().coerceIn(left + 1, activeArray.right)
        val bottom = maxOf(p1.second, p2.second).toInt().coerceIn(top + 1, activeArray.bottom)
        return SensorBounds(left, top, right, bottom)
    }

    /**
     * Maps a sensor active-array point `(sensorX, sensorY)` into normalized
     * TextureView overlay coordinates `[0..1] x [0..1]`.
     */
    fun sensorPointToViewNorm(sensorX: Float, sensorY: Float): NormalizedPointF? {
        if (viewWidth <= 0 || viewHeight <= 0) return null
        val uBuf = (sensorX - visibleLeft) / visibleWidth
        val vBuf = (sensorY - visibleTop) / visibleHeight
        val (xNorm, yNorm) = bufferUvToViewNorm(uBuf, vBuf)
        val (viewX, viewY) = viewTransform.mapPoint(
            xNorm * viewWidth.toFloat(),
            yNorm * viewHeight.toFloat()
        )
        return NormalizedPointF(
            x = (viewX / viewWidth.toFloat()),
            y = (viewY / viewHeight.toFloat())
        )
    }

    /**
     * Maps a sensor active-array bounding box to a normalized TextureView
     * rectangle `[0..1] x [0..1]`.
     */
    fun sensorBoundsToViewNormRect(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): NormalizedRectF? {
        val p1 = sensorPointToViewNorm(left.toFloat(), top.toFloat()) ?: return null
        val p2 = sensorPointToViewNorm(right.toFloat(), bottom.toFloat()) ?: return null
        return NormalizedRectF(
            left = minOf(p1.x, p2.x),
            top = minOf(p1.y, p2.y),
            right = maxOf(p1.x, p2.x),
            bottom = maxOf(p1.y, p2.y)
        )
    }

    fun viewNormToBufferUv(xNorm: Float, yNorm: Float): Pair<Float, Float> {
        val m = surfaceTextureMatrix
        val inv = stAffineInverse
        if (m != null && m.size >= 16 && inv != null) {
            val s = xNorm
            // SurfaceTexture.getTransformMatrix expects OpenGL coordinates where t=0
            // is the bottom of the texture and t=1 is the top.
            val tGl = 1f - yNorm
            val w = m[3] * s + m[7] * tGl + m[15]
            return if (abs(w) >= 1e-6f) {
                val (u, v) = inv.mapPoint(s, tGl)
                (u / w) to (v / w)
            } else {
                analyticalViewNormToBufferUv(xNorm, yNorm)
            }
        }
        return analyticalViewNormToBufferUv(xNorm, yNorm)
    }

    fun bufferUvToViewNorm(uBuf: Float, vBuf: Float): Pair<Float, Float> {
        val affine = stAffine
        if (affine != null) {
            val (s, tGl) = affine.mapPoint(uBuf, vBuf)
            return s to (1f - tGl)
        }
        return analyticalBufferUvToViewNorm(uBuf, vBuf)
    }

    private fun analyticalViewNormToBufferUv(xNorm: Float, yNorm: Float): Pair<Float, Float> {
        val x = if (isFrontCamera) 1f - xNorm else xNorm
        val y = yNorm
        val normalizedOrientation = ((sensorOrientation % 360) + 360) % 360
        return when (normalizedOrientation) {
            90 -> y to (1f - x)
            180 -> (1f - x) to (1f - y)
            270 -> (1f - y) to x
            else -> x to y
        }
    }

    private fun analyticalBufferUvToViewNorm(uBuf: Float, vBuf: Float): Pair<Float, Float> {
        val normalizedOrientation = ((sensorOrientation % 360) + 360) % 360
        val (x, y) = when (normalizedOrientation) {
            90 -> (1f - vBuf) to uBuf
            180 -> (1f - uBuf) to (1f - vBuf)
            270 -> vBuf to (1f - uBuf)
            else -> uBuf to vBuf
        }
        return (if (isFrontCamera) 1f - x else x) to y
    }

    companion object {
        fun createMeteringRectangle(
            active: Rect,
            centerX: Float,
            centerY: Float,
            halfWidth: Int,
            halfHeight: Int = halfWidth
        ): MeteringRectangle {
            val hw = halfWidth.coerceAtLeast(1)
            val hh = halfHeight.coerceAtLeast(1)
            val maxR = maxOf(active.left, active.right - 1)
            val maxB = maxOf(active.top, active.bottom - 1)
            val left = (centerX - hw).toInt().coerceIn(active.left, maxR)
            val top = (centerY - hh).toInt().coerceIn(active.top, maxB)
            val right = (centerX + hw).toInt().coerceIn(left + 1, maxOf(left + 1, active.right))
            val bottom = (centerY + hh).toInt().coerceIn(top + 1, maxOf(top + 1, active.bottom))
            return MeteringRectangle(
                left,
                top,
                right - left,
                bottom - top,
                MeteringRectangle.METERING_WEIGHT_MAX
            )
        }

        fun createMeteringRectangle(
            active: Rect,
            bounds: SensorBounds
        ): MeteringRectangle {
            val maxR = maxOf(active.left, active.right - 1)
            val maxB = maxOf(active.top, active.bottom - 1)
            val left = bounds.left.coerceIn(active.left, maxR)
            val top = bounds.top.coerceIn(active.top, maxB)
            val right = bounds.right.coerceIn(left + 1, maxOf(left + 1, active.right))
            val bottom = bounds.bottom.coerceIn(top + 1, maxOf(top + 1, active.bottom))
            return MeteringRectangle(
                left,
                top,
                right - left,
                bottom - top,
                MeteringRectangle.METERING_WEIGHT_MAX
            )
        }

        val ZERO_METERING_REGION = arrayOf(MeteringRectangle(0, 0, 0, 0, 0))
    }
}
