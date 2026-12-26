package com.goreecloud.browser.core

import java.net.URLDecoder

object FileNames {
    /** Installs something or runs by itself. These are kept closed until someone looks at them. */
    private val risky = setOf("apk", "apks", "xapk", "apkm", "aab", "exe", "msi", "bat", "cmd", "scr", "com", "ps1", "vbs", "jar", "sh", "dmg", "pkg", "deb", "rpm", "appimage", "reg", "lnk")
    fun isRisky(name: String) = name.substringAfterLast('.', "").lowercase() in risky

    /** A safe file name: no folders, no hidden files, no control characters or text that flips direction. */
    fun from(disposition: String?, url: String, mime: String?): String {
        val asked = disposition?.let { d ->
            Regex("""filename\*\s*=\s*([\w-]*)'[^']*'([^;]+)""", RegexOption.IGNORE_CASE).find(d)?.let { decode(it.groupValues[2].trim().trim('"')) }
                ?: Regex("""filename\s*=\s*("([^"]*)"|[^;]+)""", RegexOption.IGNORE_CASE).find(d)?.let { it.groupValues[2].ifEmpty { it.groupValues[1].trim('"', ' ') } }
        }
        val path = if (url.startsWith("http", true)) url.substringBefore('#').substringBefore('?').substringAfter("://").substringAfter('/', "") else ""
        val raw = asked?.takeIf { it.isNotBlank() } ?: decode(path.substringAfterLast('/'))
        var name = raw.substringAfterLast('/').substringAfterLast('\\')
            .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT || it in "<>:\"|?*" }.trim().trimStart('.').trimEnd('.', ' ')
        if (name.isEmpty()) name = "download"
        if ('.' !in name) extension(mime)?.let { name += ".$it" }
        if (name.length > 120) { val end = name.substringAfterLast('.', "").take(10); name = name.take(110) + if (end.isEmpty()) "" else ".$end" }
        return name
    }

    private fun decode(text: String) = runCatching { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)
    private fun extension(mime: String?) = when (mime?.substringBefore(';')?.trim()?.lowercase()) {
        "application/pdf" -> "pdf"; "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/webp" -> "webp"; "image/gif" -> "gif"
        "text/plain" -> "txt"; "text/html" -> "html"; "text/csv" -> "csv"; "application/zip" -> "zip"; "video/mp4" -> "mp4"; "audio/mpeg" -> "mp3"
        else -> null
    }

    fun size(bytes: Long) = when {
        bytes < 0 -> "Size unknown"
        bytes < 1_000 -> "$bytes bytes"
        bytes < 1_000_000 -> "${bytes / 1_000} kB"
        bytes < 1_000_000_000 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1e6).replace(".0 ", " ")
        else -> String.format(java.util.Locale.US, "%.1f GB", bytes / 1e9)
    }
}
