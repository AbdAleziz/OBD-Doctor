package com.obddoctor.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * المقارنة بين الإصدارات، وفواصل التوقيت (6 ساعات / 24 ساعة)، وقواعد الروابط.
 */
class UpdatePolicyTest {

    private val hour = 60L * 60L * 1000L

    @Test fun update_exists_only_when_remote_code_is_greater() {
        assertTrue(UpdatePolicy.isUpdateAvailable(200L, 100L))
        assertFalse(UpdatePolicy.isUpdateAvailable(100L, 100L))
        assertFalse(UpdatePolicy.isUpdateAvailable(99L, 100L))
    }

    @Test fun auto_check_is_allowed_at_most_once_every_six_hours() {
        val now = 1_000_000_000_000L
        assertTrue("first check must be allowed", UpdatePolicy.shouldAutoCheck(now, 0L))
        assertFalse(UpdatePolicy.shouldAutoCheck(now, now - 1L))
        assertFalse(UpdatePolicy.shouldAutoCheck(now, now - 5L * hour))
        assertTrue(UpdatePolicy.shouldAutoCheck(now, now - 6L * hour))
        assertTrue(UpdatePolicy.shouldAutoCheck(now, now - 7L * hour))
    }

    @Test fun dismissal_covers_that_version_for_24_hours_only() {
        val now = 1_000_000_000_000L
        val dismissedAt = now - 23L * hour
        assertTrue(
            "the same version stays hidden for 24 hours",
            UpdatePolicy.isDismissed(now, 200L, dismissedAt, 200L),
        )
        assertFalse(
            "a newer version is not hidden",
            UpdatePolicy.isDismissed(now, 200L, dismissedAt, 201L),
        )
        assertFalse(
            "the window ends after 24 hours",
            UpdatePolicy.isDismissed(now, 200L, now - 25L * hour, 200L),
        )
        assertFalse(
            "nothing was dismissed yet",
            UpdatePolicy.isDismissed(now, 0L, 0L, 200L),
        )
    }

    @Test fun notification_is_sent_once_per_version() {
        assertTrue(UpdatePolicy.shouldNotifyVersion(0L, 200L))
        assertFalse(UpdatePolicy.shouldNotifyVersion(200L, 200L))
        assertTrue(UpdatePolicy.shouldNotifyVersion(200L, 201L))
    }

    @Test fun apk_url_must_be_https_and_start_with_the_releases_prefix() {
        assertTrue(UpdateUrls.isAllowedApkUrl("https://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/app.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl("http://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/app.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl("https://github.com/other/repo/releases/download/v1.2.0/app.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl("https://example.com/app.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl("https://github.com/AbdAleziz/OBD-Doctor/releases/download/../../etc/passwd"))
        assertFalse(UpdateUrls.isAllowedApkUrl("https://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/a b.apk"))
    }

    @Test fun redirected_url_only_has_to_be_https() {
        // GitHub يوجّه تنزيل الأصول إلى مستودع الملفات: يجب أن يبقى HTTPS
        assertTrue(UpdateUrls.isHttps("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(UpdateUrls.isHttps("http://objects.githubusercontent.com/123"))
        assertFalse(UpdateUrls.isHttps("ftp://example.com/123"))
    }

    @Test fun free_space_needs_a_margin_over_the_file_size() {
        assertTrue(UpdatePolicy.hasFreeSpace(100L * 1024L * 1024L, 10L * 1024L * 1024L))
        assertFalse(UpdatePolicy.hasFreeSpace(10L * 1024L * 1024L, 10L * 1024L * 1024L))
        assertFalse(UpdatePolicy.hasFreeSpace(0L, 10L * 1024L * 1024L))
    }

    @Test fun intervals_are_the_documented_values() {
        assertEquals(6L * 60L * 60L * 1000L, UpdatePolicy.CHECK_INTERVAL_MS)
        assertEquals(24L * 60L * 60L * 1000L, UpdatePolicy.DISMISS_WINDOW_MS)
    }
}
