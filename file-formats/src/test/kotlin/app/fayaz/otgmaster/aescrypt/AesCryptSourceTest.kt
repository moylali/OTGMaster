package app.fayaz.otgmaster.aescrypt

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/** The AES Crypt reader against files pyAesCrypt (run through uv) encrypted. */
class AesCryptSourceTest {

    private val password = "aes-crypt-test-pw"

    private fun encrypt(plain: ByteArray): File {
        assumeTrue("uv missing", ProcessBuilder("sh", "-c", "command -v uv").start().waitFor() == 0)
        val src = File.createTempFile("aesplain", ".bin").apply { deleteOnExit(); writeBytes(plain) }
        val out = File.createTempFile("Manual.pdf", ".aes").apply { delete(); deleteOnExit() }
        val p = ProcessBuilder("uv", "run", "--quiet", "--with", "pyAesCrypt", "python", "-c",
            "import pyAesCrypt,sys; pyAesCrypt.encryptFile(sys.argv[1], sys.argv[2], sys.argv[3])",
            src.path, out.path, password).redirectErrorStream(true).start()
        val log = p.inputStream.bufferedReader().readText()
        assertEquals(log, 0, p.waitFor())
        return out
    }

    private fun <R> open(f: File, pw: String = password, block: (AesCryptSource) -> R): R =
        RandomAccessFile(f, "r").use { raf -> block(AesCryptSource.open(raf.channel, f.length(), pw.toCharArray(), "Manual.pdf.aes")) }

    @Test
    fun `every padding case reads back byte for byte`() {
        for (size in listOf(0, 1, 15, 16, 17, 1_000_003)) {
            val plain = ByteArray(size).also { java.util.Random(size.toLong()).nextBytes(it) }
            open(encrypt(plain)) { src ->
                val node = src.children(src.root()).single()
                assertEquals("Manual.pdf", node.name)
                assertEquals("size $size", size.toLong(), node.size)
                src.open(node).use { h ->
                    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(65_537); var off = 0L
                    while (true) { val n = h.read(off, buf, buf.size); if (n == 0) break; out.write(buf, 0, n); off += n }
                    assertArrayEquals("size $size", plain, out.toByteArray())
                }
            }
        }
    }

    @Test
    fun `random reads at any offset decrypt the right bytes`() {
        val plain = ByteArray(300_007).also { java.util.Random(9).nextBytes(it) }
        open(encrypt(plain)) { src ->
            src.open(src.children(src.root()).single()).use { h ->
                val buf = ByteArray(5000)
                for (off in listOf(299_000L, 0L, 17L, 15L, 16L, 150_001L, 300_006L, 7L)) {
                    val n = h.read(off, buf, 5000)
                    assertEquals("at $off", minOf(5000L, plain.size - off).toInt(), n)
                    assertArrayEquals("at $off", plain.copyOfRange(off.toInt(), off.toInt() + n), buf.copyOf(n))
                }
                assertEquals(0, h.read(plain.size.toLong(), buf, 10))
            }
        }
    }

    @Test
    fun `a wrong password is refused before anything is decrypted`() {
        val f = encrypt(ByteArray(1000))
        assertThrows(AesCryptSource.WrongPasswordException::class.java) { open(f, "not-it") { } }
    }

    @Test
    fun `an altered file serves nothing`() {
        val f = encrypt(ByteArray(100_000) { 7 })
        val bytes = f.readBytes(); bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 1).toByte(); f.writeBytes(bytes)
        assertTrue(assertThrows(IOException::class.java) { open(f) { } }.message!!.contains("HMAC"))
    }

    /** aescrypt.com's hello_world.txt: "Hello, World!\n" in version 3 under "apples", by aescrypt_cli 4.0.0.0. */
    private val helloWorldV3 = hex(
        "414553030000" + "1f" + "435245415445445f4259" + "00" + "6165736372797074" + "5f636c6920342e302e302e30" + "0000" +
            "000493e0" + "947021f8eeb32ea44ea823720a912a18" +
            "d5ec63f1417b7737b00c450ce3a6ce1077897895ed48b4567a360462fb242d5c8abc448d47852eeb9dc3b7911f4bf002" +
            "e9ee26bfea2ffc4712d36198855053" + "45f5357363d90b6a2fac2b37d1db8f34f6" +
            "06a2de1e8c662a94c03b15fdf94ace23" +
            "835b909e3fef96a7071411fd72517862cb008cb590a405654ba8d3a718d3a8fa")

    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun file(bytes: ByteArray) = File.createTempFile("aesv3", ".aes").apply { deleteOnExit(); writeBytes(bytes) }

    private fun readAll(src: AesCryptSource): ByteArray = src.open(src.children(src.root()).single()).use { h ->
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(65_537); var off = 0L
        while (true) { val n = h.read(off, buf, buf.size); if (n == 0) break; out.write(buf, 0, n); off += n }
        out.toByteArray()
    }

    /**
     * A version 3 writer for the cases the one published file cannot cover, built the way that
     * file is: only its agreement with [helloWorldV3]'s reading makes it a fair stand-in.
     */
    private fun encryptV3(plain: ByteArray, pw: String = password, iterations: Int = 1000, pad: ByteArray? = null): ByteArray {
        val rnd = java.security.SecureRandom()
        val iv1 = ByteArray(16).also(rnd::nextBytes); val iv0 = ByteArray(16).also(rnd::nextBytes); val key = ByteArray(32).also(rnd::nextBytes)
        val kek = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512")
            .generateSecret(javax.crypto.spec.PBEKeySpec(pw.toCharArray(), iv1, iterations, 256)).encoded
        fun cbc(k: ByteArray, iv: ByteArray, d: ByteArray) = javax.crypto.Cipher.getInstance("AES/CBC/NoPadding").run {
            init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec(k, "AES"), javax.crypto.spec.IvParameterSpec(iv)); doFinal(d)
        }
        fun hmac(k: ByteArray, d: ByteArray) = javax.crypto.Mac.getInstance("HmacSHA256").run { init(javax.crypto.spec.SecretKeySpec(k, "HmacSHA256")); doFinal(d) }
        val enc = cbc(kek, iv1, iv0 + key)
        val n = 16 - plain.size % 16
        val ct = cbc(key, iv0, plain + (pad ?: ByteArray(n) { n.toByte() }))
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf('A'.code.toByte(), 'E'.code.toByte(), 'S'.code.toByte(), 3, 0, 0, 0))
        out.write(java.nio.ByteBuffer.allocate(4).putInt(iterations).array())
        out.write(iv1); out.write(enc); out.write(hmac(kek, enc + byteArrayOf(3))); out.write(ct); out.write(hmac(key, ct))
        return out.toByteArray()
    }

    @Test
    fun `aescrypt_com's version 3 file reads back`() {
        val f = file(helloWorldV3)
        assertEquals(188, f.length())
        open(f, "apples") { src -> assertArrayEquals("Hello, World!\n".toByteArray(), readAll(src)) }
        assertThrows(AesCryptSource.WrongPasswordException::class.java) { open(f, "pears") { } }
    }

    @Test
    fun `version 3, every padding case reads back byte for byte`() {
        for (size in listOf(0, 1, 15, 16, 17, 1_000_003)) {
            val plain = ByteArray(size).also { java.util.Random(size.toLong()).nextBytes(it) }
            open(file(encryptV3(plain))) { src ->
                assertEquals("size $size", size.toLong(), src.children(src.root()).single().size)
                assertArrayEquals("size $size", plain, readAll(src))
            }
        }
    }

    @Test
    fun `version 3, a non-ASCII password is hashed as UTF-8`() {
        val pw = "pässwörd-日本-\uD83D\uDD11"
        open(file(encryptV3(ByteArray(40) { it.toByte() }, pw)), pw) { src -> assertEquals(40, readAll(src).size) }
    }

    @Test
    fun `version 3, random reads at any offset decrypt the right bytes`() {
        val plain = ByteArray(300_007).also { java.util.Random(9).nextBytes(it) }
        open(file(encryptV3(plain))) { src ->
            src.open(src.children(src.root()).single()).use { h ->
                val buf = ByteArray(5000)
                for (off in listOf(299_000L, 0L, 17L, 15L, 16L, 150_001L, 300_006L, 7L)) {
                    val n = h.read(off, buf, 5000)
                    assertEquals("at $off", minOf(5000L, plain.size - off).toInt(), n)
                    assertArrayEquals("at $off", plain.copyOfRange(off.toInt(), off.toInt() + n), buf.copyOf(n))
                }
                assertEquals(0, h.read(plain.size.toLong(), buf, 10))
            }
        }
    }

    @Test
    fun `version 3, an altered ciphertext, header HMAC or version byte serves nothing`() {
        val good = encryptV3(ByteArray(100_000) { 7 })
        val ct = good.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 1).toByte() }
        assertTrue(assertThrows(IOException::class.java) { open(file(ct)) { } }.message!!.contains("HMAC"))
        // The header HMAC sits after "AES", version, reserved, end of extensions, rounds, IV1, 48 bytes.
        val h1 = good.copyOf().also { it[7 + 4 + 16 + 48] = (it[7 + 4 + 16 + 48].toInt() xor 1).toByte() }
        assertThrows(AesCryptSource.WrongPasswordException::class.java) { open(file(h1)) { } }
        // A version 3 file relabelled as version 2 is read with version 2's rules and fails.
        val v2 = good.copyOf().also { it[3] = 2 }
        assertThrows(Exception::class.java) { open(file(v2)) { } }
    }

    @Test
    fun `version 3, damaged padding under a good HMAC is refused`() {
        for (pad in listOf(ByteArray(16), ByteArray(16) { 17 }, ByteArray(16) { if (it == 15) 2 else 9 })) {
            val e = assertThrows(IOException::class.java) { open(file(encryptV3(ByteArray(0), pad = pad))) { } }
            assertTrue(e.message, e.message!!.contains("padding"))
        }
    }

    @Test
    fun `version 3, too many rounds is refused before any are run`() {
        val f = file(encryptV3(ByteArray(10)).also { java.nio.ByteBuffer.wrap(it).putInt(7, AesCryptSource.MAX_ITERATIONS + 1) })
        val e = assertThrows(IOException::class.java) { open(f) { } }
        assertTrue(e.message, e.message!!.contains("rounds"))
        val zero = file(encryptV3(ByteArray(10)).also { java.nio.ByteBuffer.wrap(it).putInt(7, 0) })
        assertThrows(IOException::class.java) { open(zero) { } }
    }

    @Test
    fun `versions other than 2 and 3 are refused with their reason`() {
        val f = encrypt(ByteArray(100))
        for (v in listOf(1, 4)) {
            val bytes = f.readBytes().also { it[3] = v.toByte() }
            assertTrue(assertThrows(IOException::class.java) { open(file(bytes)) { } }.message!!.contains("version $v"))
        }
    }
}
