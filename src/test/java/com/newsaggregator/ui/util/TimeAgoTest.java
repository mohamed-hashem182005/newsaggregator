package com.newsaggregator.ui.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeAgoTest {

    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    private static final ZoneOffset UTC = ZoneOffset.UTC;

    private static String at(String instant) {
        return TimeAgo.format(Instant.parse(instant), NOW, UTC);
    }

    @Test
    @DisplayName("a missing timestamp produces no label")
    void nullTimestamp() {
        assertEquals("", TimeAgo.format(null, NOW, UTC));
    }

    @Test
    @DisplayName("a future timestamp is reported as just now, never a negative age")
    void futureTimestamp() {
        assertEquals("just now", at("2026-12-16T12:04:00Z"));
    }

    @Test
    @DisplayName("under a minute is just now")
    void underAMinute() {
        assertEquals("just now", at("2026-12-16T11:59:47Z"));
    }

    @Test
    @DisplayName("minutes, hours and days use compact units")
    void compactUnits() {
        assertEquals("5m ago", at("2026-12-16T11:55:00Z"));
        assertEquals("3h ago", at("2026-12-16T09:00:00Z"));
        assertEquals("2d ago", at("2026-12-14T12:00:00Z"));
    }

    @Test
    @DisplayName("a week or more becomes a real date")
    void olderThanAWeek() {
        assertEquals("8 Dec", at("2026-12-08T12:00:00Z"));
        assertEquals("16 Nov", at("2026-11-16T12:00:00Z"));
    }

    @Test
    @DisplayName("a different year is included so the date is unambiguous")
    void previousYear() {
        assertEquals("20 Dec 2025", at("2025-12-20T12:00:00Z"));
    }

    @Test
    @DisplayName("the boundary at one week switches to a date")
    void sevenDayBoundary() {
        assertEquals("6d ago", at("2026-12-10T12:00:00Z"));
        assertEquals("9 Dec", at("2026-12-09T12:00:00Z"));
        assertEquals("8 Dec", at("2026-12-08T12:00:00Z"));
    }

    @Test
    @DisplayName("missing zone and reference fall back to sensible defaults")
    void defaults() {
        // Only the absolute result matters here; the default zone is the machine's.
        assertEquals("", TimeAgo.format(null, null, null));
        assertEquals("just now", TimeAgo.format(Instant.now(), null, null));
    }
}
