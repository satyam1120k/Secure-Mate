package com.example.securemate

import android.Manifest
import com.example.securemate.domain.model.ApkInspectionResult
import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.AppVerdict
import com.example.securemate.domain.model.DeviceSecurityInfo
import com.example.securemate.domain.model.PermissionHarmLevel
import com.example.securemate.domain.model.RiskLevel
import com.example.securemate.security.apps.ApkInspector
import com.example.securemate.security.apps.AppSecurityAnalyzer
import com.example.securemate.security.permissions.PermissionAnalyzer
import com.example.securemate.security.risk.SecurityRiskEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SecurityAnalyzerUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `trusted Play Store app with safe permissions is classified as SECURE`() {
        val eval = SecurityRiskEngine.evaluateAppRisk(
            packageName = "com.example.notes",
            appName = "Clean Notes",
            targetSdk = 35,
            isSystemApp = false,
            isDebuggable = false,
            requestedPermissions = listOf(
                Manifest.permission.INTERNET,
                Manifest.permission.POST_NOTIFICATIONS
            ),
            grantedPermissions = setOf(
                Manifest.permission.INTERNET,
                Manifest.permission.POST_NOTIFICATIONS
            ),
            isSideloaded = false,
            installSourceLabel = "Google Play Store"
        )

        assertEquals(AppVerdict.SECURE, eval.verdict)
        assertEquals(RiskLevel.LOW, eval.riskLevel)
        assertTrue(eval.riskScore < 30)
    }

    @Test
    fun `app with denied manifest permissions is not falsely marked HARMFUL`() {
        val eval = SecurityRiskEngine.evaluateAppRisk(
            packageName = "com.example.denied",
            appName = "Denied Perms App",
            targetSdk = 35,
            isSystemApp = false,
            isDebuggable = false,
            requestedPermissions = listOf(
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.READ_CONTACTS
            ),
            grantedPermissions = emptySet(),
            isSideloaded = false,
            installSourceLabel = "Google Play Store"
        )

        assertEquals(AppVerdict.SECURE, eval.verdict)
        assertTrue(eval.riskScore < 30)
    }

    @Test
    fun `sideloaded app with granted harmful permissions and overlay is HARMFUL`() {
        val perms = listOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.SYSTEM_ALERT_WINDOW,
            PermissionAnalyzer.PERM_REQUEST_INSTALL_PACKAGES,
            Manifest.permission.INTERNET
        )
        val granted = perms.toSet()

        val eval = SecurityRiskEngine.evaluateAppRisk(
            packageName = "com.evil.dropper",
            appName = "Free Booster",
            targetSdk = 33,
            isSystemApp = false,
            isDebuggable = false,
            requestedPermissions = perms,
            grantedPermissions = granted,
            isSideloaded = true,
            installSourceLabel = "Sideloaded via APK Installer"
        )

        assertEquals(AppVerdict.HARMFUL, eval.verdict)
        assertTrue(eval.riskScore >= 60)
        assertTrue(eval.dangerousPermissions.contains(Manifest.permission.READ_SMS))
        assertTrue(eval.riskReasons.any { it.contains("Granted harmful permission") })
        assertTrue(eval.riskReasons.any { it.contains("Dropper pattern") })
    }

    @Test
    fun `app with active accessibility service and embedded APK payload is HARMFUL`() {
        val eval = SecurityRiskEngine.evaluateAppRisk(
            packageName = "com.example.trojan",
            appName = "Screen Helper",
            targetSdk = 34,
            isSystemApp = false,
            isDebuggable = false,
            requestedPermissions = listOf(PermissionAnalyzer.PERM_BIND_ACCESSIBILITY_SERVICE),
            grantedPermissions = setOf(PermissionAnalyzer.PERM_BIND_ACCESSIBILITY_SERVICE),
            hasActiveAccessibilityService = true,
            apkInspection = ApkInspectionResult(
                apkSizeBytes = 2_000_000L,
                dexCount = 2,
                embeddedPayloads = listOf("assets/payload.apk"),
                inspectionSucceeded = true
            )
        )

        assertEquals(AppVerdict.HARMFUL, eval.verdict)
        assertTrue(eval.riskScore >= 75)
        assertTrue(eval.riskReasons.any { it.contains("Active Accessibility Service") })
        assertTrue(eval.riskReasons.any { it.contains("Embedded executable payload") })
    }

    @Test
    fun `apk inspector detects dex files, native libs, and embedded payloads`() {
        val fakeApk: File = tempFolder.newFile("sample.apk")
        ZipOutputStream(fakeApk.outputStream()).use { zos ->
            listOf(
                "AndroidManifest.xml",
                "classes.dex",
                "classes2.dex",
                "lib/arm64-v8a/libcrypto.so",
                "res/xml/network_security_config.xml",
                "assets/secondary.dex"
            ).forEach { entryName ->
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(byteArrayOf(1, 2, 3))
                zos.closeEntry()
            }
        }

        val result = ApkInspector.inspectApk(fakeApk.absolutePath)
        assertTrue(result.inspectionSucceeded)
        assertEquals(2, result.dexCount)
        assertEquals(1, result.nativeLibraryCount)
        assertTrue(result.hasNetworkSecurityConfig)
        assertEquals(listOf("assets/secondary.dex"), result.embeddedPayloads)
    }

    @Test
    fun `permission analyzer separates granted vs denied apps and identifies harm levels`() {
        val smsDetailGranted = PermissionAnalyzer.classifyPermission(
            permission = Manifest.permission.READ_SMS,
            isGranted = true
        )
        assertEquals(PermissionHarmLevel.CRITICAL, smsDetailGranted.harmLevel)
        assertTrue(smsDetailGranted.isGranted)

        val internetDetail = PermissionAnalyzer.classifyPermission(
            permission = Manifest.permission.INTERNET,
            isGranted = true
        )
        assertEquals(PermissionHarmLevel.SAFE, internetDetail.harmLevel)

        val appWithGranted = AppSecurityInfo(
            packageName = "com.granted.app",
            appName = "Granted App",
            versionName = "1.0",
            versionCode = 1L,
            targetSdk = 34,
            minSdk = 24,
            isSystemApp = false,
            isDebuggable = false,
            requestedPermissions = listOf(Manifest.permission.READ_SMS),
            grantedPermissions = listOf(Manifest.permission.READ_SMS),
            dangerousPermissions = listOf(Manifest.permission.READ_SMS),
            permissionDetails = listOf(smsDetailGranted),
            riskScore = 70,
            riskLevel = RiskLevel.HIGH,
            verdict = AppVerdict.HARMFUL,
            riskReasons = emptyList()
        )
        val appWithDenied = appWithGranted.copy(
            packageName = "com.denied.app",
            appName = "Denied App",
            grantedPermissions = emptyList(),
            permissionDetails = listOf(smsDetailGranted.copy(isGranted = false)),
            riskScore = 10,
            riskLevel = RiskLevel.LOW,
            verdict = AppVerdict.SECURE
        )

        val summary = PermissionAnalyzer.analyzePermissions(listOf(appWithGranted, appWithDenied))
        val smsSummary = summary.first { it.name == Manifest.permission.READ_SMS }
        assertEquals(2, smsSummary.appsUsingCount)
        assertEquals(1, smsSummary.appsGrantedCount)
        assertTrue(smsSummary.appGrants.first { it.packageName == "com.granted.app" }.isGranted)
        assertFalse(smsSummary.appGrants.first { it.packageName == "com.denied.app" }.isGranted)
    }

    @Test
    fun `install source classifier identifies trusted stores vs sideloaded sources`() {
        val (playLabel, playSideloaded) = AppSecurityAnalyzer.classifyInstallSource("com.android.vending", false)
        assertEquals("Google Play Store", playLabel)
        assertFalse(playSideloaded)

        val (unknownLabel, unknownSideloaded) = AppSecurityAnalyzer.classifyInstallSource(null, false)
        assertTrue(unknownSideloaded)
        assertTrue(unknownLabel.contains("Sideloaded"))

        val (sysLabel, sysSideloaded) = AppSecurityAnalyzer.classifyInstallSource(null, true)
        assertEquals("Pre-installed System", sysLabel)
        assertFalse(sysSideloaded)
    }

    @Test
    fun `overall score penalizes permissive SELinux, unencrypted storage, and harmful apps`() {
        val smsDetail = PermissionAnalyzer.classifyPermission(Manifest.permission.READ_SMS, isGranted = true)
        val overlayDetail = PermissionAnalyzer.classifyPermission(Manifest.permission.SYSTEM_ALERT_WINDOW, isGranted = true)
        val harmfulApp = AppSecurityInfo(
            packageName = "com.evil.app",
            appName = "Evil App",
            versionName = "1.0",
            versionCode = 1L,
            targetSdk = 27,
            minSdk = 21,
            isSystemApp = false,
            isDebuggable = true,
            requestedPermissions = listOf(Manifest.permission.READ_SMS, Manifest.permission.SYSTEM_ALERT_WINDOW),
            grantedPermissions = listOf(Manifest.permission.READ_SMS, Manifest.permission.SYSTEM_ALERT_WINDOW),
            dangerousPermissions = listOf(Manifest.permission.READ_SMS, Manifest.permission.SYSTEM_ALERT_WINDOW),
            permissionDetails = listOf(smsDetail, overlayDetail),
            riskScore = 85,
            riskLevel = RiskLevel.CRITICAL,
            verdict = AppVerdict.HARMFUL,
            riskReasons = listOf("Harmful")
        )
        val harmfulApps = listOf(
            harmfulApp,
            harmfulApp.copy(packageName = "com.evil.app2", appName = "Evil App 2"),
            harmfulApp.copy(packageName = "com.evil.app3", appName = "Evil App 3")
        )

        val insecureDevice = DeviceSecurityInfo(
            androidVersion = "14",
            apiLevel = 34,
            securityPatch = "2024-01-01",
            patchAgeDays = 300L,
            deviceModel = "TestPhone",
            manufacturer = "TestOEM",
            isDeviceSecure = false,
            isKeyguardSecure = false,
            storageEncryptionStatus = "Not Encrypted",
            isStorageEncrypted = false,
            seLinuxStatus = "Permissive",
            isSeLinuxPermissive = true,
            isDeveloperOptionsEnabled = true,
            isAdbEnabled = true,
            isPackageVerifierEnabled = false,
            httpProxyConfigured = "10.0.0.2:8080",
            rootIndicatorsDetected = true,
            rootIndicatorsList = listOf("su binary present"),
            playProtectNote = ""
        )

        val score = SecurityRiskEngine.calculateOverallSecurityScore(
            apps = harmfulApps,
            deviceInfo = insecureDevice
        )

        assertEquals(0, score.deviceScore)
        assertTrue(score.appScore < 5)
        assertTrue(score.overallScore < 50)
    }
}
