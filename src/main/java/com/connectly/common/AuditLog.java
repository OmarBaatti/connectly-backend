package com.connectly.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Security-relevant events (failed logins, sanctions, role changes, rate limiting, rejected
 * requests) go to a logger called "audit", one line each: {@code AUDIT ACTION key=value ...}.
 * Values are made safe first, because anything a client sent could contain a line break and be
 * used to forge log lines (log injection). Passwords, tokens and message texts are never logged.
 */
public final class AuditLog {

    private static final Logger LOG = LoggerFactory.getLogger("audit");
    private static final int MAX_VALUE_LENGTH = 100;

    private AuditLog() {
    }

    public static void info(String action, Object... keyValues) {
        LOG.info(line(action, keyValues));
    }

    public static void warn(String action, Object... keyValues) {
        LOG.warn(line(action, keyValues));
    }

    static String line(String action, Object[] keyValues) {
        StringBuilder text = new StringBuilder("AUDIT ").append(action);
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            text.append(' ').append(keyValues[i]).append('=').append(safe(String.valueOf(keyValues[i + 1])));
        }
        return text.toString();
    }

    /** Replaces control characters (including line breaks) and caps the length. */
    public static String safe(String value) {
        if (value == null) {
            return "null";
        }
        String capped = value.length() > MAX_VALUE_LENGTH ? value.substring(0, MAX_VALUE_LENGTH) + "..." : value;
        StringBuilder clean = new StringBuilder(capped.length());
        capped.codePoints().forEach(cp -> clean.appendCodePoint(Character.isISOControl(cp) ? '?' : cp));
        return clean.toString();
    }
}
