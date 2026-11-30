package com.example.securemate.security.apps

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.example.securemate.domain.model.ApkInspectionResult
import com.example.securemate.domain.model.AppPermissionDetail
import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.PermissionHarmLevel
import com.example.securemate.security.permissions.PermissionAnalyzer
import com.example.securemate.security.risk.SecurityRiskEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class AppSecurityAnalyzer(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    companion object {
        private val TRUSTED_INSTALLERS = mapOf(
            "com.android.vending" to "Google Play Store",
            "com.sec.android.app.samsungapps" to "Samsung Galaxy Store",
            "com.amazon.venezia" to "Amazon Appstore",
            "org.fdroid.fdroid" to "F-Droid",
            "org.fdroid.fdroid.privileged" to "F-Droid",
            "com.huawei.appmarket" to "Huawei AppGallery",
            "com.xiaomi.market" to "Xiaomi GetApps",
            "com.oppo.market" to "OPPO App Market",
            "com.heytap.market" to "App Market"
        )

        fun classifyInstallSource(installerPackage: String?, isSystemApp: Boolean): Pair<String, Boolean> {
            if (isSystemApp && installerPackage == null) {
                return "Pre-installed System" to false
            }
            if (installerPackage == null) {
                return "Sideloaded / Unknown Source" to true
            }
            val trustedLabel = TRUSTED_INSTALLERS[installerPackage]
            if (trustedLabel != null) {
                return trustedLabel to false
            }
            return when {
                installerPackage.contains("packageinstaller", ignoreCase = true) ->
                    "Sideloaded via APK Installer" to true
                installerPackage.contains("chrome", ignoreCase = true) ||
                    installerPackage.contains("browser", ignoreCase = true) ||
                    installerPackage.contains("firefox", ignoreCase = true) ->
                    "Sideloaded via Browser ($installerPackage)" to true
                installerPackage == "com.android.shell" ->
                    "Installed via ADB Shell" to true
                else -> "Third-Party Source ($installerPackage)" to true
            }
        }
    }

    suspend fun getInstalledAppsSecurity(): List<AppSecurityInfo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<AppSecurityInfo>()

        val activeAccessibilityPkgs = queryActiveAccessibilityPackages()
        val activeDeviceAdminPkgs = queryActiveDeviceAdminPackages()
        val activeNotificationListenerPkgs = queryActiveNotificationListenerPackages()

        try {
            val baseFlags = PackageManager.GET_PERMISSIONS
            val installedPackages: List<PackageInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(baseFlags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getInstalledPackages(baseFlags)
            }

            for (pkg in installedPackages) {
                if (pkg.packageName == context.packageName) continue

                val appInfo: ApplicationInfo? = pkg.applicationInfo
                val appName = if (appInfo != null) {
                    try {
                        packageManager.getApplicationLabel(appInfo).toString()
                    } catch (_: Exception) {
                        pkg.packageName
                    }
                } else {
                    pkg.packageName
                }

                val isSystem = appInfo?.let {
                    (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                } ?: false

                val isDebuggable = appInfo?.let {
                    (it.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
                } ?: false

                val allowsBackup = appInfo?.let {
                    (it.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
                } ?: false

                val usesCleartextTraffic = appInfo?.let {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        (it.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
                    } else {
                        false
                    }
                } ?: false

                val isTestOnly = appInfo?.let {
                    (it.flags and ApplicationInfo.FLAG_TEST_ONLY) != 0
                } ?: false

                val targetSdk = appInfo?.targetSdkVersion
                val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    appInfo?.minSdkVersion
                } else null

                val versionCode: Long? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkg.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    pkg.versionCode.toLong()
                }

                // 1. Requested vs Granted Permissions (actual device runtime state)
                val reqPerms = pkg.requestedPermissions ?: emptyArray()
                val reqFlags = pkg.requestedPermissionsFlags ?: IntArray(0)
                val requestedPermsList = reqPerms.toList()
                val grantedPermsSet = mutableSetOf<String>()

                for (i in reqPerms.indices) {
                    val perm = reqPerms[i]
                    val flag = if (i < reqFlags.size) reqFlags[i] else 0
                    val isManifestGranted = (flag and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                    if (isManifestGranted || isSpecialAppOpGranted(perm, pkg.packageName, appInfo?.uid)) {
                        grantedPermsSet.add(perm)
                    }
                }

                // 2. Per-package deep component & signing inspection (avoids TransactionTooLargeException)
                val deepComponentInfo = inspectPackageComponentsAndSigning(pkg.packageName, isSystem)

                val hasActiveAccessibility = activeAccessibilityPkgs.contains(pkg.packageName)
                val hasActiveDeviceAdmin = activeDeviceAdminPkgs.contains(pkg.packageName)
                val hasActiveNotifListener = activeNotificationListenerPkgs.contains(pkg.packageName)

                // Include special service/receiver capabilities in the effective permission audit
                val effectivePermissions = requestedPermsList.toMutableSet()
                if (deepComponentInfo.declaresAccessibilityService || hasActiveAccessibility) {
                    effectivePermissions.add(PermissionAnalyzer.PERM_BIND_ACCESSIBILITY_SERVICE)
                    if (hasActiveAccessibility) {
                        grantedPermsSet.add(PermissionAnalyzer.PERM_BIND_ACCESSIBILITY_SERVICE)
                    }
                }
                if (deepComponentInfo.declaresDeviceAdmin || hasActiveDeviceAdmin) {
                    effectivePermissions.add(PermissionAnalyzer.PERM_BIND_DEVICE_ADMIN)
                    if (hasActiveDeviceAdmin) {
                        grantedPermsSet.add(PermissionAnalyzer.PERM_BIND_DEVICE_ADMIN)
                    }
                }
                if (deepComponentInfo.declaresNotificationListener || hasActiveNotifListener) {
                    effectivePermissions.add(PermissionAnalyzer.PERM_BIND_NOTIFICATION_LISTENER)
                    if (hasActiveNotifListener) {
                        grantedPermsSet.add(PermissionAnalyzer.PERM_BIND_NOTIFICATION_LISTENER)
                    }
                }

                // 3. Install source verification
                val installer = try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        packageManager.getInstallSourceInfo(pkg.packageName).installingPackageName
                    } else {
                        @Suppress("DEPRECATION")
                        packageManager.getInstallerPackageName(pkg.packageName)
                    }
                } catch (_: Exception) {
                    null
                }
                val (installSourceLabel, isSideloaded) = classifyInstallSource(installer, isSystem)

                // 4. APK Binary Inspection (for user apps, and lightweight for system apps)
                val apkInspection: ApkInspectionResult? = if (!isSystem) {
                    ApkInspector.inspectApk(appInfo?.sourceDir ?: appInfo?.publicSourceDir)
                } else null

                // 5. Classify every permission with granted status & harm explanation
                val permissionDetails: List<AppPermissionDetail> = effectivePermissions
                    .map { perm ->
                        PermissionAnalyzer.classifyPermission(
                            permission = perm,
                            isGranted = grantedPermsSet.contains(perm),
                            packageManager = packageManager
                        )
                    }
                    .sortedWith(
                        compareByDescending<AppPermissionDetail> { it.isGranted }
                            .thenByDescending { it.harmLevel.ordinal }
                            .thenByDescending { it.riskWeight }
                            .thenBy { it.simpleName }
                    )

                // 6. Multi-signal Risk Evaluation
                val evaluation = SecurityRiskEngine.evaluateAppRisk(
                    packageName = pkg.packageName,
                    appName = appName,
                    targetSdk = targetSdk,
                    isSystemApp = isSystem,
                    isDebuggable = isDebuggable,
                    requestedPermissions = effectivePermissions.toList(),
                    grantedPermissions = grantedPermsSet,
                    permissionDetails = permissionDetails,
                    isSideloaded = isSideloaded,
                    installSourceLabel = installSourceLabel,
                    usesCleartextTraffic = usesCleartextTraffic,
                    allowsBackup = allowsBackup,
                    isTestOnly = isTestOnly,
                    isDebugSigned = deepComponentInfo.isDebugSigned,
                    unprotectedExportedComponents = deepComponentInfo.unprotectedExportedCount,
                    hasActiveAccessibilityService = hasActiveAccessibility,
                    hasActiveDeviceAdmin = hasActiveDeviceAdmin,
                    hasActiveNotificationListener = hasActiveNotifListener,
                    apkInspection = apkInspection
                )

                result.add(
                    AppSecurityInfo(
                        packageName = pkg.packageName,
                        appName = appName,
                        versionName = pkg.versionName,
                        versionCode = versionCode,
                        targetSdk = targetSdk,
                        minSdk = minSdk,
                        isSystemApp = isSystem,
                        isDebuggable = isDebuggable,
                        requestedPermissions = effectivePermissions.toList(),
                        grantedPermissions = grantedPermsSet.toList(),
                        dangerousPermissions = evaluation.dangerousPermissions,
                        permissionDetails = permissionDetails,
                        riskScore = evaluation.riskScore,
                        riskLevel = evaluation.riskLevel,
                        verdict = evaluation.verdict,
                        riskReasons = evaluation.riskReasons,
                        installSource = installer,
                        installSourceLabel = installSourceLabel,
                        isSideloaded = isSideloaded,
                        usesCleartextTraffic = usesCleartextTraffic,
                        allowsBackup = allowsBackup,
                        isTestOnly = isTestOnly,
                        isDebugSigned = deepComponentInfo.isDebugSigned,
                        signerSha256 = deepComponentInfo.signerSha256,
                        signerSubject = deepComponentInfo.signerSubject,
                        exportedComponentsCount = deepComponentInfo.totalExportedCount,
                        unprotectedExportedComponentsCount = deepComponentInfo.unprotectedExportedCount,
                        hasActiveAccessibilityService = hasActiveAccessibility,
                        hasActiveDeviceAdmin = hasActiveDeviceAdmin,
                        hasActiveNotificationListener = hasActiveNotifListener,
                        apkInspection = apkInspection
                    )
                )
            }
        } catch (_: Exception) {
            // Fallback gracefully on security or platform error
        }

        result.sortedWith(
            compareBy<AppSecurityInfo> { it.isSystemApp }
                .thenByDescending { it.riskScore }
                .thenByDescending { it.grantedHarmfulPermissions.size }
        )
    }

    private data class DeepPackageMeta(
        val totalExportedCount: Int = 0,
        val unprotectedExportedCount: Int = 0,
        val declaresAccessibilityService: Boolean = false,
        val declaresDeviceAdmin: Boolean = false,
        val declaresNotificationListener: Boolean = false,
        val isDebugSigned: Boolean = false,
        val signerSha256: String? = null,
        val signerSubject: String? = null
    )

    private fun inspectPackageComponentsAndSigning(
        packageName: String,
        isSystemApp: Boolean
    ): DeepPackageMeta {
        return try {
            @Suppress("DEPRECATION")
            val signFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val flags = PackageManager.GET_SERVICES or
                PackageManager.GET_RECEIVERS or
                PackageManager.GET_PROVIDERS or
                (if (!isSystemApp) PackageManager.GET_ACTIVITIES else 0) or
                signFlag

            val pkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, flags)
            }

            var totalExported = 0
            var unprotectedExported = 0
            var declaresA11y = false
            var declaresAdmin = false
            var declaresNotif = false

            pkg.services?.forEach { service ->
                if (service.permission == PermissionAnalyzer.PERM_BIND_ACCESSIBILITY_SERVICE) {
                    declaresA11y = true
                }
                if (service.permission == PermissionAnalyzer.PERM_BIND_NOTIFICATION_LISTENER) {
                    declaresNotif = true
                }
                if (service.exported) {
                    totalExported++
                    if (service.permission.isNullOrBlank()) {
                        unprotectedExported++
                    }
                }
            }

            pkg.receivers?.forEach { receiver ->
                if (receiver.permission == PermissionAnalyzer.PERM_BIND_DEVICE_ADMIN) {
                    declaresAdmin = true
                }
                if (receiver.exported) {
                    totalExported++
                    if (receiver.permission.isNullOrBlank()) {
                        unprotectedExported++
                    }
                }
            }

            pkg.providers?.forEach { provider ->
                if (provider.exported) {
                    totalExported++
                    if (provider.readPermission.isNullOrBlank() && provider.writePermission.isNullOrBlank()) {
                        unprotectedExported++
                    }
                }
            }

            pkg.activities?.forEach { activity ->
                if (activity.exported) {
                    totalExported++
                }
            }

            val signature: Signature? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkg.signingInfo?.apkContentsSigners?.firstOrNull()
                    ?: pkg.signingInfo?.signingCertificateHistory?.firstOrNull()
            } else {
                @Suppress("DEPRECATION")
                pkg.signatures?.firstOrNull()
            }

            var isDebugSigned = false
            var signerSha256: String? = null
            var signerSubject: String? = null

            if (signature != null) {
                val bytes = signature.toByteArray()
                signerSha256 = MessageDigest.getInstance("SHA-256")
                    .digest(bytes)
                    .joinToString(":") { "%02X".format(it) }
                try {
                    val certFactory = CertificateFactory.getInstance("X.509")
                    val cert = certFactory.generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
                    val subject = cert?.subjectX500Principal?.name
                    signerSubject = subject
                    if (subject != null && subject.contains("Android Debug", ignoreCase = true)) {
                        isDebugSigned = true
                    }
                } catch (_: Exception) {
                }
            }

            DeepPackageMeta(
                totalExportedCount = totalExported,
                unprotectedExportedCount = unprotectedExported,
                declaresAccessibilityService = declaresA11y,
                declaresDeviceAdmin = declaresAdmin,
                declaresNotificationListener = declaresNotif,
                isDebugSigned = isDebugSigned,
                signerSha256 = signerSha256,
                signerSubject = signerSubject
            )
        } catch (_: Exception) {
            DeepPackageMeta()
        }
    }

    private fun isSpecialAppOpGranted(permission: String, packageName: String, uid: Int?): Boolean {
        if (uid == null) return false
        val opStr = when (permission) {
            android.Manifest.permission.SYSTEM_ALERT_WINDOW -> AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW
            PermissionAnalyzer.PERM_PACKAGE_USAGE_STATS -> AppOpsManager.OPSTR_GET_USAGE_STATS
            android.Manifest.permission.WRITE_SETTINGS -> AppOpsManager.OPSTR_WRITE_SETTINGS
            else -> null
        } ?: return false

        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(opStr, uid, packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(opStr, uid, packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun queryActiveAccessibilityPackages(): Set<String> {
        return try {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
                ?: return emptySet()
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun queryActiveDeviceAdminPackages(): Set<String> {
        return try {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return emptySet()
            dpm.activeAdmins?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun queryActiveNotificationListenerPackages(): Set<String> {
        return try {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return emptySet()
            flat.split(":")
                .mapNotNull { ComponentName.unflattenFromString(it.trim())?.packageName }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun createLaunchIntent(packageName: String): Intent? {
        return packageManager.getLaunchIntentForPackage(packageName)
    }

    fun createAppDetailsIntent(packageName: String): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createUninstallIntent(packageName: String): Intent {
        return Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
