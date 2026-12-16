package com.example.cameraselect.capture

import kotlin.math.max
import kotlin.math.min

/**
 * Fits normalized target rectangles into a camera's advertised AF/AE region limit.
 * When there are more selected faces than slots, excess faces are merged into a
 * bounding region rather than silently dropped. This intentionally asks the camera
 * for a compromise focus zone covering every selected face.
 */
object MeteringRegionPlanner {
    fun plan(regions: List<NormalizedRectF>, maxRegions: Int): List<NormalizedRectF> {
        if (maxRegions <= 0) return emptyList()
        val valid = regions.filter { it.width > 1e-4f && it.height > 1e-4f }
        if (valid.isEmpty()) return emptyList()
        if (valid.size <= maxRegions) return valid
        if (maxRegions == 1) return listOf(union(valid))

        val result = mutableListOf<NormalizedRectF>()
        for (i in 0 until maxRegions - 1) {
            result += valid[i]
        }
        result += union(valid.subList(maxRegions - 1, valid.size))
        return result
    }

    private fun union(regions: List<NormalizedRectF>): NormalizedRectF {
        var left = regions.first().left
        var top = regions.first().top
        var right = regions.first().right
        var bottom = regions.first().bottom
        for (i in 1 until regions.size) {
            val r = regions[i]
            left = min(left, r.left)
            top = min(top, r.top)
            right = max(right, r.right)
            bottom = max(bottom, r.bottom)
        }
        return NormalizedRectF(left, top, right, bottom)
    }
}
