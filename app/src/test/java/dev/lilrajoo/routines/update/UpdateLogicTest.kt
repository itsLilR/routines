package dev.lilrajoo.routines.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {
    private fun fixture(): String =
        checkNotNull(javaClass.classLoader!!.getResource("github_release_latest.json")).readText()

    @Test
    fun `newer patch minor and major are newer`() {
        assertTrue(isNewer("v0.4.1", "0.4.0"))
        assertTrue(isNewer("v0.5.0", "0.4.9"))
        assertTrue(isNewer("v1.0.0", "0.9.9"))
    }

    @Test
    fun `comparison is numeric not textual`() {
        assertTrue(isNewer("v0.10.0", "0.9.9"))
        assertFalse(isNewer("v0.9.9", "0.10.0"))
    }

    @Test
    fun `equal and older versions are not newer`() {
        assertFalse(isNewer("v0.4.0", "0.4.0"))
        assertFalse(isNewer("0.4.0", "v0.4.0"))
        assertFalse(isNewer("v0.3.9", "0.4.0"))
    }

    @Test
    fun `garbage input is never newer`() {
        assertFalse(isNewer("", "0.4.0"))
        assertFalse(isNewer("latest", "0.4.0"))
        assertFalse(isNewer("v1.2", "0.4.0"))
        assertFalse(isNewer("v1.2.3.4", "0.4.0"))
        assertFalse(isNewer("v1.x.3", "0.4.0"))
        assertFalse(isNewer("v1.2.3-beta", "0.4.0"))
        assertFalse(isNewer("v1.0.0", "garbage"))
        assertFalse(isNewer("v1.0.0", ""))
    }

    @Test
    fun `release json is parsed from a github shaped fixture`() {
        val info = parseUpdateInfo(fixture())
        assertNotNull(info)
        info!!
        assertEquals("v0.4.1", info.tag)
        assertEquals("0.4.1", info.version)
        assertEquals("https://github.com/lilrajoo/routines/releases/tag/v0.4.1", info.htmlUrl)
        assertEquals(
            "https://github.com/lilrajoo/routines/releases/download/v0.4.1/routines-v0.4.1.apk",
            info.apkUrl,
        )
        assertEquals(7340032L, info.apkSize)
        assertTrue(info.notes.contains("Fixed a thing"))
    }

    @Test
    fun `invalid or incomplete json gives null`() {
        assertNull(parseUpdateInfo("{not json"))
        assertNull(parseUpdateInfo("{}"))
        assertNull(parseUpdateInfo("""{"tag_name":"v1.0.0","assets":[]}"""))
    }

    @Test
    fun `asset selection picks the routines apk`() {
        val release = parseRelease(fixture())!!
        assertEquals("routines-v0.4.1.apk", selectApk(release.assets)?.name)
    }

    @Test
    fun `no matching asset gives null`() {
        val assets = listOf(
            ReleaseAsset("checksums.txt", "https://github.com/x/checksums.txt", 1),
            ReleaseAsset("app-debug.apk", "https://github.com/x/app-debug.apk", 1),
            ReleaseAsset("routines-v1.0.0.zip", "https://github.com/x/r.zip", 1),
        )
        assertNull(selectApk(assets))
        assertNull(selectApk(emptyList()))
    }

    @Test
    fun `release without a notes body still parses`() {
        val json = """{"tag_name":"v2.0.0","html_url":"https://github.com/lilrajoo/routines/releases/tag/v2.0.0",
            "body":null,"assets":[{"name":"routines-v2.0.0.apk","size":10,
            "browser_download_url":"https://github.com/lilrajoo/routines/releases/download/v2.0.0/routines-v2.0.0.apk"}]}"""
        assertEquals("", parseUpdateInfo(json)!!.notes)
    }

    @Test
    fun `allow list accepts only https github hosts`() {
        assertTrue(isAllowedDownloadUrl("https://github.com/lilrajoo/routines/releases/download/v1/r.apk"))
        assertTrue(isAllowedDownloadUrl("https://objects.githubusercontent.com/abc/def?x=1"))
        assertFalse(isAllowedDownloadUrl("http://github.com/lilrajoo/routines/r.apk"))
        assertFalse(isAllowedDownloadUrl("https://evil.com/github.com/r.apk"))
        assertFalse(isAllowedDownloadUrl("https://github.com.evil.com/r.apk"))
        assertFalse(isAllowedDownloadUrl("https://evilgithub.com/r.apk"))
        assertFalse(isAllowedDownloadUrl("https://user@evil.com\\@github.com/r.apk"))
        assertFalse(isAllowedDownloadUrl("ftp://github.com/r.apk"))
        assertFalse(isAllowedDownloadUrl("file:///sdcard/r.apk"))
        assertFalse(isAllowedDownloadUrl("not a url"))
        assertFalse(isAllowedDownloadUrl(""))
    }

    @Test
    fun `allow list accepts the release assets host but not lookalikes`() {
        assertTrue(isAllowedDownloadUrl("https://release-assets.githubusercontent.com/github-production-release-asset/1?x=2"))
        assertFalse(isAllowedDownloadUrl("http://release-assets.githubusercontent.com/a"))
        assertFalse(isAllowedDownloadUrl("https://release-assets.githubusercontent.com.evil.example/a"))
        assertFalse(isAllowedDownloadUrl("https://evil-release-assets.githubusercontent.com/a"))
        assertFalse(isAllowedDownloadUrl("https://githubusercontent.com/a"))
    }

    @Test
    fun `evaluate release classifies the outcome`() {
        assertTrue(evaluateRelease(fixture(), "0.4.0") is CheckResult.Available)
        assertEquals(CheckResult.UpToDate, evaluateRelease(fixture(), "0.4.1"))
        assertEquals(CheckResult.UpToDate, evaluateRelease(fixture(), "0.5.0"))
        assertEquals(CheckResult.Failed, evaluateRelease("{not json", "0.4.0"))
    }

    @Test
    fun `newer release without an apk is reported as no apk`() {
        val json = """{"tag_name":"v9.0.0","assets":[{"name":"notes.txt","size":1,
            "browser_download_url":"https://github.com/lilrajoo/routines/releases/download/v9.0.0/notes.txt"}]}"""
        assertEquals(CheckResult.NoApk, evaluateRelease(json, "0.4.0"))
        assertEquals(CheckResult.UpToDate, evaluateRelease(json, "9.0.0"))
    }

    private fun info(url: String) = UpdateInfo("v1.3.11", "1.3.11", "", url, "https://github.com/x.apk", 1)

    @Test
    fun `changelog link uses the release page`() {
        val url = "https://github.com/lilrajoo/routines/releases/tag/v1.3.11"
        org.junit.Assert.assertEquals(url, changelogUrl(info(url)))
    }

    @Test
    fun `changelog link falls back to the tag page for anything else`() {
        val fallback = "https://github.com/lilrajoo/routines/releases/tag/v1.3.11"
        for (bad in listOf("", "http://github.com/lilrajoo/routines/releases/tag/v1.3.11", "https://evil.example/releases", "https://github.com/someone/else/releases/1", "not a url")) {
            org.junit.Assert.assertEquals(bad, fallback, changelogUrl(info(bad)))
        }
    }

    @Test
    fun `open check runs first time, then at most every 10 minutes`() {
        assertTrue(openCheckDue(0L, 1_000L))
        assertFalse(openCheckDue(1_000L, 1_000L + 9 * 60_000L))
        assertTrue(openCheckDue(1_000L, 1_000L + 10 * 60_000L))
        assertTrue(openCheckDue(5_000_000L, 1_000L)) // clock moved back
    }

    @Test
    fun `whats new shows once per new version`() {
        assertTrue(shouldShowWhatsNew(null, "1.5.0"))
        assertTrue(shouldShowWhatsNew("1.4.2", "1.5.0"))
        assertFalse(shouldShowWhatsNew("1.5.0", "1.5.0"))
    }

    @Test
    fun `release notes become plain text`() {
        val md = "## New\r\n\r\n- **Best streak.** Tap the flame.\r\n* Second\r\n\r\n\r\n**Full Changelog**: https://x/compare/a...b\r\n"
        assertEquals("New\n\n• Best streak. Tap the flame.\n• Second", plainNotes(md))
        assertEquals("https://api.github.com/repos/lilrajoo/routines/releases/tags/v1.5.0", releaseByTagUrl("1.5.0"))
    }
}
