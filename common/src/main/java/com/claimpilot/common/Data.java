package com.claimpilot.common;

import java.util.Map;

/** Null-safe readers for the loosely typed message payloads. */
public final class Data {
    private Data() {}

    public static String str(Map<String, ?> m, String key, String dflt) {
        Object v = m == null ? null : m.get(key);
        return v == null ? dflt : String.valueOf(v);
    }

    public static double num(Map<String, ?> m, String key, double dflt) {
        Object v = m == null ? null : m.get(key);
        if (v instanceof Number n) return n.doubleValue();
        if (v != null) {
            try { return Double.parseDouble(v.toString()); } catch (NumberFormatException ignored) { /* fall through */ }
        }
        return dflt;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> map(Map<String, ?> m, String key) {
        Object v = m == null ? null : m.get(key);
        return v instanceof Map<?, ?> mm ? (Map<String, Object>) mm : Map.of();
    }
}
