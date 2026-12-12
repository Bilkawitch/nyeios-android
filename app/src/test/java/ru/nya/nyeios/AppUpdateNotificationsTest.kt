package ru.nya.nyeios

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.update.AppUpdateNotifications

class AppUpdateNotificationsTest {

    @Test
    fun `notifies when this version was never notified`() {
        assertTrue(AppUpdateNotifications.shouldNotify(null, "0.5.0"))
    }

    @Test
    fun `does not re-notify the same version every hour`() {
        assertFalse(AppUpdateNotifications.shouldNotify("0.5.0", "0.5.0"))
    }

    @Test
    fun `notifies again when a newer version appears`() {
        assertTrue(AppUpdateNotifications.shouldNotify("0.5.0", "0.6.0"))
    }
}
