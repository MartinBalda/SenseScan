package com.sensescan.sample

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Package visibility (API 30+): the app can only name the app that opens a scanned link if
 * that app is declared in the manifest `<queries>`. Robolectric does not enforce visibility,
 * so only this test notices a package that fell off the list.
 */
class LinkAppsQueriesTest {

    private val queriedPackages: List<String> by lazy {
        val manifest = File("src/main/AndroidManifest.xml")
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(manifest)
        val children = document.getElementsByTagName("queries").item(0).childNodes
        (0 until children.length)
            .map { children.item(it) }
            .filter { it.nodeName == "package" }
            .map { it.attributes.getNamedItem("android:name").nodeValue }
    }

    @Test
    fun `the common link apps are declared as visible`() {
        val expected = listOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "com.instagram.android",
            "com.facebook.katana",
            "com.google.android.youtube",
            "com.mercadolibre",
            "com.spotify.music",
        )
        assertTrue(queriedPackages.containsAll(expected), "missing: ${expected - queriedPackages.toSet()}")
    }

    @Test
    fun `no package is declared twice`() {
        assertEquals(queriedPackages.distinct(), queriedPackages)
    }
}
