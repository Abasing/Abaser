package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Optional calibration observer (plan §4.1.12): when a server combat-start is
 * followed by a combat-end, log the observed interval. Log-only by default;
 * appends to aspa-diagnostics.json ONLY when combat.diagnostics=true.
 * Never rewrites config automatically.
 */
public final class CalibrationObserver {

    private int startTick = -1;
    private final File diagnosticsFile;

    public CalibrationObserver(File configDir) {
        this.diagnosticsFile = new File(configDir, "aspa-diagnostics.json");
    }

    public void onServerCombatStart(int tick) {
        startTick = tick;
    }

    public void onServerCombatEnd(int tick) {
        if (startTick < 0) {
            return;
        }
        int observedTicks = tick - startTick;
        int configured = ConfigCache.combatDurationTicks;
        int observedSeconds = (observedTicks + 19) / 20;
        int configuredSeconds = (configured + 19) / 20;
        AspDebugger.log("CALIBRATION: observed combat interval = " + observedSeconds
                + "s (configured " + configuredSeconds + "s)");
        if (ConfigCache.combatDiagnostics) {
            appendDiagnostics(observedTicks, configured);
        }
        startTick = -1;
    }

    private void appendDiagnostics(int observedTicks, int configured) {
        String entry = "{\"kind\":\"combat-interval\",\"observedTicks\":" + observedTicks
                + ",\"configuredTicks\":" + configured + "}";
        try {
            String existing = "";
            if (diagnosticsFile.exists()) {
                byte[] bytes = java.nio.file.Files.readAllBytes(diagnosticsFile.toPath());
                existing = new String(bytes, java.nio.charset.StandardCharsets.UTF_8).trim();
            }
            // keep the file a valid JSON array: [ ... , entry ]
            if (existing.isEmpty() || "[]".equals(existing) || "[".equals(existing)) {
                java.nio.file.Files.write(diagnosticsFile.toPath(),
                        ("[\n" + entry + "\n]").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            } else {
                String body = existing;
                if (body.endsWith("]")) {
                    body = body.substring(0, body.length() - 1).trim();
                }
                if (body.startsWith("[")) {
                    body = body.substring(1).trim();
                }
                java.nio.file.Files.write(diagnosticsFile.toPath(),
                        ("[\n" + body + ",\n" + entry + "\n]").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (IOException ex) {
            AspDebugger.log("CALIBRATION: could not append diagnostics: " + ex);
        }
    }
}
