package dev.ftcsim.app;

import dev.ftcsim.contracts.host.HostPlatform;
import java.nio.file.Path;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the application asks of the computer it runs on: its environment variables, from which it finds the folders
 * that programs and user data are in, and its platform. A test describes a computer with a folder and a few variables.
 *
 * @param environment the value of an environment variable by name, or null when it is not set
 * @param platform    the operating system and processor
 */
public record Machine(UnaryOperator<String> environment, HostPlatform platform) {
    private static final Pattern VARIABLE = Pattern.compile("%([^%]+)%");

    /** A computer of the kind this program runs on, with an environment of its own. */
    public Machine(UnaryOperator<String> environment) {
        this(environment, HostPlatform.current());
    }

    /** The computer this program runs on. */
    public static Machine real() {
        return new Machine(System::getenv);
    }

    /** The value of an environment variable, without surrounding quotes, or null when it is not set or is blank. */
    public String variable(String name) {
        String value = environment.apply(name);
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1).trim();
        }
        return text.isEmpty() ? null : text;
    }

    /** The folder programs keep the user's data in: {@code %LOCALAPPDATA%}, or {@code ~/Library/Application Support} on a Mac. */
    public Path userData() {
        return platform.userData(this::variable);
    }

    /** The folder Android Studio puts the Android SDK in unless told otherwise. */
    Path standardAndroidSdk() {
        return platform.isMac()
                ? platform.home(this::variable).resolve("Library").resolve("Android").resolve("sdk")
                : userData().resolve("Android").resolve("Sdk");
    }

    /** {@code text} with every {@code %NAME%} replaced by the value of the variable, or null when one of them is not set. */
    String expand(String text) {
        Matcher matcher = VARIABLE.matcher(text);
        StringBuilder expanded = new StringBuilder();
        while (matcher.find()) {
            String value = variable(matcher.group(1));
            if (value == null) {
                return null;
            }
            matcher.appendReplacement(expanded, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(expanded);
        return expanded.toString();
    }
}
