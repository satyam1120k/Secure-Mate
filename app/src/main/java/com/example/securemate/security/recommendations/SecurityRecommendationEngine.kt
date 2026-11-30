package com.example.securemate.security.recommendations

import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.AppVerdict
import com.example.securemate.domain.model.DeviceSecurityInfo
import com.example.securemate.domain.model.RecommendationPriority
import com.example.securemate.domain.model.SecurityRecommendation

object SecurityRecommendationEngine {

    fun generateRecommendations(
        apps: List<AppSecurityInfo>,
        deviceInfo: DeviceSecurityInfo
    ): List<SecurityRecommendation> {
        val recommendations = mutableListOf<SecurityRecommendation>()
        val userApps = apps.filter { !it.isSystemApp }

        // 1. Device Lock Screen (High)
        if (!deviceInfo.isKeyguardSecure) {
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_lock_screen",
                    title = "Set Up Screen Lock & Biometrics",
                    priority = RecommendationPriority.HIGH,
                    reason = "Your device currently has no screen lock or biometrics configured. Physical access exposes all data and unencrypted keystore items.",
                    action = "Open Security Settings and configure a PIN, pattern, or fingerprint.",
                    relatedScreenRoute = "checklist"
                )
            )
        }

        // 2. SELinux / Root / Storage Encryption Integrity (High)
        if (!deviceInfo.isStorageEncrypted || deviceInfo.isSeLinuxPermissive) {
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_os_integrity",
                    title = "Critical Device Integrity Issue",
                    priority = RecommendationPriority.HIGH,
                    reason = buildString {
                        if (!deviceInfo.isStorageEncrypted) append("Device storage is not encrypted (${deviceInfo.storageEncryptionStatus}). ")
                        if (deviceInfo.isSeLinuxPermissive) append("SELinux is running in Permissive mode, weakening app sandbox boundaries.")
                    }.trim(),
                    action = "Review Device Security diagnostics and restore stock OS protections.",
                    relatedScreenRoute = "device_security"
                )
            )
        }

        // 3. Harmful Applications (High)
        val harmfulApps = userApps.filter { it.verdict == AppVerdict.HARMFUL }
        if (harmfulApps.isNotEmpty()) {
            val appNames = harmfulApps.take(3).joinToString(", ") { it.appName }
            val grantedHarmfulCount = harmfulApps.sumOf { it.grantedHarmfulPermissions.size }
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_harmful_apps",
                    title = "Review ${harmfulApps.size} Harmful Application${if (harmfulApps.size > 1) "s" else ""}",
                    priority = RecommendationPriority.HIGH,
                    reason = "Harmful apps ($appNames) hold $grantedHarmfulCount granted harmful permission(s) or dangerous APK/sideload indicators.",
                    action = "Open App Security, inspect which permissions are harmful, and revoke or uninstall.",
                    relatedScreenRoute = "apps"
                )
            )
        }

        // 4. Active Privileged Services (Accessibility / Device Admin / Notification Listeners)
        val totalPrivileged = deviceInfo.activeAccessibilityServices.size +
            deviceInfo.activeDeviceAdmins.size +
            deviceInfo.activeNotificationListeners.size
        if (totalPrivileged > 0) {
            val activeNames = (deviceInfo.activeAccessibilityServices +
                deviceInfo.activeDeviceAdmins +
                deviceInfo.activeNotificationListeners).distinct().take(3).joinToString(", ")
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_privileged_services",
                    title = "Audit Active Privileged Apps ($activeNames)",
                    priority = RecommendationPriority.HIGH,
                    reason = "Third-party apps with active Accessibility, Device Admin, or Notification Listener access can read OTPs, control taps, or block uninstallation.",
                    action = "Review active services in Device Security & App Details.",
                    relatedScreenRoute = "device_security"
                )
            )
        }

        // 5. Granted SMS Access (High)
        val smsGrantedApps = userApps.filter { app ->
            app.grantedPermissions.any { it.contains("SMS") }
        }
        if (smsGrantedApps.isNotEmpty()) {
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_sms",
                    title = "Audit Granted SMS & 2FA Access",
                    priority = RecommendationPriority.HIGH,
                    reason = "${smsGrantedApps.size} user app(s) actively hold granted SMS permissions, which can read or intercept verification codes.",
                    action = "Ensure only your primary SMS messaging app has SMS access.",
                    relatedScreenRoute = "permissions"
                )
            )
        }

        // 6. Sideloaded Apps & Unknown Installers (Medium)
        val sideloadedApps = userApps.filter { it.isSideloaded }
        if (sideloadedApps.isNotEmpty() || deviceInfo.unknownSourcesInstallers.isNotEmpty()) {
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_sideloaded",
                    title = "Verify ${sideloadedApps.size} Sideloaded App(s)",
                    priority = RecommendationPriority.MEDIUM,
                    reason = "Apps installed outside Google Play or trusted OEM stores bypass automated Play Store security vetting.",
                    action = "Verify origin of sideloaded apps and disable 'Install unknown apps' for unused installers.",
                    relatedScreenRoute = "apps"
                )
            )
        }

        // 7. USB / Wireless Debugging & Developer Options (Medium)
        if (deviceInfo.isAdbEnabled || deviceInfo.isWirelessAdbEnabled || deviceInfo.isDeveloperOptionsEnabled) {
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_dev_options",
                    title = "Disable ADB Debugging & Dev Options",
                    priority = RecommendationPriority.MEDIUM,
                    reason = "USB/Wireless debugging permits command execution and APK installation from connected computers.",
                    action = "Turn off USB/Wireless Debugging in Developer Options when not testing.",
                    relatedScreenRoute = "device_security"
                )
            )
        }

        // 8. Security Patch Update (Medium / High)
        val patchAge = deviceInfo.patchAgeDays
        if (patchAge != null && patchAge > 90) {
            val priority = if (patchAge > 180) RecommendationPriority.HIGH else RecommendationPriority.MEDIUM
            recommendations.add(
                SecurityRecommendation(
                    id = "rec_patch_update",
                    title = "Install Latest Android Security Update",
                    priority = priority,
                    reason = "Last security patch was issued $patchAge days ago (${deviceInfo.securityPatch}). Known OS vulnerabilities may remain unpatched.",
                    action = "Check for system updates in Device Settings.",
                    relatedScreenRoute = "checklist"
                )
            )
        }

        // 9. General Hygiene Baseline (Low)
        recommendations.add(
            SecurityRecommendation(
                id = "rec_passwords",
                title = "Verify Password Hygiene & Complexity",
                priority = RecommendationPriority.LOW,
                reason = "Credential stuffing and weak passwords remain the top vector for personal account breaches.",
                action = "Use the Password Strength Tool to evaluate and generate high-entropy passwords.",
                relatedScreenRoute = "passwords"
            )
        )

        return recommendations.sortedBy { it.priority }
    }
}
