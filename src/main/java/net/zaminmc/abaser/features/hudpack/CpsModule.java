package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * CPS module (plan §4.7): clicks per second (left + right), frame-poll the
 * attack/use keybind held state (edge = one click), 1-second window.
 */
public final class CpsModule extends HudModule {

    private final Deque<Long> left = new ArrayDeque<Long>();
    private final Deque<Long> right = new ArrayDeque<Long>();
    private boolean lastLmb;
    private boolean lastRmb;
    private String cached = "CPS: 0 | 0";

    public CpsModule() {
        super("cps");
    }

    @Override
    public int getWidth() {
        return 64;
    }

    @Override
    public int getHeight() {
        return 14;
    }

    @Override
    public void render(Minecraft mc, ScaledResolution res, float partialTicks) {
        boolean lmb = mc.gameSettings.keyBindAttack.isKeyDown();
        boolean rmb = mc.gameSettings.keyBindUseItem.isKeyDown();
        long now = System.currentTimeMillis();
        if (lmb && !lastLmb) {
            left.addLast(now);
        }
        if (rmb && !lastRmb) {
            right.addLast(now);
        }
        lastLmb = lmb;
        lastRmb = rmb;

        while (!left.isEmpty() && now - left.peekFirst() > 1000L) {
            left.pollFirst();
        }
        while (!right.isEmpty() && now - right.peekFirst() > 1000L) {
            right.pollFirst();
        }
        cached = "CPS: " + left.size() + " | " + right.size();

        panel(mc, baseX(res), baseY(res), getWidth(), getHeight());
        text(mc, cached, baseX(res) + 4, baseY(res) + 3, 0xFFFFFFFF);
    }
}
