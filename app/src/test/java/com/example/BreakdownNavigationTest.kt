package com.example.securemate

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.securemate.domain.model.DeviceSecurityInfo
import com.example.securemate.domain.model.ScoreCategoryBreakdown
import com.example.securemate.domain.model.SecurityScore
import com.example.securemate.ui.components.ScoreBreakdownRow
import com.example.securemate.ui.screens.DeviceSecurityScreen
import com.example.securemate.ui.theme.SecureMateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h915dp", sdk = [34])
class BreakdownNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `clicking ScoreBreakdownRow triggers navigation callback`() {
        var clickedCategory: String? = null
        val item = ScoreCategoryBreakdown(
            category = "Applications",
            earnedScore = 8,
            maxScore = 20,
            statusIcon = "✕",
            statusText = "Harmful Apps Found",
            explanation = "2 harmful apps detected."
        )

        composeTestRule.setContent {
            SecureMateTheme {
                ScoreBreakdownRow(
                    breakdown = item,
                    onClick = { clickedCategory = item.category }
                )
            }
        }

        composeTestRule.onNodeWithTag("breakdown_row_applications").performClick()
        assertEquals("Applications", clickedCategory)
    }

    @Test
    fun `DeviceSecurityScreen displays individual device check results and score`() {
        var checklistOpened = false
        val deviceInfo = DeviceSecurityInfo(
            androidVersion = "14",
            apiLevel = 34,
            securityPatch = "2026-09-05",
            patchAgeDays = 30L,
            deviceModel = "Pixel",
            manufacturer = "Google",
            isDeviceSecure = false,
            isKeyguardSecure = false,
            storageEncryptionStatus = "Encrypted (File-Based)",
            isStorageEncrypted = true,
            seLinuxStatus = "Enforcing",
            isSeLinuxPermissive = false,
            isDeveloperOptionsEnabled = true,
            isAdbEnabled = true,
            rootIndicatorsDetected = true,
            rootIndicatorsList = listOf("OS compiled with test-keys signature"),
            playProtectNote = "Play Protect verifier active"
        )
        val score = SecurityScore(
            overallScore = 59,
            scoreLevel = "Attention Required",
            permissionScore = 18,
            appScore = 8,
            passwordScore = 15,
            phishingScore = 8,
            deviceScore = 0,
            updateScore = 10,
            breakdown = emptyList()
        )

        composeTestRule.setContent {
            SecureMateTheme {
                DeviceSecurityScreen(
                    deviceInfo = deviceInfo,
                    securityScore = score,
                    onNavigateToChecklist = { checklistOpened = true },
                    onBack = {}
                )
            }
        }

        composeTestRule.onNodeWithText("0 / 25").assertIsDisplayed()
        composeTestRule.onNodeWithText("Screen Lock / PIN / Biometrics").assertIsDisplayed()
        composeTestRule.onNodeWithText("✕ Disabled (-10 pts)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Open Full Hardening Checklist")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertTrue(checklistOpened)
    }
}
