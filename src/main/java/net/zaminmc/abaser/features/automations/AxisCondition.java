package net.zaminmc.abaser.features.automations;

/**
 * One axis condition (plan §4.5, spec §28): OFF | EXACT | LTE | GTE | RANGE.
 * Parsing accepts the /abaser coords and config spec forms: "off", "exact 5",
 * "<= 5", ">= 100", "range -20 20". Invalid specs degrade to OFF (with a
 * describe() that says so) — never an exception in a tick path.
 */
public final class AxisCondition {

    public enum Kind { OFF, EXACT, LTE, GTE, RANGE }

    public final Kind kind;
    public final double a;
    public final double b;
    final String rawSpec;

    private AxisCondition(Kind kind, double a, double b, String rawSpec) {
        this.kind = kind;
        this.a = a;
        this.b = b;
        this.rawSpec = rawSpec == null ? "" : rawSpec;
    }

    public static AxisCondition off() {
        return new AxisCondition(Kind.OFF, 0, 0, "off");
    }

    public static AxisCondition exact(double v) {
        return new AxisCondition(Kind.EXACT, v, v, "exact " + v);
    }

    public static AxisCondition lte(double v) {
        return new AxisCondition(Kind.LTE, v, v, "<= " + trim(v));
    }

    public static AxisCondition gte(double v) {
        return new AxisCondition(Kind.GTE, v, v, ">= " + trim(v));
    }

    public static AxisCondition range(double lo, double hi) {
        return new AxisCondition(Kind.RANGE, lo, hi, "range " + trim(lo) + " " + trim(hi));
    }

    public static AxisCondition parse(String spec) {
        if (spec == null) {
            return off();
        }
        String s = spec.trim().toLowerCase().replace("< =", "<=").replace("> =", ">=");
        if (s.isEmpty() || s.equals("off") || s.equals("none") || s.equals("-")) {
            return off();
        }
        try {
            if (s.startsWith("exact")) {
                return exact(Double.parseDouble(s.substring(5).trim()));
            }
            if (s.startsWith("<=")) {
                return lte(Double.parseDouble(s.substring(2).trim()));
            }
            if (s.startsWith(">=")) {
                return gte(Double.parseDouble(s.substring(2).trim()));
            }
            if (s.startsWith("range")) {
                String[] parts = s.substring(5).trim().split("\\s+");
                if (parts.length == 2) {
                    return range(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]));
                }
            }
        } catch (RuntimeException ignored) {
            // fall through to OFF with the raw spec retained
        }
        return new AxisCondition(Kind.OFF, 0, 0, spec.trim());
    }

    public boolean isOff() {
        return kind == Kind.OFF;
    }

    /** Evaluate against one coordinate value. OFF is always true (identity of AND). */
    public boolean evaluate(double v) {
        switch (kind) {
            case OFF:
                return true;
            case EXACT:
                return Math.abs(v - a) < 0.5; // exact block coordinate, tolerant
            case LTE:
                return v <= a;
            case GTE:
                return v >= a;
            case RANGE:
                return v >= Math.min(a, b) && v <= Math.max(a, b);
            default:
                return true;
        }
    }

    /** Human form, e.g. "Y<=5.0". */
    public String describe(String axis) {
        switch (kind) {
            case OFF:
                return axis + ":off";
            case EXACT:
                return axis + "=" + trim(a);
            case LTE:
                return axis + "<=" + trim(a);
            case GTE:
                return axis + ">=" + trim(a);
            case RANGE:
                return axis + "[" + trim(Math.min(a, b)) + "," + trim(Math.max(a, b)) + "]";
            default:
                return axis + ":?";
        }
    }

    private static String trim(double v) {
        if (v == Math.floor(v) && Math.abs(v) < 1e12) {
            return String.valueOf((long) v);
        }
        return String.valueOf(Math.round(v * 100.0) / 100.0);
    }

    @Override
    public String toString() {
        return rawSpec.isEmpty() ? describe("?") : rawSpec;
    }
}
