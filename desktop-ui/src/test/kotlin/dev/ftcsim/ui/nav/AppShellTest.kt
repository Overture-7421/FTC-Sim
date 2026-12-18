package dev.ftcsim.ui.nav

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.ftcsim.ui.common.FtcSimTheme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalTestApi::class)
class AppShellTest {
    private val navigator = Navigator()

    private fun ComposeUiTest.show(mac: Boolean = false) = setContent {
        FtcSimTheme(darkTheme = true) {
            AppShell(navigator, mac = mac) { destination ->
                Column {
                    Text("Screen: ${destination.label}")
                    Button(onClick = {}) { Text("Content button") }
                    Button(onClick = {}, Modifier.onKeyEvent { it.key == Key.DirectionLeft }) { Text("Uses Left itself") }
                }
            }
        }
    }

    @Test
    fun theRailListsEveryDestinationAndMarksTheCurrentOne() = runComposeUiTest {
        show()

        for (destination in Destination.entries) {
            onNodeWithText(destination.label).assertExists()
        }
        onNodeWithText("Projects").assertIsSelected()
        onNodeWithText("Screen: Projects").assertExists()
    }

    @Test
    fun choosingADestinationShowsItAndMarksItSelected() = runComposeUiTest {
        show()

        onNodeWithText("Controls").performClick()
        waitForIdle()

        onNodeWithText("Screen: Controls").assertExists()
        onNodeWithText("Controls").assertIsSelected()
        assertEquals(Destination.CONTROLS, navigator.state.value.current)
    }

    @Test
    fun backIsDisabledAtFirstAndReturnsToThePreviousDestinationAfterwards() = runComposeUiTest {
        show()
        onNodeWithContentDescription("Back").assertIsNotEnabled()

        onNodeWithText("Settings").performClick()
        waitForIdle()
        onNodeWithContentDescription("Back").assertIsEnabled()
        onNodeWithContentDescription("Back").performClick()
        waitForIdle()

        onNodeWithText("Screen: Projects").assertExists()
        onNodeWithContentDescription("Back").assertIsNotEnabled()
    }

    @Test
    fun controlNumberKeysGoToTheDestinationsInTheOrderOfTheRailWhereverTheFocusIs() = runComposeUiTest {
        show()
        val digits = listOf(Key.One, Key.Two, Key.Three, Key.Four)
        assertEquals(digits.size, Destination.entries.size, "a digit for every destination")

        for ((index, destination) in Destination.entries.withIndex().reversed()) {
            onNodeWithText("Content button").requestFocus()
            onNodeWithText("Content button").performKeyInput {
                keyDown(Key.CtrlLeft)
                pressKey(digits[index])
                keyUp(Key.CtrlLeft)
            }
            waitForIdle()

            assertEquals(destination, navigator.state.value.current)
            onNodeWithText("Screen: ${destination.label}").assertExists()
        }
    }

    @Test
    fun onAMacCmdIsTheKeyAndCtrlAndOptionAreLeftToTheSystem() = runComposeUiTest {
        show(mac = true)
        fun press(modifier: Key, key: Key): Destination {
            onNodeWithText("Content button").requestFocus()
            onNodeWithText("Content button").performKeyInput {
                keyDown(modifier)
                pressKey(key)
                keyUp(modifier)
            }
            waitForIdle()
            return navigator.state.value.current
        }

        assertEquals(Destination.PROJECTS, press(Key.CtrlLeft, Key.Four))
        assertEquals(Destination.SETTINGS, press(Key.MetaLeft, Key.Four))
        assertEquals(Destination.SETTINGS, press(Key.AltLeft, Key.DirectionLeft))
        assertEquals(Destination.PROJECTS, press(Key.MetaLeft, Key.DirectionLeft))
    }

    @Test
    fun onAMacContentThatUsesCmdLeftKeepsIt() = runComposeUiTest {
        navigator.go(Destination.SETTINGS)
        show(mac = true)
        onNodeWithText("Uses Left itself").requestFocus()
        onNodeWithText("Uses Left itself").performKeyInput {
            keyDown(Key.MetaLeft)
            pressKey(Key.DirectionLeft)
            keyUp(Key.MetaLeft)
        }
        waitForIdle()

        assertEquals(Destination.SETTINGS, navigator.state.value.current)
    }

    @Test
    fun altLeftGoesBackFromTheKeyboard() = runComposeUiTest {
        show()
        navigator.go(Destination.SETTINGS)
        waitForIdle()
        onNodeWithText("Content button").requestFocus()

        onNodeWithText("Content button").performKeyInput {
            keyDown(Key.AltLeft)
            pressKey(Key.DirectionLeft)
            keyUp(Key.AltLeft)
        }
        waitForIdle()

        assertEquals(Destination.PROJECTS, navigator.state.value.current)
    }

    @Test
    fun theRailItemsCanBeReachedAndPressedWithoutAMouse() = runComposeUiTest {
        show()
        onNodeWithText("Simulator").requestFocus()

        onNodeWithText("Simulator").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()

        assertEquals(Destination.PRACTICE, navigator.state.value.current)
    }

    @Test
    fun theBackButtonExplainsItselfInATooltipWhenThePointerRestsOnIt() = runComposeUiTest {
        show()
        navigator.go(Destination.SETTINGS)
        waitForIdle()

        onNodeWithContentDescription("Back").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(2_000)
        waitForIdle()

        onNodeWithText("Back (Alt+Left)").assertExists()
    }
}
