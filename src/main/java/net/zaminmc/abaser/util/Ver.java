package net.zaminmc.abaser.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Semver-lite comparison for the update checker (plan §4.8, §3.1 util).
 * Supports: 2.0.0, v2.0.0, 2.1.0-beta.1, 2.1.0-rc.2, 2.0.0-SNAPSHOT.
 */
public final class Ver {

    private Ver() {
    }

    /**
     * Update-checker decision: is {@code latest} strictly newer than
     * {@code current}? A "-SNAPSHOT" current is treated as equal to its base
     * (a dev build of 2.0.0 is not older than release 2.0.0 — no nagging
     * the developer).
     */
    public static boolean isNewer(String latest, String current) {
        String normalizedCurrent = current == null ? "" : current.replaceFirst("(?i)-snapshot$", "");
        return compare(latest, normalizedCurrent) > 0;
    }

    /** @return -1 / 0 / 1 comparing two version strings. */
    public static int compare(String a, String b) {
        int[] coreA = core(a);
        int[] coreB = core(b);
        for (int i = 0; i < 3; i++) {
            if (coreA[i] != coreB[i]) {
                return coreA[i] < coreB[i] ? -1 : 1;
            }
        }
        List<String> preA = prerelease(a);
        List<String> preB = prerelease(b);
        if (preA.isEmpty() && preB.isEmpty()) {
            return 0;
        }
        if (preA.isEmpty()) {
            return 1; // release > any prerelease (2.0.0 > 2.0.0-rc.1)
        }
        if (preB.isEmpty()) {
            return -1;
        }
        int n = Math.min(preA.size(), preB.size());
        for (int i = 0; i < n; i++) {
            String idA = preA.get(i);
            String idB = preB.get(i);
            boolean numA = isNumeric(idA);
            boolean numB = isNumeric(idB);
            if (numA && numB) {
                long la = Long.parseLong(idA);
                long lb = Long.parseLong(idB);
                if (la != lb) {
                    return la < lb ? -1 : 1;
                }
            } else if (numA != numB) {
                return numA ? -1 : 1; // numeric identifiers < alphanumeric (semver)
            } else {
                int lex = idA.compareTo(idB);
                if (lex != 0) {
                    return lex < 0 ? -1 : 1;
                }
            }
        }
        if (preA.size() != preB.size()) {
            return preA.size() < preB.size() ? -1 : 1; // more fields = larger when prefix equal
        }
        return 0;
    }

    private static int[] core(String v) {
        String s = strip(v);
        int dash = s.indexOf('-');
        if (dash >= 0) {
            s = s.substring(0, dash);
        }
        String[] parts = s.split("\\.");
        int[] out = {0, 0, 0};
        for (int i = 0; i < 3 && i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException ignored) {
                // non-numeric segment counts as 0
            }
        }
        return out;
    }

    private static List<String> prerelease(String v) {
        List<String> out = new ArrayList<String>();
        String s = strip(v);
        int dash = s.indexOf('-');
        if (dash < 0) {
            return out;
        }
        String pre = s.substring(dash + 1);
        // first identifier "snapshot" is treated as a prerelease marker; keep it
        for (String id : pre.split("\\.")) {
            if (!id.trim().isEmpty()) {
                out.add(id.trim().toLowerCase());
            }
        }
        return out;
    }

    private static String strip(String v) {
        if (v == null) {
            return "0";
        }
        String s = v.trim();
        if (s.toLowerCase().startsWith("v")) {
            s = s.substring(1);
        }
        return s;
    }

    private static boolean isNumeric(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}
