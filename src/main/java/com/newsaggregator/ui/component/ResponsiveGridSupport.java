package com.newsaggregator.ui.component;

import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * Makes a tile or flow grid stretch its columns to fill the available viewport width.
 *
 * <p>A fixed-width TilePane leaves a wide empty strip on the right once the window is maximised.
 * This helper derives the column count from the current viewport and the minimum comfortable cell
 * width, then gives every cell the exact width needed for the row to fill both content margins.
 * Fixed-size cells reflow whenever the viewport changes; grids use a {@code FlowPane} so rows wrap
 * naturally at every window width.</p>
 */
public final class ResponsiveGridSupport {

    /** Result of fitting columns into a viewport. */
    public record Metrics(int columns, double cellWidth, double contentWidth) {
    }

    private ResponsiveGridSupport() {
        // utility
    }

    /**
     * Computes the column count and stretched cell width for a viewport.
     *
     * @param viewportWidth      width of the scroll viewport, in logical pixels
     * @param horizontalPadding  total left + right padding inside the viewport
     * @param gap                horizontal gap between cells
     * @param minCellWidth       narrowest acceptable cell before dropping a column
     */
    public static Metrics metrics(double viewportWidth, double horizontalPadding,
                                  double gap, double minCellWidth) {
        double available = Math.max(0, viewportWidth - horizontalPadding);
        if (available <= 0 || minCellWidth <= 0) {
            return new Metrics(1, available, available);
        }
        double safeGap = Math.max(0, gap);
        int columns = Math.max(1, (int) Math.floor(
                (available + safeGap) / (minCellWidth + safeGap)));
        double usable = available - safeGap * (columns - 1);
        // Leave a two-pixel safety margin per cell. JavaFX snaps child widths and gaps to whole
        // device pixels; without the margin a mathematically exact row can round a fraction of
        // a pixel past the pane width and wrap its last card onto the next row.
        double cellWidth = Math.max(1, Math.floor(usable / columns) - 2);
        return new Metrics(columns, cellWidth, available);
    }

    /**
     * Binds a grid pane to a scroll viewport so it reflows and stretches whenever the window or
     * its children change.
     *
     * @param pane              the TilePane or FlowPane holding the cells
     * @param scroll            the ScrollPane that owns the viewport
     * @param horizontalPadding total left + right content padding (32 + 32 = 64 in this app)
     * @param gap               horizontal gap between cells
     * @param minCellWidth      narrowest acceptable cell before wrapping to fewer columns
     */
    public static void bind(Pane pane, ScrollPane scroll, double horizontalPadding,
                            double gap, double minCellWidth) {
        Runnable relayout = () -> layout(pane, scroll, horizontalPadding, gap, minCellWidth);
        scroll.viewportBoundsProperty().addListener((observable, previous, bounds) -> relayout.run());
        pane.getChildren().addListener(
                (javafx.collections.ListChangeListener<Node>) change -> relayout.run());
        relayout.run();
    }

    private static void layout(Pane pane, ScrollPane scroll, double horizontalPadding,
                               double gap, double minCellWidth) {
        Bounds bounds = scroll.getViewportBounds();
        if (bounds == null) {
            return;
        }
        Metrics metrics = metrics(bounds.getWidth(), horizontalPadding, gap, minCellWidth);
        if (metrics.contentWidth() <= 0) {
            return;
        }
        // Keep the pane's own minimum width at zero: forcing min width here would propagate
        // up through VBox -> ScrollPane -> BorderPane and let the content widen past the window
        // (clipping the right-hand column) while the window is resizing.
        pane.setMinWidth(0);
        pane.setPrefWidth(metrics.contentWidth());
        pane.setMaxWidth(Double.MAX_VALUE);
        for (Node child : pane.getChildren()) {
            if (child instanceof Region region) {
                region.setMinWidth(metrics.cellWidth());
                region.setPrefWidth(metrics.cellWidth());
                region.setMaxWidth(metrics.cellWidth());
            }
        }
    }
}
