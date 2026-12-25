package com.example.data

import android.os.Build
import java.util.Locale

/**
 * Lightweight runtime environment helper used to avoid unnecessary headless WebView
 * GPU/render-node initialization on software-rendered emulators.
 */
object DeviceEnv {
    fun isEmulator(): Boolean {
        val fp = Build.FINGERPRINT.orEmpty().lowercase(Locale.ROOT)
        val model = Build.MODEL.orEmpty().lowercase(Locale.ROOT)
        val hardware = Build.HARDWARE.orEmpty().lowercase(Locale.ROOT)
        val product = Build.PRODUCT.orEmpty().lowercase(Locale.ROOT)
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase(Locale.ROOT)
        return fp.startsWith("generic") ||
            fp.contains("emu64") ||
            fp.contains("sdk_gphone") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            manufacturer.contains("genymotion")
    }
}
