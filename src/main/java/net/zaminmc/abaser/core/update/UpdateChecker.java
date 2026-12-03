package net.zaminmc.abaser.core.update;

import net.zaminmc.abaser.AbaserInfo;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.persist.JsonStore;
import net.zaminmc.abaser.util.ChatUtil;
import net.zaminmc.abaser.util.Ver;
import net.minecraft.client.Minecraft;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Update checker (plan §4.8): one async HTTP call per session against GitHub
 * Releases (releases/latest — stable releases only, never prereleases).
 * Silent-fail offline. One in-game notice, never repeated.
 */
public final class UpdateChecker {

    private static final String API = "https://api.github.com/repos/Abasing/Abaser/releases/latest";
    private static final int TIMEOUT_MS = 5000;

    private volatile String pendingNotice;
    private boolean delivered;

    /** Starts the one-shot background fetch (the only justified thread, §3.2). */
    public void start() {
        if (!ConfigCache.updateCheck) {
            AspDebugger.log("UPDATE: check disabled (update.check=false)");
            return;
        }
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String tag = fetchLatestTag();
                    if (tag == null || tag.isEmpty()) {
                        AspDebugger.log("UPDATE: no latest release (silent)");
                        return;
                    }
                    String current = AbaserInfo.VERSION;
                    if (Ver.isNewer(tag, current)) {
                        pendingNotice = "\u00a7d[Abaser]\u00a77 Update v" + tag
                                + " available: \u00a7fhttps://github.com/Abasing/Abaser/releases";
                        AspDebugger.log("UPDATE: newer version " + tag + " > current " + current);
                    } else {
                        AspDebugger.log("UPDATE: up to date (" + tag + " vs " + current + ")");
                    }
                } catch (Exception ex) {
                    AspDebugger.log("UPDATE: silent-fail (" + ex + ")");
                }
            }
        });
        executor.shutdown();
    }

    private String fetchLatestTag() throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(API).openConnection();
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "Abaser-UpdateChecker");
        int status = conn.getResponseCode();
        if (status != 200) {
            AspDebugger.log("UPDATE: HTTP " + status + " (silent)");
            return null;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = conn.getInputStream();
        try {
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } finally {
            in.close();
        }
        conn.disconnect();
        Object root = JsonStore.parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
        if (root instanceof Map) {
            Object tag = ((Map<?, ?>) root).get("tag_name");
            return tag instanceof String ? (String) tag : null;
        }
        return null;
    }

    /** Per-tick: delivers the one-shot notice once the player is in-world. */
    public void onTick() {
        if (delivered || pendingNotice == null) {
            return;
        }
        if (Minecraft.getMinecraft().thePlayer != null) {
            ChatUtil.localMessage(pendingNotice);
            delivered = true;
            pendingNotice = null;
        }
    }
}
