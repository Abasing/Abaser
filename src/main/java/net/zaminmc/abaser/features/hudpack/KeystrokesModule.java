package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * Keystrokes module (plan §4.7): WASD / space / LMB / RMB from the real
 * vanilla keybinds' held state (render-polled per frame).
 */
public final class KeystrokesModule extends HudModule {

    private static final int CELL = 20;
    private static final int GAP = 2;
    private static final int W = CELL * 3 + GAP * 2;      // 64
    private static final int H = CELL * 4 + GAP * 3;      // 4 rows: W / ASD / LMB RMB / space

    public KeystrokesModule() {
        super("keystrokes");
    }

    @Override
    public int getWidth() {
        return W;
    }

    @Override
    public int getHeight() {
        return H;
    }

    @Override
    public void render(Minecraft mc, ScaledResolution res, float partialTicks) {
        int x = baseX(res);
        int y = baseY(res);

        boolean w = mc.gameSettings.keyBindForward.isKeyDown();
        boolean a = mc.gameSettings.keyBindLeft.isKeyDown();
        boolean s = mc.gameSettings.keyBindBack.isKeyDown();
        boolean d = mc.gameSettings.keyBindRight.isKeyDown();
        boolean lmb = mc.gameSettings.keyBindAttack.isKeyDown();
        boolean rmb = mc.gameSettings.keyBindUseItem.isKeyDown();
        boolean space = mc.gameSettings.keyBindJump.isKeyDown();

        // row 1: centered W
        cell(mc, x + CELL + GAP, y, CELL, CELL, w, "W");
        // row 2: A S D
        int row2 = y + CELL + GAP;
        cell(mc, x, row2, CELL, CELL, a, "A");
        cell(mc, x + CELL + GAP, row2, CELL, CELL, s, "S");
        cell(mc, x + (CELL + GAP) * 2, row2, CELL, CELL, d, "D");
        // row 3: LMB / RMB (half width each)
        int row3 = row2 + CELL + GAP;
        cell(mc, x, row3, (W - GAP) / 2, CELL, lmb, "LMB");
        cell(mc, x + (W - GAP) / 2 + GAP, row3, (W - GAP) / 2, CELL, rmb, "RMB");
        // row 4: space bar
        int row4 = row3 + CELL + GAP;
        cell(mc, x, row4, W, CELL, space, "-----");
    }

    private static void cell(Minecraft mc, int x, int y, int w, int h, boolean down, String label) {
        net.minecraft.client.gui.Gui.drawRect(x, y, x + w, y + h, down ? 0x90FFFFFF : 0x90202020);
        int color = down ? 0xFF202020 : 0xFFC8C8C8;
        int tx = x + (w - mc.fontRendererObj.getStringWidth(label)) / 2;
        int ty = y + (h - 8) / 2;
        mc.fontRendererObj.drawStringWithShadow(label, tx, ty, color);
    }
}
