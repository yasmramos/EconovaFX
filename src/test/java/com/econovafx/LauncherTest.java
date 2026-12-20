package com.econovafx;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the runtime-profile detection used by the packaged launcher to turn
 * off verbose logging in test and production runs.
 */
class LauncherTest {

    @Test
    void explicitPropertySelectsTheProfile() {
        withEnvProperty("production", () ->
                assertEquals(Launcher.Environment.PRODUCTION,
                        Launcher.detectEnvironment(new String[0])));
        withEnvProperty("test", () ->
                assertEquals(Launcher.Environment.TEST,
                        Launcher.detectEnvironment(new String[0])));
        withEnvProperty("development", () ->
                assertEquals(Launcher.Environment.DEVELOPMENT,
                        Launcher.detectEnvironment(new String[0])));
    }

    @Test
    void commandLineOverridesAutomaticDetection() {
        withEnvProperty(null, () -> {
            assertEquals(Launcher.Environment.PRODUCTION,
                    Launcher.detectEnvironment(new String[]{"--env=prod"}));
            assertEquals(Launcher.Environment.TEST,
                    Launcher.detectEnvironment(new String[]{"--env", "test"}));
            assertEquals(Launcher.Environment.DEVELOPMENT,
                    Launcher.detectEnvironment(new String[]{"--env=dev"}));
        });
    }

    @Test
    void quietProfilePinsEveryLoggerToError() {
        LoggerContext context = new LoggerContext();
        ch.qos.logback.classic.Logger appLogger = context.getLogger("com.econovafx.Test");
        appLogger.setLevel(Level.DEBUG);
        ch.qos.logback.classic.Logger ebeanLogger = context.getLogger("io.ebean.SQL");
        ebeanLogger.setLevel(Level.INFO);

        Launcher.applyQuietLevels(context);

        assertEquals(Level.ERROR, appLogger.getLevel());
        assertEquals(Level.ERROR, ebeanLogger.getLevel());
        assertEquals(Level.ERROR,
                context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).getLevel());
    }

    private static void withEnvProperty(String value, Runnable assertion) {
        String previous = System.getProperty(Launcher.ENV_PROPERTY);
        try {
            if (value == null) {
                System.clearProperty(Launcher.ENV_PROPERTY);
            } else {
                System.setProperty(Launcher.ENV_PROPERTY, value);
            }
            assertion.run();
        } finally {
            if (previous == null) {
                System.clearProperty(Launcher.ENV_PROPERTY);
            } else {
                System.setProperty(Launcher.ENV_PROPERTY, previous);
            }
        }
    }
}
