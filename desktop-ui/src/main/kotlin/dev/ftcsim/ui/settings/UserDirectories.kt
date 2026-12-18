package dev.ftcsim.ui.settings

import dev.ftcsim.contracts.host.HostPlatform
import java.nio.file.Path

/** Where the application keeps what belongs to one user of the computer. */
object UserDirectories {
    private const val APP_FOLDER = "FTC-Sim"

    /** The file the user interface's settings are saved in, below the folder the application keeps its caches in. */
    fun uiSettingsFile(): Path =
        HostPlatform.current().userData(System::getenv).resolve(APP_FOLDER).resolve("config").resolve("ui.properties")
}
