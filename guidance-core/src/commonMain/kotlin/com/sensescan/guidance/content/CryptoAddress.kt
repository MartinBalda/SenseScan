package com.sensescan.guidance.content

/** A network whose payment links SenseScan reads, with its coin's ticker. */
enum class CryptoNetwork(val ticker: String) {
    BITCOIN("BTC"),
    LITECOIN("LTC"),
    DOGECOIN("DOGE"),
    ETHEREUM("ETH"),
    SOLANA("SOL"),
}

/** What a crypto link asks for: a plain payment, a token transfer, an approval that lets a contract move the user's tokens, any other contract call, or a payment a website builds. */
enum class CryptoRequest { PAYMENT, TOKEN_TRANSFER, CONTRACT_AUTHORIZATION, CONTRACT_CALL, TRANSACTION_REQUEST }

/**
 * True when [address] is well formed for [network] and its check digits match: Base58Check with the
 * network's version bytes, Bech32 (witness v0) or Bech32m (v1 and later) with its human-readable part,
 * EIP-55 for a mixed-case Ethereum address, or Base58 for exactly 32 bytes on Solana (which has no
 * check digits). This catches a mistyped or damaged address; it says nothing about who owns it.
 */
fun isValidCryptoAddress(network: CryptoNetwork, address: String): Boolean = when (network) {
    CryptoNetwork.BITCOIN -> isBase58Check(address, setOf(0x00, 0x05)) || isSegwit(address, "bc")
    CryptoNetwork.LITECOIN -> isBase58Check(address, setOf(0x30, 0x32, 0x05)) || isSegwit(address, "ltc")
    CryptoNetwork.DOGECOIN -> isBase58Check(address, setOf(0x1E, 0x16))
    CryptoNetwork.ETHEREUM -> isEthereumAddress(address)
    CryptoNetwork.SOLANA -> base58Decode(address)?.size == 32
}

private fun isBase58Check(address: String, versions: Set<Int>): Boolean {
    val bytes = base58Decode(address) ?: return false
    if (bytes.size != 25) return false
    val body = bytes.copyOfRange(0, 21)
    val checksum = sha256(sha256(body)).copyOfRange(0, 4)
    return checksum.contentEquals(bytes.copyOfRange(21, 25)) && (bytes[0].toInt() and 0xFF) in versions
}

private const val BECH32_CHARSET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
private val BECH32_GENERATOR = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)
private const val BECH32_CONST = 1
private const val BECH32M_CONST = 0x2bc830a3

private fun bech32Polymod(values: IntArray): Int {
    var check = 1
    for (value in values) {
        val top = check ushr 25
        check = ((check and 0x1ffffff) shl 5) xor value
        for (i in 0 until 5) if ((top ushr i) and 1 == 1) check = check xor BECH32_GENERATOR[i]
    }
    return check
}

/** A segwit address (BIP173 v0, BIP350 v1+) whose human-readable part is [hrp], with a matching checksum and program. */
private fun isSegwit(address: String, hrp: String): Boolean {
    if (address.length > 90 || (address != address.lowercase() && address != address.uppercase())) return false
    val lower = address.lowercase()
    val separator = lower.lastIndexOf('1')
    if (separator < 1 || lower.substring(0, separator) != hrp || lower.length - separator - 1 < 7) return false
    val data = lower.substring(separator + 1).map { BECH32_CHARSET.indexOf(it) }
    if (data.any { it < 0 }) return false
    val expanded = hrp.map { it.code ushr 5 } + 0 + hrp.map { it.code and 31 }
    val constant = bech32Polymod((expanded + data).toIntArray())
    val version = data[0]
    if (version > 16) return false
    if (constant != if (version == 0) BECH32_CONST else BECH32M_CONST) return false
    val program = convertBits(data.subList(1, data.size - 6)) ?: return false
    if (program.size !in 2..40) return false
    return version != 0 || program.size == 20 || program.size == 32
}

/** 5-bit groups to bytes, refusing non-zero padding (BIP173). */
private fun convertBits(groups: List<Int>): ByteArray? {
    var accumulator = 0
    var bits = 0
    val out = ArrayList<Byte>()
    for (value in groups) {
        accumulator = (accumulator shl 5) or value
        bits += 5
        while (bits >= 8) {
            bits -= 8
            out.add(((accumulator ushr bits) and 0xFF).toByte())
        }
    }
    if (bits >= 5 || ((accumulator shl (8 - bits)) and 0xFF) != 0) return null
    return out.toByteArray()
}

private val ETHEREUM_ADDRESS = Regex("0x[0-9a-fA-F]{40}")

/** `0x` and 40 hex digits; a mixed-case address must also match its EIP-55 checksum. */
private fun isEthereumAddress(address: String): Boolean {
    if (!ETHEREUM_ADDRESS.matches(address)) return false
    val hex = address.substring(2)
    if (hex == hex.lowercase() || hex == hex.uppercase()) return true
    val hash = keccak256(hex.lowercase().encodeToByteArray())
    return hex.indices.all { i ->
        val c = hex[i]
        if (c.isDigit()) return@all true
        val nibble = (hash[i / 2].toInt() ushr (if (i % 2 == 0) 4 else 0)) and 0xF
        if (nibble >= 8) c.isUpperCase() else c.isLowerCase()
    }
}

private val KECCAK_ROUND_CONSTANTS = listOf(
    0x0000000000000001uL, 0x0000000000008082uL, 0x800000000000808AuL, 0x8000000080008000uL,
    0x000000000000808BuL, 0x0000000080000001uL, 0x8000000080008081uL, 0x8000000000008009uL,
    0x000000000000008AuL, 0x0000000000000088uL, 0x0000000080008009uL, 0x000000008000000AuL,
    0x000000008000808BuL, 0x800000000000008BuL, 0x8000000000008089uL, 0x8000000000008003uL,
    0x8000000000008002uL, 0x8000000000000080uL, 0x000000000000800AuL, 0x800000008000000AuL,
    0x8000000080008081uL, 0x8000000000008080uL, 0x0000000080000001uL, 0x8000000080008008uL,
).map { it.toLong() }

private val KECCAK_ROTATIONS = intArrayOf(
    0, 1, 62, 28, 27,
    36, 44, 6, 55, 20,
    3, 10, 43, 25, 39,
    41, 45, 15, 21, 8,
    18, 2, 61, 56, 14,
)

/** Keccak-256 as Ethereum uses it (the original 0x01 padding, not SHA3-256's 0x06). */
internal fun keccak256(input: ByteArray): ByteArray {
    val rate = 136
    val padded = ByteArray(((input.size / rate) + 1) * rate)
    input.copyInto(padded)
    padded[input.size] = (padded[input.size].toInt() xor 0x01).toByte()
    padded[padded.size - 1] = (padded[padded.size - 1].toInt() xor 0x80).toByte()
    val state = LongArray(25)
    for (block in 0 until padded.size / rate) {
        for (lane in 0 until rate / 8) {
            var value = 0L
            for (b in 0 until 8) value = value or ((padded[block * rate + lane * 8 + b].toLong() and 0xFF) shl (8 * b))
            state[lane] = state[lane] xor value
        }
        keccakF(state)
    }
    return ByteArray(32) { i -> (state[i / 8] ushr (8 * (i % 8))).toByte() }
}

private fun keccakF(a: LongArray) {
    val c = LongArray(5)
    val b = LongArray(25)
    for (round in 0 until 24) {
        for (x in 0 until 5) c[x] = a[x] xor a[x + 5] xor a[x + 10] xor a[x + 15] xor a[x + 20]
        for (x in 0 until 5) {
            val d = c[(x + 4) % 5] xor c[(x + 1) % 5].rotateLeft(1)
            for (y in 0 until 5) a[x + 5 * y] = a[x + 5 * y] xor d
        }
        for (x in 0 until 5) {
            for (y in 0 until 5) {
                b[y + 5 * ((2 * x + 3 * y) % 5)] = a[x + 5 * y].rotateLeft(KECCAK_ROTATIONS[x + 5 * y])
            }
        }
        for (x in 0 until 5) {
            for (y in 0 until 5) {
                a[x + 5 * y] = b[x + 5 * y] xor (b[(x + 1) % 5 + 5 * y].inv() and b[(x + 2) % 5 + 5 * y])
            }
        }
        a[0] = a[0] xor KECCAK_ROUND_CONSTANTS[round]
    }
}
