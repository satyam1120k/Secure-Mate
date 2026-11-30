package com.example.securemate.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.securemate.domain.model.AppPermissionDetail
import com.example.securemate.domain.model.AppSecurityInfo
import com.example.securemate.domain.model.AppVerdict
import com.example.securemate.domain.model.PermissionHarmLevel
import com.example.securemate.security.apps.AppSecurityAnalyzer
import com.example.securemate.ui.components.SecurityCard
import com.example.securemate.ui.components.VerdictBadge
import com.example.securemate.ui.theme.SecurityAmber
import com.example.securemate.ui.theme.SecurityGreen
import com.example.securemate.ui.theme.SecurityOrange
import com.example.securemate.ui.theme.SecurityRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailScreen(
    app: AppSecurityInfo?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val analyzer = remember(context) { AppSecurityAnalyzer(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(app?.appName ?: "App Details", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        modifier = modifier.testTag("app_detail_screen")
    ) { innerPadding ->
        if (app == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Text("Application information not found.")
            }
            return@Scaffold
        }

        val concerningPerms = app.permissionDetails.filter { it.harmLevel != PermissionHarmLevel.SAFE }
        val safePerms = app.permissionDetails.filter { it.harmLevel == PermissionHarmLevel.SAFE }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 1. Verdict & Identity Header Card
            item {
                val verdictTitle = when (app.verdict) {
                    AppVerdict.SECURE -> "Secure Application"
                    AppVerdict.CAUTION -> "Caution Recommended"
                    AppVerdict.HARMFUL -> "Potentially Harmful Application"
                }
                val verdictSummary = when (app.verdict) {
                    AppVerdict.SECURE -> "No harmful granted permissions or suspicious APK indicators found."
                    AppVerdict.CAUTION -> "Holds moderate-risk permissions or legacy/sideloaded flags that merit review."
                    AppVerdict.HARMFUL -> "Exhibits high-risk granted permissions, active special privileges, or suspicious APK/install traits."
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = app.verdict.color.copy(alpha = 0.12f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, app.verdict.color.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = if (app.verdict == AppVerdict.SECURE) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = app.verdict.color,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = verdictTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = app.verdict.color
                            )
                            Text(
                                text = verdictSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            item {
                SecurityCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(app.verdict.color.copy(alpha = 0.16f))
                            ) {
                                Text(
                                    text = app.appName.firstOrNull()?.uppercase() ?: "A",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = app.verdict.color
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            VerdictBadge(verdict = app.verdict)
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SpecItem(label = "Version", value = app.versionName ?: "Unknown")
                            SpecItem(label = "Target SDK", value = app.targetSdk?.toString() ?: "N/A")
                            SpecItem(label = "Type", value = if (app.isSystemApp) "System" else "User App")
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SpecItem(label = "Install Source", value = app.installSourceLabel)
                            SpecItem(
                                label = "Granted / Total",
                                value = "${app.grantedPermissions.size} / ${app.requestedPermissions.size}"
                            )
                        }
                    }
                }
            }

            // 2. Action Buttons
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            val intent = analyzer.createLaunchIntent(app.packageName)
                            if (intent != null) {
                                context.startActivity(intent)
                            } else {
                                Toast.makeText(context, "Cannot launch this application directly", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("launch_app_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open")
                    }

                    Button(
                        onClick = {
                            context.startActivity(analyzer.createAppDetailsIntent(app.packageName))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("app_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Manage Perms")
                    }

                    if (!app.isSystemApp) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(analyzer.createUninstallIntent(app.packageName))
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SecurityRed
                            ),
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("uninstall_app_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Uninstall")
                        }
                    }
                }
            }

            // 3. APK, Certificate & Device Privilege Inspection
            item {
                Text(
                    text = "APK, Certificate & Privilege Audit",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                SecurityCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuditStatusRow(
                            label = "Origin Verification",
                            value = if (app.isSideloaded && !app.isSystemApp) "Sideloaded (${app.installSourceLabel})" else app.installSourceLabel,
                            isWarning = app.isSideloaded && !app.isSystemApp
                        )
                        AuditStatusRow(
                            label = "Signing Certificate",
                            value = if (app.isDebugSigned) "Debug Certificate (Unsafe)" else (app.signerSha256?.take(23)?.plus("...") ?: "Verified"),
                            isWarning = app.isDebugSigned
                        )
                        AuditStatusRow(
                            label = "Cleartext HTTP Traffic",
                            value = if (app.usesCleartextTraffic) "Allowed (Unencrypted)" else "Restricted",
                            isWarning = app.usesCleartextTraffic && !app.isSystemApp
                        )
                        AuditStatusRow(
                            label = "Debuggable Flag",
                            value = if (app.isDebuggable) "Debuggable (High Risk)" else "Disabled",
                            isWarning = app.isDebuggable
                        )
                        AuditStatusRow(
                            label = "Exported Components",
                            value = "${app.exportedComponentsCount} exported (${app.unprotectedExportedComponentsCount} unprotected)",
                            isWarning = app.unprotectedExportedComponentsCount > 0 && !app.isSystemApp
                        )
                        AuditStatusRow(
                            label = "Active Special Privileges",
                            value = buildList {
                                if (app.hasActiveAccessibilityService) add("Accessibility")
                                if (app.hasActiveDeviceAdmin) add("Device Admin")
                                if (app.hasActiveNotificationListener) add("Notification Reader")
                            }.ifEmpty { listOf("None Active") }.joinToString(", "),
                            isWarning = app.hasActiveAccessibilityService || app.hasActiveDeviceAdmin || app.hasActiveNotificationListener
                        )
                        app.apkInspection?.takeIf { it.inspectionSucceeded }?.let { apk ->
                            val sizeMb = String.format(java.util.Locale.US, "%.1f MB", apk.apkSizeBytes / (1024.0 * 1024.0))
                            AuditStatusRow(
                                label = "APK Binary Structure",
                                value = "$sizeMb • ${apk.dexCount} DEX • ${apk.nativeLibraryCount} native libs",
                                isWarning = apk.embeddedPayloads.isNotEmpty()
                            )
                            if (apk.embeddedPayloads.isNotEmpty()) {
                                Text(
                                    text = "⚠ Embedded payloads inside APK: ${apk.embeddedPayloads.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecurityRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 4. Risk Evaluation & Transparent Explanations
            item {
                Text(
                    text = "Risk Analysis & Reasons",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(8.dp))

                SecurityCard {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Composite Risk Score",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${app.riskScore} / 100",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = app.verdict.color
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(10.dp))

                        app.riskReasons.forEach { reason ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Text(
                                    text = "•",
                                    color = app.verdict.color,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // 5. Harmful & Sensitive Permissions Section
            item {
                Text(
                    text = "Harmful & Sensitive Permissions (${concerningPerms.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Shows which permissions are harmful in this app and whether they are currently granted on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (concerningPerms.isEmpty()) {
                item {
                    SecurityCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = SecurityGreen)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "No harmful or sensitive permissions declared or granted for this app.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            } else {
                items(concerningPerms, key = { "harm_${it.permission}" }) { detail ->
                    PermissionDetailCard(detail = detail)
                }
            }

            // 6. Standard / Safe Permissions Section
            item {
                Text(
                    text = "Standard / Safe Permissions (${safePerms.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (safePerms.isEmpty()) {
                item {
                    Text(
                        text = "No additional standard permissions declared.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(safePerms, key = { "safe_${it.permission}" }) { detail ->
                    PermissionDetailCard(detail = detail)
                }
            }
        }
    }
}

@Composable
private fun AuditStatusRow(
    label: String,
    value: String,
    isWarning: Boolean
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
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isWarning) SecurityOrange else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun PermissionDetailCard(detail: AppPermissionDetail) {
    val borderColor = when {
        detail.harmLevel == PermissionHarmLevel.SAFE -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        detail.isGranted -> detail.harmLevel.color.copy(alpha = 0.55f)
        else -> SecurityAmber.copy(alpha = 0.3f)
    }

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail.simpleName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = detail.permission,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = detail.harmLevel.color.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = detail.harmLevel.label,
                            color = detail.harmLevel.color,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }

                    if (detail.harmLevel != PermissionHarmLevel.SAFE) {
                        val grantColor = if (detail.isGranted) SecurityRed else SecurityGreen
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = grantColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (detail.isGranted) "GRANTED" else "NOT GRANTED",
                                color = grantColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (detail.harmLevel != PermissionHarmLevel.SAFE) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = detail.harmReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (detail.isGranted) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Action: ${detail.recommendation}",
                        style = MaterialTheme.typography.labelSmall,
                        color = detail.harmLevel.color,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun SpecItem(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}
