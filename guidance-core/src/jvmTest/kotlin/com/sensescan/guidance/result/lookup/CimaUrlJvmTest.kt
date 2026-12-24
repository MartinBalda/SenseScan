package com.sensescan.guidance.result.lookup

import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [isCimaUrl] answers as Android's earlier `java.net.URI` check did (scheme `https`, host exactly
 * `cima.aemps.es`, no user info, and false when `URI` refuses the address), for every address here.
 */
class CimaUrlJvmTest {

    @Test
    fun `the common check agrees with java net URI`() {
        val addresses = listOf(
            "https://cima.aemps.es/cima/dochtml/p/1/P_1.html",
            "https://cima.aemps.es/cima/pdfs/p/73300/P_73300.pdf",
            "https://cima.aemps.es",
            "https://cima.aemps.es/",
            "https://cima.aemps.es:443/p.pdf",
            "https://cima.aemps.es:/p.pdf",
            "https://cima.aemps.es:x/p.pdf",
            "https://cima.aemps.es?x=1",
            "https://cima.aemps.es#top",
            "https://cima.aemps.es/a#b#c",
            "https://cima.aemps.es/a%20b.html",
            "https://cima.aemps.es/%zz",
            "https://cima.aemps.es/%2",
            "https://cima.aemps.es/a b.html",
            "https://cima.aemps.es/a\tb",
            "https://cima.aemps.es/a|b",
            "https://cima.aemps.es/a{b}",
            "https://cima.aemps.es/ñandú.html",
            "https://cima.aemps.es/a b",
            "https://user@cima.aemps.es/p.html",
            "https://user:pw@cima.aemps.es/p.html",
            "https://CIMA.aemps.es/p.html",
            "HTTPS://cima.aemps.es/p.html",
            "http://cima.aemps.es/p.html",
            "https://cima.aemps.es.evil.example/p.html",
            "https://evil.example/cima.aemps.es",
            "https://evil.example?u=https://cima.aemps.es",
            "https:/cima.aemps.es/p.html",
            "https:cima.aemps.es/p.html",
            "javascript:alert(1)",
            "",
        )
        addresses.forEach { address -> assertEquals(viaUri(address), isCimaUrl(address), address) }
    }

    private fun viaUri(url: String): Boolean = try {
        val uri = URI(url)
        uri.scheme == "https" && uri.host == CIMA_HOST && uri.userInfo == null
    } catch (_: Exception) {
        false
    }
}
