package dev.ftcsim.ui

import dev.ftcsim.contracts.host.HostPlatform
import dev.ftcsim.platform.MacActivity
import java.awt.Desktop
import java.awt.desktop.QuitStrategy

/** What a program has to ask for on a Mac to behave as it does on Windows without asking. Does nothing elsewhere. */
internal object MacHabits {
    /** Call it once, before the window opens. A Mac that refuses is told of in the log, and the program goes on. */
    fun adopt() {
        if (!HostPlatform.current().isMac) return
        attempt("Cmd+Q may end FTC-Sim without closing its window") {
            // Otherwise Cmd+Q ends the process at once: no link is closed and no update that was fetched is installed.
            Desktop.getDesktop().setQuitStrategy(QuitStrategy.CLOSE_ALL_WINDOWS)
        }
        attempt("FTC-Sim may run slowly while its window is covered") {
            MacActivity.beginForThisProgram("Simulating a robot")
        }
    }

    private fun attempt(consequence: String, action: () -> Unit) {
        try {
            action()
        } catch (failure: RuntimeException) {
            System.err.println("$consequence: ${failure.message}")
        }
    }
}
