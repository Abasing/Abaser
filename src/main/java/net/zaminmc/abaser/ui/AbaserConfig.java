package net.zaminmc.abaser.ui;

import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.annotations.Category;
import io.github.notenoughupdates.moulconfig.annotations.ConfigAccordionId;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorAccordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorText;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import io.github.notenoughupdates.moulconfig.observer.GetSetter;
import io.github.notenoughupdates.moulconfig.observer.Property;
import net.zaminmc.abaser.Abaser;
import net.zaminmc.abaser.AbaserFeatures;
import net.zaminmc.abaser.AbaserInfo;
import net.zaminmc.abaser.AimAssist;
import net.zaminmc.abaser.AimAssistConfig;
import net.zaminmc.abaser.ClientTickHandler;
import net.zaminmc.abaser.LinkState;
import net.zaminmc.abaser.core.config.AspaConfig;
import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.core.debug.AspDebugger;
import net.zaminmc.abaser.core.hud.HudLayoutScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The unified MoulConfig configuration — one screen, every feature.
 *
 * Options are live bridges into the real config owners (ConfigCache,
 * AimAssist.cfg, the clicker link): reading pulls the current value,
 * writing persists it immediately through the owner's own save path. No
 * second copy of any setting exists here.
 *
 * The Clicker category edits the standalone exe's settings through the same
 * stdin link the old panel used — the exe still applies, clamps and
 * persists them; this screen is a cockpit, not the engine. It works with
 * the link down too: values are kept locally and pushed when the exe
 * connects.
 */
public class AbaserConfig extends Config {

    @Category(name = "General", desc = "Master switches and helpers")
    public final General general = new General();
    @Category(name = "Combat", desc = "Combat estimate and detection")
    public final Combat combat = new Combat();
    @Category(name = "Aim Assist", desc = "Melee camera assist")
    public final Aim aim = new Aim();
    @Category(name = "Bow Aim", desc = "Projectile-aware aim assist")
    public final BowAim bowAim = new BowAim();
    @Category(name = "ESP", desc = "Player ESP")
    public final Esp esp = new Esp();
    @Category(name = "Projectiles", desc = "Trajectory prediction")
    public final Projectiles projectiles = new Projectiles();
    @Category(name = "Regions", desc = "Region waypoints and death navigation")
    public final Regions regions = new Regions();
    @Category(name = "Targets", desc = "Bounty targets")
    public final Targets targets = new Targets();
    @Category(name = "Moggers", desc = "Kill announcements")
    public final Moggers moggers = new Moggers();
    @Category(name = "HUD", desc = "Floating HUD elements")
    public final Hud hud = new Hud();
    @Category(name = "Heal", desc = "Heal charge helper")
    public final Heal heal = new Heal();
    @Category(name = "Repair", desc = "Repair macro")
    public final Repair repair = new Repair();
    @Category(name = "Automations", desc = "Coordinate and held-item automation")
    public final Automations automations = new Automations();
    @Category(name = "Event Guider", desc = "Waypoint navigation for server events")
    public final Guider guider = new Guider();
    @Category(name = "Clicker", desc = "The standalone Abaser Clicker exe (live settings)")
    public final Clicker clicker = new Clicker();
    @Category(name = "Friends", desc = "Who the assist and the clicker must skip")
    public final Friends friends = new Friends();

    @Override
    public StructuredText getTitle() {
        return StructuredText.empty()
                .append(StructuredText.of("Abaser").lightPurple())
                .append(StructuredText.of(" " + AbaserInfo.VERSION).grey());
    }

    @Override
    public void executeRunnable(int runnableId) {
        // buttons that prefer explicit ids (list reloads, editor opens)
        switch (runnableId) {
            case 1:
                openHudEditor();
                break;
            case 2:
                AspaConfig.load(Abaser.configDir);
                AspDebugger.setEnabled(ConfigCache.debug);
                chat("Config reloaded.");
                break;
            default:
        }
    }

    private static void openHudEditor() {
        net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(
                new HudLayoutScreen(AbaserFeatures.get().hudModules()));
    }

    private static void chat(String text) {
        net.zaminmc.abaser.util.ChatUtil.localMessage("\u00a7d[Abaser]\u00a77 " + text);
    }

    // ------------------------------------------------------------------ bridges

    private static <T> Property<T> bridge(GetSetter<T> setter) {
        return Property.wrap(setter);
    }

    /** An ARGB-hex text bridge with typo tolerance (keeps the old value). */
    private static Property<String> hexColor(final String key, final Getter<Integer> get, final Writer<Integer> set) {
        return bridge(new GetSetter<String>() {
            @Override public String get() { return String.format("0x%08X", get.get()); }
            @Override public void set(String value) {
                try {
                    int decoded = Integer.decode(value.trim());
                    set.write(decoded);
                    AspaConfig.setOverride(Abaser.configDir, key, String.format("0x%08X", decoded));
                } catch (NumberFormatException ignored) {
                    // keep the previous color; a typo must not reset the config
                }
            }
        });
    }

    /** Writes a ConfigCache-backed value + persists it in aspa.cfg. */
    private static <T> Property<T> cached(final String key, final Getter<T> get, final Writer<T> set) {
        return bridge(new GetSetter<T>() {
            @Override public T get() { return get.get(); }

            @Override public void set(T value) {
                set.write(value);
                AspaConfig.setOverride(Abaser.configDir, key, String.valueOf(value));
            }
        });
    }

    private interface Getter<T> {
        T get();
    }

    private interface Writer<T> {
        void write(T value);
    }

    // ------------------------------------------------------------------ categories

    public static class General {
        @ConfigOption(name = "Aim assist", desc = "The melee camera assist (players only).")
        @ConfigEditorBoolean
        public Property<Boolean> aim = AbaserConfig.aimEnabled();

        @ConfigOption(name = "Bow aim assist", desc = "Projectile-aware camera assist while charging a bow.")
        @ConfigEditorBoolean
        public Property<Boolean> bowAim = AbaserConfig.bowEnabled();

        @ConfigOption(name = "Player ESP", desc = "Boxes, tracers and screen-space info for tracked players.")
        @ConfigEditorBoolean
        public Property<Boolean> esp = AbaserConfig.cached("esp.enabled", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espEnabled = value; }
        });

        @ConfigOption(name = "Trajectory prediction", desc = "Live projectile paths and the bow draw prediction.")
        @ConfigEditorBoolean
        public Property<Boolean> projectile = AbaserConfig.cached("projectile.enabled", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.projEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.projEnabled = value; }
        });

        @ConfigOption(name = "Debug logging", desc = "Diagnostics in the log: raw chat, combat signals, projectile events.")
        @ConfigEditorBoolean
        public Property<Boolean> debug = AbaserConfig.cached("general.debug", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.debug; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) {
                ConfigCache.debug = value;
                AspDebugger.setEnabled(value);
            }
        });

        @ConfigOption(name = "Update check", desc = "Check GitHub Releases once per session.")
        @ConfigEditorBoolean
        public Property<Boolean> updateCheck = AbaserConfig.cached("update.check", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.updateCheck; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.updateCheck = value; }
        });

        @ConfigOption(name = "Open HUD editor", desc = "Drag and scale the floating HUD elements.")
        @ConfigEditorButton(buttonText = "Open")
        public Runnable openHudEditor = new Runnable() {
            @Override public void run() { AbaserConfig.openHudEditor(); }
        };

        @ConfigOption(name = "Reload config", desc = "Re-read aspa.cfg from disk.")
        @ConfigEditorButton(buttonText = "Reload")
        public Runnable reload = new Runnable() {
            @Override public void run() {
                AspaConfig.load(Abaser.configDir);
                AspDebugger.setEnabled(ConfigCache.debug);
                chat("Config reloaded.");
            }
        };

        @ConfigOption(name = "Keybinds", desc = "Every action is rebindable in Controls > Abaser: panel (Right Shift), aim (G), heal (F), repair (R), HUD editor (H), ESP, trajectory, quick target, bow aim.")
        @ConfigEditorInfoText(infoTitle = "Keybinds")
        public boolean keybindInfo;
    }

    static Property<Boolean> aimEnabled() {
        return bridge(new GetSetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.enabled; }
            @Override public void set(Boolean value) {
                AimAssist.cfg.enabled = value;
                AimAssist.cfg.save();
            }
        });
    }

    static Property<Boolean> bowEnabled() {
        return bridge(new GetSetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.bowEnabled; }
            @Override public void set(Boolean value) {
                AimAssist.cfg.bowEnabled = value;
                AimAssist.cfg.save();
            }
        });
    }

    public static class Combat {
        @ConfigOption(name = "Combat window", desc = "Ticks of combat after the last confirmed hit (Twerion Combatlog: 140 ticks = 7 s).")
        @ConfigEditorSlider(minValue = 20, maxValue = 400, minStep = 5)
        public Property<Integer> durationTicks = AbaserConfig.cached("combat.durationTicks", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.combatDurationTicks; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.combatDurationTicks = value; }
        });

        @ConfigOption(name = "Sensitivity", desc = "strict: only confirmed evidence enters combat. balanced: medium evidence too (recommended). aggressive: weak evidence too (false positives).")
        @ConfigEditorDropdown(values = {"Strict", "Balanced", "Aggressive"})
        public Property<Integer> mode = AbaserConfig.cached("combat.mode", new Getter<Integer>() {
            @Override public Integer get() {
                return "strict".equals(ConfigCache.combatMode) ? 0
                        : "aggressive".equals(ConfigCache.combatMode) ? 2 : 1;
            }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) {
                ConfigCache.combatMode = value == 0 ? "strict" : value == 2 ? "aggressive" : "balanced";
                AspaConfig.setOverride(Abaser.configDir, "combat.mode", ConfigCache.combatMode);
            }
        });

        @ConfigOption(name = "Correlation window", desc = "Ticks in which attempt signals merge into one evidence record.")
        @ConfigEditorSlider(minValue = 1, maxValue = 40, minStep = 1)
        public Property<Integer> correlation = AbaserConfig.cached("combat.correlationTicks", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.combatCorrelationTicks; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.combatCorrelationTicks = value; }
        });

        @ConfigOption(name = "Combat HUD", desc = "The floating In Combat / uncertain / Out of Combat element.")
        @ConfigEditorBoolean
        public Property<Boolean> combatHud = hudModule("combat");

        @ConfigOption(name = "Spawn exclusion", desc = "No combat evidence is accepted or refreshed inside the spawn region (region manager's \"spawn\" region; the abaser_aim.json box until one is defined).")
        @ConfigEditorInfoText(infoTitle = "Spawn exclusion")
        public boolean spawnExclusionInfo;

        @ConfigOption(name = "Combat-start patterns", desc = "Comma-separated regexes matched against normalized chat as AUTHORITATIVE combat starts. Capture Twerion's real line with debug on.")
        @ConfigEditorText
        public Property<String> startPatterns = bridge(new GetSetter<String>() {
            @Override public String get() { return String.join(", ", ConfigCache.combatChatStartPatterns); }
            @Override public void set(String value) {
                List<String> patterns = new ArrayList<String>();
                for (String s : value.split(",")) {
                    if (!s.trim().isEmpty()) patterns.add(s.trim());
                }
                ConfigCache.combatChatStartPatterns = patterns.toArray(new String[0]);
                AspaConfig.setOverride(Abaser.configDir, "combat.chatStartPatterns",
                        String.join(",", patterns));
            }
        });
    }

    public static class Aim {
        @ConfigOption(name = "Max distance", desc = "Blocks around the player the melee assist may target.")
        @ConfigEditorSlider(minValue = 1, maxValue = 10, minStep = 0.5f)
        public Property<Float> distance = aimField("aim.maxDistance", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.maxDistance; }
            @Override public void set(Float v) { AimAssist.cfg.maxDistance = v; }
        });

        @ConfigOption(name = "FOV", desc = "Half-cone (degrees) a target must sit in.")
        @ConfigEditorSlider(minValue = 30, maxValue = 180, minStep = 5)
        public Property<Float> fov = aimField("aim.fov", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.fov; }
            @Override public void set(Float v) { AimAssist.cfg.fov = v; }
        });

        @ConfigOption(name = "Strength", desc = "Overall pull per tick.")
        @ConfigEditorSlider(minValue = 0, maxValue = 1, minStep = 0.05f)
        public Property<Float> strength = aimField("aim.strength", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.strength; }
            @Override public void set(Float v) { AimAssist.cfg.strength = v; }
        });

        @ConfigOption(name = "Smoothing", desc = "Fraction of the turn applied per tick (lower = smoother).")
        @ConfigEditorSlider(minValue = 0.05f, maxValue = 1, minStep = 0.05f)
        public Property<Float> smooth = aimField("aim.smoothFactor", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.smoothFactor; }
            @Override public void set(Float v) { AimAssist.cfg.smoothFactor = v; }
        });

        @ConfigOption(name = "Horizontal", desc = "Extra yaw multiplier.")
        @ConfigEditorSlider(minValue = 0, maxValue = 2, minStep = 0.1f)
        public Property<Float> horizontal = aimField("aim.horizontalStrength", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.horizontalStrength; }
            @Override public void set(Float v) { AimAssist.cfg.horizontalStrength = v; }
        });

        @ConfigOption(name = "Vertical", desc = "Extra pitch multiplier.")
        @ConfigEditorSlider(minValue = 0, maxValue = 2, minStep = 0.1f)
        public Property<Float> vertical = aimField("aim.verticalStrength", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.verticalStrength; }
            @Override public void set(Float v) { AimAssist.cfg.verticalStrength = v; }
        });

        @ConfigOption(name = "Silent mode", desc = "Feed the turn through the mouse path instead of the camera fields.")
        @ConfigEditorBoolean
        public Property<Boolean> silent = aimField("aim.silent", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.silent; }
            @Override public void set(Boolean v) { AimAssist.cfg.silent = v; }
        });

        @ConfigOption(name = "Require attack", desc = "Assist only while the attack key is held.")
        @ConfigEditorBoolean
        public Property<Boolean> requireClick = aimField("aim.requireClick", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.requireClick; }
            @Override public void set(Boolean v) { AimAssist.cfg.requireClick = v; }
        });

        @ConfigOption(name = "Freeze inside spawn", desc = "No aim inside the spawn box.")
        @ConfigEditorBoolean
        public Property<Boolean> spawnBlockAim = aimField("aim.spawnBlockAim", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.spawnBlockAim; }
            @Override public void set(Boolean v) { AimAssist.cfg.spawnBlockAim = v; }
        });
    }

    private interface FieldGetter<T> {
        T get();

        void set(T value);
    }

    private static <T> Property<T> aimField(final String key, final FieldGetter<T> field) {
        return bridge(new GetSetter<T>() {
            @Override public T get() { return field.get(); }
            @Override public void set(T value) {
                field.set(value);
                AimAssist.cfg.save();
            }
        });
    }

    public static class BowAim {
        @ConfigOption(name = "Max distance", desc = "Blocks the bow assist may target (the client only knows tracked players).")
        @ConfigEditorSlider(minValue = 4, maxValue = 128, minStep = 1)
        public Property<Float> distance = aimField("aim.bowMaxDistance", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.bowMaxDistance; }
            @Override public void set(Float v) { AimAssist.cfg.bowMaxDistance = v; }
        });

        @ConfigOption(name = "FOV", desc = "Half-cone (degrees) for bow targets.")
        @ConfigEditorSlider(minValue = 10, maxValue = 180, minStep = 5)
        public Property<Float> fov = aimField("aim.bowFov", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.bowFov; }
            @Override public void set(Float v) { AimAssist.cfg.bowFov = v; }
        });

        @ConfigOption(name = "Strength", desc = "Overall pull per tick.")
        @ConfigEditorSlider(minValue = 0, maxValue = 1, minStep = 0.05f)
        public Property<Float> strength = aimField("aim.bowStrength", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.bowStrength; }
            @Override public void set(Float v) { AimAssist.cfg.bowStrength = v; }
        });

        @ConfigOption(name = "Smoothing", desc = "Fraction of the turn per tick.")
        @ConfigEditorSlider(minValue = 0.05f, maxValue = 1, minStep = 0.05f)
        public Property<Float> smooth = aimField("aim.bowSmoothFactor", new FieldGetter<Float>() {
            @Override public Float get() { return AimAssist.cfg.bowSmoothFactor; }
            @Override public void set(Float v) { AimAssist.cfg.bowSmoothFactor = v; }
        });

        @ConfigOption(name = "Target prediction", desc = "Lead the target by its estimated velocity and solve the interception.")
        @ConfigEditorBoolean
        public Property<Boolean> prediction = aimField("aim.bowPrediction", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.bowPrediction; }
            @Override public void set(Boolean v) { AimAssist.cfg.bowPrediction = v; }
        });

        @ConfigOption(name = "Prediction horizon", desc = "Max lead ticks for the velocity estimate (caps how far ahead jitter can throw the aim).")
        @ConfigEditorSlider(minValue = 1, maxValue = 40, minStep = 1)
        public Property<Integer> horizon = aimField("aim.bowPredictionHorizonTicks", new FieldGetter<Integer>() {
            @Override public Integer get() { return AimAssist.cfg.bowPredictionHorizonTicks; }
            @Override public void set(Integer v) { AimAssist.cfg.bowPredictionHorizonTicks = v; }
        });

        @ConfigOption(name = "Target stickiness", desc = "Keep the current target while it stays valid (no flip-flopping between two players).")
        @ConfigEditorBoolean
        public Property<Boolean> sticky = aimField("aim.bowSticky", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.bowSticky; }
            @Override public void set(Boolean v) { AimAssist.cfg.bowSticky = v; }
        });

        @ConfigOption(name = "Require bow draw", desc = "Assist only while charging a shot.")
        @ConfigEditorBoolean
        public Property<Boolean> requireDraw = aimField("aim.bowRequireDraw", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.bowRequireDraw; }
            @Override public void set(Boolean v) { AimAssist.cfg.bowRequireDraw = v; }
        });

        @ConfigOption(name = "Require attack", desc = "Assist only while the attack key is held.")
        @ConfigEditorBoolean
        public Property<Boolean> requireAttack = aimField("aim.bowRequireAttack", new FieldGetter<Boolean>() {
            @Override public Boolean get() { return AimAssist.cfg.bowRequireAttack; }
            @Override public void set(Boolean v) { AimAssist.cfg.bowRequireAttack = v; }
        });
    }

    public static class Esp {
        @ConfigOption(name = "3D boxes", desc = "Interpolated bounding boxes.")
        @ConfigEditorBoolean
        public Property<Boolean> box3d = AbaserConfig.cached("esp.box3d", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espBox3d; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espBox3d = value; }
        });

        @ConfigOption(name = "2D outline", desc = "Projected rectangle around each player.")
        @ConfigEditorBoolean
        public Property<Boolean> box2d = AbaserConfig.cached("esp.box2d", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espBox2d; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espBox2d = value; }
        });

        @ConfigOption(name = "Tracers", desc = "Lines from your eye to each player.")
        @ConfigEditorBoolean
        public Property<Boolean> tracers = AbaserConfig.cached("esp.tracers", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espTracers; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espTracers = value; }
        });

        @ConfigOption(name = "Through walls", desc = "Draw without depth testing.")
        @ConfigEditorBoolean
        public Property<Boolean> throughWalls = AbaserConfig.cached("esp.throughWalls", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espThroughWalls; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espThroughWalls = value; }
        });

        @ConfigOption(name = "Line width", desc = "Box/tracer line width.")
        @ConfigEditorSlider(minValue = 0.5f, maxValue = 8, minStep = 0.5f)
        public Property<Double> lineWidth = AbaserConfig.cached("esp.lineWidth", new Getter<Double>() {
            @Override public Double get() { return (double) ConfigCache.espLineWidth; }
        }, new Writer<Double>() {
            @Override public void write(Double value) { ConfigCache.espLineWidth = value.floatValue(); }
        });

        @ConfigOption(name = "Color mode", desc = "auto = health tint, custom = the fixed color below.")
        @ConfigEditorDropdown(values = {"Auto", "Custom"})
        public Property<Integer> colorMode = AbaserConfig.cached("esp.colorMode", new Getter<Integer>() {
            @Override public Integer get() { return "custom".equals(ConfigCache.espColorMode) ? 1 : 0; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) {
                ConfigCache.espColorMode = value == 1 ? "custom" : "auto";
                AspaConfig.setOverride(Abaser.configDir, "esp.colorMode", ConfigCache.espColorMode);
            }
        });

        @ConfigOption(name = "Custom color", desc = "ARGB hex, used when the mode is custom (e.g. 0x90FF5555).")
        @ConfigEditorText
        public Property<String> color = bridge(new GetSetter<String>() {
            @Override public String get() { return String.format("0x%08X", ConfigCache.espColor); }
            @Override public void set(String value) {
                try {
                    ConfigCache.espColor = Integer.decode(value.trim());
                    AspaConfig.setOverride(Abaser.configDir, "esp.color",
                            String.format("0x%08X", ConfigCache.espColor));
                } catch (NumberFormatException ignored) {
                    // keep the previous color; a typo must not reset the config
                }
            }
        });

        @ConfigOption(name = "Tracer origin", desc = "eye = from your eye position, bottom = from the bottom-center of the screen.")
        @ConfigEditorDropdown(values = {"Eye", "Bottom"})
        public Property<Integer> tracerOrigin = AbaserConfig.cached("esp.tracerOrigin", new Getter<Integer>() {
            @Override public Integer get() { return "bottom".equals(ConfigCache.espTracerOrigin) ? 1 : 0; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) {
                ConfigCache.espTracerOrigin = value == 1 ? "bottom" : "eye";
                AspaConfig.setOverride(Abaser.configDir, "esp.tracerOrigin", ConfigCache.espTracerOrigin);
            }
        });

        @ConfigOption(name = "Max distance", desc = "Blocks (the client only tracks players the server sends).")
        @ConfigEditorSlider(minValue = 4, maxValue = 512, minStep = 4)
        public Property<Integer> distance = AbaserConfig.cached("esp.distance", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.espDistance; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.espDistance = value; }
        });

        @ConfigOption(name = "Info line", desc = "Name / health / distance above players.")
        @ConfigEditorBoolean
        public Property<Boolean> info = AbaserConfig.cached("esp.info", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowInfo; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowInfo = value; }
        });

        @ConfigOption(name = "Health", desc = "Server-synced value only — masked health is reported as unavailable, never guessed.")
        @ConfigEditorBoolean
        public Property<Boolean> infoHealth = AbaserConfig.cached("esp.infoHealth", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowHealth; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowHealth = value; }
        });

        @ConfigOption(name = "Health bar", desc = "Bar under the info line, scaled by (server-synced) health.")
        @ConfigEditorBoolean
        public Property<Boolean> infoHealthBar = AbaserConfig.cached("esp.infoHealthBar", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowHealthBar; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowHealthBar = value; }
        });

        @ConfigOption(name = "Distance", desc = "Blocks to the player.")
        @ConfigEditorBoolean
        public Property<Boolean> infoDistance = AbaserConfig.cached("esp.infoDistance", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowDistance; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowDistance = value; }
        });

        @ConfigOption(name = "Armor", desc = "Armor points row.")
        @ConfigEditorBoolean
        public Property<Boolean> infoArmor = AbaserConfig.cached("esp.infoArmor", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowArmor; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowArmor = value; }
        });

        @ConfigOption(name = "Armor icons", desc = "Render the four armor slots as item icons instead of the points row.")
        @ConfigEditorBoolean
        public Property<Boolean> infoArmorIcons = AbaserConfig.cached("esp.infoArmorIcons", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowArmorIcons; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowArmorIcons = value; }
        });

        @ConfigOption(name = "Held item", desc = "Item name row.")
        @ConfigEditorBoolean
        public Property<Boolean> infoHeld = AbaserConfig.cached("esp.infoHeld", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.espShowHeld; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.espShowHeld = value; }
        });
    }

    public static class Projectiles {
        @ConfigOption(name = "Live tracking", desc = "Simulate projectiles already flying (yours and other players').")
        @ConfigEditorBoolean
        public Property<Boolean> live = AbaserConfig.cached("projectile.liveTracking", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.projLiveTracking; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.projLiveTracking = value; }
        });

        @ConfigOption(name = "Bow pre-fire", desc = "Predict your own arrow from the current draw.")
        @ConfigEditorBoolean
        public Property<Boolean> prefire = AbaserConfig.cached("projectile.prefire", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.projPrefire; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.projPrefire = value; }
        });

        @ConfigOption(name = "Impact labels", desc = "Flight time + distance at the predicted impact.")
        @ConfigEditorBoolean
        public Property<Boolean> info = AbaserConfig.cached("projectile.info", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.projShowInfo; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.projShowInfo = value; }
        });

        @ConfigOption(name = "Client-side estimate", desc = "Servers can correct projectile motion at any time — the path is a prediction, not a promise.")
        @ConfigEditorInfoText(infoTitle = "Accuracy")
        public boolean accuracyNote;
    }

    public static class Regions {
        @ConfigOption(name = "Render regions", desc = "Wireframes + waypoint beams for this server.")
        @ConfigEditorBoolean
        public Property<Boolean> render = AbaserConfig.cached("regions.render", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.regionRender; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.regionRender = value; }
        });

        @ConfigOption(name = "Region color", desc = "Wireframes for normal regions (ARGB hex, default gold 0x66FFC744).")
        @ConfigEditorText
        public Property<String> color = hexColor("regions.color", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.regionColor; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.regionColor = value; }
        });

        @ConfigOption(name = "Spawn color", desc = "Wireframe color for the spawn exclusion region (default orange 0x66FFAA00).")
        @ConfigEditorText
        public Property<String> spawnColor = hexColor("regions.spawnColor", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.regionSpawnColor; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.regionSpawnColor = value; }
        });

        @ConfigOption(name = "Death color", desc = "Last Death marker color (default red 0x88FF3B30).")
        @ConfigEditorText
        public Property<String> deathColor = hexColor("regions.deathColor", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.regionDeathColor; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.regionDeathColor = value; }
        });

        @ConfigOption(name = "How to define", desc = "/abaser region pos1 + pos2 mark the corners, /abaser region define <name> saves it, /abaser region home <name> <homename> attaches navigation.")
        @ConfigEditorInfoText(infoTitle = "Regions")
        public boolean howTo;

        @ConfigOption(name = "Waypoints", desc = "Shift + right-click a gold marker sends its /home command once; the red Last Death marker uses the death home below.")
        @ConfigEditorInfoText(infoTitle = "Navigation")
        public boolean navigation;

        @ConfigOption(name = "Death home", desc = "/home target for the Last Death waypoint (Shift + right-click).")
        @ConfigEditorText
        public Property<String> deathHome = bridge(new GetSetter<String>() {
            @Override public String get() {
                AbaserFeatures features = AbaserFeatures.get();
                return features == null ? "" : features.regions().manager().death().homeCommand;
            }
            @Override public void set(String value) {
                AbaserFeatures features = AbaserFeatures.get();
                if (features == null) return;
                net.zaminmc.abaser.regions.DeathLocation death = features.regions().manager().death();
                death.homeCommand = value == null ? "" : value.trim();
                features.regions().manager().setDeath(death);
            }
        });
    }

    public static class Targets {
        @ConfigOption(name = "Auto bounty", desc = "Three consecutive deaths by the same killer add them as a target and queue \"/bounty <name> 1\" once per server.")
        @ConfigEditorBoolean
        public Property<Boolean> auto = AbaserConfig.cached("targets.autoBounty", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.autoTargetEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.autoTargetEnabled = value; }
        });

        @ConfigOption(name = "Your targets", desc = "/abaser target add|remove <name>, or the quick-mark keybind on a crosshair player. The bounty amount is fixed at one.")
        @ConfigEditorInfoText(infoTitle = "Commands")
        public boolean commands;
    }

    public static class Moggers {
        @ConfigOption(name = "Announcement", desc = "Template for the public chat announcement; <player> is the victim.")
        @ConfigEditorText
        public Property<String> template = bridge(new GetSetter<String>() {
            @Override public String get() {
                AbaserFeatures features = AbaserFeatures.get();
                return features == null ? "" : features.moggers().manager().template();
            }
            @Override public void set(String value) {
                AbaserFeatures features = AbaserFeatures.get();
                if (features != null) features.moggers().manager().setTemplate(value);
            }
        });

        @ConfigOption(name = "Cooldown", desc = "Seconds between two announcements (anti-flood).")
        @ConfigEditorSlider(minValue = 0, maxValue = 60, minStep = 1)
        public Property<Integer> cooldown = bridge(new GetSetter<Integer>() {
            @Override public Integer get() {
                AbaserFeatures features = AbaserFeatures.get();
                return features == null ? 10 : features.moggers().manager().cooldownTicks() / 20;
            }
            @Override public void set(Integer value) {
                AbaserFeatures features = AbaserFeatures.get();
                if (features != null) features.moggers().manager().setCooldownTicks(value * 20);
            }
        });

        @ConfigOption(name = "Your moggers", desc = "/abaser mogger add|remove <name>. Only the server's \"You have killed\" message triggers an announcement.")
        @ConfigEditorInfoText(infoTitle = "Commands")
        public boolean commands;
    }

    public static class Hud {
        @ConfigOption(name = "HUD pack", desc = "Keystrokes, CPS, FPS, ping, potions, armor.")
        @ConfigEditorBoolean
        public Property<Boolean> pack = AbaserConfig.cached("hud.enabled", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.hudEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.hudEnabled = value; }
        });

        @ConfigOption(name = "Combat status", desc = "The floating In Combat / uncertain / Out of Combat element.")
        @ConfigEditorBoolean
        public Property<Boolean> combat = hudModule("combat");

        @ConfigOption(name = "Heal status", desc = "The floating heal charge element.")
        @ConfigEditorBoolean
        public Property<Boolean> healStatus = hudModule("heal");

        @ConfigOption(name = "Notifications", desc = "Transient notices (targets, bounties, friends).")
        @ConfigEditorBoolean
        public Property<Boolean> notifications = hudModule("notifications");

        @ConfigOption(name = "Layout editor", desc = "Drag to move, scroll to scale, ESC saves.")
        @ConfigEditorButton(buttonText = "Open")
        public Runnable openEditor = new Runnable() {
            @Override public void run() { AbaserConfig.openHudEditor(); }
        };
    }

    private static Property<Boolean> hudModule(final String name) {
        return bridge(new GetSetter<Boolean>() {
            @Override public Boolean get() {
                AbaserFeatures features = AbaserFeatures.get();
                if (features == null) return false;
                for (net.zaminmc.abaser.features.hudpack.HudModule m : features.hudModules()) {
                    if (m.name().equals(name)) return m.isEnabled();
                }
                return false;
            }
            @Override public void set(Boolean value) {
                AbaserFeatures features = AbaserFeatures.get();
                if (features == null) return;
                for (net.zaminmc.abaser.features.hudpack.HudModule m : features.hudModules()) {
                    if (m.name().equals(name)) {
                        m.setEnabled(value);
                        AspaConfig.setOverride(Abaser.configDir, "hud." + name + ".enabled",
                                String.valueOf(value));
                    }
                }
            }
        });
    }

    public static class Heal {
        @ConfigOption(name = "Auto heal", desc = "Trigger /heal at or below the threshold.")
        @ConfigEditorBoolean
        public Property<Boolean> auto = AbaserConfig.cached("heal.autoEnabled", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.healAutoEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.healAutoEnabled = value; }
        });

        @ConfigOption(name = "Threshold", desc = "Hearts that count as 'low'.")
        @ConfigEditorSlider(minValue = 1, maxValue = 20, minStep = 0.5f)
        public Property<Double> threshold = AbaserConfig.cached("heal.autoThresholdHearts", new Getter<Double>() {
            @Override public Double get() { return ConfigCache.healAutoThresholdHearts; }
        }, new Writer<Double>() {
            @Override public void write(Double value) { ConfigCache.healAutoThresholdHearts = value; }
        });

        @ConfigOption(name = "Cooldown", desc = "Ticks between heal uses (1200 = 60 s, the usual server limit).")
        @ConfigEditorSlider(minValue = 100, maxValue = 2400, minStep = 20)
        public Property<Integer> cooldown = AbaserConfig.cached("heal.cooldownTicks", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.healCooldownTicks; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.healCooldownTicks = value; }
        });
    }

    public static class Repair {
        @ConfigOption(name = "Step delay", desc = "Ticks between /repair all, /stack, /repair hand.")
        @ConfigEditorSlider(minValue = 0, maxValue = 40, minStep = 1)
        public Property<Integer> stepDelay = AbaserConfig.cached("repair.stepDelayTicks", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.repairStepDelayTicks; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.repairStepDelayTicks = value; }
        });

        @ConfigOption(name = "Inter-run cooldown", desc = "Ticks before R is accepted again.")
        @ConfigEditorSlider(minValue = 0, maxValue = 200, minStep = 5)
        public Property<Integer> cooldown = AbaserConfig.cached("repair.cooldownTicks", new Getter<Integer>() {
            @Override public Integer get() { return ConfigCache.repairCooldownTicks; }
        }, new Writer<Integer>() {
            @Override public void write(Integer value) { ConfigCache.repairCooldownTicks = value; }
        });
    }

    public static class Automations {
        @ConfigOption(name = "Coordinate automation", desc = "Fire a command when the position condition becomes true (e.g. void guard).")
        @ConfigEditorBoolean
        public Property<Boolean> coordEnabled = AbaserConfig.cached("coord.enabled", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.coordEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.coordEnabled = value; }
        });

        @ConfigOption(name = "Command", desc = "Sent on the false->true edge (e.g. /spawn).")
        @ConfigEditorText
        public Property<String> coordCommand = AbaserConfig.cached("coord.command", new Getter<String>() {
            @Override public String get() { return ConfigCache.coordCommand; }
        }, new Writer<String>() {
            @Override public void write(String value) { ConfigCache.coordCommand = value; }
        });

        @ConfigOption(name = "Held-item rules", desc = "/abaser held add <name> <item> <mode> <cooldown> <command> — rules fire when you select a matching item.")
        @ConfigEditorInfoText(infoTitle = "Held item")
        public boolean heldInfo;
    }

    public static class Guider {
        @ConfigOption(name = "Enabled", desc = "Event Guider: arrow + label + beam toward the active waypoint.")
        @ConfigEditorBoolean
        public Property<Boolean> enabled = AbaserConfig.cached("guider.enabled", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.guiderEnabled; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.guiderEnabled = value; }
        });

        @ConfigOption(name = "Auto detect", desc = "Parse event announcements from chat into waypoints.")
        @ConfigEditorBoolean
        public Property<Boolean> autoDetect = AbaserConfig.cached("guider.autoDetect", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.guiderAutoDetect; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.guiderAutoDetect = value; }
        });

        @ConfigOption(name = "Arrow", desc = "HUD arrow orbiting the crosshair.")
        @ConfigEditorBoolean
        public Property<Boolean> arrow = AbaserConfig.cached("guider.arrow", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.guiderArrow; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.guiderArrow = value; }
        });

        @ConfigOption(name = "Beam", desc = "Vertical world beam at the waypoint.")
        @ConfigEditorBoolean
        public Property<Boolean> beam = AbaserConfig.cached("guider.beam", new Getter<Boolean>() {
            @Override public Boolean get() { return ConfigCache.guiderBeam; }
        }, new Writer<Boolean>() {
            @Override public void write(Boolean value) { ConfigCache.guiderBeam = value; }
        });
    }

    public static class Friends {
        @ConfigOption(name = "Peace list", desc = "Parsed from the server's \"You have peace with N player(s)\" block; the aim assist and the clicker skip them.")
        @ConfigEditorInfoText(infoTitle = "Peace list")
        public boolean peaceInfo;

        @ConfigOption(name = "Manual exceptions", desc = "/abaser except add|remove <name> — never targeted, clicks held while under the crosshair.")
        @ConfigEditorInfoText(infoTitle = "Exceptions")
        public boolean exceptionInfo;

        @ConfigOption(name = "Lock-in mode", desc = "/abaser lock on + /abaser lock add <name> — only the locked names are targeted at all.")
        @ConfigEditorInfoText(infoTitle = "Lock-in")
        public boolean lockInfo;
    }

    public static class Clicker {
        @ConfigOption(name = "Link status", desc = "Live from the exe: armed sides, CPS, gates. Settings below are pushed over the link; the exe applies, clamps and persists them (abaser.ini).")
        @ConfigEditorInfoText(infoTitle = "Abaser Clicker")
        public boolean status;

        @ConfigOption(name = "Left clicker", desc = "Arm the left channel.")
        @ConfigEditorBoolean
        public Property<Boolean> leftEnabled = exeBool("left_enabled", "left_enabled");

        @ConfigOption(name = "Right clicker", desc = "Arm the right channel.")
        @ConfigEditorBoolean
        public Property<Boolean> rightEnabled = exeBool("right_enabled", "right_enabled");

        @ConfigOption(name = "Left CPS max", desc = "Upper clicks/second for the left channel.")
        @ConfigEditorSlider(minValue = 1, maxValue = 25, minStep = 0.5f)
        public Property<Float> leftMaxCps = exeFloat("left_max_cps", "left_max_cps");

        @ConfigOption(name = "Left CPS min", desc = "Lower clicks/second for the left channel.")
        @ConfigEditorSlider(minValue = 1, maxValue = 25, minStep = 0.5f)
        public Property<Float> leftMinCps = exeFloat("left_min_cps", "left_min_cps");

        @ConfigOption(name = "Right CPS max", desc = "Upper clicks/second for the right channel.")
        @ConfigEditorSlider(minValue = 1, maxValue = 25, minStep = 0.5f)
        public Property<Float> rightMaxCps = exeFloat("right_max_cps", "right_max_cps");

        @ConfigOption(name = "Right CPS min", desc = "Lower clicks/second for the right channel.")
        @ConfigEditorSlider(minValue = 1, maxValue = 25, minStep = 0.5f)
        public Property<Float> rightMinCps = exeFloat("right_min_cps", "right_min_cps");

        @ConfigOption(name = "Hit chance", desc = "Left channel hit chance (%).")
        @ConfigEditorSlider(minValue = 1, maxValue = 100, minStep = 1)
        public Property<Float> hitChance = exeFloat("hit_chance", "hit_chance");

        @ConfigOption(name = "Right chance", desc = "Right channel hit chance (%).")
        @ConfigEditorSlider(minValue = 1, maxValue = 100, minStep = 1)
        public Property<Float> rightChance = exeFloat("right_chance", "right_chance");

        @ConfigOption(name = "Block hit", desc = "Sword-block taps (right channel).")
        @ConfigEditorBoolean
        public Property<Boolean> blockhit = exeBool("blockhit", "blockhit");

        @ConfigOption(name = "Spawn gate", desc = "The exe holds every click while you stand in the spawn box.")
        @ConfigEditorBoolean
        public Property<Boolean> spawnGate = exeBool("spawn_gate", "spawn_gate");

        @ConfigOption(name = "Hold mode", desc = "Classic hold-to-click activation instead of always-on.")
        @ConfigEditorBoolean
        public Property<Boolean> holdMode = exeBool("hold_mode", "hold_mode");

        @ConfigOption(name = "Require focus", desc = "No clicks while the game window is unfocused.")
        @ConfigEditorBoolean
        public Property<Boolean> requireFocus = exeBool("require_focus", "require_focus");
    }

    private static final Map<String, String> exeWork = new java.util.HashMap<String, String>();

    private static String exeValue(String key, String fallback) {
        if (LinkState.config != null && LinkState.config.containsKey(key)) {
            String v = LinkState.config.get(key);
            exeWork.put(key, v);
            return v;
        }
        String local = exeWork.get(key);
        return local == null ? fallback : local;
    }

    private static void exeWrite(String key, String value) {
        exeWork.put(key, value);
        // one {"config":{...}} line per change — the exe's own apply path
        ClientTickHandler.sendConfigLine("{\"config\":{\"" + key + "\":" + value + "}}");
    }

    private static Property<Boolean> exeBool(final String key, final String fallbackKey) {
        return bridge(new GetSetter<Boolean>() {
            @Override public Boolean get() {
                return Boolean.parseBoolean(exeValue(key, "true").trim());
            }
            @Override public void set(Boolean value) {
                exeWrite(key, String.valueOf(value));
            }
        });
    }

    private static Property<Float> exeFloat(final String key, final String fallbackKey) {
        return bridge(new GetSetter<Float>() {
            @Override public Float get() {
                try {
                    return Float.parseFloat(exeValue(key, "10").trim());
                } catch (NumberFormatException e) {
                    return 10.0F;
                }
            }
            @Override public void set(Float value) {
                exeWrite(key, String.format(Locale.ROOT, "%.2f", value));
            }
        });
    }
}
