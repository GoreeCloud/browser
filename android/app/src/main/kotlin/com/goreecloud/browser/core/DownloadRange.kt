package com.goreecloud.browser.core

/** A full response replaces the partial file. Only a verified tail may extend it. */
internal data class DownloadRange(val offset: Long, val total: Long, val tag: String?) {
    companion object {
        private val range = Regex("""bytes ([0-9]+)-([0-9]+)/([0-9]+)""", RegexOption.IGNORE_CASE)
        private val digits = Regex("[0-9]+")

        fun strong(tag: String?): String? = tag?.takeIf {
            it.length >= 2 && it.first() == '"' && it.last() == '"' &&
                it.substring(1, it.lastIndex).all { c -> c == '!' || c.code in 35..126 || c.code in 128..255 }
        }

        fun response(
            requested: Long, previousTotal: Long, previousTag: String?,
            status: Int, contentRange: String?, length: String?, tag: String?, encoding: String?
        ): DownloadRange? {
            val size = if (length == null) -1L else length.takeIf(digits::matches)?.toLongOrNull() ?: return null
            val identity = encoding == null || encoding.equals("identity", ignoreCase = true)
            if (status == 200 && contentRange == null) {
                // An encoded body can have a different length after decoding. Never range-resume it.
                return if (identity) DownloadRange(0, size, strong(tag)) else DownloadRange(0, -1, null)
            }
            if (!identity || status != 206 || requested <= 0 || strong(previousTag) == null || tag != previousTag) return null
            val fields = range.matchEntire(contentRange ?: return null)?.groupValues ?: return null
            val start = fields[1].toLongOrNull() ?: return null
            val end = fields[2].toLongOrNull() ?: return null
            val total = fields[3].toLongOrNull() ?: return null
            if (start != requested || start > end || end != total - 1) return null
            if (previousTotal >= 0 && total != previousTotal) return null
            if (size >= 0 && size != total - start) return null
            return DownloadRange(start, total, tag)
        }
    }
}
