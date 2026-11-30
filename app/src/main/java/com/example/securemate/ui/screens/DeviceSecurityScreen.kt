package com.example.securemate.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.securemate.domain.model.DeviceSecurityInfo
import com.example.securemate.domain.model.SecurityScore
import com.example.securemate.ui.components.SecurityCard
import com.example.securemate.ui.theme.CyanPrimary
import com.example.securemate.ui.theme.SecurityAmber
import com.example.securemate.ui.theme.SecurityGreen
import com.example.securemate.ui.theme.SecurityRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceSecurityScreen(
    deviceInfo: DeviceSecurityInfo?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    securityScore: SecurityScore? = null,
    onNavigateToChecklist: (() -> Unit)? = null
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Device Security", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        modifier = modifier.testTag("device_security_screen")
    ) { innerPadding ->
        if (deviceInfo == null) {
            Text("Loading device information...", modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 0. Individual Device Security Score & Check Breakdown
            item {
                val devScore = securityScore?.deviceScore
                val devColor = when {
                    devScore == null -> CyanPrimary
                    devScore >= 20 -> SecurityGreen
                    devScore >= 14 -> SecurityAmber
                    else -> SecurityRed
                }

                SecurityCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Device Security Audit",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Individual results for every device check",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (devScore != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = devColor.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "$devScore / 25",
                                        color = devColor,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        DeviceCheckImpactRow(
                            title = "Screen Lock / PIN / Biometrics",
                            passed = deviceInfo.isKeyguardSecure,
                            detail = if (deviceInfo.isKeyguardSecure) "✓ Armed" else "✕ Disabled (-10 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Hardware Keystore Lock",
                            passed = deviceInfo.isDeviceSecure,
                            detail = if (deviceInfo.isDeviceSecure) "✓ Secured" else "✕ Unlocked (-4 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Storage Encryption",
                            passed = deviceInfo.isStorageEncrypted,
                            detail = if (deviceInfo.isStorageEncrypted) "✓ ${deviceInfo.storageEncryptionStatus}" else "✕ ${deviceInfo.storageEncryptionStatus} (-6 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "SELinux Enforcement",
                            passed = !deviceInfo.isSeLinuxPermissive,
                            detail = if (!deviceInfo.isSeLinuxPermissive) "✓ ${deviceInfo.seLinuxStatus}" else "✕ Permissive (-8 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Root & OS Integrity",
                            passed = !deviceInfo.rootIndicatorsDetected,
                            detail = if (!deviceInfo.rootIndicatorsDetected) "✓ Clean" else "⚠ ${deviceInfo.rootIndicatorsList.size} indicator(s) (-8 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Play Protect Package Verifier",
                            passed = deviceInfo.isPackageVerifierEnabled,
                            detail = if (deviceInfo.isPackageVerifierEnabled) "✓ Enabled" else "✕ Disabled (-3 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Developer Options",
                            passed = !deviceInfo.isDeveloperOptionsEnabled,
                            detail = if (!deviceInfo.isDeveloperOptionsEnabled) "✓ Off" else "⚠ Enabled (-2 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "USB / Wireless Debugging (ADB)",
                            passed = !deviceInfo.isAdbEnabled && !deviceInfo.isWirelessAdbEnabled,
                            detail = if (!deviceInfo.isAdbEnabled && !deviceInfo.isWirelessAdbEnabled) "✓ Off" else "⚠ Active (-3 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Third-Party Accessibility / Admin",
                            passed = deviceInfo.activeAccessibilityServices.isEmpty() && deviceInfo.activeDeviceAdmins.isEmpty(),
                            detail = if (deviceInfo.activeAccessibilityServices.isEmpty() && deviceInfo.activeDeviceAdmins.isEmpty()) "✓ None Active" else "⚠ Active (-2 to -4 pts)"
                        )
                        DeviceCheckImpactRow(
                            title = "Network HTTP Proxy",
                            passed = deviceInfo.httpProxyConfigured == null,
                            detail = if (deviceInfo.httpProxyConfigured == null) "✓ None" else "⚠ ${deviceInfo.httpProxyConfigured} (-2 pts)"
                        )

                        if (onNavigateToChecklist != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onNavigateToChecklist,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open Full Hardening Checklist")
                            }
                        }
                    }
                }
            }

            // 1. Device Overview Card
            item {
                SecurityCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${deviceInfo.manufacturer} ${deviceInfo.deviceModel}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Android ${deviceInfo.androidVersion} (API ${deviceInfo.apiLevel}) • Build: ${deviceInfo.buildType}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = "Security Patch Level",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = deviceInfo.securityPatch,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val patchAge = deviceInfo.patchAgeDays
                            val patchColor = when {
                                patchAge == null -> MaterialTheme.colorScheme.onSurfaceVariant
                                patchAge < 90 -> SecurityGreen
                                patchAge < 180 -> SecurityAmber
                                else -> SecurityRed
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = patchColor.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = if (patchAge != null) "$patchAge days old" else "Verified",
                                    color = patchColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_SYSTEM_UPDATE_SETTINGS))
                                } catch (_: Exception) {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check for OS Updates")
                        }
                    }
                }
            }

            // 2. Hardware Keystore, Lock Screen & Storage Encryption
            item {
                Text(
                    text = "Lock Screen, Keystore & Encryption",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                SecurityCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (deviceInfo.isKeyguardSecure) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (deviceInfo.isKeyguardSecure) SecurityGreen else SecurityRed
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (deviceInfo.isKeyguardSecure) "Screen Lock & Keyguard Armed" else "Screen Lock Disabled",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (deviceInfo.isKeyguardSecure)
                                        "Biometrics / PIN credentials gate cryptographic keystore operations."
                                    else "Cryptographic keys are vulnerable to unauthenticated local use.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        DeviceStatusLine(
                            label = "Storage Encryption",
                            status = deviceInfo.storageEncryptionStatus,
                            color = if (deviceInfo.isStorageEncrypted) SecurityGreen else SecurityRed
                        )
                        DeviceStatusLine(
                            label = "Hardware Keystore",
                            status = if (deviceInfo.isDeviceSecure) "Secured" else "Unlocked",
                            color = if (deviceInfo.isDeviceSecure) SecurityGreen else SecurityAmber
                        )
                    }
                }
            }

            // 3. System Integrity, SELinux, Verified Boot & Root Heuristics
            item {
                Text(
                    text = "OS Integrity, SELinux & Root Checks",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                SecurityCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (!deviceInfo.rootIndicatorsDetected && !deviceInfo.isSeLinuxPermissive) Icons.Default.Shield else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (!deviceInfo.rootIndicatorsDetected && !deviceInfo.isSeLinuxPermissive) SecurityGreen else SecurityRed
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (!deviceInfo.rootIndicatorsDetected && !deviceInfo.isSeLinuxPermissive)
                                        "OS Integrity Intact" else "Integrity Indicators Detected",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Checks SU/Magisk/KernelSU/Xposed artifacts, /proc/mounts, SELinux, and bootloader state.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DeviceStatusLine(
                            label = "SELinux Mode",
                            status = deviceInfo.seLinuxStatus,
                            color = if (deviceInfo.isSeLinuxPermissive) SecurityRed else SecurityGreen
                        )
                        DeviceStatusLine(
                            label = "Verified Boot",
                            status = deviceInfo.verifiedBootState,
                            color = if (deviceInfo.verifiedBootState.equals("orange", ignoreCase = true)) SecurityRed else MaterialTheme.colorScheme.onSurface
                        )
                        DeviceStatusLine(
                            label = "Bootloader Lock",
                            status = deviceInfo.bootloaderLocked,
                            color = if (deviceInfo.bootloaderLocked == "Unlocked") SecurityRed else MaterialTheme.colorScheme.onSurface
                        )

                        if (deviceInfo.rootIndicatorsDetected) {
                            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            deviceInfo.rootIndicatorsList.forEach { indicator ->
                                Text(
                                    text = "• $indicator",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecurityAmber
                                )
                            }
                        }
                    }
                }
            }

            // 4. Privileged Services & Unknown Sources
            item {
                Text(
                    text = "Privileged Apps & Install Security",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                SecurityCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeviceStatusLine(
                            label = "Play Protect Verifier",
                            status = if (deviceInfo.isPackageVerifierEnabled) "Enabled" else "Disabled",
                            color = if (deviceInfo.isPackageVerifierEnabled) SecurityGreen else SecurityRed
                        )
                        DeviceStatusLine(
                            label = "Unknown APK Installers",
                            status = if (deviceInfo.unknownSourcesInstallers.isEmpty()) "None Granted"
                            else "${deviceInfo.unknownSourcesInstallers.size} (${deviceInfo.unknownSourcesInstallers.take(2).joinToString(", ")})",
                            color = if (deviceInfo.unknownSourcesInstallers.isEmpty()) SecurityGreen else SecurityAmber
                        )
                        DeviceStatusLine(
                            label = "Active Accessibility Apps",
                            status = if (deviceInfo.activeAccessibilityServices.isEmpty()) "None"
                            else deviceInfo.activeAccessibilityServices.joinToString(", "),
                            color = if (deviceInfo.activeAccessibilityServices.isEmpty()) SecurityGreen else SecurityAmber
                        )
                        DeviceStatusLine(
                            label = "Active Device Admins",
                            status = if (deviceInfo.activeDeviceAdmins.isEmpty()) "None"
                            else deviceInfo.activeDeviceAdmins.joinToString(", "),
                            color = if (deviceInfo.activeDeviceAdmins.isEmpty()) SecurityGreen else SecurityAmber
                        )
                        DeviceStatusLine(
                            label = "Notification Readers",
                            status = if (deviceInfo.activeNotificationListeners.isEmpty()) "None"
                            else deviceInfo.activeNotificationListeners.joinToString(", "),
                            color = if (deviceInfo.activeNotificationListeners.isEmpty()) SecurityGreen else SecurityAmber
                        )
                    }
                }
            }

            // 5. Attack Surface & Network Posture
            item {
                Text(
                    text = "Attack Surface & Network Posture",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                SecurityCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeviceStatusLine(
                            label = "Developer Options",
                            status = if (deviceInfo.isDeveloperOptionsEnabled) "Enabled (Attention)" else "Disabled (Secure)",
                            color = if (deviceInfo.isDeveloperOptionsEnabled) SecurityAmber else SecurityGreen
                        )
                        DeviceStatusLine(
                            label = "USB Debugging (ADB)",
                            status = if (deviceInfo.isAdbEnabled) "Active (Attention)" else "Disabled (Secure)",
                            color = if (deviceInfo.isAdbEnabled) SecurityAmber else SecurityGreen
                        )
                        DeviceStatusLine(
                            label = "Wireless Debugging",
                            status = if (deviceInfo.isWirelessAdbEnabled) "Active (Attention)" else "Disabled (Secure)",
                            color = if (deviceInfo.isWirelessAdbEnabled) SecurityAmber else SecurityGreen
                        )
                        DeviceStatusLine(
                            label = "Network / VPN",
                            status = "${deviceInfo.networkTransport} • VPN ${if (deviceInfo.isVpnActive) "Active" else "Off"}",
                            color = if (deviceInfo.isVpnActive) SecurityGreen else MaterialTheme.colorScheme.onSurface
                        )
                        DeviceStatusLine(
                            label = "Private DNS (DoT)",
                            status = deviceInfo.privateDnsMode,
                            color = if (deviceInfo.privateDnsMode.equals("Off", ignoreCase = true)) SecurityAmber else SecurityGreen
                        )
                        DeviceStatusLine(
                            label = "HTTP Proxy",
                            status = deviceInfo.httpProxyConfigured ?: "None",
                            color = if (deviceInfo.httpProxyConfigured != null) SecurityRed else SecurityGreen
                        )

                        if (deviceInfo.isDeveloperOptionsEnabled || deviceInfo.isAdbEnabled || deviceInfo.isWirelessAdbEnabled) {
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open Developer Options")
                            }
                        }
                    }
                }
            }

            // 6. Google Play Protect Transparency Card
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = CyanPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Platform API Transparency Notice",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = deviceInfo.playProtectNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceCheckImpactRow(
    title: String,
    passed: Boolean,
    detail: String
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
        Text(
            text = detail,
            color = if (passed) SecurityGreen else if (detail.startsWith("✕")) SecurityRed else SecurityAmber,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.weight(0.45f)
        )
    }
}

@Composable
private fun DeviceStatusLine(
    label: String,
    status: String,
    color: Color
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = status,
            color = color,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.weight(0.55f)
        )
    }
}
