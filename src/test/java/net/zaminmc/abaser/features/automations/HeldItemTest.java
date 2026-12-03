package net.zaminmc.abaser.features.automations;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Plan §8 HeldItemTest: selected matches; empty hand no trigger; switch
 * onto/continue/away/back; meta mismatch; display-name optional; cooldown mode.
 */
public class HeldItemTest {

    private static final class Provider implements HeldItemAutomation.Provider {
        ItemRule.ItemView view = ItemRule.ItemView.empty();

        @Override
        public ItemRule.ItemView currentItem() {
            return view;
        }
    }

    private static final class Fired {
        final List<String> events = new ArrayList<String>();
    }

    private static HeldItemAutomation make(Provider provider, final Fired fired) {
        return new HeldItemAutomation(provider, new HeldItemAutomation.Sink() {
            @Override
            public void fire(ItemRule rule) {
                fired.events.add(rule.name + ":" + rule.command);
            }
        });
    }

    private static ItemRule.ItemView view(String registryName, int meta, String display) {
        return new ItemRule.ItemView(registryName, meta, display);
    }

    // ------------------------------------------------------------------ ItemRule matching

    @Test
    public void registryIdentityPrimary() {
        ItemRule rule = new ItemRule("gold", "golden_helmet", -1, null, ItemRule.Mode.ONCE_ON_SELECT, 100, "/hat on");
        assertTrue(rule.matches(view("minecraft:golden_helmet", 0, "Golden Helmet"))); // short form matches
        assertTrue(rule.matches(view("minecraft:golden_helmet", 50, "Anything Named"))); // meta any, display off
        assertFalse(rule.matches(view("minecraft:golden_chestplate", 0, null)));
        assertFalse(rule.matches(ItemRule.ItemView.empty())); // empty hand never matches
        assertNull(rule.displayName); // display is strictly optional
    }

    @Test
    public void metaMismatchBlocks() {
        ItemRule rule = new ItemRule("sharp5", "diamond_sword", 1000, null, ItemRule.Mode.ONCE_ON_SELECT, 100, "/kit");
        assertTrue(rule.matches(view("minecraft:diamond_sword", 1000, "Sharp V")));
        assertFalse(rule.matches(view("minecraft:diamond_sword", 800, "Sharp IV"))); // wrong meta
    }

    @Test
    public void displayNameOptionalAndNormalized() {
        ItemRule rule = new ItemRule("named", "golden_helmet", -1, "Golden_Helmet", ItemRule.Mode.ONCE_ON_SELECT, 100, "/x");
        assertTrue(rule.matches(view("minecraft:golden_helmet", 0, "golden helmet"))); // underscores -> spaces, case-insensitive
        assertFalse(rule.matches(view("minecraft:golden_helmet", 0, "Rusty Helmet")));
    }

    // ------------------------------------------------------------------ edge semantics

    @Test
    public void firesOncePerSelection() {
        Provider provider = new Provider();
        Fired fired = new Fired();
        HeldItemAutomation auto = make(provider, fired);
        auto.addRule(new ItemRule("shield", "golden_helmet", -1, null, ItemRule.Mode.ONCE_ON_SELECT, 100, "/hat on"));

        provider.view = view("minecraft:golden_helmet", 0, "Golden Helmet");
        auto.onTick(); // select edge: FIRE
        auto.onTick(); // still holding: ONCE mode — silent (§27)
        auto.onTick();
        assertEquals(1, fired.events.size());
    }

    @Test
    public void emptyHandNeverTriggersAndRearmsOnSwitchAway() {
        Provider provider = new Provider();
        Fired fired = new Fired();
        HeldItemAutomation auto = make(provider, fired);
        auto.addRule(new ItemRule("shield", "golden_helmet", -1, null, ItemRule.Mode.ONCE_ON_SELECT, 100, "/hat on"));

        provider.view = view("minecraft:golden_helmet", 0, null);
        auto.onTick(); // FIRE (select)
        provider.view = ItemRule.ItemView.empty(); // switch away (empty hand)
        auto.onTick(); // no fire; re-armed
        provider.view = view("minecraft:diamond_sword", 0, null); // different item: no match
        auto.onTick(); // no fire
        provider.view = view("minecraft:golden_helmet", 0, null); // back on: edge fires again
        auto.onTick();
        assertEquals(2, fired.events.size());
    }

    @Test
    public void inventoryOnlyIsNotMainHand() {
        // the provider reports ONLY the main hand; a rule cannot fire for inventory contents
        Provider provider = new Provider();
        provider.view = ItemRule.ItemView.empty(); // nothing in hand
        Fired fired = new Fired();
        HeldItemAutomation auto = make(provider, fired);
        auto.addRule(new ItemRule("shield", "golden_helmet", -1, null, ItemRule.Mode.ONCE_ON_SELECT, 100, "/hat on"));
        auto.onTick();
        auto.onTick();
        assertEquals(0, fired.events.size());
    }

    @Test
    public void cooldownModeRefiresAtInterval() {
        Provider provider = new Provider();
        Fired fired = new Fired();
        HeldItemAutomation auto = make(provider, fired);
        auto.addRule(new ItemRule("grinder", "diamond_sword", -1, null, ItemRule.Mode.COOLDOWN, 100, "/sellall"));

        provider.view = view("minecraft:diamond_sword", 0, null);
        auto.onTick(); // select edge: FIRE
        for (int i = 0; i < 99; i++) {
            auto.onTick(); // holding: within cooldown — silent
        }
        assertEquals(1, fired.events.size());
        auto.onTick(); // tick 100 since fire: COOLDOWN re-fires while held (§27)
        assertEquals(2, fired.events.size());
    }

    @Test
    public void disabledRuleNeverFires() {
        Provider provider = new Provider();
        provider.view = view("minecraft:golden_helmet", 0, null);
        Fired fired = new Fired();
        HeldItemAutomation auto = make(provider, fired);
        ItemRule rule = new ItemRule("shield", "golden_helmet", -1, null, ItemRule.Mode.ONCE_ON_SELECT, 100, "/hat on");
        rule.enabled = false;
        auto.addRule(rule);
        auto.onTick();
        assertEquals(0, fired.events.size());
    }

    @Test
    public void encodeDecodeRoundTrip() {
        ItemRule rule = new ItemRule("shield", "golden_helmet", 3, "Golden_Helmet", ItemRule.Mode.COOLDOWN, 40, "/hat on");
        String encoded = rule.encode();
        // displayName normalized once at construction: lowercase, underscores -> spaces
        assertEquals("shield|golden_helmet:3|golden helmet|cooldown|40|/hat on", encoded);
        ItemRule back = ItemRule.decode(encoded);
        assertEquals("shield", back.name);
        assertEquals("golden_helmet", back.item);
        assertEquals(3, back.meta);
        assertEquals("golden helmet", back.displayName);
        assertEquals(ItemRule.Mode.COOLDOWN, back.mode);
        assertEquals(40, back.cooldownTicks);
        assertEquals("/hat on", back.command);
        // meta-any form
        ItemRule any = new ItemRule("a", "stick", -1, null, ItemRule.Mode.ONCE_ON_SELECT, 0, "/cmd");
        assertEquals("a|stick||once|0|/cmd", any.encode());
        assertEquals(-1, ItemRule.decode(any.encode()).meta);
        // malformed encodings are null
        assertNull(ItemRule.decode("no-pipes-here"));
        assertNull(ItemRule.decode(null));
    }
}
