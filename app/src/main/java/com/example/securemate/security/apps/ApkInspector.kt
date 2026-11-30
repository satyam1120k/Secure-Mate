package com.example.securemate.security.apps

import com.example.securemate.domain.model.ApkInspectionResult
import java.io.File
import java.util.zip.ZipFile

/**
 * Inspects installed APK archives on-device (ZIP central directory structure)
 * to detect dynamic code payloads, native binaries, multi-dex count, and network security config
 * without requiring root access.
 */
object ApkInspector {

    private val SUSPICIOUS_PAYLOAD_REGEX = Regex(
        pattern = "^(assets|res/raw)/.+\\.(apk|dex|jar|elf|sh)$",
        option = RegexOption.IGNORE_CASE
    )
    private val DEX_REGEX = Regex("^classes\\d*\\.dex$", RegexOption.IGNORE_CASE)
    private val NATIVE_LIB_REGEX = Regex("^lib/[^/]+/.+\\.so$", RegexOption.IGNORE_CASE)

    fun inspectApk(sourceDir: String?): ApkInspectionResult {
        if (sourceDir.isNullOrBlank()) return ApkInspectionResult()

        val apkFile = File(sourceDir)
        if (!apkFile.exists() || !apkFile.isFile || !apkFile.canRead()) {
            return ApkInspectionResult()
        }

        return try {
            val sizeBytes = apkFile.length()
            var dexCount = 0
            var nativeLibCount = 0
            var hasNetworkSecurityConfig = false
            val embeddedPayloads = mutableListOf<String>()

            ZipFile(apkFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    when {
                        DEX_REGEX.matches(name) -> dexCount++
                        NATIVE_LIB_REGEX.matches(name) -> nativeLibCount++
                        name.equals("res/xml/network_security_config.xml", ignoreCase = true) -> {
                            hasNetworkSecurityConfig = true
                        }
                        SUSPICIOUS_PAYLOAD_REGEX.matches(name) -> {
                            if (embeddedPayloads.size < 10) {
                                embeddedPayloads.add(name)
                            }
                        }
                    }
                }
            }

            ApkInspectionResult(
                apkSizeBytes = sizeBytes,
                dexCount = dexCount,
                nativeLibraryCount = nativeLibCount,
                embeddedPayloads = embeddedPayloads,
                hasNetworkSecurityConfig = hasNetworkSecurityConfig,
                inspectionSucceeded = true
            )
        } catch (_: Exception) {
            ApkInspectionResult()
        }
    }
}
