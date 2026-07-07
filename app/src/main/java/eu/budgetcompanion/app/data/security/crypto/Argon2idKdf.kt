package eu.budgetcompanion.app.data.security.crypto

import eu.budgetcompanion.app.domain.security.Kdf
import java.nio.charset.StandardCharsets
import java.util.Arrays
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

/** Argon2id KDF with memory-hard, mobile-appropriate parameters. */
class Argon2idKdf : Kdf {

    override fun deriveKey(pin: CharArray, salt: ByteArray, keyLengthBytes: Int): ByteArray {
        val pinBytes = charsToUtf8Bytes(pin)
        try {
            val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(MEMORY_AS_KB)
                .withIterations(ITERATIONS)
                .withParallelism(PARALLELISM)
                .withSalt(salt)
                .build()

            val generator = Argon2BytesGenerator()
            generator.init(params)

            val out = ByteArray(keyLengthBytes)
            generator.generateBytes(pinBytes, out)
            return out
        } finally {
            Arrays.fill(pinBytes, 0)
        }
    }

    private fun charsToUtf8Bytes(chars: CharArray): ByteArray {
        val byteBuffer = StandardCharsets.UTF_8.encode(java.nio.CharBuffer.wrap(chars))
        val bytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(bytes)
        // The encoder's heap-backed buffer holds a plaintext copy of the PIN; wipe it too.
        if (byteBuffer.hasArray()) Arrays.fill(byteBuffer.array(), 0)
        return bytes
    }

    private companion object {
        const val MEMORY_AS_KB = 19456
        const val ITERATIONS = 2
        const val PARALLELISM = 1
    }
}
