package com.example.securemate.security.risk

import com.example.securemate.domain.model.ApkInspectionResult
import com.example.securemate.domain.model.AppPermissionDetail
import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.AppVerdict
import com.example.securemate.domain.model.DeviceSecurityInfo
import com.example.securemate.domain.model.PermissionHarmLevel
import com.example.securemate.domain.model.RiskLevel
import com.example.securemate.domain.model.ScoreCategoryBreakdown
import com.example.securemate.domain.model.SecurityScore
import com.example.securemate.security.permissions.PermissionAnalyzer
import kotlin.math.max
import kotlin.math.min

object SecurityRiskEngine {

    /**
     * Evaluates a single installed application using granted runtime permissions,
     * manifest flags, install source, signing certificate, exported components,
     * active special privileges, and APK binary structure.
     */
    fun evaluateAppRisk(
        packageName: String,
        appName: String,
        targetSdk: Int?,
        isSystemApp: Boolean,
        isDebuggable: Boolean,
        requestedPermissions: List<String>,
        grantedPermissions: Set<String> = emptySet(),
        permissionDetails: List<AppPermissionDetail> = emptyList(),
        isSideloaded: Boolean = false,
        installSourceLabel: String = if (isSystemApp) "Pre-installed System" else "Unknown",
        usesCleartextTraffic: Boolean = false,
        allowsBackup: Boolean = false,
        isTestOnly: Boolean = false,
        isDebugSigned: Boolean = false,
        unprotectedExportedComponents: Int = 0,
        hasActiveAccessibilityService: Boolean = false,
        hasActiveDeviceAdmin: Boolean = false,
        hasActiveNotificationListener: Boolean = false,
        apkInspection: ApkInspectionResult? = null
    ): AppRiskEvaluation {
        var score = 0
        val reasons = mutableListOf<String>()
        val dangerousPermissions = mutableListOf<String>()

        val details = if (permissionDetails.isNotEmpty()) {
            permissionDetails
        } else {
            requestedPermissions.map { perm ->
                PermissionAnalyzer.classifyPermission(
                    permission = perm,
                    isGranted = grantedPermissions.contains(perm)
                )
            }
        }

        // 1. Evaluate permissions (distinguishing actively GRANTED vs manifest-only REQUESTED)
        var ungrantedScore = 0
        for (detail in details) {
            if (detail.harmLevel == PermissionHarmLevel.SAFE || detail.riskWeight <= 0) continue

            dangerousPermissions.add(detail.permission)
            if (detail.isGranted) {
                score += detail.riskWeight
                reasons.add("Granted harmful permission: ${detail.simpleName} (+${detail.riskWeight} pts)")
            } else {
                val declaredPts = max(1, detail.riskWeight / 4)
                ungrantedScore += declaredPts
            }
        }
        val cappedUngranted = min(20, ungrantedScore)
        if (cappedUngranted > 0) {
            score += cappedUngranted
            val ungrantedCount = details.count { !it.isGranted && it.harmLevel != PermissionHarmLevel.SAFE }
            reasons.add("Declares $ungrantedCount sensitive permission(s) in manifest not currently granted (+$cappedUngranted pts)")
        }

        // 2. Active Special Privileges on Device
        if (hasActiveAccessibilityService) {
            score += 25
            reasons.add("Active Accessibility Service enabled on device (can read screen & perform taps) (+25 pts)")
        }
        if (hasActiveDeviceAdmin) {
            score += 22
            reasons.add("Active Device Administrator enabled (can lock/wipe device or block uninstall) (+22 pts)")
        }
        if (hasActiveNotificationListener) {
            score += 18
            reasons.add("Active Notification Listener enabled (can read incoming 2FA/OTP notifications) (+18 pts)")
        }

        // 3. Dangerous Permission Combinations (higher weight when actively granted)
        val effectiveSet = requestedPermissions.toSet()
        val hasMic = effectiveSet.contains("android.permission.RECORD_AUDIO")
        val hasLoc = effectiveSet.contains("android.permission.ACCESS_FINE_LOCATION") ||
            effectiveSet.contains(PermissionAnalyzer.PERM_ACCESS_BACKGROUND_LOCATION)
        val hasSms = effectiveSet.any { it.contains("SMS") }
        val hasContacts = effectiveSet.any { it.contains("CONTACTS") }
        val hasOverlay = effectiveSet.contains("android.permission.SYSTEM_ALERT_WINDOW")
        val hasInstall = effectiveSet.contains(PermissionAnalyzer.PERM_REQUEST_INSTALL_PACKAGES)
        val hasAccessibility = effectiveSet.contains(PermissionAnalyzer.PERM_BIND_ACCESSIBILITY_SERVICE)
        val hasUsageStats = effectiveSet.contains(PermissionAnalyzer.PERM_PACKAGE_USAGE_STATS)
        val hasInternet = effectiveSet.contains("android.permission.INTERNET")
        val hasCallLog = effectiveSet.contains("android.permission.READ_CALL_LOG")

        fun isGrantedAny(vararg perms: String): Boolean = perms.any { grantedPermissions.contains(it) }

        if (hasMic && hasLoc) {
            val pts = if (isGrantedAny("android.permission.RECORD_AUDIO", "android.permission.ACCESS_FINE_LOCATION", PermissionAnalyzer.PERM_ACCESS_BACKGROUND_LOCATION)) 15 else 6
            score += pts
            reasons.add("Surveillance combination: Microphone and Location access (+$pts pts)")
        }
        if (hasSms && hasContacts) {
            val pts = if (grantedPermissions.any { it.contains("SMS") || it.contains("CONTACTS") }) 15 else 6
            score += pts
            reasons.add("Credential/Phishing combination: SMS and Contacts access (+$pts pts)")
        }
        if (hasOverlay && hasInstall) {
            val pts = if (isGrantedAny("android.permission.SYSTEM_ALERT_WINDOW", PermissionAnalyzer.PERM_REQUEST_INSTALL_PACKAGES)) 20 else 10
            score += pts
            reasons.add("Dropper pattern: Screen overlay and package installation capabilities (+$pts pts)")
        }
        if (hasOverlay && (hasAccessibility || hasUsageStats)) {
            score += 18
            reasons.add("Banking trojan pattern: Screen overlay combined with Accessibility or Usage tracking (+18 pts)")
        }
        if (hasInternet && (grantedPermissions.any { it.contains("SMS") } || hasActiveNotificationListener)) {
            score += 12
            reasons.add("OTP exfiltration risk: Network access paired with granted SMS or Notification reading (+12 pts)")
        }
        if (hasInternet && hasCallLog && hasMic && isGrantedAny("android.permission.READ_CALL_LOG", "android.permission.RECORD_AUDIO")) {
            score += 10
            reasons.add("Call spyware pattern: Call log, Microphone, and Internet access (+10 pts)")
        }

        // 4. Install Source & Sideloading Verification
        if (!isSystemApp && isSideloaded) {
            score += 15
            reasons.add("Installed outside trusted app stores: $installSourceLabel (+15 pts)")
            val hasGrantedHarmful = details.any {
                it.isGranted && (it.harmLevel == PermissionHarmLevel.HARMFUL || it.harmLevel == PermissionHarmLevel.CRITICAL)
            }
            if (hasGrantedHarmful) {
                score += 12
                reasons.add("Sideloaded app holds actively granted harmful permissions (+12 pts)")
            }
        }

        // 5. APK Binary, Certificate & Component Signals
        if (isDebuggable) {
            score += 22
            reasons.add("Compiled with android:debuggable=true (allows memory inspection & code injection) (+22 pts)")
        }
        if (isDebugSigned) {
            score += 20
            reasons.add("Signed with an Android Debug certificate instead of a release key (+20 pts)")
        }
        if (isTestOnly) {
            score += 10
            reasons.add("Marked android:testOnly=true (development test build) (+10 pts)")
        }
        if (usesCleartextTraffic && !isSystemApp) {
            score += 10
            reasons.add("Permits unencrypted HTTP cleartext traffic (vulnerable to MitM interception) (+10 pts)")
        }
        if (allowsBackup && !isSystemApp) {
            score += 4
            reasons.add("android:allowBackup=true (app data may be extracted via ADB backups) (+4 pts)")
        }
        if (!isSystemApp && unprotectedExportedComponents >= 3) {
            score += 10
            reasons.add("$unprotectedExportedComponents exported components lack permission protection (+10 pts)")
        } else if (!isSystemApp && unprotectedExportedComponents > 0) {
            score += 5
            reasons.add("$unprotectedExportedComponents exported component(s) lack permission protection (+5 pts)")
        }

        if (apkInspection != null && apkInspection.embeddedPayloads.isNotEmpty()) {
            score += 25
            val preview = apkInspection.embeddedPayloads.take(2).joinToString(", ")
            reasons.add("Embedded executable payload(s) found inside APK ($preview) (+25 pts)")
        }

        // 6. Target SDK checks
        if (targetSdk != null) {
            if (targetSdk < 28) {
                score += 18
                reasons.add("Targets legacy Android SDK $targetSdk (Android 8 or older, bypasses modern runtime/network protections) (+18 pts)")
            } else if (targetSdk < 31) {
                score += 8
                reasons.add("Targets older Android SDK $targetSdk (misses Android 12+ privacy dashboard & scoped protections) (+8 pts)")
            }
        }

        // System app dampening unless tampered/debuggable/debug-signed
        if (isSystemApp && !isDebuggable && !isDebugSigned && apkInspection?.embeddedPayloads.isNullOrEmpty()) {
            score = (score * 0.55).toInt()
        }

        val finalScore = min(100, max(0, score))
        val riskLevel = RiskLevel.fromScore(finalScore)
        val verdict = AppVerdict.fromRiskLevel(riskLevel)

        if (reasons.isEmpty()) {
            reasons.add("✓ Verified safe: no harmful permissions granted, trusted install origin, and clean APK configuration.")
        }

        return AppRiskEvaluation(
            riskScore = finalScore,
            riskLevel = riskLevel,
            verdict = verdict,
            dangerousPermissions = dangerousPermissions,
            riskReasons = reasons
        )
    }

    /**
     * Calculates the overall composite security score (0-100) and breakdown
     */
    fun calculateOverallSecurityScore(
        apps: List<AppSecurityInfo>,
        deviceInfo: DeviceSecurityInfo,
        passwordHygieneScore: Int = 100,
        phishingAwarenessScore: Int = 85
    ): SecurityScore {
        val userApps = apps.filter { !it.isSystemApp }
        val harmfulAppsCount = userApps.count { it.verdict == AppVerdict.HARMFUL }
        val cautionAppsCount = userApps.count { it.verdict == AppVerdict.CAUTION }

        // 1. Applications Score (Max: 20 pts)
        val maxAppScore = 20
        val appScoreDeduction = (harmfulAppsCount * 6) + (cautionAppsCount * 2)
        val appScore = max(0, maxAppScore - appScoreDeduction)

        // 2. Permissions Score (Max: 20 pts) — driven by actively GRANTED harmful permissions
        val maxPermScore = 20
        val totalGrantedHarmful = userApps.sumOf { it.grantedHarmfulPermissions.size }
        val totalDeclaredDangerous = userApps.sumOf { it.dangerousPermissions.size }
        val permDeduction = min(maxPermScore, (totalGrantedHarmful * 2) + (totalDeclaredDangerous / 6))
        val permScore = max(0, maxPermScore - permDeduction)

        // 3. Device Security Score (Max: 25 pts)
        val maxDeviceScore = 25
        var devScore = maxDeviceScore
        if (!deviceInfo.isKeyguardSecure) devScore -= 10
        if (!deviceInfo.isDeviceSecure) devScore -= 4
        if (!deviceInfo.isStorageEncrypted) devScore -= 6
        if (deviceInfo.isSeLinuxPermissive) devScore -= 8
        if (deviceInfo.rootIndicatorsDetected) devScore -= 8
        if (deviceInfo.isDeveloperOptionsEnabled) devScore -= 2
        if (deviceInfo.isAdbEnabled || deviceInfo.isWirelessAdbEnabled) devScore -= 3
        if (!deviceInfo.isPackageVerifierEnabled) devScore -= 3
        if (deviceInfo.activeAccessibilityServices.isNotEmpty()) devScore -= 2
        if (deviceInfo.activeDeviceAdmins.isNotEmpty()) devScore -= 2
        if (deviceInfo.httpProxyConfigured != null) devScore -= 2
        val deviceScore = max(0, devScore)

        // 4. Update / Patch Score (Max: 10 pts)
        val maxUpdateScore = 10
        var updateScore = maxUpdateScore
        val patchAge = deviceInfo.patchAgeDays
        if (patchAge != null) {
            if (patchAge > 180) updateScore -= 7
            else if (patchAge > 90) updateScore -= 4
        } else if (deviceInfo.apiLevel < 31) {
            updateScore -= 5
        }
        updateScore = max(0, updateScore)

        // 5. Password Score (Max: 15 pts)
        val maxPasswordScore = 15
        val passwordScore = ((passwordHygieneScore / 100.0) * maxPasswordScore).toInt()

        // 6. Phishing & Network Score (Max: 10 pts)
        val maxPhishingScore = 10
        var phishingScore = ((phishingAwarenessScore / 100.0) * maxPhishingScore).toInt()
        if (deviceInfo.httpProxyConfigured != null) phishingScore = max(0, phishingScore - 3)
        if (deviceInfo.privateDnsMode.equals("Off", ignoreCase = true)) phishingScore = max(0, phishingScore - 1)

        val overall = min(100, max(0, appScore + permScore + deviceScore + updateScore + passwordScore + phishingScore))

        val level = when {
            overall >= 80 -> "Secure"
            overall >= 65 -> "Good"
            overall >= 45 -> "Attention Required"
            else -> "Critical"
        }

        val breakdowns = listOf(
            ScoreCategoryBreakdown(
                category = "Permissions",
                earnedScore = permScore,
                maxScore = maxPermScore,
                statusIcon = if (permScore >= 16) "✓" else if (permScore >= 10) "⚠" else "✕",
                statusText = if (permScore >= 16) "Optimal" else "Review Needed",
                explanation = "$totalGrantedHarmful granted harmful permission(s) across ${userApps.size} installed user apps."
            ),
            ScoreCategoryBreakdown(
                category = "Applications",
                earnedScore = appScore,
                maxScore = maxAppScore,
                statusIcon = if (appScore >= 16) "✓" else if (appScore >= 10) "⚠" else "✕",
                statusText = if (appScore >= 16) "Healthy" else "Harmful Apps Found",
                explanation = if (harmfulAppsCount > 0) "$harmfulAppsCount harmful app(s) detected." else "No harmful user applications identified."
            ),
            ScoreCategoryBreakdown(
                category = "Device Security",
                earnedScore = deviceScore,
                maxScore = maxDeviceScore,
                statusIcon = if (deviceScore >= 20) "✓" else if (deviceScore >= 14) "⚠" else "✕",
                statusText = if (deviceInfo.isKeyguardSecure && !deviceInfo.rootIndicatorsDetected && !deviceInfo.isSeLinuxPermissive) "Protected" else "Vulnerable",
                explanation = if (deviceInfo.isKeyguardSecure) "Lock screen, encryption (${deviceInfo.storageEncryptionStatus}), and SELinux (${deviceInfo.seLinuxStatus})." else "Screen lock or device protections require attention."
            ),
            ScoreCategoryBreakdown(
                category = "Updates",
                earnedScore = updateScore,
                maxScore = maxUpdateScore,
                statusIcon = if (updateScore >= 8) "✓" else if (updateScore >= 5) "⚠" else "✕",
                statusText = if (updateScore >= 8) "Current" else "Outdated",
                explanation = "Security patch: ${deviceInfo.securityPatch} (API ${deviceInfo.apiLevel})."
            ),
            ScoreCategoryBreakdown(
                category = "Passwords",
                earnedScore = passwordScore,
                maxScore = maxPasswordScore,
                statusIcon = if (passwordScore >= 12) "✓" else "⚠",
                statusText = "Checked",
                explanation = "Password entropy and dictionary security analyzer active."
            ),
            ScoreCategoryBreakdown(
                category = "Phishing & Network",
                earnedScore = phishingScore,
                maxScore = maxPhishingScore,
                statusIcon = if (phishingScore >= 8) "✓" else "⚠",
                statusText = if (deviceInfo.httpProxyConfigured != null) "Proxy Active" else "Active",
                explanation = "Private DNS: ${deviceInfo.privateDnsMode}; VPN: ${if (deviceInfo.isVpnActive) "Active" else "Off"}."
            )
        )

        return SecurityScore(
            overallScore = overall,
            scoreLevel = level,
            permissionScore = permScore,
            appScore = appScore,
            passwordScore = passwordScore,
            phishingScore = phishingScore,
            deviceScore = deviceScore,
            updateScore = updateScore,
            breakdown = breakdowns
        )
    }
}

data class AppRiskEvaluation(
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val verdict: AppVerdict = AppVerdict.fromRiskLevel(riskLevel),
    val dangerousPermissions: List<String>,
    val riskReasons: List<String>
)
