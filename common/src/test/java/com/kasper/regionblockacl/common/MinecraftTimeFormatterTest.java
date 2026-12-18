package com.kasper.regionblockacl.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kasper.regionblockacl.common.util.MinecraftTimeFormatter;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("MinecraftTimeFormatter — Tick to 24h Clock Conversion")
final class MinecraftTimeFormatterTest {

    @ParameterizedTest
    @CsvSource({
            "0, 06:00",
            "1000, 07:00",
            "6000, 12:00",
            "12000, 18:00",
            "12500, 18:30",
            "18000, 00:00",
            "23500, 05:30",
            "24000, 06:00",
            "30000, 12:00",
            "+6000, 12:00",
            " +18000 , 00:00",
            "-6000, 00:00",
            "23999, 06:00"
    })
    void formatsStandardRelativeAndWrappedTickValues(String raw, String expectedClock) {
        assertEquals(Optional.of(expectedClock), MinecraftTimeFormatter.formatTicksToClock(raw));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "+", "+   ", "noon", "12:00", "9999999999999999999999999"})
    void returnsEmptyForNonIntegerInputs(String raw) {
        assertTrue(MinecraftTimeFormatter.formatTicksToClock(raw).isEmpty());
    }

    @Test
    void handlesQuarterHourPrecision() {
        assertEquals(Optional.of("06:15"), MinecraftTimeFormatter.formatTicksToClock("250"));
        assertEquals(Optional.of("15:45"), MinecraftTimeFormatter.formatTicksToClock("9750"));
    }
}
