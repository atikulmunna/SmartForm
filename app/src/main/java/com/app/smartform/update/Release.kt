package com.app.smartform.update

import org.json.JSONException
import org.json.JSONObject

/**
 * A version of SmartForm that can be downloaded, with the file that fits this phone.
 *
 * @param notes  what's new, one short line each.
 * @param size   of the file, in bytes.
 * @param sha256 of the file, to notice a broken download.
 */
data class Release(
    val version: String,
    val notes: List<String>,
    val file: String,
    val size: Long,
    val sha256: String
) {
    val url: String get() = "$RELEASES/download/v$version/$file"

    /** As in "49 MB". */
    val megabytes: Long get() = (size + 500_000) / 1_000_000

    companion object {
        const val RELEASES = "https://github.com/atikulmunna/SmartForm/releases"

        /** Attached to every release by scripts/latest_json.py. Always leads to the newest one. */
        const val LATEST = "$RELEASES/latest/download/latest.json"

        private val VERSION = Regex("""\d{1,6}(\.\d{1,6}){0,3}""")
        private val FILE = Regex("""[A-Za-z0-9._-]+\.apk""")
        private val SHA256 = Regex("[0-9a-f]{64}")

        /**
         * Reads latest.json.
         *
         * @param abis what this phone's processor can run, best first.
         * @return null if nothing in it runs on this phone, or if it makes no sense.
         */
        fun parse(json: String, abis: List<String>, sdk: Int): Release? = try {
            val root = JSONObject(json)
            val files = root.getJSONObject("files")
            val abi = (abis + "universal").firstOrNull { files.has(it) }
            if (abi == null || sdk < root.optInt("minSdk")) null
            else {
                val file = files.getJSONObject(abi)
                val notes = root.optJSONArray("notes")
                Release(
                    version = root.getString("version"),
                    notes = List(notes?.length() ?: 0) { notes!!.getString(it) },
                    file = file.getString("name"),
                    size = file.getLong("size"),
                    sha256 = file.getString("sha256").lowercase()
                ).takeIf {
                    VERSION.matches(it.version) && FILE.matches(it.file) && SHA256.matches(it.sha256) && it.size > 0
                }
            }
        } catch (_: JSONException) {
            null
        }

        /** Whether version [a] came after [b]: 2.10 is newer than 2.9, and 2.0.0 is the same as 2.0. */
        fun isNewer(a: String, b: String): Boolean {
            fun numbers(version: String) = version.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val left = numbers(a)
            val right = numbers(b)
            for (i in 0 until maxOf(left.size, right.size)) {
                val difference = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
                if (difference != 0) return difference > 0
            }
            return false
        }
    }
}
