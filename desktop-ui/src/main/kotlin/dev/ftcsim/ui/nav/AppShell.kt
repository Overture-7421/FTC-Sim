package dev.ftcsim.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import dev.ftcsim.contracts.host.HostPlatform
import dev.ftcsim.ui.common.AppIcons
import dev.ftcsim.ui.common.Tip

private val DIGIT_KEYS = listOf(Key.One, Key.Two, Key.Three, Key.Four)

/**
 * The frame around every screen: a Material 3 navigation rail with the destinations and a Back button, and the shown
 * destination beside it. Ctrl+1 to Ctrl+4 go to the destinations in the order of the rail and Alt+Left goes back, from
 * wherever the keyboard focus is. On a Mac ([mac]) the key for all of them is Cmd: Ctrl with a digit changes desktops there,
 * and Option with an arrow moves by words in a text. Cmd+Left goes to the start of a line in a text, so it goes back only
 * when the content had no use for it.
 */
@Composable
fun AppShell(
    navigator: Navigator,
    modifier: Modifier = Modifier,
    mac: Boolean = HostPlatform.current().isMac,
    content: @Composable (Destination) -> Unit,
) {
    val state by navigator.state.collectAsState()
    val shortcuts = Modifier
        .onPreviewKeyEvent { navigator.handleDestinationKey(it, mac) || (!mac && navigator.handleBackKey(it, mac = false)) }
        .onKeyEvent { mac && navigator.handleBackKey(it, mac = true) }
    Row(modifier.fillMaxSize().then(shortcuts)) {
        NavigationRail(
            header = {
                Tip(if (mac) "Back (Cmd+Left)" else "Back (Alt+Left)") {
                    IconButton(onClick = { navigator.back() }, enabled = state.canGoBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            },
        ) {
            Destination.entries.forEach { destination ->
                NavigationRailItem(
                    selected = destination == state.current,
                    onClick = { navigator.go(destination) },
                    icon = { Icon(iconOf(destination), contentDescription = null) },
                    label = { Text(destination.label) },
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight()) { content(state.current) }
    }
}

private fun iconOf(destination: Destination): ImageVector = when (destination) {
    Destination.PROJECTS -> AppIcons.Folder
    Destination.CONTROLS -> AppIcons.Gamepad
    Destination.PRACTICE -> Icons.Filled.PlayArrow
    Destination.SETTINGS -> Icons.Filled.Settings
}

/** Goes to a destination when [event] is the shortcut of one; true when it was. */
private fun Navigator.handleDestinationKey(event: KeyEvent, mac: Boolean): Boolean {
    val index = DIGIT_KEYS.indexOf(event.key)
    val modifier = if (mac) event.isMetaPressed else event.isCtrlPressed
    if (event.type != KeyEventType.KeyDown || !modifier || index !in Destination.entries.indices) return false
    go(Destination.entries[index])
    return true
}

/** Goes back when [event] is the shortcut for it; true when that led somewhere. */
private fun Navigator.handleBackKey(event: KeyEvent, mac: Boolean): Boolean {
    val modifier = if (mac) event.isMetaPressed else event.isAltPressed && !event.isCtrlPressed
    return event.type == KeyEventType.KeyDown && modifier && event.key == Key.DirectionLeft && back()
}
