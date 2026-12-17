package com.newsaggregator.ui.util;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Turns an instant into the short relative label a news card needs.
 *
 * <p>"3h ago" is more useful on a card than an absolute timestamp, but older stories need a real
 * date. A future timestamp (providers do occasionally publish clock-skewed items) is reported as
 * "just now" rather than a negative age.</p>
 */
public final class TimeAgo {

    private static final DateTimeFormatter SAME_YEAR =
            DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter OTHER_YEAR =
            DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH);

    private TimeAgo() {
        // utility
    }

    public static String format(Instant publishedAt, Instant now) {
        return format(publishedAt, now, ZoneId.systemDefault());
    }

    public static String format(Instant publishedAt, Instant reference, ZoneId zone) {
        if (publishedAt == null) {
            return "";
        }
        Instant now = reference == null ? Instant.now() : reference;
        ZoneId resolvedZone = zone == null ? ZoneId.systemDefault() : zone;
        Duration age = Duration.between(publishedAt, now);

        if (age.isNegative() || age.toMinutes() < 1) {
            return "just now";
        }
        if (age.toHours() < 1) {
            return age.toMinutes() + "m ago";
        }
        if (age.toDays() < 1) {
            return age.toHours() + "h ago";
        }
        if (age.toDays() < 7) {
            return age.toDays() + "d ago";
        }

        boolean sameYear = publishedAt.atZone(resolvedZone).getYear() == now.atZone(resolvedZone).getYear();
        return (sameYear ? SAME_YEAR : OTHER_YEAR)
                .format(publishedAt.atZone(resolvedZone));
    }
}
