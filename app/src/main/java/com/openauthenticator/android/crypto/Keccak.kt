package com.openauthenticator.android.crypto

internal object Keccak {
    private val RC = longArrayOf(
        0x0000000000000001uL.toLong(), 0x0000000000008082uL.toLong(), 0x800000000000808AuL.toLong(), 0x8000000080008000uL.toLong(),
        0x000000000000808BuL.toLong(), 0x0000000080000001uL.toLong(), 0x8000000080008081uL.toLong(), 0x8000000000008009uL.toLong(),
        0x000000000000008AuL.toLong(), 0x0000000000000088uL.toLong(), 0x0000000080008009uL.toLong(), 0x000000008000000AuL.toLong(),
        0x000000008000808BuL.toLong(), 0x800000000000008BuL.toLong(), 0x8000000000008089uL.toLong(), 0x8000000000008003uL.toLong(),
        0x8000000000008002uL.toLong(), 0x8000000000000080uL.toLong(), 0x000000000000800AuL.toLong(), 0x800000008000000AuL.toLong(),
        0x8000000080008081uL.toLong(), 0x8000000000008080uL.toLong(), 0x0000000080000001uL.toLong(), 0x8000000080008008uL.toLong()
    )
    private val PILN = intArrayOf(10, 7, 11, 17, 18, 3, 5, 16, 8, 21, 24, 4, 15, 23, 19, 13, 12, 2, 20, 14, 22, 9, 6, 1)
    private val ROTC = intArrayOf(1, 3, 6, 10, 15, 21, 28, 36, 45, 55, 2, 14, 27, 41, 56, 8, 25, 43, 62, 18, 39, 61, 20, 44)

    private const val RATE = 136

    fun sha3_256(input: ByteArray): ByteArray {
        val state = LongArray(25)
        var offset = 0
        while (input.size - offset >= RATE) {
            for (i in 0 until RATE / 8) {
                state[i] = state[i] xor readLongLe(input, offset + i * 8)
            }
            keccakF(state)
            offset += RATE
        }
        val block = ByteArray(RATE)
        val remaining = input.size - offset
        System.arraycopy(input, offset, block, 0, remaining)
        block[remaining] = 0x06.toByte()
        block[RATE - 1] = (block[RATE - 1].toInt() or 0x80).toByte()
        for (i in 0 until RATE / 8) {
            state[i] = state[i] xor readLongLe(block, i * 8)
        }
        keccakF(state)
        val out = ByteArray(32)
        for (i in 0 until 4) {
            writeLongLe(out, i * 8, state[i])
        }
        return out
    }

    fun hmacSha3_256(key: ByteArray, message: ByteArray): ByteArray {
        var normalizedKey = key
        if (normalizedKey.size > RATE) {
            normalizedKey = sha3_256(normalizedKey)
        }
        val paddedKey = normalizedKey.copyOf(RATE)
        val inner = ByteArray(RATE + message.size)
        for (i in 0 until RATE) {
            inner[i] = (paddedKey[i].toInt() xor 0x36).toByte()
        }
        System.arraycopy(message, 0, inner, RATE, message.size)
        val innerHash = sha3_256(inner)
        val outer = ByteArray(RATE + innerHash.size)
        for (i in 0 until RATE) {
            outer[i] = (paddedKey[i].toInt() xor 0x5c).toByte()
        }
        System.arraycopy(innerHash, 0, outer, RATE, innerHash.size)
        return sha3_256(outer)
    }

    private fun keccakF(st: LongArray) {
        val bc = LongArray(5)
        for (round in 0 until 24) {
            for (i in 0 until 5) {
                bc[i] = st[i] xor st[i + 5] xor st[i + 10] xor st[i + 15] xor st[i + 20]
            }
            for (i in 0 until 5) {
                val t = bc[(i + 4) % 5] xor rotl(bc[(i + 1) % 5], 1)
                var j = 0
                while (j < 25) {
                    st[j + i] = st[j + i] xor t
                    j += 5
                }
            }
            var t = st[1]
            for (i in 0 until 24) {
                val j = PILN[i]
                bc[0] = st[j]
                st[j] = rotl(t, ROTC[i])
                t = bc[0]
            }
            var j = 0
            while (j < 25) {
                for (i in 0 until 5) {
                    bc[i] = st[j + i]
                }
                for (i in 0 until 5) {
                    st[j + i] = st[j + i] xor (bc[(i + 1) % 5].inv() and bc[(i + 2) % 5])
                }
                j += 5
            }
            st[0] = st[0] xor RC[round]
        }
    }

    private fun rotl(value: Long, bits: Int): Long = (value shl bits) or (value ushr (64 - bits))

    private fun readLongLe(data: ByteArray, offset: Int): Long {
        var result = 0L
        for (i in 0 until 8) {
            result = result or ((data[offset + i].toLong() and 0xffL) shl (8 * i))
        }
        return result
    }

    private fun writeLongLe(data: ByteArray, offset: Int, value: Long) {
        for (i in 0 until 8) {
            data[offset + i] = ((value ushr (8 * i)) and 0xffL).toByte()
        }
    }
}
