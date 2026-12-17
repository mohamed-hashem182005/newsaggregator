package com.newsaggregator.ui.util;

import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLConnection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Loads a remote article image without blocking the JavaFX Application Thread.
 *
 * <p>Providers give image URLs that are sometimes dead, slow, redirected or not http(s). Image
 * loading therefore runs on a small daemon pool with explicit connect/read timeouts, short
 * retries and an in-memory cache, so opening the same story in the detail view never waits on a
 * second network round-trip. Identical URLs requested at the same time share one download.
 * Failures fall back to the component's designed placeholder; a card never shows a broken frame
 * or freezes the UI.</p>
 *
 * <p>Loaded images are centre-cropped to the frame they are shown in ("cover", not "contain") via
 * the {@link ImageView#viewportProperty() viewport}. That keeps grid cards and the detail hero
 * flush with their rounded media panels instead of leaving letterbox bars around narrow photos.</p>
 */
public final class ImageSupport {

    private static final Logger LOG = LoggerFactory.getLogger(ImageSupport.class);

    private static final int CONNECT_TIMEOUT_MS = 4_000;
    private static final int READ_TIMEOUT_MS = 6_000;
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_REDIRECTS = 4;
    private static final int MAX_BYTES = 12 * 1024 * 1024;
    private static final int CACHE_ENTRIES = 96;

    private static final String TOKEN_KEY = "newsaggregator.image.token";
    private static final String COVER_BOUND_KEY = "newsaggregator.image.cover-bound";

    private static final Map<String, Image> CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(CACHE_ENTRIES, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
                    return size() > CACHE_ENTRIES;
                }
            });

    /** One in-flight download per URL so a card and its detail view share the same bytes. */
    private static final Map<String, CompletableFuture<Image>> IN_FLIGHT = new ConcurrentHashMap<>();

    private static final AtomicInteger THREAD_ID = new AtomicInteger();
    private static final ExecutorService LOADER = Executors.newFixedThreadPool(6, runnable -> {
        Thread thread = new Thread(runnable, "image-loader-" + THREAD_ID.incrementAndGet());
        thread.setDaemon(true);
        return thread;
    });

    private ImageSupport() {
        // utility
    }

    /** Article images are remote, so only http(s) is attempted. */
    public static boolean isLoadable(String url) {
        return Browser.isBrowsable(url);
    }

    /**
     * Starts a background load and reports the outcome on the JavaFX thread.
     *
     * @param view     the target view, already sized by its parent
     * @param url      the remote image URL
     * @param onLoaded called once the image is fully available and assigned to the view
     * @param onFailed called when the URL is unusable or the image cannot be loaded
     */
    public static void load(ImageView view, String url, Runnable onLoaded, Runnable onFailed) {
        if (view == null) {
            return;
        }
        Object token = new Object();
        view.getProperties().put(TOKEN_KEY, token);
        ensureCoverBinding(view);

        if (!isLoadable(url)) {
            runOnFx(() -> {
                if (isCurrent(view, token)) {
                    onFailed.run();
                }
            });
            return;
        }

        Image cached = CACHE.get(url);
        if (cached != null && !cached.isError()) {
            runOnFx(() -> {
                if (!isCurrent(view, token)) {
                    return;
                }
                view.setImage(cached);
                fitCover(view);
                onLoaded.run();
            });
            return;
        }

        request(url).whenComplete((image, error) -> runOnFx(() -> {
            if (!isCurrent(view, token)) {
                return;
            }
            if (error == null && image != null && !image.isError()) {
                view.setImage(image);
                fitCover(view);
                onLoaded.run();
            } else {
                view.setImage(null);
                view.setViewport(null);
                onFailed.run();
            }
        }));
    }

    /**
     * Invalidates any in-flight load for this view and clears its image. Call before reusing a
     * detail surface for another story so a late response cannot overwrite the new story.
     */
    public static void cancel(ImageView view) {
        if (view == null) {
            return;
        }
        view.getProperties().put(TOKEN_KEY, new Object());
        view.setImage(null);
        view.setViewport(null);
    }

    /**
     * Centre-crops the current image to the view's current fit dimensions. Safe to call at any
     * time; it does nothing until both the image and the frame have a usable size.
     */
    public static void fitCover(ImageView view) {
        Image image = view.getImage();
        if (image == null || image.isError()) {
            return;
        }
        double imageWidth = image.getWidth();
        double imageHeight = image.getHeight();
        double frameWidth = view.getFitWidth();
        double frameHeight = view.getFitHeight();
        if (imageWidth <= 0 || imageHeight <= 0 || frameWidth <= 0 || frameHeight <= 0) {
            return;
        }

        double frameRatio = frameWidth / frameHeight;
        double imageRatio = imageWidth / imageHeight;
        Rectangle2D viewport;
        if (imageRatio > frameRatio) {
            double cropWidth = imageHeight * frameRatio;
            viewport = new Rectangle2D((imageWidth - cropWidth) / 2.0, 0, cropWidth, imageHeight);
        } else {
            double cropHeight = imageWidth / frameRatio;
            viewport = new Rectangle2D(0, (imageHeight - cropHeight) / 2.0, imageWidth, cropHeight);
        }
        view.setViewport(viewport);
    }

    private static CompletableFuture<Image> request(String url) {
        Image cached = CACHE.get(url);
        if (cached != null && !cached.isError()) {
            return CompletableFuture.completedFuture(cached);
        }

        CompletableFuture<Image> created = new CompletableFuture<>();
        CompletableFuture<Image> existing = IN_FLIGHT.putIfAbsent(url, created);
        if (existing != null) {
            return existing;
        }

        LOADER.submit(() -> {
            try {
                Image image = loadImage(url);
                IN_FLIGHT.remove(url, created);
                created.complete(image);
            } catch (Exception ex) {
                IN_FLIGHT.remove(url, created);
                LOG.debug("Could not load image {}: {}", url, ex.toString());
                created.completeExceptionally(ex);
            }
        });
        return created;
    }

    private static Image loadImage(String url) throws IOException {
        IOException lastFailure = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                byte[] bytes = fetch(url);
                Image image = new Image(new ByteArrayInputStream(bytes));
                if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
                    throw new IOException("Unreadable image data", image.getException());
                }
                CACHE.put(url, image);
                return image;
            } catch (IOException ex) {
                lastFailure = ex;
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(200L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Interrupted while loading image", interrupted);
                    }
                }
            }
        }
        throw lastFailure;
    }

    private static byte[] fetch(String url) throws IOException {
        URI current = URI.create(url);
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            URLConnection raw = current.toURL().openConnection();
            if (!(raw instanceof HttpURLConnection connection)) {
                throw new IOException("Not an HTTP connection");
            }
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/126.0 Safari/537.36 NewsAggregator/1.0");
            // Advertise only formats JavaFX can decode; otherwise some CDNs negotiate WebP or
            // AVIF, which decode as an error and leave the card on its placeholder.
            connection.setRequestProperty("Accept", "image/jpeg,image/png,image/gif,image/bmp,image/*;q=0.8");
            connection.setRequestProperty("Accept-Encoding", "identity");

            try {
                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null || location.isBlank()) {
                        throw new IOException("Redirect without Location");
                    }
                    URI next = current.resolve(location.trim());
                    if (!isLoadable(next.toString())) {
                        throw new IOException("Redirect left HTTP(S): " + next);
                    }
                    current = next;
                    continue;
                }
                if (status != HttpURLConnection.HTTP_OK) {
                    throw new IOException("HTTP " + status);
                }
                String contentType = connection.getContentType();
                if (contentType != null && !contentType.isBlank()
                        && !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
                    throw new IOException("Unexpected content type " + contentType);
                }
                try (InputStream input = connection.getInputStream();
                     ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                    byte[] buffer = new byte[8_192];
                    int read;
                    int total = 0;
                    while ((read = input.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_BYTES) {
                            throw new IOException("Image exceeds " + MAX_BYTES + " bytes");
                        }
                        output.write(buffer, 0, read);
                    }
                    return output.toByteArray();
                }
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }

    private static void ensureCoverBinding(ImageView view) {
        if (Boolean.TRUE.equals(view.getProperties().get(COVER_BOUND_KEY))) {
            return;
        }
        view.getProperties().put(COVER_BOUND_KEY, Boolean.TRUE);
        view.fitWidthProperty().addListener((observable, previous, value) -> fitCover(view));
        view.fitHeightProperty().addListener((observable, previous, value) -> fitCover(view));
    }

    private static boolean isCurrent(ImageView view, Object token) {
        return view.getProperties().get(TOKEN_KEY) == token;
    }

    private static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
        } else {
            Platform.runLater(action);
        }
    }
}
