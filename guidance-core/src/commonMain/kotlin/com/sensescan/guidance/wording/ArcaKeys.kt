package com.sensescan.guidance.wording

/**
 * The names of ARCA's voucher types, said when an Argentine invoice's QR code is read ("Factura
 * B"). ARCA is Argentina's tax agency; the code printed in the QR (`tipoCmp`) follows its web
 * service `FEParamGetTiposCbte` ("Tipos de Comprobantes"), not verified against ARCA's own table
 * online. They used to be the `sensescan_arca_voucher_*` strings of `:ui-android`; [SenseScanWording.legacyAndroidNames]
 * keeps each old name.
 */
object ArcaKeys {
    val invoiceA = PhraseKey("arca.voucher.invoice_a", note = arcaNote("Factura A"))
    val debitNoteA = PhraseKey("arca.voucher.debit_note_a", note = arcaNote("Nota de débito A"))
    val creditNoteA = PhraseKey("arca.voucher.credit_note_a", note = arcaNote("Nota de crédito A"))
    val receiptA = PhraseKey("arca.voucher.receipt_a", note = arcaNote("Recibo A"))
    val invoiceB = PhraseKey("arca.voucher.invoice_b", note = arcaNote("Factura B"))
    val debitNoteB = PhraseKey("arca.voucher.debit_note_b", note = arcaNote("Nota de débito B"))
    val creditNoteB = PhraseKey("arca.voucher.credit_note_b", note = arcaNote("Nota de crédito B"))
    val receiptB = PhraseKey("arca.voucher.receipt_b", note = arcaNote("Recibo B"))
    val invoiceC = PhraseKey("arca.voucher.invoice_c", note = arcaNote("Factura C"))
    val debitNoteC = PhraseKey("arca.voucher.debit_note_c", note = arcaNote("Nota de débito C"))
    val creditNoteC = PhraseKey("arca.voucher.credit_note_c", note = arcaNote("Nota de crédito C"))
    val receiptC = PhraseKey("arca.voucher.receipt_c", note = arcaNote("Recibo C"))
    val invoiceE = PhraseKey("arca.voucher.invoice_e", note = arcaNote("Factura de exportación E"))
    val debitNoteE = PhraseKey("arca.voucher.debit_note_e", note = arcaNote("Nota de débito E"))
    val creditNoteE = PhraseKey("arca.voucher.credit_note_e", note = arcaNote("Nota de crédito E"))
    val invoiceM = PhraseKey("arca.voucher.invoice_m", note = arcaNote("Factura M"))
    val debitNoteM = PhraseKey("arca.voucher.debit_note_m", note = arcaNote("Nota de débito M"))
    val creditNoteM = PhraseKey("arca.voucher.credit_note_m", note = arcaNote("Nota de crédito M"))
    val receiptM = PhraseKey("arca.voucher.receipt_m", note = arcaNote("Recibo M"))
    val smeInvoiceA = PhraseKey("arca.voucher.sme_invoice_a", note = arcaNote("Factura de crédito electrónica MiPyME A", sme = true))
    val smeDebitNoteA = PhraseKey("arca.voucher.sme_debit_note_a", note = arcaNote("Nota de débito de factura de crédito electrónica MiPyME A", sme = true))
    val smeCreditNoteA = PhraseKey("arca.voucher.sme_credit_note_a", note = arcaNote("Nota de crédito de factura de crédito electrónica MiPyME A", sme = true))
    val smeInvoiceB = PhraseKey("arca.voucher.sme_invoice_b", note = arcaNote("Factura de crédito electrónica MiPyME B", sme = true))
    val smeDebitNoteB = PhraseKey("arca.voucher.sme_debit_note_b", note = arcaNote("Nota de débito de factura de crédito electrónica MiPyME B", sme = true))
    val smeCreditNoteB = PhraseKey("arca.voucher.sme_credit_note_b", note = arcaNote("Nota de crédito de factura de crédito electrónica MiPyME B", sme = true))
    val smeInvoiceC = PhraseKey("arca.voucher.sme_invoice_c", note = arcaNote("Factura de crédito electrónica MiPyME C", sme = true))
    val smeDebitNoteC = PhraseKey("arca.voucher.sme_debit_note_c", note = arcaNote("Nota de débito de factura de crédito electrónica MiPyME C", sme = true))
    val smeCreditNoteC = PhraseKey("arca.voucher.sme_credit_note_c", note = arcaNote("Nota de crédito de factura de crédito electrónica MiPyME C", sme = true))

    /** The voucher types by the code ARCA gives them; an unknown code has no entry. */
    val byVoucherCode: Map<String, PhraseKey> = mapOf(
        "1" to invoiceA,
        "2" to debitNoteA,
        "3" to creditNoteA,
        "4" to receiptA,
        "6" to invoiceB,
        "7" to debitNoteB,
        "8" to creditNoteB,
        "9" to receiptB,
        "11" to invoiceC,
        "12" to debitNoteC,
        "13" to creditNoteC,
        "15" to receiptC,
        "19" to invoiceE,
        "20" to debitNoteE,
        "21" to creditNoteE,
        "51" to invoiceM,
        "52" to debitNoteM,
        "53" to creditNoteM,
        "54" to receiptM,
        "201" to smeInvoiceA,
        "202" to smeDebitNoteA,
        "203" to smeCreditNoteA,
        "206" to smeInvoiceB,
        "207" to smeDebitNoteB,
        "208" to smeCreditNoteB,
        "211" to smeInvoiceC,
        "212" to smeDebitNoteC,
        "213" to smeCreditNoteC,
    )

    /** The voucher type of ARCA [code] ("6" -> [invoiceB]), or null when the code is unknown. */
    fun voucherType(code: String): PhraseKey? = byVoucherCode[code]

    internal val all: List<PhraseKey> = listOf(
        invoiceA, debitNoteA, creditNoteA, receiptA, invoiceB, debitNoteB,
        creditNoteB, receiptB, invoiceC, debitNoteC, creditNoteC, receiptC,
        invoiceE, debitNoteE, creditNoteE, invoiceM, debitNoteM, creditNoteM,
        receiptM, smeInvoiceA, smeDebitNoteA, smeCreditNoteA, smeInvoiceB, smeDebitNoteB,
        smeCreditNoteB, smeInvoiceC, smeDebitNoteC, smeCreditNoteC,
    )

    /** The Android string name each key had before it moved here, by key id. */
    internal val legacyAndroidNames: Map<String, String> = mapOf(
        invoiceA.id to "sensescan_arca_voucher_invoice_a",
        debitNoteA.id to "sensescan_arca_voucher_debit_note_a",
        creditNoteA.id to "sensescan_arca_voucher_credit_note_a",
        receiptA.id to "sensescan_arca_voucher_receipt_a",
        invoiceB.id to "sensescan_arca_voucher_invoice_b",
        debitNoteB.id to "sensescan_arca_voucher_debit_note_b",
        creditNoteB.id to "sensescan_arca_voucher_credit_note_b",
        receiptB.id to "sensescan_arca_voucher_receipt_b",
        invoiceC.id to "sensescan_arca_voucher_invoice_c",
        debitNoteC.id to "sensescan_arca_voucher_debit_note_c",
        creditNoteC.id to "sensescan_arca_voucher_credit_note_c",
        receiptC.id to "sensescan_arca_voucher_receipt_c",
        invoiceE.id to "sensescan_arca_voucher_invoice_e",
        debitNoteE.id to "sensescan_arca_voucher_debit_note_e",
        creditNoteE.id to "sensescan_arca_voucher_credit_note_e",
        invoiceM.id to "sensescan_arca_voucher_invoice_m",
        debitNoteM.id to "sensescan_arca_voucher_debit_note_m",
        creditNoteM.id to "sensescan_arca_voucher_credit_note_m",
        receiptM.id to "sensescan_arca_voucher_receipt_m",
        smeInvoiceA.id to "sensescan_arca_voucher_sme_invoice_a",
        smeDebitNoteA.id to "sensescan_arca_voucher_sme_debit_note_a",
        smeCreditNoteA.id to "sensescan_arca_voucher_sme_credit_note_a",
        smeInvoiceB.id to "sensescan_arca_voucher_sme_invoice_b",
        smeDebitNoteB.id to "sensescan_arca_voucher_sme_debit_note_b",
        smeCreditNoteB.id to "sensescan_arca_voucher_sme_credit_note_b",
        smeInvoiceC.id to "sensescan_arca_voucher_sme_invoice_c",
        smeDebitNoteC.id to "sensescan_arca_voucher_sme_debit_note_c",
        smeCreditNoteC.id to "sensescan_arca_voucher_sme_credit_note_c",
    )
}

private fun arcaNote(name: String, sme: Boolean = false): String =
    "Tipo de comprobante que se dice al leer el código QR de una factura argentina: «$name». " +
        "ARCA es la agencia de impuestos de Argentina y este es el nombre legal del comprobante. " +
        (if (sme) "MiPyME quiere decir micro, pequeña y mediana empresa. " else "") +
        "La letra final (A, B, C, E o M) es la clase del comprobante y no se traduce. " +
        "Si el idioma no tiene un nombre equivalente claro, puede convenir dejarlo como en Argentina."
