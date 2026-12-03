package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

/**
 * Transient notification element: small labeled lines above the hotbar that
 * fade after a few seconds. Target automation, mogger announcements and
 * friends report through here instead of spamming chat.
 */
public final class NotificationsModule extends HudModule {

    private static final int VISIBLE_TICKS = 100;   // 5 s per notice
    private static final int MAX_NOTICES = 4;

    private final Deque<Notice> notices = new ArrayDeque<Notice>();

    public NotificationsModule() {
        super("notifications");
    }

    /** Adds a notice (called from any tick participant). */
    public void notify(String text) {
        notices.addLast(new Notice(text, VISIBLE_TICKS));
        while (notices.size() > MAX_NOTICES) {
            notices.pollFirst();
        }
    }

    @Override
    public int getWidth() {
        int w = 60;
        for (Notice n : notices) {
            w = Math.max(w, Minecraft.getMinecraft().fontRendererObj.getStringWidth(n.text) + 8);
        }
        return w;
    }

    @Override
    public int getHeight() {
        return 2 + notices.size() * 10;
    }

    @Override
    protected void renderBody(Minecraft mc, ScaledResolution res, float partialTicks) {
        if (notices.isEmpty()) {
            return;
        }
        int y = 0;
        Iterator<Notice> it = notices.iterator();
        while (it.hasNext()) {
            Notice n = it.next();
            n.ticks--;
            if (n.ticks <= 0) {
                it.remove();
                continue;
            }
            int alpha = Math.min(0x50, n.ticks > 20 ? 0x50 : 0x50 * n.ticks / 20) << 24;
            panel(mc, 0, y, getWidth(), 10);
            text(mc, n.text, 4, y + 1, alpha | 0x00FFFFFF);
            y += 10;
        }
    }

    private static final class Notice {
        final String text;
        int ticks;

        Notice(String text, int ticks) {
            this.text = text;
            this.ticks = ticks;
        }
    }
}
