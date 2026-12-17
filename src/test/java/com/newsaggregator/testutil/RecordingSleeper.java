package com.newsaggregator.testutil;

import com.newsaggregator.api.NewsApiClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Records backoff instead of waiting for it, so retry tests finish instantly. */
public final class RecordingSleeper implements NewsApiClient.Sleeper {

    private final List<Duration> sleeps = new ArrayList<>();

    @Override
    public void sleep(Duration duration) {
        sleeps.add(duration);
    }

    public List<Duration> sleeps() {
        return List.copyOf(sleeps);
    }

    public Duration total() {
        return sleeps.stream().reduce(Duration.ZERO, Duration::plus);
    }
}
