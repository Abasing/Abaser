package net.zaminmc.abaser.features.combat;

import net.zaminmc.abaser.core.config.ConfigCache;
import net.zaminmc.abaser.util.TextCleaner;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Normalized chat -> server combat evidence (plan §4.1.10, fixes B5).
 *
 * Match semantics: normalized line (codes stripped, whitespace collapsed,
 * lowercased) equals/starts-with the explicit pattern after trailing
 * punctuation tolerance. Never broad "contains" matching.
 *
 * Combat-start patterns are a CONFIG REGEX LIST (default empty — Twerion's
 * real line is not yet known; capture it with /abaser debug -> CHAT RAW).
 */
public final class ChatCombatParser {

    public enum Result { NONE, COMBAT_START, COMBAT_END, DEATH }

    private static final String END_PATTERN = "you are no longer in combat";
    private static final String DEATH_PATTERN = "you got killed by";

    private final List<Pattern> startPatterns;

    public ChatCombatParser() {
        this.startPatterns = compile(ConfigCache.combatChatStartPatterns);
    }

    private static List<Pattern> compile(String[] regexes) {
        List<Pattern> out = new ArrayList<Pattern>();
        if (regexes != null) {
            for (String regex : regexes) {
                if (regex == null || regex.trim().isEmpty()) {
                    continue;
                }
                try {
                    out.add(Pattern.compile(regex.trim().toLowerCase()));
                } catch (RuntimeException ex) {
                    net.zaminmc.abaser.core.debug.AspDebugger.log("CHAT PARSER: invalid start regex dropped: " + regex);
                }
            }
        }
        return out;
    }

    public Result parse(String rawLine) {
        String line = TextCleaner.normalize(rawLine);
        if (line.isEmpty()) {
            return Result.NONE;
        }
        String bare = TextCleaner.stripTrailingPunctuation(line);

        if (bare.startsWith(END_PATTERN)) {
            return Result.COMBAT_END;
        }
        if (bare.startsWith(DEATH_PATTERN)) {
            return Result.DEATH;
        }
        for (Pattern p : startPatterns) {
            if (p.matcher(line).find()) {
                return Result.COMBAT_START;
            }
        }
        return Result.NONE;
    }
}
