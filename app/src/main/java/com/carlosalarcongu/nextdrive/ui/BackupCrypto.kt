package com.carlosalarcongu.nextdrive.ui

import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal class WrongPasswordException : IOException("Contraseña incorrecta")

/**
 * Cifrado de la copia con contraseña: AES-256-GCM por bloques de 1 MB (así no hay que tener el archivo entero en
 * memoria) y clave derivada con PBKDF2. Cada bloque lleva su número y si es el último, de modo que no se puede
 * recortar, repetir ni reordenar el archivo sin que se note.
 */
internal object BackupCrypto {
    val MAGIC = "NDBACKUP1".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS = 600_000
    private const val CHUNK = 1 shl 20
    private const val TAG = 16
    private const val PREFIX = 7

    private fun key(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(chars, salt, iterations, 256)).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, n: Int, last: Boolean, header: ByteArray): Cipher {
        val nonce = ByteBuffer.allocate(12).put(prefix).putInt(n).put(if (last) 1 else 0).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(TAG * 8, nonce)); updateAAD(header) }
    }

    fun encrypt(out: OutputStream, password: String): OutputStream {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes); val prefix = ByteArray(PREFIX).also(random::nextBytes)
        val header = ByteBuffer.allocate(MAGIC.size + 4 + 16 + PREFIX).put(MAGIC).putInt(ITERATIONS).put(salt).put(prefix).array()
        val key = key(password, salt, ITERATIONS)
        out.write(header)
        // Bloque 0, vacío: solo sirve para saber si la contraseña es buena
        out.write(cipher(Cipher.ENCRYPT_MODE, key, prefix, 0, false, header).doFinal())
        return object : OutputStream() {
            private val buf = ByteArray(CHUNK); private var used = 0; private var n = 1; private var closed = false
            private fun flushChunk(last: Boolean) { out.write(cipher(Cipher.ENCRYPT_MODE, key, prefix, n++, last, header).doFinal(buf, 0, used)); used = 0 }
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, off: Int, len: Int) {
                var o = off; var left = len
                while (left > 0) {
                    if (used == CHUNK) flushChunk(false)
                    val k = minOf(left, CHUNK - used)
                    System.arraycopy(b, o, buf, used, k); used += k; o += k; left -= k
                }
            }
            override fun flush() = out.flush()
            override fun close() { if (!closed) { closed = true; flushChunk(true); out.close() } }
        }
    }

    /** [input] empieza justo en la cabecera. Lanza [WrongPasswordException] si la contraseña no es la suya. */
    fun decrypt(input: InputStream, password: String): InputStream {
        val source = DataInputStream(input)
        val header = ByteArray(MAGIC.size + 4 + 16 + PREFIX).also(source::readFully)
        val b = ByteBuffer.wrap(header); val magic = ByteArray(MAGIC.size).also { b.get(it) }
        if (!magic.contentEquals(MAGIC)) throw IOException("No es una copia cifrada")
        val iterations = b.int; if (iterations !in 1..5_000_000) throw IOException("Cabecera dañada")
        val salt = ByteArray(16).also { b.get(it) }; val prefix = ByteArray(PREFIX).also { b.get(it) }
        val key = key(password, salt, iterations)
        val check = ByteArray(TAG).also(source::readFully)
        try { cipher(Cipher.DECRYPT_MODE, key, prefix, 0, false, header).doFinal(check) } catch (e: AEADBadTagException) { throw WrongPasswordException() }
        return object : InputStream() {
            private val raw = ByteArray(CHUNK + TAG + 1); private var carried = 0
            private var plain = ByteArray(0); private var pos = 0; private var n = 1; private var done = false
            // Se lee un byte de más para saber si queda otro bloque
            private fun next(): Boolean {
                if (done) return false
                var have = carried
                while (have < raw.size) { val r = source.read(raw, have, raw.size - have); if (r < 0) break; have += r }
                val last = have < raw.size
                val size = if (last) have else raw.size - 1
                plain = try { cipher(Cipher.DECRYPT_MODE, key, prefix, n, last, header).doFinal(raw, 0, size) } catch (e: java.security.GeneralSecurityException) { throw IOException("Copia dañada", e) }
                if (last) done = true else { raw[0] = raw[raw.size - 1]; carried = 1 }
                n++; pos = 0
                return true
            }
            override fun read(): Int { val one = ByteArray(1); return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (len == 0) return 0
                while (pos == plain.size) if (!next()) return -1
                val k = minOf(len, plain.size - pos)
                System.arraycopy(plain, pos, b, off, k); pos += k
                return k
            }
            override fun close() = source.close()
        }
    }
}
