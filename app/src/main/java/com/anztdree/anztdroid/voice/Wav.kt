package com.anztdree.anztdroid.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder

object Wav {
    const val RATE = 16_000
    private const val HEADER = 44 // 标准头长度,写法见 [Pcm16.wav]

    fun encode(pcm16: ShortArray, rate: Int = RATE): ByteArray = Pcm16.wav(Pcm16.toBytes(pcm16), rate)

    /**
     */
    fun decode(wav: ByteArray): ShortArray {
        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        val end = wav.size.toLong()
        var start = HEADER.toLong()
        var stop = end
        var off = 12L
        while (off + 8 <= end) {
            val id = String(wav, off.toInt(), 4, Charsets.US_ASCII)
            val len = buf.getInt(off.toInt() + 4).toLong() and 0xFFFF_FFFFL
            if (id == "data") {
                start = off + 8
                stop = if (start + len > end) end else start + len
                break
            }
            off += 8 + len + (len and 1)
        }
        if (start >= stop) return ShortArray(0)
        return Pcm16.toSamples(wav.copyOfRange(start.toInt(), stop.toInt()))
    }

    fun silence(ms: Int, rate: Int = RATE): ByteArray = encode(ShortArray(rate * ms / 1000), rate)
}
