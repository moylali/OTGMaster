package app.fayaz.otgmaster.aescrypt

import app.fayaz.otgmaster.core.DocumentHandle
import app.fayaz.otgmaster.core.DocumentNode
import app.fayaz.otgmaster.core.DocumentSource
import java.io.EOFException
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * An AES Crypt file (format version 2 or 3) as a read-only DocumentSource holding one file
 * (architecture proposal, Milestone 6, F10). Both versions start "AES", the version, a reserved
 * byte and extensions, and end in the AES-256-CBC ciphertext and its HMAC-SHA256 under the
 * session key. In between:
 *
 * - **Version 2:** IV1, the session IV and key encrypted under a key stretched from the password
 *   (SHA-256, 8192 rounds over IV1 and the UTF-16LE password), their HMAC-SHA256 under that key,
 *   then after the ciphertext the plaintext length modulo 16.
 * - **Version 3** (AES Crypt 4): the rounds as 4 bytes big-endian, IV1, the session IV and key
 *   encrypted under PBKDF2-HMAC-SHA512 of the UTF-8 password with IV1 as salt, and
 *   HMAC-SHA256 under that key of the 48 encrypted bytes followed by 0x03. The ciphertext is
 *   PKCS#7 padded, and nothing follows its HMAC. The details the published layout leaves open
 *   (salt, password encoding, what each HMAC covers and under which key) were settled against
 *   aescrypt.com's hello_world.txt, which `AesCryptSourceTest` reads.
 *
 * Verified before it is served: [open] checks the header's HMAC (a wrong password fails there,
 * with no decryption tried) and then the HMAC of the whole ciphertext, so a damaged or altered
 * file never serves a byte. Reads are random: CBC decrypts any block from the ciphertext block
 * before it. Version 2 does not authenticate the length byte, so the last block's length (up
 * to 15 bytes) is the one unauthenticated thing; that is the format's, as pyAesCrypt notes.
 * Version 3's padding is inside the authenticated ciphertext.
 * The file is assumed not to change while open; Container Master opens it read-only.
 */
class AesCryptSource private constructor(
    private val channel: FileChannel,
    private val cipherStart: Long,
    private val cipherLength: Long,
    private val plainLength: Long,
    private val iv0: ByteArray,
    private val key: ByteArray,
    private val fileName: String,
) : DocumentSource {

    class WrongPasswordException : Exception("Wrong password, or the file is damaged")
    class AesCryptFormatException(message: String) : IOException(message)

    private class Node(override val name: String, override val isDirectory: Boolean, override val isRoot: Boolean, override val size: Long) : DocumentNode {
        override val lastModified: Long get() = 0
    }

    private val root = Node("", true, true, 0)
    private val file = Node(fileName, false, false, plainLength)

    override val readOnlyReason: String get() = READ_ONLY
    override fun root(): DocumentNode = root
    override fun child(dir: DocumentNode, name: String): DocumentNode? = if (dir === root && name == fileName) file else null
    override fun children(dir: DocumentNode): List<DocumentNode> = if (dir === root) listOf(file) else emptyList()

    override fun open(node: DocumentNode): DocumentHandle {
        if (node !== file) throw IOException("A folder cannot be opened")
        return object : DocumentHandle {
            private val aes = Cipher.getInstance("AES/CBC/NoPadding")
            override fun size() = plainLength
            override fun read(offset: Long, buffer: ByteArray, length: Int): Int {
                if (offset >= plainLength) return 0
                val want = minOf(length.toLong(), plainLength - offset).toInt()
                val first = offset / 16
                val last = (offset + want - 1) / 16
                val iv = if (first == 0L) iv0 else readFully(channel, cipherStart + (first - 1) * 16, 16)
                val ct = readFully(channel, cipherStart + first * 16, ((last - first + 1) * 16).toInt())
                aes.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                val pt = aes.doFinal(ct)
                System.arraycopy(pt, (offset - first * 16).toInt(), buffer, 0, want)
                pt.fill(0)
                return want
            }
            override fun write(offset: Long, buffer: ByteArray, length: Int) = refuse()
            override fun truncate() = refuse()
            override fun flush() {}
            override fun close() {}
        }
    }

    private fun refuse(): Nothing = throw IOException(READ_ONLY)
    override fun createFile(dir: DocumentNode, name: String): DocumentNode = refuse()
    override fun createDirectory(dir: DocumentNode, name: String): DocumentNode = refuse()
    override fun rename(node: DocumentNode, name: String) = refuse()
    override fun delete(node: DocumentNode) = refuse()

    /** Forgets the session key. */
    fun close() = key.fill(0)

    companion object {
        const val READ_ONLY = "AES Crypt files open read-only"

        fun looksLikeAesCrypt(head: ByteArray) = head.size >= 4 && head[0] == 'A'.code.toByte() &&
            head[1] == 'E'.code.toByte() && head[2] == 'S'.code.toByte() && (head[3].toInt() in 1..3)

        private fun readFully(channel: FileChannel, pos: Long, len: Int): ByteArray {
            val b = ByteBuffer.allocate(len); var p = pos
            while (b.hasRemaining()) { val n = channel.read(b, p); if (n < 0) throw EOFException("the file ended at byte $p"); p += n }
            return b.array()
        }

        /** The most PBKDF2 rounds a version 3 file may ask for. AES Crypt 4 writes 300,000. */
        const val MAX_ITERATIONS = 10_000_000

        /**
         * Opens [channel] with [password], verifying the header and the whole ciphertext. [name] is
         * the container's file name; the file inside is named after it without its ".aes".
         */
        fun open(channel: FileChannel, length: Long, password: CharArray, name: String): AesCryptSource {
            if (length < 5 + 2 + 16 + 48 + 32 + 1 + 32) throw AesCryptFormatException("too short to be an AES Crypt file")
            val head = readFully(channel, 0, 5)
            if (!(head[0] == 'A'.code.toByte() && head[1] == 'E'.code.toByte() && head[2] == 'S'.code.toByte()))
                throw AesCryptFormatException("not an AES Crypt file")
            val version = head[3].toInt()
            if (version != 2 && version != 3) throw AesCryptFormatException("AES Crypt version $version is not supported; versions 2 and 3 are")
            // Version 3's smallest file: an empty plaintext is still one padded block.
            if (version == 3 && length < 5 + 2 + 4 + 16 + 48 + 32 + 16 + 32) throw AesCryptFormatException("too short to be an AES Crypt file")
            var p = 5L
            var extensions = 0
            while (true) {
                val lenBytes = readFully(channel, p, 2); p += 2
                val len = ((lenBytes[0].toInt() and 0xFF) shl 8) or (lenBytes[1].toInt() and 0xFF)
                if (len == 0) break
                if (++extensions > 256) throw AesCryptFormatException("too many header extensions")
                p += len
                if (p > length) throw AesCryptFormatException("the header runs past the end")
            }
            val iterations = if (version == 3) {
                val b = readFully(channel, p, 4); p += 4
                val n = ByteBuffer.wrap(b).int.toLong() and 0xFFFFFFFFL
                if (n < 1 || n > MAX_ITERATIONS)
                    throw AesCryptFormatException("the file asks for $n key derivation rounds; at most $MAX_ITERATIONS are allowed")
                n.toInt()
            } else 0
            val iv1 = readFully(channel, p, 16); p += 16
            val encrypted = readFully(channel, p, 48); p += 48
            val hmac1 = readFully(channel, p, 32); p += 32

            val digest = if (version == 3) pbkdf2Sha512(password, iv1, iterations) else stretchV2(password, iv1)
            try {
                val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(digest, "HmacSHA256")) }
                mac.update(encrypted)
                if (version == 3) mac.update(3.toByte())
                if (!MessageDigest.isEqual(mac.doFinal(), hmac1)) throw WrongPasswordException()
                val ivKey = Cipher.getInstance("AES/CBC/NoPadding").run {
                    init(Cipher.DECRYPT_MODE, SecretKeySpec(digest, "AES"), IvParameterSpec(iv1)); doFinal(encrypted)
                }
                val iv0 = ivKey.copyOfRange(0, 16); val key = ivKey.copyOfRange(16, 48); ivKey.fill(0)

                val cipherStart = p
                // Version 2 ends in the length byte and the HMAC, version 3 in the HMAC alone.
                val trailer = if (version == 3) 32 else 33
                val cipherLength = length - trailer - cipherStart
                if (cipherLength < 0 || cipherLength % 16 != 0L) throw AesCryptFormatException("the ciphertext is not a whole number of blocks")
                if (version == 3 && cipherLength == 0L) throw AesCryptFormatException("the ciphertext is missing its padding")
                val tail = readFully(channel, length - trailer, trailer)
                val fs16 = if (version == 3) 0 else tail[0].toInt() and 0xFF
                if (fs16 > 15) throw AesCryptFormatException("a damaged length byte")
                // The whole ciphertext's HMAC, before anything is served.
                val mac0 = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
                val buf = ByteBuffer.allocate(1 shl 20)
                var q = cipherStart
                while (q < cipherStart + cipherLength) {
                    buf.clear(); buf.limit(minOf(buf.capacity().toLong(), cipherStart + cipherLength - q).toInt())
                    val n = channel.read(buf, q); if (n < 0) throw EOFException("the file ended at byte $q")
                    mac0.update(buf.array(), 0, n); q += n
                }
                if (!MessageDigest.isEqual(mac0.doFinal(), tail.copyOfRange(trailer - 32, trailer)))
                    throw AesCryptFormatException("the file is damaged or was altered: its HMAC does not match")
                val removed = if (version == 3) pkcs7Padding(channel, cipherStart, cipherLength, iv0, key)
                    else if (cipherLength == 0L) 0 else (16 - fs16) % 16
                val plain = cipherLength - removed
                val inner = name.removeSuffix(".aes").removeSuffix(".AES").ifEmpty { "file" }
                return AesCryptSource(channel, cipherStart, cipherLength, plain, iv0, key, inner)
            } finally {
                digest.fill(0)
            }
        }

        /** Version 2's key: SHA-256 8192 times over IV1 (zero-padded to 32) and the UTF-16LE password. */
        private fun stretchV2(password: CharArray, iv1: ByteArray): ByteArray {
            val pw = String(password).toByteArray(Charsets.UTF_16LE)
            var digest = iv1 + ByteArray(16)
            val sha = MessageDigest.getInstance("SHA-256")
            repeat(8192) { sha.update(digest); sha.update(pw); digest = sha.digest() }
            pw.fill(0)
            return digest
        }

        /**
         * Version 3's key: PBKDF2-HMAC-SHA512 of the UTF-8 password, salted with IV1, 32 bytes.
         * Written out rather than through SecretKeyFactory, whose char-to-byte rule is the
         * provider's: the bytes hashed here are always the UTF-8 ones AES Crypt hashes. 32 bytes
         * is under one SHA-512 block of output, so it is the first block, truncated.
         */
        internal fun pbkdf2Sha512(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
            val encoded = Charsets.UTF_8.newEncoder().encode(java.nio.CharBuffer.wrap(password))
            val pw = ByteArray(encoded.remaining()).also { encoded.get(it) }
            if (encoded.hasArray()) encoded.array().fill(0)
            // An empty password cannot key the HMAC (SecretKeySpec refuses it); AES Crypt asks for one.
            if (pw.isEmpty()) throw WrongPasswordException()
            try {
                val mac = Mac.getInstance("HmacSHA512").apply { init(SecretKeySpec(pw, "HmacSHA512")) }
                val u = ByteArray(64); val t = ByteArray(64)
                mac.update(salt); mac.update(byteArrayOf(0, 0, 0, 1)); mac.doFinal(u, 0)
                System.arraycopy(u, 0, t, 0, 64)
                for (i in 1 until iterations) {
                    mac.update(u); mac.doFinal(u, 0)
                    for (j in 0 until 64) t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
                u.fill(0)
                return t.copyOf(32).also { t.fill(0) }
            } finally {
                pw.fill(0)
            }
        }

        /**
         * Version 3's padding length, from the last ciphertext block. It is checked only after the
         * ciphertext's HMAC, so a bad value means a writer's fault, not an attacker's probe.
         */
        private fun pkcs7Padding(channel: FileChannel, cipherStart: Long, cipherLength: Long, iv0: ByteArray, key: ByteArray): Int {
            val lastStart = cipherStart + cipherLength - 16
            val iv = if (cipherLength == 16L) iv0 else readFully(channel, lastStart - 16, 16)
            val block = Cipher.getInstance("AES/CBC/NoPadding").run {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv)); doFinal(readFully(channel, lastStart, 16))
            }
            try {
                val n = block[15].toInt() and 0xFF
                if (n < 1 || n > 16 || (16 - n until 16).any { (block[it].toInt() and 0xFF) != n })
                    throw AesCryptFormatException("the file's padding is damaged")
                return n
            } finally {
                block.fill(0)
            }
        }
    }
}
