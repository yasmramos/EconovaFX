package com.econovafx;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.time.LocalDateTime;
import java.util.Locale;

import javafx.application.Application;
import org.slf4j.LoggerFactory;

/**
 * Entry point for the packaged application.
 *
 * <p>{@code mainClass} points here rather than at {@link App} so the JavaFX
 * runtime is not on the classpath when the launcher class is loaded. This is the
 * class GluonFX writes to its reflection configuration automatically; {@code App}
 * needs an explicit entry (see {@code pom.xml} and
 * {@code META-INF/native-image/reflect-config.json}).
 *
 * <p>A native Windows build is a windowed {@code .exe} with no console, so a
 * failure before the first window would be invisible. When
 * {@link Application#launch} propagates a startup failure, this writes it to
 * {@code ~/.econovafx/logs/startup-crash.log} (logback is not up yet at that
 * point, so the normal log file does not receive it) and rethrows.
 *
 * <p>Test and production runs quieten logback before JavaFX starts: every
 * logger is pinned to {@code ERROR}, so only critical failures are formatted
 * and written while INFO/DEBUG logging costs nothing during normal operation.
 * Development runs keep the verbose configuration from {@code logback.xml}.
 */
public class Launcher {

    /** System property that forces the runtime profile; also accepts the
     *  {@code ECONOVAFX_ENV} environment variable and {@code --env=<name>}. */
    static final String ENV_PROPERTY = "econovafx.env";

    private static final Path CRASH_LOG =
            Path.of(System.getProperty("user.home"), ".econovafx", "logs", "startup-crash.log");

    /** Runtime profile used to decide how loudly the application logs. */
    enum Environment {
        DEVELOPMENT,
        TEST,
        PRODUCTION
    }

    public static void main(String[] args) {
        configureLogging(args);
        try {
            Application.launch(App.class, args);
        } catch (Throwable t) {
            writeCrashLog(t);
            throw t;
        }
    }

    /**
     * Detects the runtime profile and, for test or production runs, reduces
     * logging to critical errors only.
     */
    static void configureLogging(String[] args) {
        if (detectEnvironment(args) == Environment.DEVELOPMENT) {
            return;
        }
        if (LoggerFactory.getILoggerFactory() instanceof LoggerContext context) {
            applyQuietLevels(context);
        }
    }

    /**
     * Pins every configured logger to {@code ERROR}, including the loggers
     * whose level would otherwise override the root from {@code logback.xml}
     * (such as {@code com.econovafx} at DEBUG).
     */
    static void applyQuietLevels(LoggerContext context) {
        for (ch.qos.logback.classic.Logger logger : context.getLoggerList()) {
            logger.setLevel(Level.ERROR);
        }
        context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).setLevel(Level.ERROR);
    }

    /**
     * Resolves the runtime profile. An explicit override wins; otherwise tests
     * are recognised by the Maven Surefire runtime, and production by a GraalVM
     * native image or any launch whose code source is not a development output
     * directory.
     */
    static Environment detectEnvironment(String[] args) {
        String override = environmentOverride(args);
        if (override != null) {
            String value = override.trim().toLowerCase(Locale.ROOT);
            switch (value) {
                case "prod":
                case "production":
                    return Environment.PRODUCTION;
                case "test":
                case "testing":
                    return Environment.TEST;
                case "dev":
                case "development":
                    return Environment.DEVELOPMENT;
                default:
                    // Ignore unknown values and fall back to automatic detection.
                    break;
            }
        }
        if (isTestRuntime()) {
            return Environment.TEST;
        }
        return isProductionRuntime() ? Environment.PRODUCTION : Environment.DEVELOPMENT;
    }

    private static String environmentOverride(String[] args) {
        String property = System.getProperty(ENV_PROPERTY);
        if (property != null && !property.isBlank()) {
            return property;
        }
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (arg == null) {
                    continue;
                }
                if (arg.startsWith("--env=")) {
                    return arg.substring("--env=".length());
                }
                if (arg.equals("--env") && i + 1 < args.length) {
                    return args[i + 1];
                }
            }
        }
        String fromEnv = System.getenv("ECONOVAFX_ENV");
        return fromEnv != null && !fromEnv.isBlank() ? fromEnv : null;
    }

    private static boolean isTestRuntime() {
        if (System.getProperty("surefire.test.class.path") != null) {
            return true;
        }
        String classPath = System.getProperty("java.class.path", "");
        return classPath.contains("test-classes")
                || classPath.contains("surefirebooter")
                || classPath.contains("junit-platform");
    }

    private static boolean isProductionRuntime() {
        if (System.getProperty("org.graalvm.nativeimage.imagecode") != null) {
            return true;
        }
        String location = codeSourceLocation();
        if (location == null) {
            // Native images and packaged launchers have no filesystem code source.
            return true;
        }
        String normalized = location.replace('\\', '/').toLowerCase(Locale.ROOT);
        if (normalized.contains("/target/classes")
                || normalized.contains("/target/test-classes")
                || normalized.contains("/build/classes")
                || normalized.contains("/out/production/")) {
            return false;
        }
        return normalized.endsWith(".jar") || !normalized.contains("/classes");
    }

    private static String codeSourceLocation() {
        try {
            CodeSource source = Launcher.class.getProtectionDomain().getCodeSource();
            if (source == null) {
                return null;
            }
            URL location = source.getLocation();
            if (location == null) {
                return null;
            }
            try {
                return Path.of(location.toURI()).toString();
            } catch (URISyntaxException | IllegalArgumentException e) {
                return location.getPath();
            }
        } catch (SecurityException e) {
            return null;
        }
    }

    private static void writeCrashLog(Throwable failure) {
        StringWriter stack = new StringWriter();
        failure.printStackTrace(new PrintWriter(stack));
        String report = "EconovaFX failed to start at " + LocalDateTime.now()
                + System.lineSeparator() + System.lineSeparator() + stack;

        // The application cannot report the failure on screen (the toolkit may
        // never have started), so best-effort: console for a terminal run, file
        // for the packaged .exe.
        System.err.println(report);
        try {
            Files.createDirectories(CRASH_LOG.getParent());
            Files.writeString(CRASH_LOG, report, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // Nothing left to do: the stack trace is already on stderr.
        }
    }
}
