package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.model.UpdateInfo
import ru.nya.nyeios.data.update.GwestellReleasesFeed
import ru.nya.nyeios.data.update.ReleaseApk
import ru.nya.nyeios.data.update.UpdateSource
import ru.nya.nyeios.data.update.selectUpdateCandidate

class GwestellReleasesFeedTest {

    private val sampleListing = """
        <html><head><title>Index of /releases/</title></head><body><h1>Index of /releases/</h1><hr><pre><a href="../">../</a>
        <a href="NyEIOS-0.5.0.apk">NyEIOS-0.5.0.apk</a>                                   21-Dec-2026 15:52      4M
        </pre><hr></body></html>
    """.trimIndent()

    @Test
    fun `parses real nginx autoindex listing with single apk`() {
        val apks = GwestellReleasesFeed.parseListing(sampleListing)
        assertEquals(1, apks.size)
        val apk = apks.first()
        assertEquals("NyEIOS-0.5.0.apk", apk.fileName)
        assertEquals("0.5.0", apk.version)
        assertEquals("https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", apk.url)
    }

    @Test
    fun `handles crlf absolute encoded query and duplicate links`() {
        val html = (
            "<html><body><pre>\r\n" +
                "<a href=\"../\">../</a>\r\n" +
                "<a href=\"?C=N;O=D\">?C=N;O=D</a>\r\n" +
                "<a href=\"subdir/\">subdir/</a>\r\n" +
                "<a href=\"/releases/NyEIOS-0.5.0.apk\">NyEIOS-0.5.0.apk</a>\r\n" +
                "<a href=\"NyEIOS-0.4.9.apk?download=1\">NyEIOS-0.4.9.apk</a>\r\n" +
                "<a href=\"NyEIOS-0.4.8%2Eapk\">NyEIOS-0.4.8.apk</a>\r\n" +
                "<a href=\"NyEIOS-0.5.0.apk#frag\">NyEIOS-0.5.0.apk</a>\r\n" +
                "<a href=\"https://gwestell.mooo.com/releases/NyEIOS-0.5.1a.apk\">NyEIOS-0.5.1a.apk</a>\r\n" +
                "<a href=\"NyEIOS-0.6.0.apk.tmp\">NyEIOS-0.6.0.apk.tmp</a>\r\n" +
                "<a href=\"latest.apk\">latest.apk</a>\r\n" +
                "<a href=\"NyEIOS-latest.apk\">NyEIOS-latest.apk</a>\r\n" +
                "<a href=\"README.txt\">README.txt</a>\r\n" +
                "</pre></body></html>\r\n"
            )

        val apks = GwestellReleasesFeed.parseListing(html)
        assertEquals(
            listOf("0.4.8", "0.4.9", "0.5.0", "0.5.1a"),
            apks.map { it.version }.sortedBy { it }
        )
        assertEquals(
            "https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk",
            apks.first { it.version == "0.5.0" }.url
        )
        assertEquals(
            "https://gwestell.mooo.com/releases/NyEIOS-0.4.9.apk",
            apks.first { it.version == "0.4.9" }.url
        )
        assertEquals(
            "https://gwestell.mooo.com/releases/NyEIOS-0.4.8%2Eapk",
            apks.first { it.version == "0.4.8" }.url
        )
        assertEquals(
            "https://gwestell.mooo.com/releases/NyEIOS-0.5.1a.apk",
            apks.first { it.version == "0.5.1a" }.url
        )
    }

    @Test
    fun `selects maximum version across multiple apks including letter suffix`() {
        val apks = listOf(
            ReleaseApk("NyEIOS-0.4.9.apk", "0.4.9", "https://example.com/NyEIOS-0.4.9.apk"),
            ReleaseApk("NyEIOS-0.5.0.apk", "0.5.0", "https://example.com/NyEIOS-0.5.0.apk"),
            ReleaseApk("NyEIOS-0.5.0a.apk", "0.5.0a", "https://example.com/NyEIOS-0.5.0a.apk")
        )
        assertEquals("0.5.0a", GwestellReleasesFeed.selectLatest(apks)?.version)
    }

    @Test
    fun `empty listing selects no apk`() {
        assertNull(GwestellReleasesFeed.selectLatest(emptyList()))
    }

    @Test
    fun `equal versions prefer gwestell and take changelog from github`() {
        val gwestell = UpdateInfo("0.5.0", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", 0L)
        val github = UpdateInfo("0.5.0", "Fixed crash\nImproved UI", "https://github.com/a/NyEIOS-0.5.0.apk", 4197715L)

        val selected = selectUpdateCandidate("0.4.6", gwestell, github)
        assertEquals(UpdateSource.GWESTELL, selected?.source)
        assertEquals("https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", selected?.info?.apkUrl)
        assertEquals("Fixed crash\nImproved UI", selected?.info?.changelog)
        assertEquals(0L, selected?.info?.apkSize)
    }

    @Test
    fun `github higher version wins over gwestell`() {
        val gwestell = UpdateInfo("0.5.0", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", 100L)
        val github = UpdateInfo("0.5.1", "New release", "https://github.com/a/NyEIOS-0.5.1.apk", 200L)

        val selected = selectUpdateCandidate("0.4.6", gwestell, github)
        assertEquals(UpdateSource.GITHUB, selected?.source)
        assertEquals("https://github.com/a/NyEIOS-0.5.1.apk", selected?.info?.apkUrl)
        assertEquals("New release", selected?.info?.changelog)
        assertEquals(200L, selected?.info?.apkSize)
    }

    @Test
    fun `gwestell higher version wins and keeps empty changelog`() {
        val gwestell = UpdateInfo("0.5.1", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.1.apk", 300L)
        val github = UpdateInfo("0.5.0", "Old changelog", "https://github.com/a/NyEIOS-0.5.0.apk", 200L)

        val selected = selectUpdateCandidate("0.4.6", gwestell, github)
        assertEquals(UpdateSource.GWESTELL, selected?.source)
        assertEquals("0.5.1", selected?.info?.version)
        assertEquals("", selected?.info?.changelog)
        assertEquals(300L, selected?.info?.apkSize)
    }

    @Test
    fun `falls back to github when gwestell is missing or empty`() {
        val github = UpdateInfo("0.5.0", "GitHub notes", "https://github.com/a/NyEIOS-0.5.0.apk", 200L)

        val selected = selectUpdateCandidate("0.4.6", null, github)
        assertEquals(UpdateSource.GITHUB, selected?.source)
        assertEquals("https://github.com/a/NyEIOS-0.5.0.apk", selected?.info?.apkUrl)
    }

    @Test
    fun `falls back to gwestell when github is unavailable`() {
        val gwestell = UpdateInfo("0.5.0", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", 0L)

        val selected = selectUpdateCandidate("0.4.6", gwestell, null)
        assertEquals(UpdateSource.GWESTELL, selected?.source)
        assertEquals("https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", selected?.info?.apkUrl)
    }

    @Test
    fun `ignores versions not newer than installed`() {
        val gwestell = UpdateInfo("0.5.0", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.0.apk", 0L)
        val github = UpdateInfo("0.5.0", "notes", "https://github.com/a/NyEIOS-0.5.0.apk", 200L)

        assertNull(selectUpdateCandidate("0.5.0", gwestell, github))
        assertNull(selectUpdateCandidate("0.5.0a", gwestell, github))
        assertNull(selectUpdateCandidate("0.6.0", gwestell, github))
        assertNull(selectUpdateCandidate("0.5.0", null, null))
    }

    @Test
    fun `github higher letter suffix wins over gwestell base suffix`() {
        val gwestell = UpdateInfo("0.5.0a", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.0a.apk", 0L)
        val github = UpdateInfo("0.5.0b", "Beta fix", "https://github.com/a/NyEIOS-0.5.0b.apk", 200L)

        val selected = selectUpdateCandidate("0.4.6", gwestell, github)
        assertEquals(UpdateSource.GITHUB, selected?.source)
        assertEquals("0.5.0b", selected?.info?.version)
    }

    @Test
    fun `gwestell letter suffix wins over github base version`() {
        val gwestell = UpdateInfo("0.5.0a", "", "https://gwestell.mooo.com/releases/NyEIOS-0.5.0a.apk", 0L)
        val github = UpdateInfo("0.5.0", "Base notes", "https://github.com/a/NyEIOS-0.5.0.apk", 200L)

        val selected = selectUpdateCandidate("0.4.6", gwestell, github)
        assertEquals(UpdateSource.GWESTELL, selected?.source)
        assertEquals("0.5.0a", selected?.info?.version)
        assertTrue(selected!!.info.changelog.isEmpty())
    }
}
