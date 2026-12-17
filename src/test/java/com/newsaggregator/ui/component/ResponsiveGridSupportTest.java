package com.newsaggregator.ui.component;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResponsiveGridSupportTest {

    @Test
    void fitsThreeColumnsAtDefaultWindow() {
        // 1280 logical window - 248 sidebar = 1032 content; scroll viewport ~1022.
        ResponsiveGridSupport.Metrics metrics =
                ResponsiveGridSupport.metrics(1022, 64, 18, 280);

        assertEquals(3, metrics.columns());
        assertEquals(958, metrics.contentWidth(), 0.001);
        assertEquals(305, metrics.cellWidth(), 0.001);
    }

    @Test
    void fitsFourColumnsWhenMaximized() {
        // 1550 logical window - 248 sidebar = 1302 content; available = 1238.
        ResponsiveGridSupport.Metrics metrics =
                ResponsiveGridSupport.metrics(1302, 64, 18, 280);

        assertEquals(4, metrics.columns());
        assertEquals(1238, metrics.contentWidth(), 0.001);
        assertEquals(294, metrics.cellWidth(), 0.001);
    }

    @Test
    void dropsToTwoColumnsAtMinimumWindow() {
        ResponsiveGridSupport.Metrics metrics =
                ResponsiveGridSupport.metrics(776, 64, 18, 280);

        assertEquals(2, metrics.columns());
        assertEquals(712, metrics.contentWidth(), 0.001);
        assertEquals(345, metrics.cellWidth(), 0.001);
    }

    @Test
    void leavesSnapSafetyMarginWhenColumnsFitExactly() {
        // available = 3 * 280 + 2 * 18 = 876 -> three exact columns before the 2 px margin.
        ResponsiveGridSupport.Metrics metrics =
                ResponsiveGridSupport.metrics(940, 64, 18, 280);

        assertEquals(3, metrics.columns());
        assertEquals(876, metrics.contentWidth(), 0.001);
        assertEquals(278, metrics.cellWidth(), 0.001);
        double needed = metrics.columns() * metrics.cellWidth() + 18 * (metrics.columns() - 1);
        assertTrue(needed <= metrics.contentWidth(), "cells must not force an extra row wrap");
    }

    @Test
    void returnsSingleFullWidthColumnForNarrowViewport() {
        ResponsiveGridSupport.Metrics metrics =
                ResponsiveGridSupport.metrics(264, 64, 18, 280);

        assertEquals(1, metrics.columns());
        assertEquals(200, metrics.contentWidth(), 0.001);
        assertEquals(198, metrics.cellWidth(), 0.001);
    }

    @Test
    void handlesZeroWidthAndNonPositiveInputsSafely() {
        ResponsiveGridSupport.Metrics empty =
                ResponsiveGridSupport.metrics(0, 64, 18, 280);
        assertEquals(1, empty.columns());
        assertEquals(0, empty.contentWidth(), 0.001);
        assertEquals(0, empty.cellWidth(), 0.001);

        ResponsiveGridSupport.Metrics invalidMin =
                ResponsiveGridSupport.metrics(800, 64, 18, 0);
        assertEquals(1, invalidMin.columns());
        assertEquals(736, invalidMin.contentWidth(), 0.001);
        assertEquals(736, invalidMin.cellWidth(), 0.001);
    }
}
