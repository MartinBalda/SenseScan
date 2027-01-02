package com.sensescan.guidance

import com.sensescan.guidance.content.BarcodeFormat
import com.sensescan.guidance.content.Gs1Date
import com.sensescan.guidance.content.ScannedContent
import com.sensescan.guidance.content.contentForRead
import com.sensescan.guidance.content.contentFromText
import com.sensescan.guidance.content.contentFromUntypedText
import com.sensescan.guidance.content.crc16CcittFalse
import com.sensescan.guidance.content.isValidGtin
import com.sensescan.guidance.content.linkWarningsOf
import com.sensescan.guidance.content.platformLocaleOf
import com.sensescan.guidance.content.twoFactorSecretOf
import com.sensescan.guidance.content.webLinkOf
import com.sensescan.guidance.content.wifiPasswordOf
import com.sensescan.guidance.result.contentActionKindsFor
import com.sensescan.guidance.result.contentDescriptionFor
import com.sensescan.guidance.result.hiddenCharactersWarning
import com.sensescan.guidance.result.linkWarningSentences
import com.sensescan.guidance.result.lookup.cimaMedicineUrl
import com.sensescan.guidance.result.lookup.isLookupableBarcode
import com.sensescan.guidance.result.lookup.notSearchableMedicineResult
import com.sensescan.guidance.result.lookup.parseGs1Response
import com.sensescan.guidance.result.lookup.parseMedicineResponse
import com.sensescan.guidance.result.lookup.parseProductLookupResponse
import com.sensescan.guidance.result.lookup.personalLabelKeyFor
import com.sensescan.guidance.result.lookup.productLookupDetailLines
import com.sensescan.guidance.result.lookup.productLookupDigitsFor
import com.sensescan.guidance.result.lookup.productLookupSpokenTextFor
import com.sensescan.guidance.result.lookup.productLookupUrl
import com.sensescan.guidance.result.primaryActionFor
import com.sensescan.guidance.result.resultDetailLinesFor
import com.sensescan.guidance.result.withNumericDates
import com.sensescan.guidance.result.withPaymentNotice
import com.sensescan.guidance.wording.ResultWording
import com.sensescan.guidance.wording.WordingLanguage
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * Hostile codes: thousands of random, damaged and oversized payloads go through everything a
 * scanned text meets in the core (the typed content, the sentence, the detail lines, the actions
 * and the product lookup key). None may throw, and none may take [TIME_LIMIT] or more.
 *
 * The seeds are fixed, so a run is repeatable; a failure prints the payload, escaped, ready to be
 * copied into a test of its own. It covers `:guidance-core` only, not ML Kit, ZXing or the screens.
 */
class HostileScanFuzzTest {

    private val today = Gs1Date(2026, 12, 22)
    private val wordings = listOf(
        ResultWording(WordingLanguage.ENGLISH, platformLocaleOf("en", "US"), today),
        ResultWording(WordingLanguage.SPANISH, platformLocaleOf("es", "AR"), today),
    )

    @Test
    fun `random text never breaks a result`() {
        val random = Random(1)
        repeat(4_000) { check(randomText(random, random.nextInt(200)), formatFor(random)) }
    }

    @Test
    fun `a known prefix followed by random text never breaks a result`() {
        val random = Random(2)
        repeat(6_000) { check(PREFIXES.random(random) + randomText(random, random.nextInt(120)), formatFor(random)) }
    }

    @Test
    fun `damaged real payloads never break a result`() {
        val random = Random(3)
        for (sample in SAMPLES) {
            check(sample, BarcodeFormat.QR_CODE)
            repeat(400) { check(damaged(sample, random), formatFor(random)) }
        }
    }

    /** Without this, a sample the parsers refuse from the start would make the damage tests prove nothing. */
    @Test
    fun `every sample is recognized before it is damaged`() {
        val emv = EMV_BODY + "6304"
        val payloads = SAMPLES.dropLast(3) +
            (emv + crc16CcittFalse(emv.encodeToByteArray()).toString(16).uppercase().padStart(4, '0')) +
            (ARCA_BASE + Base64.encode(ARCA_JSON.encodeToByteArray()))
        val unread = payloads.filter {
            when (val content = contentForRead(it, BarcodeFormat.QR_CODE, today.year)) {
                is ScannedContent.PlainText, is ScannedContent.Gs1Unreadable, is ScannedContent.BinaryData, ScannedContent.UnreadablePayment -> true
                is ScannedContent.WebLink -> it.startsWith(ARCA_BASE) || "/01/" in it || "agenciatributaria" in it
                else -> content.toString().isEmpty()
            }
        }
        assertTrue(unread.isEmpty(), "not recognized: " + unread.joinToString("; ") { escaped(it) })
    }

    /** Damage alone would fail the CRC or the base64, so it is done first and the envelope is rebuilt. */
    @Test
    fun `damage inside a valid envelope never breaks a result`() {
        val random = Random(4)
        repeat(3_000) {
            val emv = damaged(EMV_BODY, random) + "6304"
            check(emv + crc16CcittFalse(emv.encodeToByteArray()).toString(16).uppercase().padStart(4, '0'), BarcodeFormat.QR_CODE)
            check(ARCA_BASE + Base64.encode(damaged(ARCA_JSON, random).encodeToByteArray()), BarcodeFormat.QR_CODE)
        }
    }

    /** Found by the damage above: a short amount that expands to a billion zeros ran out of memory. */
    @Test
    fun `a payment amount with a huge exponent never breaks a result`() {
        for (amount in listOf("1e999999999", "1.5e999999999", "100e2147483647", "1e-999999999", "1e-2147483647", "0e999999999")) {
            check("upi://pay?pa=ravi@upi&pn=Ravi&am=$amount", BarcodeFormat.QR_CODE)
            val emv = "00020153033565911Kiosco Juan54" + amount.length.toString().padStart(2, '0') + amount + "6304"
            check(emv + crc16CcittFalse(emv.encodeToByteArray()).toString(16).uppercase().padStart(4, '0'), BarcodeFormat.QR_CODE)
        }
    }

    @Test
    fun `oversized payloads never break or stall a result`() {
        val random = Random(5)
        val units = listOf("a", "0", "9", " ", "%", "%41", "\n", "\\", ";", ":", "@", ".", "-", "/", "=", "&a=", "<", "\u001d", "\u0000", "\u202e", "\uD83D", "ñ", "{\"a\":", "[")
        for (prefix in PREFIXES + SAMPLES) {
            for (unit in units) {
                check(prefix + unit.repeat(MAX_PAYLOAD / unit.length), BarcodeFormat.QR_CODE)
            }
        }
        repeat(100) { check(randomText(random, MAX_PAYLOAD), formatFor(random)) }
    }

    @Test
    fun `only plain digits ever reach a product lookup`() {
        val random = Random(6)
        val asked = mutableSetOf<String>()
        val hostile = listOf("7790040719804", "77900407198O4", "7790040719804&x=1", "../../token", "7790040719804\n", "٧٧٩٠٠٤٠٧١٩٨٠٤", "7790040'--")
        val payloads = hostile + List(4_000) { damaged(hostile.random(random), random) }
        for (payload in payloads) {
            for (format in listOf(BarcodeFormat.EAN_13, BarcodeFormat.UPC_E, BarcodeFormat.QR_CODE)) {
                val digits = productLookupDigitsFor(contentForRead(payload, format, today.year)) ?: continue
                if (!isLookupableBarcode(digits)) continue
                assertTrue(digits.length <= 14 && digits.all { it in '0'..'9' }, "asked for ${escaped(digits)} from ${escaped(payload)}")
                asked += digits
            }
        }
        assertTrue("7790040719804" in asked, "the intact number was not asked for")
    }

    @Test
    fun `damaged service answers never break a lookup`() {
        val random = Random(7)
        for (body in ANSWERS) {
            repeat(1_500) {
                val answer = if (it == 0) body else damaged(body, random)
                guarded(answer) {
                    val status = listOf(200, 200, 200, 400, 404, 500).random(random)
                    val results = listOf(
                        parseGs1Response(status, answer),
                        parseProductLookupResponse(status, answer, preferLocalizedName = it % 2 == 0),
                        parseMedicineResponse(status, answer, "654321"),
                    )
                    for (result in results) {
                        for (wording in wordings) {
                            productLookupDetailLines(wording, result)
                            productLookupSpokenTextFor(wording, result)
                        }
                    }
                }
            }
        }
    }

    /** Every core step a scan result goes through, on every path that can classify [payload]. */
    private fun check(payload: String, format: BarcodeFormat?) = guarded(payload) {
        val contents = setOf(
            contentForRead(payload, format, today.year),
            contentFromText(payload, today.year),
            contentFromUntypedText(payload, today.year),
            webLinkOf(payload),
        )
        contents.forEach { use(it, format) }
        wifiPasswordOf(payload)
        twoFactorSecretOf(payload)
        linkWarningsOf(payload)
        isValidGtin(payload)
        cimaMedicineUrl(payload)
        productLookupUrl(payload)
    }

    private fun use(content: ScannedContent, format: BarcodeFormat?) {
        content.toString()
        contentActionKindsFor(content, wifiPasswordAvailable = true, whatsAppAvailable = true, twoFactorSecretAvailable = true)
        primaryActionFor(content)
        personalLabelKeyFor(content)
        productLookupDigitsFor(content)
        notSearchableMedicineResult(content, lookupEnabled = true)
        for (wording in wordings) {
            withPaymentNotice(wording.language, contentDescriptionFor(wording, content, format), content)
            val lines = resultDetailLinesFor(wording, content, format).all
            withNumericDates(wording, content, lines, "dd/MM/yyyy")
            hiddenCharactersWarning(wording.language, content)
            if (content is ScannedContent.WebLink) linkWarningSentences(wording.language, content.url)
        }
    }

    /** Runs [step]; anything thrown (a stack overflow included) or a stall fails with [payload] printed. */
    private fun guarded(payload: String, step: () -> Unit) {
        val start = TimeSource.Monotonic.markNow()
        try {
            step()
        } catch (error: Throwable) {
            throw AssertionError("${error::class.simpleName}: ${error.message} from ${escaped(payload)}", error)
        }
        val took = start.elapsedNow()
        assertTrue(took < TIME_LIMIT, "took $took on ${escaped(payload)}")
    }

    private fun formatFor(random: Random): BarcodeFormat? = (BarcodeFormat.entries + null).random(random)

    private fun randomText(random: Random, length: Int): String = buildString {
        val pool = POOLS.random(random)
        while (this.length < length) append(if (random.nextInt(20) == 0) randomChar(random) else pool.random(random))
    }

    /** Any UTF-16 unit, half surrogates included. */
    private fun randomChar(random: Random): Char = Char(random.nextInt(0x10000))

    /** [text] after one to six random edits: a changed, dropped, added, copied or cut part, or a changed number. */
    private fun damaged(text: String, random: Random): String {
        var result = text
        repeat(1 + random.nextInt(6)) {
            if (result.isEmpty()) return@repeat
            val at = random.nextInt(result.length)
            val end = minOf(result.length, at + 1 + random.nextInt(12))
            result = when (random.nextInt(10)) {
                0 -> result.replaceRange(at, at + 1, randomChar(random).toString())
                1 -> result.replaceRange(at, at + 1, POOLS.random(random).random(random).toString())
                2 -> result.removeRange(at, end)
                3 -> result.substring(0, at) + SPECIALS.random(random) + result.substring(at)
                4 -> result.substring(0, end) + result.substring(at)
                5 -> result.substring(0, at)
                6 -> result.replaceRange(at, end, HUGE_NUMBERS.random(random))
                7 -> result.replaceRange(at, end, result.substring(at, end).map { foreignDigit(it, random) }.joinToString(""))
                8 -> result.map { foreignDigit(it, random) }.joinToString("")
                else -> NUMBER.findAll(result).toList().randomOrNull(random)?.let { result.replaceRange(it.range, HUGE_NUMBERS.random(random)) } ?: result
            }
        }
        return result
    }

    /** An Arabic or full-width digit in place of an ASCII one: `isDigit` accepts them, arithmetic on '0' does not. */
    private fun foreignDigit(c: Char, random: Random): Char = if (c in '0'..'9') listOf('\u0660', '\uFF10').random(random) + (c - '0') else c

    private fun escaped(text: String): String = buildString {
        append("(${text.length} characters) \"")
        for (c in text.take(400)) if (c in ' '..'~' && c != '"' && c != '\\') append(c) else append("\\u" + c.code.toString(16).padStart(4, '0'))
        append('"')
    }

    private companion object {
        val TIME_LIMIT = 5.seconds

        /** More than the largest code holds: a version 40 QR has at most 7089 digits. */
        const val MAX_PAYLOAD = 7_100

        val NUMBER = Regex("[0-9]+")
        val HUGE_NUMBERS = listOf("", "0", "-1", "00", "99", "9999", "2147483648", "9223372036854775808", "9".repeat(60), "1e999999999", "0.0", "NaN", "٣")
        val SPECIALS = listOf("\u0000", "\u001d", "\u001e", "\r\n", "\n", "%", "%zz", "%00", "%s", "%1\$s", "\$1", "\\", "\"", "'", "<", "]]>", "\u202e", "\u200b", "\uFEFF", "\uD800", "😀", "://", "@", "xn--", "xn--99999999")
        val POOLS = listOf(
            "0123456789",
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. \$/+%",
            "abcdefghijklmnopqrstuvwxyz0123456789:/?&=.%-_@",
            "\u0000\u0001\u001c\u001d\u001e\u001f\u007f\u0085\r\n\t ÿ©",
            "{}[]<>\"'\\;:,|@#=&%",
            "áñüßİıſΩЖ你好שלוםمرحبا\u200b\u202e\u0301",
        )

        const val EMV_BODY = "00020126360014br.gov.bcb.pix0114+55119999999995303032540" + "6150.005802AR5911Kiosco Juan6012Buenos Aires62070503abc"
        const val ARCA_BASE = "https://www.arca.gob.ar/fe/qr/?p="
        const val ARCA_JSON =
            """{"ver":1,"fecha":"2020-10-13","cuit":30000000007,"ptoVta":10,"tipoCmp":1,"nroCmp":94,"importe":12100,"moneda":"DOL","ctz":65,"tipoDocRec":80,"nroDocRec":20000000001,"tipoCodAut":"E","codAut":70417054367476}"""

        val PREFIXES = listOf(
            "", "BEGIN:VCARD\n", "MECARD:", "BEGIN:VEVENT\n", "BEGIN:VCALENDAR\nBEGIN:VEVENT\nDTSTART:", "WIFI:", "WIFI:S:", "http://", "https://", "https://xn--",
            "smsto:", "sms:", "mailto:", "mailto:a@b.co?subject=", "tel:", "otpauth://totp/", "otpauth-migration://offline?data=", "FIDO:/", "upi://pay?", "bitcoin:",
            "ethereum:", "solana:", "@\n\u001e\rANSI 636000", "@ON HC01.1", "BCD\n002\n1\nSCT\n", "SPC\r\n0200\r\n1\r\n", "PAGOPA|002|", "<TED version=\"1.0\"><DD>",
            "]d2", "]C1", "]Q3", "]e0", "01", "0107790040719804", "(01)", "000201", "#UT01", ARCA_BASE, "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=",
            "https://id.example.com/01/", "https://wa.me/", "https://instagram.com/", "geo:", "javascript:", "intent://",
        )

        /** One well-formed payload per grammar the core reads; every value is synthetic or a published sample. */
        val SAMPLES = listOf(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Perez;Ana\r\nFN:Ana Perez\r\nORG:Acme\r\nTEL;TYPE=CELL:+5491112345678\r\nEMAIL:ana@example.com\r\nADR:;;Calle 1;Ciudad;;1000;AR\r\nURL:https://example.com\r\nBDAY:1990-01-02\r\nEND:VCARD",
            "MECARD:N:Perez,Ana;TEL:+5491112345678;EMAIL:ana@example.com;ADR:Calle 1;;",
            "BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Meeting\nDTSTART;TZID=America/Argentina/Buenos_Aires:20261222T100000\nDTEND:20261222T110000Z\nLOCATION:Office\nEND:VEVENT\nEND:VCALENDAR",
            "WIFI:T:WPA;S:My\\;Net;P:pass\\\\word;H:true;;",
            "https://user:pass@www.example.com.ar:8443/path?a=1#part",
            "https://xn--mnchen-3ya.example/", "http://192.168.0.1/admin", "https://wa.me/5491112345678?text=hi", "https://www.instagram.com/example/",
            "smsto:+5491112345678:hello", "sms:+5491112345678?body=hello%20there", "mailto:ana@example.com?subject=Hi&body=Text%20here", "tel:+5491112345678",
            "otpauth://totp/Google:ana%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=Google", "FIDO:/0123456789012345678901234567890123456789",
            "upi://pay?pa=ravi@upi&pn=Ravi&am=10.50&cu=INR&tn=Tea", "bitcoin:bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq?amount=0.5&label=Shop&message=Hi",
            "ethereum:0x5aAeb6053F3E94C9b9A09f33669435E7Ef1BeAed@1?value=1e18", "solana:So11111111111111111111111111111111111111112?amount=1",
            "00000000001@PEREZ GOMEZ@ANA LUCIA@F@10000001@A@01/02/1990@03/04/2020@123",
            "@\n\u001e\rANSI 636000080101DL00310101DLDAQT64235789\nDCSSAMPLE\nDACMICHAEL\nDBB06221991\nDBD06222017\nDBA06222025\nDBC1\nDAIRICHMOND\nDAJVA\nDCGUSA\r",
            "@ON HC01.10AB12345671234567897" + "ANA PEREZ".padEnd(28, '\u0000') + "199001021202003042025010201XY\u0000\u0000ÿ©\u0012",
            "RSSMRA80A01H501U",
            "BCD\n002\n1\nSCT\nCOBADEFFXXX\nRed Cross Sample\nDE89370400440532013000\nEUR12.34\n\n\nInvoice 42",
            "SPC\r\n0200\r\n1\r\nCH4431999123000889012\r\nS\r\nRobert Schneider AG\r\nRue du Lac\r\n1268\r\n2501\r\nBiel\r\nCH\r\n\r\n\r\n\r\n\r\n\r\n\r\n\r\n1949.75\r\nCHF\r\nS\r\nPia Rutschmann\r\nGrosse Marktgasse\r\n28\r\n9400\r\nRorschach\r\nCH\r\nQRR\r\n210000000003139471430009017\r\nInstruction\r\nEPD",
            "PAGOPA|002|301000000000012345|80012345678|9999",
            "<TED version=\"1.0\"><DD><RE>97975000-5</RE><TD>39</TD><F>27</F><FE>2024-09-08</FE><RR>8414240-9</RR><MNT>502946</MNT><IT1>Cajon</IT1></DD><FRMT algoritmo=\"SHA1withRSA\">abc=</FRMT></TED>",
            "]d2010779004071980417270831" + "10L2309A\u001d21SN0001\u001d3103001250392212345", "https://id.example.com/01/07790040719804/10/L2309A/21/SN01?17=270831",
            "https://www2.agenciatributaria.gob.es/wlpl/TIKE-CONT/ValidarQR?nif=89890001K&numserie=12345678-G33&fecha=01-09-2024&importe=241.40",
            "7790040719804", "01234565", "Plain text, with a mark: 100 %",
        )

        val ANSWERS = listOf(
            """{"Descripcion":"GASEOSA 0260GRS","Marca":"ACME","Variedad":"COLA","ContenidoNeto":2.5E2,"UnidadMedida":"(GR) GRAMOS","SOURCE":"S"}""",
            """{"Descripcion":"","RazonSocial":"MOLINOS S.A.","SOURCE":"GRP"}""",
            """{"status":"success","product":{"product_name":"Yerba","product_name_es":"Yerba","brands":"Acme","quantity":"500 g","product_type":"food"}}""",
            """{"nregistro":"12345","nombre":"PARACETAMOL 500 mg","labtitular":"ACME","pactivos":"PARACETAMOL","docs":[{"tipo":2,"url":"https://cima.aemps.es/cima/pdfs/p/12345/P_12345.pdf"}],"presentaciones":[{"cn":"654321","nombre":"Caja"}]}""",
        )
    }
}
