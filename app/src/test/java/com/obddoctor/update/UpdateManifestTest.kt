package com.obddoctor.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قراءة ملف `update.json`: ملف صالح، حقول ناقصة، وJSON تالف.
 */
class UpdateManifestTest {

    private val apkUrl =
        "\"https://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/ObdDoctor-1.2.0.apk\""
    private val sha256 =
        "\"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef\""

    /**
     * يبني ملف بيانات صالح (أو ناقص حقلاً) — أوضح من التعديل على نص جاهز.
     *
     * @param notes قيمة JSON كاملة أو null لحذف الحقل.
     */
    private fun manifest(
        versionCode: String? = "29335456",
        versionName: String? = "\"1.2.0\"",
        apk: String? = apkUrl,
        size: String? = "12345678",
        sha: String? = sha256,
        notes: String? = "\"ملاحظات\"",
    ): String {
        val parts = mutableListOf<String>()
        versionCode?.let { parts += "\"versionCode\": $it" }
        versionName?.let { parts += "\"versionName\": $it" }
        apk?.let { parts += "\"apkUrl\": $it" }
        size?.let { parts += "\"size\": $it" }
        sha?.let { parts += "\"sha256\": $it" }
        notes?.let { parts += "\"notes\": $it" }
        return parts.joinToString(",", "{", "}")
    }

    private fun parseOk(raw: String): UpdateInfo {
        val parsed = UpdateManifest.parse(raw)
        assertTrue("expected a valid manifest, got: $parsed", parsed is ManifestParse.Ok)
        return (parsed as ManifestParse.Ok).info
    }

    private fun parseInvalid(raw: String): String {
        val parsed = UpdateManifest.parse(raw)
        assertTrue("expected an invalid manifest, got: $parsed", parsed is ManifestParse.Invalid)
        return (parsed as ManifestParse.Invalid).reason
    }

    @Test fun valid_manifest_is_parsed() {
        val info = parseOk(manifest())
        assertEquals(29335456L, info.versionCode)
        assertEquals("1.2.0", info.versionName)
        assertEquals(12345678L, info.size)
        assertEquals(
            "https://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/ObdDoctor-1.2.0.apk",
            info.apkUrl,
        )
        assertEquals(
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            info.sha256,
        )
        assertEquals("ملاحظات", info.notes)
    }

    @Test fun every_required_field_is_checked() {
        assertTrue(parseInvalid(manifest(versionCode = null)).isNotBlank())
        assertTrue(parseInvalid(manifest(versionName = null)).isNotBlank())
        assertTrue(parseInvalid(manifest(apk = null)).isNotBlank())
        assertTrue(parseInvalid(manifest(size = null)).isNotBlank())
        assertTrue(parseInvalid(manifest(sha = null)).isNotBlank())
        assertTrue(parseInvalid(manifest(versionName = "\"\"")).isNotBlank())
    }

    @Test fun malformed_json_is_rejected() {
        assertTrue(parseInvalid("{ this is not json").isNotBlank())
        assertTrue(parseInvalid("").isNotBlank())
        assertTrue(parseInvalid("   ").isNotBlank())
        assertTrue(parseInvalid("[1,2,3]").isNotBlank())
        assertTrue(parseInvalid("{\"versionCode\": }").isNotBlank())
    }

    @Test fun notes_are_optional_but_must_be_text() {
        assertEquals("", parseOk(manifest(notes = null)).notes)
        assertTrue(parseInvalid(manifest(notes = "42")).isNotBlank())
        assertTrue(parseInvalid(manifest(notes = "true")).isNotBlank())
    }

    @Test fun multiline_notes_are_kept() {
        val raw = "{\"versionCode\":1,\"versionName\":\"1.0\",\"apkUrl\":$apkUrl," +
            "\"size\":10,\"sha256\":$sha256,\"notes\":\"السطر الأول\\nالسطر الثاني\"}"
        assertEquals("السطر الأول\nالسطر الثاني", parseOk(raw).notes)
    }

    @Test fun non_positive_or_fractional_numbers_are_rejected() {
        assertTrue(parseInvalid(manifest(versionCode = "0")).isNotBlank())
        assertTrue(parseInvalid(manifest(versionCode = "-5")).isNotBlank())
        assertTrue(parseInvalid(manifest(versionCode = "1.5")).isNotBlank())
        assertTrue(parseInvalid(manifest(versionCode = "\"29335456\"")).isNotBlank())
        assertTrue(parseInvalid(manifest(size = "0")).isNotBlank())
        assertTrue(parseInvalid(manifest(size = "1.5")).isNotBlank())
    }

    @Test fun wrong_sha256_is_rejected() {
        assertTrue(parseInvalid(manifest(sha = "\"0123456789abcdef\"")).isNotBlank())
        assertTrue(parseInvalid(manifest(sha = "\"" + "z".repeat(64) + "\"")).isNotBlank())
    }

    @Test fun url_must_be_https_and_from_releases() {
        assertTrue(
            parseInvalid(manifest(apk = "\"http://github.com/AbdAleziz/OBD-Doctor/releases/download/v1.2.0/a.apk\""))
                .isNotBlank(),
        )
        assertTrue(
            parseInvalid(manifest(apk = "\"https://example.com/app.apk\"")).isNotBlank(),
        )
        assertTrue(
            parseInvalid(manifest(apk = "\"https://github.com/other/repo/releases/download/v1.2.0/a.apk\""))
                .isNotBlank(),
        )
    }

    @Test fun sha256_hex_check_is_strict() {
        assertTrue(UpdateManifest.isSha256Hex("a".repeat(64)))
        assertTrue(UpdateManifest.isSha256Hex("0123456789ABCDEF".repeat(4)))
        assertTrue(!UpdateManifest.isSha256Hex("z".repeat(64)))
        assertTrue(!UpdateManifest.isSha256Hex("a".repeat(63)))
    }
}
