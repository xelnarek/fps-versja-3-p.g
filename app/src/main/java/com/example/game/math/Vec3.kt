package com.example.game.math

import kotlin.math.sqrt

/**
 * Zero-allocation mutable 3D vector for the real-time combat loop.
 */
class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz
        return this
    }

    fun set(other: Vec3): Vec3 {
        x = other.x; y = other.y; z = other.z
        return this
    }

    fun addScaled(dir: Vec3, scale: Float): Vec3 {
        x += dir.x * scale
        y += dir.y * scale
        z += dir.z * scale
        return this
    }

    fun lengthSq(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSq())

    fun normalize(): Vec3 {
        val len = length()
        if (len > 1e-6f) {
            val inv = 1f / len
            x *= inv; y *= inv; z *= inv
        }
        return this
    }

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun distanceSqTo(other: Vec3): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return dx * dx + dy * dy + dz * dz
    }

    fun distanceSqTo(ox: Float, oy: Float, oz: Float): Float {
        val dx = x - ox
        val dy = y - oy
        val dz = z - oz
        return dx * dx + dy * dy + dz * dz
    }

    companion object {
        /**
         * Squared shortest distance from point P(px, py, pz) to segment AB.
         * Used for swept projectile-vs-sphere collision detection (zero tunneling).
         */
        fun segmentToPointDistSq(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            px: Float, py: Float, pz: Float
        ): Float {
            val abx = bx - ax
            val aby = by - ay
            val abz = bz - az
            val apx = px - ax
            val apy = py - ay
            val apz = pz - az
            val abLenSq = abx * abx + aby * aby + abz * abz
            if (abLenSq < 1e-8f) {
                return apx * apx + apy * apy + apz * apz
            }
            var t = (apx * abx + apy * aby + apz * abz) / abLenSq
            if (t < 0f) t = 0f else if (t > 1f) t = 1f
            val cx = ax + abx * t - px
            val cy = ay + aby * t - py
            val cz = az + abz * t - pz
            return cx * cx + cy * cy + cz * cz
        }
    }
}
