package com.obddoctor.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateUrlHardeningTest {
    private val base = "https://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/"

    @Test fun normal_release_url_is_accepted() {
        assertTrue(UpdateUrls.isAllowedApkUrl(base + "ObdDoctor-1.2.0.apk"))
    }

    @Test fun encoded_traversal_is_rejected() {
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "%2e%2e/%2e%2e/evil/app.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "..%2fapp.apk"))
    }

    @Test fun query_fragment_backslash_and_userinfo_are_rejected() {
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "a.apk?x=1"))
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "a.apk#frag"))
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "a\\b.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "x@evil.com/a.apk"))
    }

    @Test fun control_characters_are_rejected() {
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "a\u0000.apk"))
        assertFalse(UpdateUrls.isAllowedApkUrl(base + "a\r\nHost: evil.apk"))
    }

    @Test fun redirect_hosts_are_whitelisted() {
        assertTrue(UpdateUrls.isTrustedHost("https://github.com/x"))
        assertTrue(UpdateUrls.isTrustedHost("https://objects.githubusercontent.com/github-production-release-asset/1"))
        assertTrue(UpdateUrls.isTrustedHost("https://release-assets.githubusercontent.com/a"))
        assertFalse(UpdateUrls.isTrustedHost("https://evil.example.com/a"))
        assertFalse(UpdateUrls.isTrustedHost("http://github.com/a"))
        assertFalse(UpdateUrls.isTrustedHost("https://github.com.evil.com/a"))
        assertFalse(UpdateUrls.isTrustedHost("https://evil.com/github.com"))
        assertFalse(UpdateUrls.isTrustedHost("https://github.com@evil.com/a"))
        assertFalse(UpdateUrls.isTrustedHost("not a url"))
    }
}
