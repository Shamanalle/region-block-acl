package com.kasper.regionblockacl.common.util;

import java.util.Locale;
import java.util.Optional;

/**
 * Formats Minecraft world tick values (including WorldGuard relative {@code +ticks} values)
 * into human-readable 24-hour {@code HH:MM} clock strings.
 */
public final class MinecraftTimeFormatter {

    private static final long TICKS_PER_DAY = 24_000L;
    private static final long DAWN_OFFSET_TICKS = 6_000L;
    private static final int MINUTES_PER_DAY = 24 * 60;

    private MinecraftTimeFormatter() {
    }

    /**
     * Converts a numeric tick string (e.g. {@code "1000"}, {@code "12500"}, {@code "+4500"})
     * into a 24-hour {@code HH:MM} string, or {@link Optional#empty()} if not a valid integer.
     */
    public static Optional<String> formatTicksToClock(String rawTicks) {
        if (rawTicks == null) {
            return Optional.empty();
        }
        String trimmed = rawTicks.trim();
        if (trimmed.isEmpty()) {
            return Optional.empty();
        }
        String numeric = trimmed.startsWith("+") ? trimmed.substring(1).trim() : trimmed;
        if (numeric.isEmpty()) {
            return Optional.empty();
        }
        try {
            long ticks = Long.parseLong(numeric);
            long dayTicks = Math.floorMod(ticks, TICKS_PER_DAY);
            int totalMinutes = (int) Math.round(((dayTicks + DAWN_OFFSET_TICKS) % TICKS_PER_DAY) * 60.0 / 1000.0)
                    % MINUTES_PER_DAY;
            int hours = totalMinutes / 60;
            int minutes = totalMinutes % 60;
            return Optional.of(String.format(Locale.ROOT, "%02d:%02d", hours, minutes));
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }
}
