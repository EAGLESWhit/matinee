package com.matinee.tv.data.easynews

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

interface CodecCapabilityProvider {
    fun hasHardwareAv1Decoder(): Boolean
}

class DeviceCodecCapabilities : CodecCapabilityProvider {

    private val cachedHardwareAv1: Boolean by lazy {
        detectHardwareDecoder("video/av01")
    }

    override fun hasHardwareAv1Decoder(): Boolean = cachedHardwareAv1

    private fun detectHardwareDecoder(mimeType: String): Boolean {
        return try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            codecList.codecInfos.any { info ->
                !info.isEncoder &&
                    info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } &&
                    isHardwareCodec(info)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isHardwareCodec(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return info.isHardwareAccelerated && !info.isSoftwareOnly
        }
        val name = info.name.lowercase()
        return !name.startsWith("omx.google.") &&
            !name.startsWith("c2.android.") &&
            !name.contains("sw")
    }
}
