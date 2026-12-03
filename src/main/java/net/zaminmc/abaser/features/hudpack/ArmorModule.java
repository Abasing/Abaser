package net.zaminmc.abaser.features.hudpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;

/**
 * Armor module (plan §4.7): the four armor slots — item icons plus a
 * durability percentage row. Percent is colored by threshold.
 */
public final class ArmorModule extends HudModule {

    public ArmorModule() {
        super("armor");
    }

    @Override
    public int getWidth() {
        return 4 * 18 + 2; // 74: four 16px slots + padding
    }

    @Override
    public int getHeight() {
        return 16 + 12; // icon row + percent row
    }

    @Override
    public void render(Minecraft mc, ScaledResolution res, float partialTicks) {
        int x = baseX(res);
        int y = baseY(res);
        panel(mc, x, y, getWidth(), getHeight());

        if (mc.thePlayer == null) {
            return;
        }
        // slots 0..3 = helmet..boots
        ItemStack[] stacks = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            stacks[i] = mc.thePlayer.inventory.armorItemInSlot(i);
        }
        RenderHelper.enableGUIStandardItemLighting();
        for (int i = 0; i < 4; i++) {
            if (stacks[i] != null) {
                mc.getRenderItem().renderItemAndEffectIntoGUI(stacks[i], x + 1 + i * 18, y + 1);
            }
        }
        RenderHelper.disableStandardItemLighting();

        // percent row: one number per slot
        int px = x + 9;
        for (int i = 0; i < 4; i++) {
            int pct = -1;
            if (stacks[i] != null && stacks[i].getMaxDamage() > 0) {
                int max = stacks[i].getMaxDamage();
                int dmg = stacks[i].getItemDamage();
                pct = (int) Math.round((max - dmg) * 100.0 / max);
            }
            String label = pct < 0 ? "--" : pct + "";
            int color = pct < 0 ? 0xFF9A9A9A : pct > 50 ? 0xFF55FF55 : pct > 20 ? 0xFFFFFF55 : 0xFFFF5555;
            text(mc, label, px + i * 18 - mc.fontRendererObj.getStringWidth(label) / 2, y + 17, color);
        }
    }
}
