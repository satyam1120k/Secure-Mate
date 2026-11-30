package com.example.securemate.security.device

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.ChecklistStatus
import com.example.securemate.domain.model.DeviceSecurityInfo
import com.example.securemate.domain.model.SecurityChecklistItem
import com.example.securemate.security.permissions.PermissionAnalyzer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeviceSecurityInspector(private val context: Context) {

    private val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    private val devicePolicyManager = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    private val packageManager = context.packageManager

    companion object {
        private val KNOWN_ROOT_AND_HOOK_PACKAGES = mapOf(
            "com.topjohnwu.magisk" to "Magisk root manager installed",
            "io.github.vvb2060.magisk" to "Magisk Alpha/Delta installed",
            "me.weishu.kernelsu" to "KernelSU root manager installed",
            "me.bmax.apatch" to "APatch root manager installed",
            "eu.chainfire.supersu" to "SuperSU root manager installed",
            "com.koushikdutta.superuser" to "Superuser app installed",
            "com.noshufou.android.su" to "Legacy SU manager installed",
            "org.lsposed.manager" to "LSPosed hooking framework installed",
            "de.robv.android.xposed.installer" to "Xposed framework installed"
        )
    }

    fun inspectDevice(scannedApps: List<AppSecurityInfo> = emptyList()): DeviceSecurityInfo {
        val androidVersion = Build.VERSION.RELEASE ?: "Unknown"
        val apiLevel = Build.VERSION.SDK_INT
        val securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH ?: "Not Reported"
        } else {
            "Not Available"
        }
        val deviceModel = Build.MODEL ?: "Unknown Device"
        val manufacturer = Build.MANUFACTURER ?: "Android"
        val buildType = Build.TYPE ?: "user"
        val buildFingerprint = Build.FINGERPRINT ?: ""

        val patchAgeDays = calculatePatchAgeDays(securityPatch)

        val isDeviceSecure = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            keyguardManager?.isDeviceSecure ?: false
        } else {
            keyguardManager?.isKeyguardSecure ?: false
        }
        val isKeyguardSecure = keyguardManager?.isKeyguardSecure ?: false

        // Storage Encryption
        val (encryptionStatus, isEncrypted) = inspectStorageEncryption()

        // SELinux & Verified Boot / Bootloader
        val (seLinuxStatus, isSeLinuxPermissive) = inspectSeLinux()
        val verifiedBootState = readSystemProperty("ro.boot.verifiedbootstate").ifBlank { "Not Reported" }
        val flashLockedRaw = readSystemProperty("ro.boot.flash.locked")
        val bootloaderLocked = when (flashLockedRaw) {
            "1" -> "Locked"
            "0" -> "Unlocked"
            else -> "Not Reported"
        }

        // Developer / ADB / Attack Surface
        val isDevOptions = getGlobalInt(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
        val isAdb = getGlobalInt(Settings.Global.ADB_ENABLED, 0) != 0
        val isWirelessAdb = getGlobalInt("adb_wifi_enabled", 0) != 0
        val isStayAwake = getGlobalInt(Settings.Global.STAY_ON_WHILE_PLUGGED_IN, 0) != 0
        val isPackageVerifierEnabled = getGlobalInt("package_verifier_enable", 1) != 0

        @Suppress("DEPRECATION")
        val isLegacyUnknownSources = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            try {
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.INSTALL_NON_MARKET_APPS, 0) != 0
            } catch (_: Exception) {
                false
            }
        } else false

        val unknownSourceInstallers = scannedApps
            .filter { !it.isSystemApp && it.grantedPermissions.contains(PermissionAnalyzer.PERM_REQUEST_INSTALL_PACKAGES) }
            .map { it.appName }

        // Active Device Admins, Accessibility Services, Notification Listeners (non-system)
        val activeAdmins = queryNonSystemDeviceAdmins()
        val activeAccessibility = queryNonSystemAccessibilityServices()
        val activeNotifListeners = queryNonSystemNotificationListeners()

        // Network Security Posture
        val (networkTransport, isVpnActive, httpProxy) = inspectNetworkPosture()
        val privateDnsMode = inspectPrivateDnsMode()

        // Root, Tamper & Hooking Heuristics
        val rootIndicators = checkRootAndIntegrityHeuristics(
            scannedApps = scannedApps,
            isSeLinuxPermissive = isSeLinuxPermissive,
            bootloaderLocked = bootloaderLocked,
            verifiedBootState = verifiedBootState
        )

        val playProtectStatusNote = if (isPackageVerifierEnabled) {
            "App verification (Play Protect package verifier) is enabled in system settings. Google Play Protect's real-time cloud signature database is managed privately by Google Play Services."
        } else {
            "Warning: System package verifier appears disabled. Re-enable Google Play Protect in Google Play Store -> Play Protect."
        }

        return DeviceSecurityInfo(
            androidVersion = androidVersion,
            apiLevel = apiLevel,
            securityPatch = securityPatch,
            patchAgeDays = patchAgeDays,
            deviceModel = deviceModel,
            manufacturer = manufacturer,
            buildType = buildType,
            buildFingerprint = buildFingerprint,
            isDeviceSecure = isDeviceSecure,
            isKeyguardSecure = isKeyguardSecure,
            storageEncryptionStatus = encryptionStatus,
            isStorageEncrypted = isEncrypted,
            seLinuxStatus = seLinuxStatus,
            isSeLinuxPermissive = isSeLinuxPermissive,
            verifiedBootState = verifiedBootState,
            bootloaderLocked = bootloaderLocked,
            isDeveloperOptionsEnabled = isDevOptions,
            isAdbEnabled = isAdb,
            isWirelessAdbEnabled = isWirelessAdb,
            isStayAwakeEnabled = isStayAwake,
            isPackageVerifierEnabled = isPackageVerifierEnabled,
            isLegacyUnknownSourcesEnabled = isLegacyUnknownSources,
            unknownSourcesInstallers = unknownSourceInstallers,
            activeDeviceAdmins = activeAdmins,
            activeAccessibilityServices = activeAccessibility,
            activeNotificationListeners = activeNotifListeners,
            isVpnActive = isVpnActive,
            privateDnsMode = privateDnsMode,
            httpProxyConfigured = httpProxy,
            networkTransport = networkTransport,
            rootIndicatorsDetected = rootIndicators.isNotEmpty(),
            rootIndicatorsList = rootIndicators,
            playProtectNote = playProtectStatusNote
        )
    }

    fun generateSecurityChecklist(info: DeviceSecurityInfo): List<SecurityChecklistItem> {
        val list = mutableListOf<SecurityChecklistItem>()

        // 1. Screen Lock & Biometrics
        list.add(
            SecurityChecklistItem(
                id = "screen_lock",
                title = "Screen Lock & Biometrics",
                category = "Access Control",
                status = if (info.isKeyguardSecure) ChecklistStatus.PASSED else ChecklistStatus.FAILED,
                statusText = if (info.isKeyguardSecure) "Enabled (PIN/Pattern/Biometrics)" else "Disabled (Device Unlocked)",
                explanation = "A secured lock screen encrypts cryptographic keystore entries and prevents unauthorized physical access.",
                recommendedAction = if (info.isKeyguardSecure) "Maintain a strong PIN, password, or biometric authentication."
                else "Set up a lock screen PIN, password, or biometric unlock in Device Settings.",
                intentAction = Settings.ACTION_SECURITY_SETTINGS
            )
        )

        // 2. Storage Encryption
        list.add(
            SecurityChecklistItem(
                id = "storage_encryption",
                title = "Device Storage Encryption",
                category = "Data Protection",
                status = if (info.isStorageEncrypted) ChecklistStatus.PASSED else ChecklistStatus.FAILED,
                statusText = info.storageEncryptionStatus,
                explanation = "File-based or full-disk encryption protects app data, messages, and photos if your phone is lost or stolen.",
                recommendedAction = if (info.isStorageEncrypted) "Device storage encryption is active." else "Enable device encryption in Security Settings.",
                intentAction = Settings.ACTION_SECURITY_SETTINGS
            )
        )

        // 3. Hardware Keystore / Device Security
        list.add(
            SecurityChecklistItem(
                id = "device_keystore",
                title = "Hardware Keystore Encryption",
                category = "Hardware Security",
                status = if (info.isDeviceSecure) ChecklistStatus.PASSED else ChecklistStatus.WARNING,
                statusText = if (info.isDeviceSecure) "Secured by Hardware Keyguard" else "Keystore Unlocked",
                explanation = "Android Keystore protects authentication keys inside an isolated hardware environment (TEE / StrongBox).",
                recommendedAction = "Ensure lock screen is armed so cryptographic keys require user authentication.",
                intentAction = Settings.ACTION_SECURITY_SETTINGS
            )
        )

        // 4. SELinux & System Integrity
        list.add(
            SecurityChecklistItem(
                id = "root_integrity",
                title = "OS Integrity, SELinux & Root Checks",
                category = "System Integrity",
                status = when {
                    info.isSeLinuxPermissive -> ChecklistStatus.FAILED
                    info.rootIndicatorsDetected -> ChecklistStatus.WARNING
                    else -> ChecklistStatus.PASSED
                },
                statusText = "SELinux: ${info.seLinuxStatus} | Build: ${info.buildType}",
                explanation = if (info.rootIndicatorsDetected)
                    "Detected integrity indicators: ${info.rootIndicatorsList.joinToString(", ")}."
                else "No SU binaries, root managers, or permissive SELinux indicators detected.",
                recommendedAction = if (info.rootIndicatorsDetected || info.isSeLinuxPermissive)
                    "Verify bootloader/OS integrity and remove untrusted superuser or hooking tools."
                else "OS integrity controls are intact."
            )
        )

        // 5. Security Patch Level
        val patchStatus = when {
            info.patchAgeDays == null -> ChecklistStatus.INFO
            info.patchAgeDays < 90 -> ChecklistStatus.PASSED
            info.patchAgeDays < 180 -> ChecklistStatus.WARNING
            else -> ChecklistStatus.FAILED
        }
        list.add(
            SecurityChecklistItem(
                id = "security_patch",
                title = "System Security Updates",
                category = "System Integrity",
                status = patchStatus,
                statusText = "Patch Level: ${info.securityPatch}",
                explanation = "Regular monthly security bulletins patch known privilege escalation and remote code execution vulnerabilities.",
                recommendedAction = if (patchStatus == ChecklistStatus.PASSED) "Device is up-to-date." else "Check for system updates in System Settings.",
                intentAction = Settings.ACTION_SYSTEM_UPDATE_SETTINGS
            )
        )

        // 6. Unknown Sources & Package Verification
        val unknownAppsCount = info.unknownSourcesInstallers.size
        list.add(
            SecurityChecklistItem(
                id = "unknown_sources",
                title = "Unknown App Installation & Play Protect",
                category = "Malware Defense",
                status = when {
                    !info.isPackageVerifierEnabled -> ChecklistStatus.FAILED
                    info.isLegacyUnknownSourcesEnabled || unknownAppsCount > 0 -> ChecklistStatus.WARNING
                    else -> ChecklistStatus.PASSED
                },
                statusText = if (unknownAppsCount > 0) "$unknownAppsCount user app(s) allowed to install APKs"
                else if (info.isPackageVerifierEnabled) "Restricted & Verifier Active" else "Package Verifier Disabled",
                explanation = "Apps allowed to install unknown APKs can silently prompt or drop malicious software outside Google Play Store.",
                recommendedAction = if (unknownAppsCount > 0)
                    "Review 'Install unknown apps' permission for: ${info.unknownSourcesInstallers.joinToString(", ")}."
                else "Keep Play Protect active and avoid granting APK install permission to browsers or messaging apps.",
                intentAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES else Settings.ACTION_SECURITY_SETTINGS
            )
        )

        // 7. Privileged Device Monitors (Accessibility / Admin / Notification Listeners)
        val totalPrivileged = info.activeAccessibilityServices.size +
            info.activeDeviceAdmins.size +
            info.activeNotificationListeners.size
        list.add(
            SecurityChecklistItem(
                id = "privileged_services",
                title = "Active Accessibility, Admin & Notification Listeners",
                category = "Privilege Escalation",
                status = if (totalPrivileged == 0) ChecklistStatus.PASSED else ChecklistStatus.WARNING,
                statusText = if (totalPrivileged == 0) "No third-party privileged services active"
                else "${info.activeAccessibilityServices.size} Accessibility, ${info.activeDeviceAdmins.size} Admin, ${info.activeNotificationListeners.size} Notification listener(s)",
                explanation = "Third-party Accessibility Services, Device Admins, and Notification Listeners can read screens/OTPs or block uninstallation.",
                recommendedAction = if (totalPrivileged > 0) "Verify every active service belongs to an app you explicitly trust." else "Clean privilege posture.",
                intentAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
            )
        )

        // 8. Developer Options & Debugging (USB / Wireless ADB)
        list.add(
            SecurityChecklistItem(
                id = "usb_debugging",
                title = "Developer Options & ADB Debugging",
                category = "Attack Surface",
                status = if (!info.isAdbEnabled && !info.isWirelessAdbEnabled && !info.isDeveloperOptionsEnabled) ChecklistStatus.PASSED else ChecklistStatus.WARNING,
                statusText = when {
                    info.isAdbEnabled && info.isWirelessAdbEnabled -> "USB & Wireless ADB Active"
                    info.isAdbEnabled -> "USB Debugging (ADB) Active"
                    info.isWirelessAdbEnabled -> "Wireless Debugging Active"
                    info.isDeveloperOptionsEnabled -> "Developer Options Enabled"
                    else -> "Disabled"
                },
                explanation = "USB and Wireless debugging allow connected computers to run shell commands, read logs, and sideload APKs.",
                recommendedAction = if (info.isAdbEnabled || info.isWirelessAdbEnabled || info.isDeveloperOptionsEnabled)
                    "Disable USB/Wireless Debugging and Developer Options when not actively developing."
                else "No action needed.",
                intentAction = Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            )
        )

        // 9. Network, Private DNS & HTTP Proxy
        list.add(
            SecurityChecklistItem(
                id = "network_security",
                title = "Network, Private DNS & Proxy Posture",
                category = "Network Security",
                status = when {
                    info.httpProxyConfigured != null -> ChecklistStatus.WARNING
                    info.privateDnsMode.equals("Off", ignoreCase = true) -> ChecklistStatus.WARNING
                    else -> ChecklistStatus.PASSED
                },
                statusText = "Transport: ${info.networkTransport} | Private DNS: ${info.privateDnsMode}" +
                    if (info.httpProxyConfigured != null) " | Proxy: ${info.httpProxyConfigured}" else "",
                explanation = "Private DNS (DNS-over-TLS) prevents DNS spoofing, while unexpected HTTP proxies can intercept traffic.",
                recommendedAction = if (info.httpProxyConfigured != null) "Verify why an HTTP proxy (${info.httpProxyConfigured}) is configured on this network."
                else "Keep Private DNS set to Automatic or a trusted DoT provider.",
                intentAction = Settings.ACTION_WIRELESS_SETTINGS
            )
        )

        return list
    }

    private fun inspectStorageEncryption(): Pair<String, Boolean> {
        return try {
            when (devicePolicyManager?.storageEncryptionStatus) {
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_PER_USER -> "Encrypted (File-Based)" to true
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE -> "Encrypted (Full Disk)" to true
                DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE_DEFAULT_KEY -> "Encrypted (Default Key - Weak)" to false
                DevicePolicyManager.ENCRYPTION_STATUS_INACTIVE -> "Not Encrypted" to false
                DevicePolicyManager.ENCRYPTION_STATUS_UNSUPPORTED -> "Unsupported" to false
                else -> "Encrypted (System Default)" to true
            }
        } catch (_: Exception) {
            "Encrypted (System Default)" to true
        }
    }

    private fun inspectSeLinux(): Pair<String, Boolean> {
        return try {
            val enforceFile = File("/sys/fs/selinux/enforce")
            if (enforceFile.exists() && enforceFile.canRead()) {
                val value = enforceFile.readText().trim()
                when (value) {
                    "1" -> "Enforcing" to false
                    "0" -> "Permissive (Weakened)" to true
                    else -> "Unknown ($value)" to false
                }
            } else {
                val prop = readSystemProperty("ro.boot.selinux")
                if (prop.equals("permissive", ignoreCase = true)) {
                    "Permissive (Boot Flag)" to true
                } else {
                    "Enforcing (Sandbox Protected)" to false
                }
            }
        } catch (_: Exception) {
            "Enforcing (Sandbox Protected)" to false
        }
    }

    private fun inspectNetworkPosture(): Triple<String, Boolean, String?> {
        var transport = "Disconnected"
        var vpnActive = false
        var proxyDesc: String? = null

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && connectivityManager != null) {
                val activeNetwork = connectivityManager.activeNetwork
                val caps = connectivityManager.getNetworkCapabilities(activeNetwork)
                if (caps != null) {
                    transport = when {
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                        else -> "Connected"
                    }
                    vpnActive = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                }
                val defaultProxy = connectivityManager.defaultProxy
                if (defaultProxy != null && !defaultProxy.host.isNullOrBlank()) {
                    proxyDesc = "${defaultProxy.host}:${defaultProxy.port}"
                }
            }
        } catch (_: Exception) {
        }

        if (proxyDesc == null) {
            val globalProxy = try {
                Settings.Global.getString(context.contentResolver, Settings.Global.HTTP_PROXY)
            } catch (_: Exception) {
                null
            }
            if (!globalProxy.isNullOrBlank() && globalProxy != ":0") {
                proxyDesc = globalProxy
            }
        }

        return Triple(transport, vpnActive, proxyDesc)
    }

    private fun inspectPrivateDnsMode(): String {
        return try {
            val mode = Settings.Global.getString(context.contentResolver, "private_dns_mode")
            val specifier = Settings.Global.getString(context.contentResolver, "private_dns_specifier")
            when (mode?.lowercase(Locale.US)) {
                "hostname" -> if (!specifier.isNullOrBlank()) "Strict ($specifier)" else "Strict"
                "opportunistic" -> "Automatic"
                "off" -> "Off"
                null -> "Automatic"
                else -> mode
            }
        } catch (_: Exception) {
            "Automatic"
        }
    }

    private fun queryNonSystemDeviceAdmins(): List<String> {
        return try {
            val admins = devicePolicyManager?.activeAdmins ?: return emptyList()
            admins.mapNotNull { component ->
                val pkg = component.packageName
                if (isNonSystemPackage(pkg)) resolveAppLabel(pkg) else null
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun queryNonSystemAccessibilityServices(): List<String> {
        return try {
            val services = accessibilityManager
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?: return emptyList()
            services.mapNotNull { info ->
                val pkg = info.resolveInfo?.serviceInfo?.packageName ?: return@mapNotNull null
                if (isNonSystemPackage(pkg)) resolveAppLabel(pkg) else null
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun queryNonSystemNotificationListeners(): List<String> {
        return try {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return emptyList()
            flat.split(":")
                .mapNotNull { ComponentName.unflattenFromString(it.trim())?.packageName }
                .filter { isNonSystemPackage(it) }
                .map { resolveAppLabel(it) }
                .distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun isNonSystemPackage(packageName: String): Boolean {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveAppLabel(packageName: String): String {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName
        }
    }

    private fun getGlobalInt(key: String, defaultValue: Int): Int {
        return try {
            Settings.Global.getInt(context.contentResolver, key, defaultValue)
        } catch (_: Exception) {
            defaultValue
        }
    }

    @SuppressLint("PrivateApi")
    private fun readSystemProperty(key: String): String {
        return try {
            val clazz = Class.forName("android.os.SystemProperties")
            val method = clazz.getMethod("get", String::class.java, String::class.java)
            (method.invoke(null, key, "") as? String)?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun calculatePatchAgeDays(patchString: String): Long? {
        return try {
            val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val patchDate = format.parse(patchString) ?: return null
            val now = Date()
            val diff = now.time - patchDate.time
            TimeUnit.MILLISECONDS.toDays(diff)
        } catch (_: Exception) {
            null
        }
    }

    private fun checkRootAndIntegrityHeuristics(
        scannedApps: List<AppSecurityInfo>,
        isSeLinuxPermissive: Boolean,
        bootloaderLocked: String,
        verifiedBootState: String
    ): List<String> {
        val detected = mutableListOf<String>()

        // 1. SU & Magisk/Frida binaries
        val rootPaths = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/vendor/bin/su",
            "/system/sd/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/local/su",
            "/sbin/.magisk",
            "/data/adb/magisk",
            "/data/adb/ksu",
            "/data/adb/ap",
            "/system/app/Superuser.apk"
        )
        for (path in rootPaths) {
            try {
                if (File(path).exists()) {
                    detected.add("Root artifact present at $path")
                }
            } catch (_: Exception) {
            }
        }

        // 2. Installed Root / Hooking Manager Packages
        val installedPkgNames = scannedApps.map { it.packageName }.toSet()
        for ((pkg, description) in KNOWN_ROOT_AND_HOOK_PACKAGES) {
            if (installedPkgNames.contains(pkg)) {
                detected.add(description)
            } else {
                try {
                    packageManager.getPackageInfo(pkg, 0)
                    detected.add(description)
                } catch (_: Exception) {
                }
            }
        }

        // 3. /proc/mounts check for Magisk/KernelSU overlays
        try {
            val mountsFile = File("/proc/mounts")
            if (mountsFile.exists() && mountsFile.canRead()) {
                val content = mountsFile.readText()
                if (content.contains("magisk", ignoreCase = true) ||
                    content.contains("kernelsu", ignoreCase = true) ||
                    content.contains("apatch", ignoreCase = true)
                ) {
                    detected.add("Root filesystem overlay detected in /proc/mounts")
                }
            }
        } catch (_: Exception) {
        }

        // 4. Build tags, type, SELinux & Verified Boot
        val tags = Build.TAGS
        if (tags != null && tags.contains("test-keys")) {
            detected.add("OS compiled with test-keys signature")
        }
        if (Build.TYPE == "eng" || Build.TYPE == "userdebug") {
            detected.add("Non-production OS build type: ${Build.TYPE}")
        }
        if (readSystemProperty("ro.debuggable") == "1") {
            detected.add("Kernel/OS ro.debuggable=1")
        }
        if (isSeLinuxPermissive) {
            detected.add("SELinux is running in Permissive mode")
        }
        if (bootloaderLocked == "Unlocked" || verifiedBootState.equals("orange", ignoreCase = true)) {
            detected.add("Bootloader appears unlocked (verifiedbootstate=$verifiedBootState)")
        }

        return detected.distinct()
    }
}
