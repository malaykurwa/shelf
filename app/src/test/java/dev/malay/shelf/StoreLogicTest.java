package dev.malay.shelf;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Runs the layout-model checks (folders, pages, widgets, drawer order, undo) under Robolectric. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class StoreLogicTest {
    @Test
    public void layoutModelChecksPass() {
        assertEquals("failed layout-model checks (see test output)", 0, StoreChecks.run());
    }
}
