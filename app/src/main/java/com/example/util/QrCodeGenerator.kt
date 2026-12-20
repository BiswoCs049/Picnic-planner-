package com.example.util

/**
 * Pure-Kotlin ISO-18004 QR Code Matrix Generator (Byte mode, Error Correction Level L, Versions 1..12).
 * Zero external dependencies so Invite QR codes render instantaneously inside Android Compose.
 */
object QrCodeGenerator {
    data class QrMatrix(val size: Int, val modules: Array<BooleanArray>) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is QrMatrix) return false
            if (size != other.size) return false
            return modules.contentDeepEquals(other.modules)
        }

        override fun hashCode(): Int {
            var result = size
            result = 31 * result + modules.contentDeepHashCode()
            return result
        }
    }

    private val expTable = IntArray(256).also { exp ->
        for (i in 0 until 8) exp[i] = 1 shl i
        for (i in 8 until 256) {
            exp[i] = exp[i - 4] xor exp[i - 5] xor exp[i - 6] xor exp[i - 8]
        }
    }

    private val logTable = IntArray(256).also { log ->
        for (i in 0 until 255) log[expTable[i]] = i
    }

    private fun gexp(nIn: Int): Int {
        var n = nIn
        while (n < 0) n += 255
        while (n >= 256) n -= 255
        return expTable[n]
    }

    private fun glog(n: Int): Int {
        require(n >= 1) { "glog($n)" }
        return logTable[n]
    }

    private fun polyMul(a: IntArray, b: IntArray): IntArray {
        val out = IntArray(a.size + b.size - 1)
        for (i in a.indices) {
            for (j in b.indices) {
                out[i + j] = out[i + j] xor gexp(glog(a[i]) + glog(b[j]))
            }
        }
        return out
    }

    private fun polyMod(a: IntArray, b: IntArray): IntArray {
        if (a.size < b.size) return a
        if (a[0] == 0) return polyMod(a.copyOfRange(1, a.size), b)
        val ratio = glog(a[0]) - glog(b[0])
        val next = a.copyOf()
        for (i in b.indices) {
            next[i] = next[i] xor gexp(glog(b[i]) + ratio)
        }
        return polyMod(next.copyOfRange(1, next.size), b)
    }

    private fun rsPoly(ecCount: Int): IntArray {
        var p = intArrayOf(1)
        for (i in 0 until ecCount) {
            p = polyMul(p, intArrayOf(1, gexp(i)))
        }
        return p
    }

    private data class RsBlockSpec(val count: Int, val totalCount: Int, val dataCount: Int)

    // ECC Level L block specs for versions 1..12
    private val rsBlocksL: Map<Int, List<RsBlockSpec>> = mapOf(
        1 to listOf(RsBlockSpec(1, 26, 19)),
        2 to listOf(RsBlockSpec(1, 44, 34)),
        3 to listOf(RsBlockSpec(1, 70, 55)),
        4 to listOf(RsBlockSpec(1, 100, 80)),
        5 to listOf(RsBlockSpec(1, 134, 108)),
        6 to listOf(RsBlockSpec(2, 86, 68)),
        7 to listOf(RsBlockSpec(2, 98, 78)),
        8 to listOf(RsBlockSpec(2, 121, 97)),
        9 to listOf(RsBlockSpec(2, 146, 116)),
        10 to listOf(RsBlockSpec(2, 86, 68), RsBlockSpec(2, 87, 69)),
        11 to listOf(RsBlockSpec(4, 101, 81)),
        12 to listOf(RsBlockSpec(2, 116, 92), RsBlockSpec(2, 117, 93))
    )

    private val alignPos: Map<Int, IntArray> = mapOf(
        1 to intArrayOf(),
        2 to intArrayOf(6, 18),
        3 to intArrayOf(6, 22),
        4 to intArrayOf(6, 26),
        5 to intArrayOf(6, 30),
        6 to intArrayOf(6, 34),
        7 to intArrayOf(6, 22, 38),
        8 to intArrayOf(6, 24, 42),
        9 to intArrayOf(6, 26, 46),
        10 to intArrayOf(6, 28, 50),
        11 to intArrayOf(6, 30, 54),
        12 to intArrayOf(6, 32, 58)
    )

    private class BitBuffer {
        val buf = mutableListOf<Int>()
        var len = 0

        fun put(num: Int, bits: Int) {
            for (i in 0 until bits) {
                putBit(((num ushr (bits - i - 1)) and 1) == 1)
            }
        }

        fun putBit(bit: Boolean) {
            val idx = len / 8
            if (buf.size <= idx) buf.add(0)
            if (bit) buf[idx] = buf[idx] or (0x80 ushr (len % 8))
            len++
        }
    }

    private fun bchTypeInfo(data: Int): Int {
        var d = data shl 10
        while (bchDigit(d) - bchDigit(0x537) >= 0) {
            d = d xor (0x537 shl (bchDigit(d) - bchDigit(0x537)))
        }
        return ((data shl 10) or d) xor 0x5412
    }

    private fun bchTypeNumber(data: Int): Int {
        var d = data shl 12
        while (bchDigit(d) - bchDigit(0x1f25) >= 0) {
            d = d xor (0x1f25 shl (bchDigit(d) - bchDigit(0x1f25)))
        }
        return (data shl 12) or d
    }

    private fun bchDigit(dataIn: Int): Int {
        var data = dataIn
        var digit = 0
        while (data != 0) {
            digit++
            data = data ushr 1
        }
        return digit
    }

    private fun maskFn(pattern: Int, i: Int, j: Int): Boolean = when (pattern) {
        0 -> (i + j) % 2 == 0
        1 -> i % 2 == 0
        2 -> j % 3 == 0
        3 -> (i + j) % 3 == 0
        4 -> ((i / 2) + (j / 3)) % 2 == 0
        5 -> (i * j) % 2 + (i * j) % 3 == 0
        6 -> (((i * j) % 2) + ((i * j) % 3)) % 2 == 0
        else -> (((i * j) % 3) + ((i + j) % 2)) % 2 == 0
    }

    private fun buildBytes(text: String, version: Int): IntArray? {
        val rawBytes = text.toByteArray(Charsets.UTF_8)
        val specs = rsBlocksL[version] ?: return null
        val blocks = mutableListOf<Pair<Int, Int>>()
        for (s in specs) {
            repeat(s.count) {
                blocks.add(s.totalCount to s.dataCount)
            }
        }
        val totalData = blocks.sumOf { it.second }
        val bb = BitBuffer()
        bb.put(4, 4) // Byte mode
        bb.put(rawBytes.size, if (version < 10) 8 else 16)
        for (b in rawBytes) {
            bb.put(b.toInt() and 0xFF, 8)
        }
        if (bb.len > totalData * 8) return null
        if (bb.len + 4 <= totalData * 8) bb.put(0, 4)
        while (bb.len % 8 != 0) bb.putBit(false)
        while (bb.buf.size < totalData) {
            bb.put(0xEC, 8)
            if (bb.buf.size >= totalData) break
            bb.put(0x11, 8)
        }

        var offset = 0
        var maxDc = 0
        var maxEc = 0
        val dcData = Array(blocks.size) { IntArray(0) }
        val ecData = Array(blocks.size) { IntArray(0) }

        for (r in blocks.indices) {
            val dcCount = blocks[r].second
            val ecCount = blocks[r].first - dcCount
            maxDc = maxOf(maxDc, dcCount)
            maxEc = maxOf(maxEc, ecCount)

            val dc = IntArray(dcCount) { idx -> bb.buf[idx + offset] and 0xFF }
            dcData[r] = dc
            offset += dcCount

            val rs = rsPoly(ecCount)
            val rawPoly = IntArray(dcCount + ecCount)
            dc.copyInto(rawPoly, 0)
            val modPoly = polyMod(rawPoly, rs)
            val ec = IntArray(ecCount)
            for (i in 0 until ecCount) {
                val modIndex = i + modPoly.size - ecCount
                ec[i] = if (modIndex >= 0) modPoly[modIndex] else 0
            }
            ecData[r] = ec
        }

        val totalCodewords = blocks.sumOf { it.first }
        val out = IntArray(totalCodewords)
        var idx = 0
        for (i in 0 until maxDc) {
            for (r in blocks.indices) {
                if (i < dcData[r].size) out[idx++] = dcData[r][i]
            }
        }
        for (i in 0 until maxEc) {
            for (r in blocks.indices) {
                if (i < ecData[r].size) out[idx++] = ecData[r][i]
            }
        }
        return out
    }

    fun generate(text: String): QrMatrix? {
        if (text.isEmpty()) return null
        var version = 1
        var bytes: IntArray? = null
        while (version <= 12) {
            bytes = buildBytes(text, version)
            if (bytes != null) break
            version++
        }
        val dataBytes = bytes ?: return null
        val n = version * 4 + 17

        fun createGrid(maskPattern: Int): Array<BooleanArray> {
            val grid = Array(n) { arrayOfNulls<Boolean>(n) }

            fun setFinder(row: Int, col: Int) {
                for (r in -1..7) {
                    if (row + r < 0 || n <= row + r) continue
                    for (c in -1..7) {
                        if (col + c < 0 || n <= col + c) continue
                        grid[row + r][col + c] =
                            (r in 0..6 && (c == 0 || c == 6)) ||
                                (c in 0..6 && (r == 0 || r == 6)) ||
                                (r in 2..4 && c in 2..4)
                    }
                }
            }

            setFinder(0, 0)
            setFinder(n - 7, 0)
            setFinder(0, n - 7)

            for (i in 8 until n - 8) {
                if (grid[i][6] == null) grid[i][6] = i % 2 == 0
                if (grid[6][i] == null) grid[6][i] = i % 2 == 0
            }

            val pos = alignPos[version] ?: intArrayOf()
            for (i in pos.indices) {
                for (j in pos.indices) {
                    val row = pos[i]
                    val col = pos[j]
                    if (grid[row][col] != null) continue
                    for (r in -2..2) {
                        for (c in -2..2) {
                            grid[row + r][col + c] =
                                r == -2 || r == 2 || c == -2 || c == 2 || (r == 0 && c == 0)
                        }
                    }
                }
            }

            grid[n - 8][8] = true

            // Type info (ECC Level L = 01)
            val bits = bchTypeInfo((1 shl 3) or maskPattern)
            for (i in 0 until 15) {
                val mod = ((bits ushr i) and 1) == 1
                when {
                    i < 6 -> grid[i][8] = mod
                    i < 8 -> grid[i + 1][8] = mod
                    else -> grid[n - 15 + i][8] = mod
                }
                when {
                    i < 8 -> grid[8][n - i - 1] = mod
                    i < 9 -> grid[8][15 - i] = mod
                    else -> grid[8][15 - i - 1] = mod
                }
            }

            if (version >= 7) {
                val vBits = bchTypeNumber(version)
                for (i in 0 until 18) {
                    val mod = ((vBits ushr i) and 1) == 1
                    grid[i / 3][i % 3 + n - 11] = mod
                    grid[i % 3 + n - 11][i / 3] = mod
                }
            }

            var inc = -1
            var row = n - 1
            var bitIdx = 7
            var byteIdx = 0
            var col = n - 1
            while (col > 0) {
                if (col == 6) col--
                while (true) {
                    for (c in 0 until 2) {
                        if (grid[row][col - c] == null) {
                            var dark = false
                            if (byteIdx < dataBytes.size) {
                                dark = ((dataBytes[byteIdx] ushr bitIdx) and 1) == 1
                            }
                            if (maskFn(maskPattern, row, col - c)) dark = !dark
                            grid[row][col - c] = dark
                            bitIdx--
                            if (bitIdx == -1) {
                                byteIdx++
                                bitIdx = 7
                            }
                        }
                    }
                    row += inc
                    if (row < 0 || n <= row) {
                        row -= inc
                        inc = -inc
                        break
                    }
                }
                col -= 2
            }

            return Array(n) { r -> BooleanArray(n) { c -> grid[r][c] == true } }
        }

        fun penalty(m: Array<BooleanArray>): Int {
            var lost = 0
            for (c in 0 until n) {
                for (r in 0 until n) {
                    var same = 0
                    val dark = m[r][c]
                    for (dr in -1..1) {
                        if (r + dr !in 0 until n) continue
                        for (dc in -1..1) {
                            if (c + dc !in 0 until n || (dr == 0 && dc == 0)) continue
                            if (dark == m[r + dr][c + dc]) same++
                        }
                    }
                    if (same > 5) lost += 3 + same - 5
                }
            }
            for (r in 0 until n - 1) {
                for (c in 0 until n - 1) {
                    val count =
                        (if (m[r][c]) 1 else 0) +
                            (if (m[r + 1][c]) 1 else 0) +
                            (if (m[r][c + 1]) 1 else 0) +
                            (if (m[r + 1][c + 1]) 1 else 0)
                    if (count == 0 || count == 4) lost += 3
                }
            }
            for (r in 0 until n) {
                for (c in 0 until n - 6) {
                    if (m[r][c] && !m[r][c + 1] && m[r][c + 2] && m[r][c + 3] && m[r][c + 4] && !m[r][c + 5] && m[r][c + 6]) {
                        lost += 40
                    }
                    if (m[c][r] && !m[c + 1][r] && m[c + 2][r] && m[c + 3][r] && m[c + 4][r] && !m[c + 5][r] && m[c + 6][r]) {
                        lost += 40
                    }
                }
            }
            var darkCount = 0
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (m[r][c]) darkCount++
                }
            }
            lost += (kotlin.math.abs((100 * darkCount) / (n * n) - 50) / 5) * 10
            return lost
        }

        var best: Array<BooleanArray>? = null
        var bestScore = Int.MAX_VALUE
        for (pattern in 0 until 8) {
            val candidate = createGrid(pattern)
            val score = penalty(candidate)
            if (score < bestScore) {
                bestScore = score
                best = candidate
            }
        }
        return best?.let { QrMatrix(n, it) }
    }
}
