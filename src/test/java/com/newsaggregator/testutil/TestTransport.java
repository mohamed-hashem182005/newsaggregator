package com.newsaggregator.testutil;

import com.newsaggregator.api.ApiRequest;
import com.newsaggregator.api.ApiResponse;
import com.newsaggregator.api.NewsApiClient;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * A scripted {@link NewsApiClient.Transport} for tests.
 *
 * <p>Returns queued responses in order and records every request, so a provider test can assert
 * both what was mapped and what was actually sent — without touching the network.</p>
 */
public final class TestTransport implements NewsApiClient.Transport {

    private final Deque<ApiResponse> responses = new ArrayDeque<>();
    private final List<ApiRequest> requests = new ArrayList<>();
    private IOException failure;

    public static TestTransport returning(ApiResponse... scripted) {
        TestTransport transport = new TestTransport();
        for (ApiResponse response : scripted) {
            transport.responses.add(response);
        }
        return transport;
    }

    /** Every call throws this, which is how transport-failure paths are exercised. */
    public TestTransport failWith(IOException error) {
        this.failure = error;
        return this;
    }

    @Override
    public ApiResponse send(ApiRequest request) throws IOException {
        requests.add(request);
        if (failure != null) {
            throw failure;
        }
        ApiResponse next = responses.size() > 1 ? responses.poll() : responses.peek();
        if (next == null) {
            throw new IllegalStateException("TestTransport has no scripted response left");
        }
        return next;
    }

    public List<ApiRequest> requests() {
        return List.copyOf(requests);
    }

    public ApiRequest lastRequest() {
        if (requests.isEmpty()) {
            throw new IllegalStateException("No request was sent");
        }
        return requests.get(requests.size() - 1);
    }

    public int calls() {
        return requests.size();
    }
}
