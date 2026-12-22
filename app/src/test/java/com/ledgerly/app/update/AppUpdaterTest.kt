package com.ledgerly.app.update

import com.google.android.play.core.install.model.AppUpdateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun ordinaryUpdatesDownloadInTheBackground() {
        for (p in 0..3) assertEquals(AppUpdateType.FLEXIBLE, AppUpdater.chooseFlow(p, immediateAllowed = true, flexibleAllowed = true))
    }

    @Test
    fun highPriorityUpdatesAreImmediate() {
        assertEquals(AppUpdateType.IMMEDIATE, AppUpdater.chooseFlow(4, immediateAllowed = true, flexibleAllowed = true))
        assertEquals(AppUpdateType.IMMEDIATE, AppUpdater.chooseFlow(5, immediateAllowed = true, flexibleAllowed = false))
    }

    @Test
    fun fallsBackOrDoesNothingWhenPlayDisallowsAType() {
        assertEquals(AppUpdateType.FLEXIBLE, AppUpdater.chooseFlow(5, immediateAllowed = false, flexibleAllowed = true))
        assertNull("low priority never forces the full-screen flow", AppUpdater.chooseFlow(1, immediateAllowed = true, flexibleAllowed = false))
        assertNull(AppUpdater.chooseFlow(5, immediateAllowed = false, flexibleAllowed = false))
    }
}
