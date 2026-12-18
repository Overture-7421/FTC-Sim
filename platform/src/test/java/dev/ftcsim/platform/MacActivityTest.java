package dev.ftcsim.platform;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

@EnabledOnOs(OS.MAC)
class MacActivityTest {
    @Test
    void macOsAcceptsTheActivity() {
        assertDoesNotThrow(() -> MacActivity.beginForThisProgram("test"));
    }
}
