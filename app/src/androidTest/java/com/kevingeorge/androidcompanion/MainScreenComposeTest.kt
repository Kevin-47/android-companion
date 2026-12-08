package com.kevingeorge.androidcompanion

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kevingeorge.androidcompanion.ui.theme.AndroidCompanionTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Compose UI tests for Phase 3 & 4 components ([SavedPcsCard], [RemoteTab], [HistoryTab]).
 * Author: kevingeorge
 */
class MainScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun savedPcsCard_displaysProfilesAndTriggersCallbacks() {
        var selectedId: String? = null
        val profiles = listOf(
            SavedPcProfile(
                id = "pc-1",
                name = "Workstation",
                host = "192.168.1.10",
                port = 8081,
                useTls = true,
                certPinSha256 = "sha256/test="
            )
        )

        composeRule.setContent {
            AndroidCompanionTheme {
                SavedPcsCard(
                    profiles = profiles,
                    activeProfileId = "pc-1",
                    onSelectProfile = { selectedId = it.id },
                    onDeleteProfile = {},
                    onClearPin = {}
                )
            }
        }

        composeRule.onNodeWithText("Workstation (Active)").assertIsDisplayed()
        composeRule.onNodeWithText("Unpin").assertIsDisplayed()
        composeRule.onNodeWithText("Workstation (Active)").performClick()
        assertEquals("pc-1", selectedId)
    }

    @Test
    fun remoteTab_dispatchesMediaCommandWhenConnected() {
        var dispatchedAction: RemoteCommand.CommandAction? = null

        composeRule.setContent {
            AndroidCompanionTheme {
                RemoteTab(
                    isConnected = true,
                    onSendCommand = { dispatchedAction = it.action }
                )
            }
        }

        composeRule.onNodeWithText("Play / Pause").performClick()
        assertEquals(RemoteCommand.CommandAction.MEDIA_PLAY_PAUSE, dispatchedAction)
    }
}
