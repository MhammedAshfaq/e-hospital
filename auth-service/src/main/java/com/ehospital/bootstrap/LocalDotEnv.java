package com.ehospital.bootstrap;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads a local {@code .env} file into {@link System#setProperty(String, String)} before Spring
 * starts so {@code ${JWT_SECRET}} placeholders resolve without exporting vars in the shell.
 * <p>
 * Looks for {@code .env} in the current working directory, then {@code auth-service/.env} (when
 * running from the repo root). Does not override keys already present in the OS environment.
 * </p>
 */
public final class LocalDotEnv {

    private LocalDotEnv() {}

    public static void loadIfPresent() {
        Path cwd = Path.of("").toAbsolutePath();
        Path[] candidates = { cwd.resolve(".env"), cwd.resolve("auth-service").resolve(".env") };
        for (Path p : candidates) {
            if (Files.isRegularFile(p)) {
                load(p);
                return;
            }
        }
    }

    private static void load(Path p) {
        try {
            for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                if (trimmed.startsWith("export ")) {
                    trimmed = trimmed.substring(7).trim();
                }
                int eq = trimmed.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String key = trimmed.substring(0, eq).trim();
                String val = trimmed.substring(eq + 1).trim();
                if (val.length() >= 2
                        && ((val.startsWith("\"") && val.endsWith("\""))
                                || (val.startsWith("'") && val.endsWith("'")))) {
                    val = val.substring(1, val.length() - 1);
                }
                if (!key.isEmpty() && System.getenv(key) == null) {
                    System.setProperty(key, val);
                }
            }
        } catch (Exception ignored) {
            // optional file
        }
    }
}
