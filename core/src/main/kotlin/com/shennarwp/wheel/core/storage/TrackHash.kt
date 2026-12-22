package com.shennarwp.wheel.core.storage

import com.shennarwp.wheel.core.model.TrackPoint
import java.security.MessageDigest
import java.util.Locale

object TrackHash {
    fun compute(points: List<TrackPoint>): String {
        val canonical = buildString {
            for (point in points) {
                append(point.timestampMs)
                append('|')
                append(String.format(Locale.ROOT, "%.6f", point.lat))
                append('|')
                append(String.format(Locale.ROOT, "%.6f", point.lng))
                append('\n')
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> String.format(Locale.ROOT, "%02x", byte) }
    }
}
