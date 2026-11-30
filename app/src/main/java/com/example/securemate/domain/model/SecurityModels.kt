package com.example.securemate.domain.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.SecurityAmber
import com.example.ui.theme.SecurityGreen
import com.example.ui.theme.SecurityOrange
import com.example.ui.theme.SecurityRed

enum class RiskLevel(val label: String, val minScore: Int, val maxScore: Int) {
    LOW("Low", 0, 29),
    MODERATE("Moderate", 30, 59),
    HIGH("High", 60, 79),
    CRITICAL("Critical", 80, 100);

    val color: Color
        get() = when (this) {
            LOW -> SecurityGreen
            MODERATE -> SecurityAmber
            HIGH -> SecurityOrange
            CRITICAL -> SecurityRed
        }

    val badgeText: String
        get() = when (this) {
            LOW -> "✓ LOW"
            MODERATE -> "⚠ MODERATE"
            HIGH -> "⚠ HIGH"
            CRITICAL -> "✕ CRITICAL"
        }

    companion object {
        fun fromScore(score: Int): RiskLevel = when {
            score >= 80 -> CRITICAL
            score >= 60 -> HIGH
            score >= 30 -> MODERATE
            else -> LOW
        }
    }
}

enum class AppVerdict(val label: String, val badgeText: String) {
    SECURE("Secure", "✓ SECURE"),
    CAUTION("Caution", "⚠ CAUTION"),
    HARMFUL("Harmful", "✕ HARMFUL");

    val color: Color
        get() = when (this) {
            SECURE -> SecurityGreen
            CAUTION -> SecurityAmber
            HARMFUL -> SecurityRed
        }

    companion object {
        fun fromRiskLevel(level: RiskLevel): AppVerdict = when (level) {
            RiskLevel.LOW -> SECURE
            RiskLevel.MODERATE -> CAUTION
            RiskLevel.HIGH, RiskLevel.CRITICAL -> HARMFUL
        }
    }
}

enum class PermissionClassification(val title: String) {
    NORMAL("Normal"),
    DANGEROUS("Dangerous"),
    SENSITIVE("Sensitive"),
    SPECIAL("Special Access")
}

enum class PermissionHarmLevel(val label: String) {
    SAFE("Safe"),
    MODERATE("Moderate"),
    HARMFUL("Harmful"),
    CRITICAL("Critical Harm");

    val color: Color
        get() = when (this) {
            SAFE -> SecurityGreen
            MODERATE -> SecurityAmber
            HARMFUL -> SecurityOrange
            CRITICAL -> SecurityRed
        }
}

data class AppPermissionDetail(
    val permission: String,
    val simpleName: String,
    val classification: PermissionClassification,
    val harmLevel: PermissionHarmLevel,
    val isGranted: Boolean,
    val harmReason: String,
    val recommendation: String,
    val riskWeight: Int
)

data class ApkInspectionResult(
    val apkSizeBytes: Long = 0L,
    val dexCount: Int = 0,
    val nativeLibraryCount: Int = 0,
    val embeddedPayloads: List<String> = emptyList(),
    val hasNetworkSecurityConfig: Boolean = false,
    val inspectionSucceeded: Boolean = false
)

data class PermissionAppGrant(
    val appName: String,
    val packageName: String,
    val isGranted: Boolean
)

data class PermissionInfo(
    val name: String,
    val simpleName: String,
    val classification: PermissionClassification,
    val harmLevel: PermissionHarmLevel = PermissionHarmLevel.MODERATE,
    val description: String,
    val riskExplanation: String,
    val riskWeight: Int,
    val appsUsingCount: Int = 0,
    val appsGrantedCount: Int = 0,
    val apps: List<String> = emptyList(),
    val appGrants: List<PermissionAppGrant> = emptyList()
)

data class AppSecurityInfo(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val versionCode: Long?,
    val targetSdk: Int?,
    val minSdk: Int?,
    val isSystemApp: Boolean,
    val isDebuggable: Boolean,
    val requestedPermissions: List<String>,
    val grantedPermissions: List<String> = emptyList(),
    val dangerousPermissions: List<String>,
    val permissionDetails: List<AppPermissionDetail> = emptyList(),
    val riskScore: Int,
    val riskLevel: RiskLevel,
    val verdict: AppVerdict = AppVerdict.fromRiskLevel(riskLevel),
    val riskReasons: List<String>,
    val installSource: String? = null,
    val installSourceLabel: String = if (isSystemApp) "Pre-installed System" else "Unknown / Sideloaded",
    val isSideloaded: Boolean = false,
    val usesCleartextTraffic: Boolean = false,
    val allowsBackup: Boolean = false,
    val isTestOnly: Boolean = false,
    val isDebugSigned: Boolean = false,
    val signerSha256: String? = null,
    val signerSubject: String? = null,
    val exportedComponentsCount: Int = 0,
    val unprotectedExportedComponentsCount: Int = 0,
    val hasActiveAccessibilityService: Boolean = false,
    val hasActiveDeviceAdmin: Boolean = false,
    val hasActiveNotificationListener: Boolean = false,
    val apkInspection: ApkInspectionResult? = null
) {
    val harmfulPermissions: List<AppPermissionDetail>
        get() = permissionDetails.filter {
            it.harmLevel == PermissionHarmLevel.HARMFUL || it.harmLevel == PermissionHarmLevel.CRITICAL
        }

    val grantedHarmfulPermissions: List<AppPermissionDetail>
        get() = harmfulPermissions.filter { it.isGranted }
}

data class ScoreCategoryBreakdown(
    val category: String,
    val earnedScore: Int,
    val maxScore: Int,
    val statusIcon: String, // "✓", "⚠", "✕"
    val statusText: String,
    val explanation: String
)

data class SecurityScore(
    val overallScore: Int, // 0 - 100
    val scoreLevel: String, // "Secure", "Good", "Attention Required", "Critical"
    val permissionScore: Int,
    val appScore: Int,
    val passwordScore: Int,
    val phishingScore: Int,
    val deviceScore: Int,
    val updateScore: Int,
    val breakdown: List<ScoreCategoryBreakdown>
) {
    val levelColor: Color
        get() = when {
            overallScore >= 80 -> SecurityGreen
            overallScore >= 65 -> SecurityAmber
            overallScore >= 45 -> SecurityOrange
            else -> SecurityRed
        }
}

data class DeviceSecurityInfo(
    val androidVersion: String,
    val apiLevel: Int,
    val securityPatch: String,
    val patchAgeDays: Long?,
    val deviceModel: String,
    val manufacturer: String,
    val buildType: String = "user",
    val buildFingerprint: String = "",
    val isDeviceSecure: Boolean,
    val isKeyguardSecure: Boolean,
    val storageEncryptionStatus: String = "Encrypted",
    val isStorageEncrypted: Boolean = true,
    val seLinuxStatus: String = "Enforcing",
    val isSeLinuxPermissive: Boolean = false,
    val verifiedBootState: String = "Unknown",
    val bootloaderLocked: String = "Unknown",
    val isDeveloperOptionsEnabled: Boolean,
    val isAdbEnabled: Boolean,
    val isWirelessAdbEnabled: Boolean = false,
    val isStayAwakeEnabled: Boolean = false,
    val isPackageVerifierEnabled: Boolean = true,
    val isLegacyUnknownSourcesEnabled: Boolean = false,
    val unknownSourcesInstallers: List<String> = emptyList(),
    val activeDeviceAdmins: List<String> = emptyList(),
    val activeAccessibilityServices: List<String> = emptyList(),
    val activeNotificationListeners: List<String> = emptyList(),
    val isVpnActive: Boolean = false,
    val privateDnsMode: String = "Automatic",
    val httpProxyConfigured: String? = null,
    val networkTransport: String = "Unknown",
    val rootIndicatorsDetected: Boolean,
    val rootIndicatorsList: List<String>,
    val playProtectNote: String
)

enum class ChecklistStatus(val icon: String, val label: String) {
    PASSED("✓", "Secure"),
    WARNING("⚠", "Attention"),
    FAILED("✕", "Action Required"),
    INFO("ℹ", "Informational")
}

data class SecurityChecklistItem(
    val id: String,
    val title: String,
    val category: String,
    val status: ChecklistStatus,
    val statusText: String,
    val explanation: String,
    val recommendedAction: String,
    val intentAction: String? = null
)

enum class RecommendationPriority(val label: String, val color: Color) {
    HIGH("High Priority", SecurityRed),
    MEDIUM("Medium Priority", SecurityAmber),
    LOW("Low Priority", SecurityGreen)
}

data class SecurityRecommendation(
    val id: String,
    val title: String,
    val priority: RecommendationPriority,
    val reason: String,
    val action: String,
    val relatedScreenRoute: String? = null
)

data class PhishingAnalysisResult(
    val url: String,
    val riskLevel: RiskLevel,
    val riskScore: Int,
    val indicatorsDetected: List<String>,
    val heuristicDetails: List<String>,
    val isHttps: Boolean,
    val domain: String,
    val recommendations: List<String>
)

enum class PasswordStrengthLevel(val label: String, val color: Color) {
    VERY_WEAK("Very Weak", SecurityRed),
    WEAK("Weak", SecurityOrange),
    FAIR("Fair", SecurityAmber),
    STRONG("Strong", SecurityGreen),
    VERY_STRONG("Very Strong", SecurityGreen)
}

data class PasswordStrengthResult(
    val score: Int, // 0-100
    val strengthLevel: PasswordStrengthLevel,
    val entropyBits: Double,
    val feedbackMessages: List<String>,
    val hasUppercase: Boolean,
    val hasLowercase: Boolean,
    val hasDigits: Boolean,
    val hasSymbols: Boolean,
    val length: Int,
    val commonPatternDetected: Boolean
)

data class SecurityScanRecord(
    val id: Long = 0,
    val timestamp: Long,
    val overallScore: Int,
    val appRiskScore: Int,
    val permissionScore: Int,
    val phishingScore: Int,
    val deviceScore: Int,
    val passwordScore: Int,
    val totalAppsScanned: Int,
    val highRiskAppsCount: Int
)
