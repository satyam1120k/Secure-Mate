package com.example.securemate.security.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo as AndroidPermissionInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.securemate.domain.model.AppPermissionDetail
import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.PermissionAppGrant
import com.example.securemate.domain.model.PermissionClassification
import com.example.securemate.domain.model.PermissionHarmLevel
import com.example.securemate.domain.model.PermissionInfo

object PermissionAnalyzer {

    const val PERM_BIND_ACCESSIBILITY_SERVICE = "android.permission.BIND_ACCESSIBILITY_SERVICE"
    const val PERM_BIND_DEVICE_ADMIN = "android.permission.BIND_DEVICE_ADMIN"
    const val PERM_BIND_NOTIFICATION_LISTENER = "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"
    const val PERM_PACKAGE_USAGE_STATS = "android.permission.PACKAGE_USAGE_STATS"
    const val PERM_MANAGE_EXTERNAL_STORAGE = "android.permission.MANAGE_EXTERNAL_STORAGE"
    const val PERM_REQUEST_INSTALL_PACKAGES = "android.permission.REQUEST_INSTALL_PACKAGES"
    const val PERM_ACCESS_BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
    const val PERM_ANSWER_PHONE_CALLS = "android.permission.ANSWER_PHONE_CALLS"
    const val PERM_READ_PHONE_NUMBERS = "android.permission.READ_PHONE_NUMBERS"
    const val PERM_ACTIVITY_RECOGNITION = "android.permission.ACTIVITY_RECOGNITION"
    const val PERM_READ_MEDIA_IMAGES = "android.permission.READ_MEDIA_IMAGES"
    const val PERM_READ_MEDIA_VIDEO = "android.permission.READ_MEDIA_VIDEO"
    const val PERM_READ_MEDIA_AUDIO = "android.permission.READ_MEDIA_AUDIO"
    const val PERM_BLUETOOTH_CONNECT = "android.permission.BLUETOOTH_CONNECT"
    const val PERM_BLUETOOTH_SCAN = "android.permission.BLUETOOTH_SCAN"
    const val PERM_NEARBY_WIFI_DEVICES = "android.permission.NEARBY_WIFI_DEVICES"

    data class PermissionMetadata(
        val permission: String,
        val simpleName: String,
        val classification: PermissionClassification,
        val harmLevel: PermissionHarmLevel,
        val description: String,
        val riskExplanation: String,
        val recommendedAction: String,
        val riskWeight: Int,
        val settingsIntentAction: String? = null
    )

    val KNOWN_PERMISSIONS: List<PermissionMetadata> = listOf(
        PermissionMetadata(
            permission = PERM_BIND_ACCESSIBILITY_SERVICE,
            simpleName = "Accessibility Service Control",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Allows reading everything shown on screen and performing automated taps or gestures.",
            riskExplanation = "Critically harmful if misused: banking trojans and spyware abuse Accessibility Services to steal passwords, 2FA codes, and grant themselves extra permissions.",
            recommendedAction = "Only enable Accessibility access for trusted screen readers or password managers.",
            riskWeight = 28,
            settingsIntentAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
        ),
        PermissionMetadata(
            permission = PERM_BIND_DEVICE_ADMIN,
            simpleName = "Device Administrator",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Grants device management privileges such as locking the screen, wiping data, or blocking uninstallation.",
            riskExplanation = "Critically harmful if abused: ransomware and persistent malware register as Device Admin so the user cannot uninstall them normally.",
            recommendedAction = "Remove Device Admin privilege in Security Settings for any untrusted app.",
            riskWeight = 25,
            settingsIntentAction = Settings.ACTION_SECURITY_SETTINGS
        ),
        PermissionMetadata(
            permission = PERM_BIND_NOTIFICATION_LISTENER,
            simpleName = "Notification Reader",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Allows reading all incoming notifications from every app, including messages and OTP codes.",
            riskExplanation = "Can silently intercept banking alerts, SMS/email 2FA codes, and private chat previews.",
            recommendedAction = "Review Notification Access in Settings and revoke for non-essential apps.",
            riskWeight = 22,
            settingsIntentAction = "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
        ),
        PermissionMetadata(
            permission = Manifest.permission.SYSTEM_ALERT_WINDOW,
            simpleName = "Draw Over Other Apps",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Allows displaying floating windows on top of any running application.",
            riskExplanation = "Can be exploited for tapjacking, invisible click hijacking, or fake banking login screen overlays.",
            recommendedAction = "Grant only to trusted utilities or picture-in-picture media apps.",
            riskWeight = 20,
            settingsIntentAction = Settings.ACTION_MANAGE_OVERLAY_PERMISSION
        ),
        PermissionMetadata(
            permission = PERM_REQUEST_INSTALL_PACKAGES,
            simpleName = "Install Unknown Apps",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Allows the application to prompt or trigger installation of external APK packages.",
            riskExplanation = "Primary malware dropper capability: can download and install secondary malicious APKs outside Play Store protections.",
            recommendedAction = "Disable 'Install unknown apps' unless you are actively installing from a trusted store.",
            riskWeight = 20,
            settingsIntentAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES else Settings.ACTION_SECURITY_SETTINGS
        ),
        PermissionMetadata(
            permission = Manifest.permission.READ_SMS,
            simpleName = "SMS (Read)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Allows reading SMS messages stored on the phone or SIM card.",
            riskExplanation = "High-risk vector: SMS often carries two-factor authentication (2FA) one-time codes and banking alerts.",
            recommendedAction = "Only your default messaging app should have SMS read access.",
            riskWeight = 18
        ),
        PermissionMetadata(
            permission = Manifest.permission.RECEIVE_SMS,
            simpleName = "SMS (Intercept Incoming)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.CRITICAL,
            description = "Allows intercepting incoming SMS messages as soon as they arrive.",
            riskExplanation = "Can capture one-time passwords (OTPs) and verification codes in real time.",
            recommendedAction = "Revoke from any app that is not your primary SMS client.",
            riskWeight = 18
        ),
        PermissionMetadata(
            permission = Manifest.permission.SEND_SMS,
            simpleName = "SMS (Send)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows sending SMS messages on behalf of the user.",
            riskExplanation = "Can result in hidden premium-SMS charges, spam propagation, or unauthorized account actions.",
            recommendedAction = "Revoke from non-messaging applications immediately.",
            riskWeight = 16
        ),
        PermissionMetadata(
            permission = PERM_ACCESS_BACKGROUND_LOCATION,
            simpleName = "Background Location (24/7)",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows tracking device location continuously even when the app is closed.",
            riskExplanation = "Enables round-the-clock physical movement profiling, home/work inference, and stalking.",
            recommendedAction = "Change location permission to 'Only while using the app' or revoke.",
            riskWeight = 18
        ),
        PermissionMetadata(
            permission = Manifest.permission.RECORD_AUDIO,
            simpleName = "Microphone",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows the application to record audio using the device microphone.",
            riskExplanation = "Microphone access can expose private conversations and surrounding acoustic environments.",
            recommendedAction = "Review applications that do not clearly require voice or audio recording.",
            riskWeight = 15
        ),
        PermissionMetadata(
            permission = Manifest.permission.ACCESS_FINE_LOCATION,
            simpleName = "Precise Location (GPS)",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows accessing exact GPS coordinates of the device.",
            riskExplanation = "Can trace exact physical whereabouts, residences, workplaces, and daily routines.",
            recommendedAction = "Switch apps to 'Approximate Location' or 'Only while using the app'.",
            riskWeight = 14
        ),
        PermissionMetadata(
            permission = Manifest.permission.CAMERA,
            simpleName = "Camera",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows the application to capture photos and videos via the device camera.",
            riskExplanation = "Camera access allows capturing visual surroundings, faces, and sensitive documents.",
            recommendedAction = "Ensure only trusted camera, video call, or scanner apps have this permission.",
            riskWeight = 13
        ),
        PermissionMetadata(
            permission = PERM_MANAGE_EXTERNAL_STORAGE,
            simpleName = "All Files Access",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows broad read and write access across shared storage outside app-scoped folders.",
            riskExplanation = "Exposes downloaded documents, backups, photos, and files created by other applications.",
            recommendedAction = "Restrict to trusted file managers or backup utilities.",
            riskWeight = 15,
            settingsIntentAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION else Settings.ACTION_APPLICATION_SETTINGS
        ),
        PermissionMetadata(
            permission = Manifest.permission.READ_CALL_LOG,
            simpleName = "Call Log (Read)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows reading incoming, outgoing, and missed phone call history.",
            riskExplanation = "Reveals who you communicate with, call frequency, and personal relationships.",
            recommendedAction = "Restrict strictly to your default phone/dialer app.",
            riskWeight = 15
        ),
        PermissionMetadata(
            permission = Manifest.permission.WRITE_CALL_LOG,
            simpleName = "Call Log (Modify)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows modifying or deleting your phone call history.",
            riskExplanation = "Can be abused to erase traces of unauthorized calls made by malicious apps.",
            recommendedAction = "Restrict strictly to your default phone/dialer app.",
            riskWeight = 14
        ),
        @Suppress("DEPRECATION")
        PermissionMetadata(
            permission = Manifest.permission.PROCESS_OUTGOING_CALLS,
            simpleName = "Intercept Outgoing Calls",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows monitoring, modifying, or aborting outgoing phone calls.",
            riskExplanation = "Can redirect calls or track numbers you dial.",
            recommendedAction = "Revoke from any non-dialer application.",
            riskWeight = 15
        ),
        PermissionMetadata(
            permission = Manifest.permission.CALL_PHONE,
            simpleName = "Make Phone Calls",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows initiating phone calls without going through the dialer confirmation screen.",
            riskExplanation = "Can trigger unauthorized or premium-rate phone calls.",
            recommendedAction = "Revoke from apps that do not need direct calling.",
            riskWeight = 12
        ),
        PermissionMetadata(
            permission = Manifest.permission.READ_CONTACTS,
            simpleName = "Contacts (Read)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows reading the user's contacts data including names, phones, and emails.",
            riskExplanation = "Exposes your personal address book and social graph to third parties.",
            recommendedAction = "Revoke from apps that do not strictly need contacts for primary features.",
            riskWeight = 12
        ),
        PermissionMetadata(
            permission = Manifest.permission.WRITE_CONTACTS,
            simpleName = "Contacts (Modify)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows creating, modifying, or deleting contacts on the device.",
            riskExplanation = "Can tamper with saved contact details or inject phishing numbers.",
            recommendedAction = "Restrict to trusted messaging or contact manager apps.",
            riskWeight = 10
        ),
        PermissionMetadata(
            permission = PERM_PACKAGE_USAGE_STATS,
            simpleName = "Usage Access",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.HARMFUL,
            description = "Allows inspecting which applications are launched and how long they are used.",
            riskExplanation = "Can monitor when you open banking apps (often paired with overlay attacks) and profile behavior.",
            recommendedAction = "Review Usage Access in Settings and disable for unnecessary apps.",
            riskWeight = 14,
            settingsIntentAction = Settings.ACTION_USAGE_ACCESS_SETTINGS
        ),
        PermissionMetadata(
            permission = Manifest.permission.WRITE_SETTINGS,
            simpleName = "Modify System Settings",
            classification = PermissionClassification.SPECIAL,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading and writing system-level configuration values.",
            riskExplanation = "Can alter screen timeout, ringtones, or system behavior unexpectedly.",
            recommendedAction = "Only grant to trusted customization or automation utilities.",
            riskWeight = 10,
            settingsIntentAction = Settings.ACTION_MANAGE_WRITE_SETTINGS
        ),
        PermissionMetadata(
            permission = Manifest.permission.READ_PHONE_STATE,
            simpleName = "Phone State & Identifiers",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows read access to cellular network info, call state, and device identifiers.",
            riskExplanation = "Can monitor ongoing calls and collect hardware/SIM identifiers for tracking.",
            recommendedAction = "Review and disable if the application does not manage phone calls.",
            riskWeight = 9
        ),
        PermissionMetadata(
            permission = PERM_READ_PHONE_NUMBERS,
            simpleName = "Phone Numbers",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading the phone number(s) associated with the SIM/device.",
            riskExplanation = "Exposes your personal phone number for identification or spam.",
            recommendedAction = "Revoke unless required for account verification or calling.",
            riskWeight = 8
        ),
        PermissionMetadata(
            permission = Manifest.permission.ACCESS_COARSE_LOCATION,
            simpleName = "Approximate Location",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows accessing city/neighborhood-level location via Wi-Fi and cell towers.",
            riskExplanation = "Reveals general whereabouts and movement patterns.",
            recommendedAction = "Grant 'Only while using the app' when appropriate.",
            riskWeight = 7
        ),
        PermissionMetadata(
            permission = Manifest.permission.READ_EXTERNAL_STORAGE,
            simpleName = "Storage (Read)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading files, photos, downloads, and documents from external storage.",
            riskExplanation = "Grants access to downloaded documents, personal media, and saved files.",
            recommendedAction = "Prefer apps using Android Photo Picker instead of broad storage.",
            riskWeight = 9
        ),
        PermissionMetadata(
            permission = Manifest.permission.WRITE_EXTERNAL_STORAGE,
            simpleName = "Storage (Write)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows writing or deleting files on external storage.",
            riskExplanation = "Can modify or overwrite shared files on storage.",
            recommendedAction = "Revoke if the app targets modern Android scoped storage.",
            riskWeight = 8
        ),
        PermissionMetadata(
            permission = PERM_READ_MEDIA_IMAGES,
            simpleName = "Photos & Images",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading images stored in your media library.",
            riskExplanation = "Photos may contain personal documents, screenshots of passwords, and EXIF location tags.",
            recommendedAction = "Use 'Select photos' limited access on Android 14+ when possible.",
            riskWeight = 7
        ),
        PermissionMetadata(
            permission = PERM_READ_MEDIA_VIDEO,
            simpleName = "Videos",
            classification = PermissionClassification.SENSITIVE,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading video files stored on your device.",
            riskExplanation = "Exposes personal video recordings.",
            recommendedAction = "Use limited media selection if full library access isn't needed.",
            riskWeight = 6
        ),
        PermissionMetadata(
            permission = PERM_READ_MEDIA_AUDIO,
            simpleName = "Audio Files",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading audio and voice recording files on your device.",
            riskExplanation = "Could expose saved voice notes or downloaded audio.",
            recommendedAction = "Grant only to music or media player applications.",
            riskWeight = 5
        ),
        PermissionMetadata(
            permission = Manifest.permission.READ_CALENDAR,
            simpleName = "Calendar (Read)",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows reading calendar events, meeting links, and schedules.",
            riskExplanation = "Reveals schedules, attendees, and private meeting notes.",
            recommendedAction = "Restrict to calendar or productivity apps.",
            riskWeight = 7
        ),
        PermissionMetadata(
            permission = Manifest.permission.BODY_SENSORS,
            simpleName = "Body Sensors",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows accessing physiological sensors such as heart rate monitors.",
            riskExplanation = "Exposes sensitive biometric and health signals.",
            recommendedAction = "Restrict strictly to dedicated fitness and healthcare apps.",
            riskWeight = 7
        ),
        PermissionMetadata(
            permission = PERM_BLUETOOTH_CONNECT,
            simpleName = "Nearby Bluetooth Devices",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows connecting to paired Bluetooth accessories.",
            riskExplanation = "Can identify paired devices and potentially access Bluetooth audio/peripherals.",
            recommendedAction = "Allow only for apps that interact with Bluetooth hardware.",
            riskWeight = 5
        ),
        PermissionMetadata(
            permission = PERM_NEARBY_WIFI_DEVICES,
            simpleName = "Nearby Wi-Fi Devices",
            classification = PermissionClassification.DANGEROUS,
            harmLevel = PermissionHarmLevel.MODERATE,
            description = "Allows discovering and connecting to nearby Wi-Fi devices.",
            riskExplanation = "Can infer nearby hardware or local network environment.",
            recommendedAction = "Restrict to casting or local device-sharing apps.",
            riskWeight = 5
        ),
        PermissionMetadata(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            simpleName = "Notifications",
            classification = PermissionClassification.NORMAL,
            harmLevel = PermissionHarmLevel.SAFE,
            description = "Allows posting notifications in the system status bar.",
            riskExplanation = "Low security risk, though noisy apps can use it for ad spam.",
            recommendedAction = "Disable for noisy or unwanted apps.",
            riskWeight = 1
        ),
        PermissionMetadata(
            permission = Manifest.permission.INTERNET,
            simpleName = "Internet Access",
            classification = PermissionClassification.NORMAL,
            harmLevel = PermissionHarmLevel.SAFE,
            description = "Allows opening network sockets to communicate over the internet.",
            riskExplanation = "Standard capability, though combined with sensitive permissions it enables data exfiltration.",
            recommendedAction = "Expected for connected apps; verify sensitive permissions alongside it.",
            riskWeight = 1
        )
    )

    private val metadataByPermission: Map<String, PermissionMetadata> =
        KNOWN_PERMISSIONS.associateBy { it.permission }

    fun getMetadata(permission: String): PermissionMetadata? = metadataByPermission[permission]

    fun classifyPermission(
        permission: String,
        isGranted: Boolean,
        packageManager: PackageManager? = null
    ): AppPermissionDetail {
        val known = metadataByPermission[permission]
        if (known != null) {
            return AppPermissionDetail(
                permission = permission,
                simpleName = known.simpleName,
                classification = known.classification,
                harmLevel = known.harmLevel,
                isGranted = isGranted,
                harmReason = known.riskExplanation,
                recommendation = known.recommendedAction,
                riskWeight = known.riskWeight
            )
        }

        // Dynamic platform lookup via PackageManager for permissions not in static catalog
        val dynamicLevel = queryPlatformProtectionLevel(permission, packageManager)
        val simpleName = permission.substringAfterLast(".")
            .replace('_', ' ')
            .lowercase()
            .replaceFirstChar { it.uppercase() }

        return when (dynamicLevel) {
            PlatformPermCategory.DANGEROUS -> AppPermissionDetail(
                permission = permission,
                simpleName = simpleName,
                classification = PermissionClassification.DANGEROUS,
                harmLevel = PermissionHarmLevel.MODERATE,
                isGranted = isGranted,
                harmReason = "Android classifies this as a dangerous runtime permission protecting private device data.",
                recommendation = "Review in App Settings and revoke if not required for core functionality.",
                riskWeight = 8
            )
            PlatformPermCategory.APPOP -> AppPermissionDetail(
                permission = permission,
                simpleName = simpleName,
                classification = PermissionClassification.SPECIAL,
                harmLevel = PermissionHarmLevel.HARMFUL,
                isGranted = isGranted,
                harmReason = "Special AppOp-controlled permission with elevated system or user-privacy impact.",
                recommendation = "Verify why this application requires special system access.",
                riskWeight = 12
            )
            PlatformPermCategory.NORMAL -> AppPermissionDetail(
                permission = permission,
                simpleName = simpleName,
                classification = PermissionClassification.NORMAL,
                harmLevel = PermissionHarmLevel.SAFE,
                isGranted = isGranted,
                harmReason = "Standard low-risk permission with minimal privacy impact.",
                recommendation = "No action required.",
                riskWeight = 0
            )
        }
    }

    private enum class PlatformPermCategory { DANGEROUS, APPOP, NORMAL }

    @Suppress("DEPRECATION")
    private fun queryPlatformProtectionLevel(
        permission: String,
        packageManager: PackageManager?
    ): PlatformPermCategory {
        if (packageManager == null) return PlatformPermCategory.NORMAL
        return try {
            val info = packageManager.getPermissionInfo(permission, 0)
            val baseLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.protection
            } else {
                info.protectionLevel and AndroidPermissionInfo.PROTECTION_MASK_BASE
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.protectionFlags
            } else {
                info.protectionLevel
            }
            when {
                baseLevel == AndroidPermissionInfo.PROTECTION_DANGEROUS -> PlatformPermCategory.DANGEROUS
                (flags and AndroidPermissionInfo.PROTECTION_FLAG_APPOP) != 0 -> PlatformPermCategory.APPOP
                else -> PlatformPermCategory.NORMAL
            }
        } catch (_: Exception) {
            PlatformPermCategory.NORMAL
        }
    }

    /**
     * Groups scanned applications by known sensitive/harmful permissions,
     * distinguishing actively granted permissions from manifest-only declarations.
     */
    fun analyzePermissions(apps: List<AppSecurityInfo>): List<PermissionInfo> {
        val userApps = apps.filter { !it.isSystemApp }

        return KNOWN_PERMISSIONS.map { meta ->
            val grants = userApps.mapNotNull { app ->
                val detail = app.permissionDetails.find { it.permission == meta.permission }
                val hasPerm = detail != null || app.requestedPermissions.contains(meta.permission)
                if (hasPerm) {
                    val granted = detail?.isGranted ?: app.grantedPermissions.contains(meta.permission)
                    PermissionAppGrant(
                        appName = app.appName,
                        packageName = app.packageName,
                        isGranted = granted
                    )
                } else {
                    null
                }
            }.sortedWith(compareByDescending<PermissionAppGrant> { it.isGranted }.thenBy { it.appName })

            val grantedCount = grants.count { it.isGranted }

            PermissionInfo(
                name = meta.permission,
                simpleName = meta.simpleName,
                classification = meta.classification,
                harmLevel = meta.harmLevel,
                description = meta.description,
                riskExplanation = meta.riskExplanation,
                riskWeight = meta.riskWeight,
                appsUsingCount = grants.size,
                appsGrantedCount = grantedCount,
                apps = grants.map { it.appName },
                appGrants = grants
            )
        }.sortedByDescending { (it.appsGrantedCount * it.riskWeight * 2) + (it.appsUsingCount * it.riskWeight) }
    }

    /**
     * Creates an intent to review permission in system settings.
     */
    fun createReviewIntent(context: Context, permission: String, packageName: String? = null): Intent {
        if (packageName != null) {
            return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        val action = metadataByPermission[permission]?.settingsIntentAction
        if (action != null) {
            return Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        return Intent(Settings.ACTION_APPLICATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
