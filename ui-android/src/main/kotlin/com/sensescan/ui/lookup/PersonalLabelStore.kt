package com.sensescan.ui.lookup

import android.content.Context
import com.sensescan.guidance.result.lookup.PersonalLabelRules
import com.sensescan.guidance.result.lookup.PersonalLabelSave
import com.sensescan.guidance.result.lookup.canonicalLabelKey
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.json.JSONArray
import org.json.JSONObject

/**
 * The private file the user's own product names live in, next to the product cache in
 * `noBackupFilesDir`, so Android never backs it up or transfers it to a new phone.
 */
internal fun personalLabelsFile(context: Context): File = File(context.noBackupFilesDir, "personal_labels.json")

/**
 * Names the user gave to barcodes, kept on the phone in one small JSON file, so a product no
 * database knows can be said by its own name on every later scan. Nothing here is ever sent
 * anywhere, and it works with product lookup turned off.
 *
 * File format (version 1), oldest saved first: `{"v":1,"labels":[{"digits":"7790895000997",
 * "name":"Jabón Dove"}]}`. No time, count or history is stored. At most [maxEntries] labels are
 * kept; saving past that drops the least recently saved one. There is no expiry.
 *
 * Like [ProductCache], the file is read whole on every call and rewritten whole on a change, so
 * [clear] is correct for every screen. A missing or corrupt file is an empty store; a file that
 * exists but cannot be read is never rewritten, so put and delete report the failure (never as
 * saved) and get finds nothing. Nothing here throws.
 */
internal class PersonalLabelStore(private val file: File, private val maxEntries: Int = MAX_LABELS) {

    /**
     * The name for [digits], in any GTIN form ([canonicalLabelKey]). A label saved before keys were
     * canonical (stored under the raw digits) is found too, and is rewritten under the canonical
     * key the next time it is saved.
     */
    fun get(digits: String): String? = synchronized(LOCK) {
        PersonalLabelRules.find(read() ?: emptyList(), digits)
    }

    fun count(): Int = synchronized(LOCK) { read()?.size ?: 0 }

    /**
     * Saves [name] (trimmed) for [digits], replacing any earlier one for the same product; a refused
     * name or a failed write ([PersonalLabelSave.FAILED]) changes nothing.
     */
    fun put(digits: String, name: String): PersonalLabelSave {
        PersonalLabelRules.refusalOf(name)?.let { return it }
        return synchronized(LOCK) {
            val existing = read() ?: return@synchronized PersonalLabelSave.FAILED
            val entries = PersonalLabelRules.saved(existing, digits, name, maxEntries)
            if (write(entries)) PersonalLabelSave.SAVED else PersonalLabelSave.FAILED
        }
    }

    /** Deletes the name for [digits]; false when it exists and could not be removed, and also when
     * the file exists but cannot be read (nothing is rewritten then). */
    fun delete(digits: String): Boolean = synchronized(LOCK) {
        val entries = read() ?: return@synchronized false
        if (!PersonalLabelRules.holds(entries, digits)) {
            true
        } else {
            write(PersonalLabelRules.deleted(entries, digits))
        }
    }

    /** Deletes every label, by deleting the file. */
    fun clear() {
        synchronized(LOCK) {
            runCatching { file.delete() }
            runCatching { temporaryFile().delete() }
        }
    }

    /**
     * The saved labels: empty for a missing or corrupt file, null when the file is there but could
     * not be read (an I/O error), so a write never rebuilds the file from names it did not see.
     */
    private fun read(): List<Pair<String, String>>? = if (!file.exists()) {
        emptyList()
    } else {
        try {
            val array = JSONObject(file.readText(Charsets.UTF_8)).getJSONArray(LABELS)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { json ->
                    runCatching { json.getString(DIGITS) to json.getString(NAME) }.getOrNull()
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Whether the file now holds [entries]; false when the write failed and the file is unchanged. */
    private fun write(entries: List<Pair<String, String>>): Boolean =
        try {
            val array = JSONArray()
            entries.forEach { (digits, name) -> array.put(JSONObject().put(DIGITS, digits).put(NAME, name)) }
            val temporary = temporaryFile()
            temporary.writeText(JSONObject().put(VERSION, 1).put(LABELS, array).toString(), Charsets.UTF_8)
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        } catch (_: Exception) {
            // The caller reports it: a name that was not written must never be shown as saved.
            false
        }

    private fun temporaryFile() = File(file.parentFile, file.name + ".tmp")

    companion object {
        const val MAX_LABELS = PersonalLabelRules.MAX_LABELS
        const val MAX_NAME_LENGTH = PersonalLabelRules.MAX_NAME_LENGTH
        private const val VERSION = "v"
        private const val LABELS = "labels"
        private const val DIGITS = "digits"
        private const val NAME = "name"
        private val LOCK = Any()
    }
}
