package ru.nya.nyeios

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.ui.notifications.shouldShowNotificationPermissionBanner

class NotificationPermissionBannerTest {

    @Test
    fun `shows after login when notifications are not enabled`() {
        assertTrue(
            shouldShowNotificationPermissionBanner(
                isLoggedIn = true,
                notificationsEnabled = false,
                dismissedThisSession = false
            )
        )
    }

    @Test
    fun `does not show before login`() {
        assertFalse(
            shouldShowNotificationPermissionBanner(
                isLoggedIn = false,
                notificationsEnabled = false,
                dismissedThisSession = false
            )
        )
    }

    @Test
    fun `does not show when notifications are already enabled`() {
        assertFalse(
            shouldShowNotificationPermissionBanner(
                isLoggedIn = true,
                notificationsEnabled = true,
                dismissedThisSession = false
            )
        )
    }

    @Test
    fun `stays hidden after dismiss in this session`() {
        assertFalse(
            shouldShowNotificationPermissionBanner(
                isLoggedIn = true,
                notificationsEnabled = false,
                dismissedThisSession = true
            )
        )
    }
}
