package net.zaminmc.abaser.features.automations;

import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.feature.LifecycleAware;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Held-item automation (plan §4.6, spec §27) — per-rule edge state machine:
 *
 *   switching onto the matching item  -> false->true edge -> fire once;
 *   holding it forever                -> one send (ONCE_ON_SELECT) or re-fire
 *                                        at most every cooldownTicks (COOLDOWN);
 *   switching away                    -> re-arm; switching back -> fires again.
 *
 * Empty hand never matches. Lifecycle resets clear all edge states (§5.1).
 * Rule list is dynamic: /abaser held add|remove mutate it (§4.6 commands).
 */
public final class HeldItemAutomation implements LifecycleAware {

    /** Main-hand provider: null/empty registry name = empty hand. */
    public interface Provider {
        ItemRule.ItemView currentItem();
    }

    /** Command sink. */
    public interface Sink {
        void fire(ItemRule rule);
    }

    private final List<ItemRule> rules = new ArrayList<ItemRule>();
    private final Provider provider;
    private final Sink sink;
    private final List<Integer> lastFireTick = new ArrayList<Integer>();
    private final List<Boolean> prevMatched = new ArrayList<Boolean>();
    private int now;

    public HeldItemAutomation(Provider provider, Sink sink) {
        this.provider = provider;
        this.sink = sink;
    }

    public List<ItemRule> rules() {
        return rules;
    }

    public ItemRule byName(String name) {
        for (ItemRule r : rules) {
            if (r.name.equalsIgnoreCase(name)) {
                return r;
            }
        }
        return null;
    }

    public boolean addRule(ItemRule rule) {
        if (byName(rule.name) != null) {
            return false;
        }
        rules.add(rule);
        lastFireTick.add(Integer.MIN_VALUE);
        prevMatched.add(false);
        return true;
    }

    public boolean removeRule(String name) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).name.equalsIgnoreCase(name)) {
                rules.remove(i);
                lastFireTick.remove(i);
                prevMatched.remove(i);
                return true;
            }
        }
        return false;
    }

    public void onTick() {
        now++;
        ItemRule.ItemView view = provider.currentItem();
        for (int i = 0; i < rules.size(); i++) {
            ItemRule rule = rules.get(i);
            if (!rule.enabled) {
                prevMatched.set(i, false);
                continue;
            }
            boolean matched = rule.matches(view);
            boolean wasMatched = prevMatched.get(i);
            prevMatched.set(i, matched);

            if (matched && !wasMatched) {
                fire(rule, i, "select");
            } else if (matched && wasMatched && rule.mode == ItemRule.Mode.COOLDOWN) {
                if (now - lastFireTick.get(i) >= rule.cooldownTicks) {
                    fire(rule, i, "cooldown");
                }
            }
            // !matched: re-arms implicitly (prevMatched=false)
        }
    }

    private void fire(ItemRule rule, int index, String why) {
        lastFireTick.set(index, now);
        AspDebugger.log("HELD ITEM TRIGGER: rule=" + rule.name + " item=" + rule.item
                + (rule.meta == -1 ? "" : ":" + rule.meta) + " (" + why + ")");
        sink.fire(rule);
    }

    // ------------------------------------------------------------------ lifecycle (§5.1: edge states reset)

    private void resetAll() {
        for (int i = 0; i < prevMatched.size(); i++) {
            prevMatched.set(i, false);
        }
    }

    @Override
    public void onDeath() {
        resetAll();
    }

    @Override
    public void onRespawn() {
        resetAll();
    }

    @Override
    public void onWorldUnload() {
        resetAll();
    }

    @Override
    public void onDimensionChange() {
        resetAll();
    }

    @Override
    public void onServerChange() {
        resetAll();
    }
}
