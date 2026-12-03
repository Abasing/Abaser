package net.zaminmc.abaser.util;

import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * 1.8.8 main-hand item identity helpers (plan §3.1 util, §4.6):
 * registry identity is primary; metadata included; display name optional.
 */
public final class ItemMatchers {

    private ItemMatchers() {
    }

    /** Main-hand view for the held-item automation (empty view when no item). */
    public static net.zaminmc.abaser.features.automations.ItemRule.ItemView currentItemView() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) {
            return net.zaminmc.abaser.features.automations.ItemRule.ItemView.empty();
        }
        ItemStack stack = mc.thePlayer.inventory.getCurrentItem(); // main hand pre-1.9
        if (stack == null) {
            return net.zaminmc.abaser.features.automations.ItemRule.ItemView.empty();
        }
        Item item = stack.getItem();
        ResourceLocation loc = Item.itemRegistry.getNameForObject(item);
        String registryName = loc == null ? "" : loc.toString();
        return new net.zaminmc.abaser.features.automations.ItemRule.ItemView(
                registryName, stack.getItemDamage(), stack.getDisplayName());
    }
}
