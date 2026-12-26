package com.goreecloud.browser.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM. The name is part of what is checked, so one sealed file can't be passed off as another. */
class Seal(private val key: SecretKey) {
    fun close(name: String, plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key); updateAAD(name.toByteArray()) }
        return byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(plain)
    }

    fun open(name: String, sealed: ByteArray): ByteArray {
        require(sealed.size > 1 + IV + 16 && sealed[0] == VERSION) { "Not a sealed file" }
        val cipher = Cipher.getInstance(CIPHER).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 1, IV)); updateAAD(name.toByteArray())
        }
        return cipher.doFinal(sealed, 1 + IV, sealed.size - 1 - IV)
    }

    companion object {
        private const val CIPHER = "AES/GCM/NoPadding"
        private const val VERSION: Byte = 1
        private const val IV = 12
        private const val ALIAS = "browser-shelf"

        /** One key for all files. It is itself sealed by a key that never leaves the phone's secure hardware. */
        fun load(context: Context): Seal {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val outer = Seal(store.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
                generateKey()
            })
            val file = AtomicFile(File(context.noBackupFilesDir, "shelf.key"))
            val known = runCatching { outer.open("shelf.key", file.readFully()) }.getOrNull()
            val inner = known ?: ByteArray(32).also {
                SecureRandom().nextBytes(it)
                val out = file.startWrite(); out.write(outer.close("shelf.key", it)); file.finishWrite(out)
            }
            return Seal(SecretKeySpec(inner, "AES"))
        }
    }
}

/** Everything Browser remembers, sealed, one file for each name. Writing happens in the background, newest last. */
class Shelf(private val folder: File, private val seal: Seal) {
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "shelf").apply { priority = Thread.MIN_PRIORITY + 2 } }
    private val waiting = LinkedHashMap<String, (() -> ByteArray?)?>()

    init { folder.mkdirs() }

    fun read(name: String): ByteArray? {
        val file = AtomicFile(File(folder, name))
        if (!file.baseFile.exists()) return null
        // A file that can't be opened is kept aside, never silently replaced.
        return runCatching { seal.open(name, file.readFully()) }.onFailure { file.baseFile.renameTo(File(folder, "$name.unreadable")) }.getOrNull()
    }
    fun text(name: String) = read(name)?.decodeToString()

    /** [content] is called on the writing thread, so it must only use values that don't change. */
    fun write(name: String, content: () -> ByteArray?) = put(name, content)
    fun remove(name: String) = put(name, null)

    private fun put(name: String, content: (() -> ByteArray?)?) {
        synchronized(waiting) { waiting.remove(name); waiting[name] = content }
        writer.execute {
            val next = synchronized(waiting) { if (name in waiting) waiting.remove(name) to true else null to false }
            if (!next.second) return@execute
            val file = AtomicFile(File(folder, name))
            val plain = next.first?.invoke()
            if (plain == null) { file.delete(); return@execute }
            val out = file.startWrite()
            runCatching { out.write(seal.close(name, plain)) }.onSuccess { file.finishWrite(out) }.onFailure { file.failWrite(out) }
        }
    }

    fun names(): List<String> = folder.list().orEmpty().toList()
    fun run(work: () -> Unit) = writer.execute(work)

    /** Waits until everything asked for so far is on the disk. */
    fun settle(seconds: Long = 4) { runCatching { writer.submit {}.get(seconds, TimeUnit.SECONDS) } }
}
