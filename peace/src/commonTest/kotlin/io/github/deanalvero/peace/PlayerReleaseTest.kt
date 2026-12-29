package io.github.deanalvero.peace

import io.github.deanalvero.peace.core.Op
import io.github.deanalvero.peace.core.Protocol
import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerReleaseTest {
    private fun operation(op: Op, vararg values: Int): ByteArray {
        val fields = ByteArray(values.size * 4) { i ->
            (values[i / 4] ushr (24 - (i % 4) * 8)).toByte()
        }
        return byteArrayOf(op.code.toByte()) + fields
    }

    @Test
    fun preflightDoesNotPromiseAnInvalidDefaultPlayerSize() {
        val header = operation(Op.Header, Protocol.HeaderMagic, 2, 0, 2, 0x00050004, -1, 0x00060004, 80)
        val document = header + operation(Op.Root, 1) + operation(Op.End)
        assertFalse(CoreDocument.preflight(document).canPlay)
    }

    @Test
    fun referencesMustRoundTripOrBeRejected() {
        val requested = 0x400001
        val bits = try {
            Protocol.reference(requested)
        } catch (_: IllegalArgumentException) {
            return
        }
        assertEquals(requested, Scalar(bits).variable)
    }

    @Test
    fun uniformScaleAfterQuarterTurnPreservesTheScaleFactor() {
        val header = operation(Op.Header, Protocol.HeaderMagic, 2, 0, 1, 0x000e0004, 0x201)
        val transform = operation(
            Op.MatrixExpression, 71, 0, 5,
            90f.toBits(), Scalar.reference(0x320004).bits,
            2f.toBits(), 2f.toBits(), Scalar.reference(0x32000d).bits
        )
        val playback = Playback(CoreDocument.decode(header + transform))
        val matrix = playback.value(71) as FloatArray

        assertEquals(2f, matrix[4], 0.001f)
    }

    @Test
    fun legacyAndPropertyHeaderDimensionsShareBoundaries() {
        fun legacy(w: Int, h: Int) = operation(Op.Header, 1, 0, 0, w, h, 0, 0)
        assertFalse(CoreDocument.preflight(legacy(1, -1)).canPlay)
        assertFalse(CoreDocument.preflight(legacy(-1, 1)).canPlay)
        assertFalse(CoreDocument.preflight(legacy(1, Protocol.MaxDimension + 1)).canPlay)
        assertTrue(CoreDocument.preflight(legacy(Protocol.MaxDimension, 0)).canPlay)
        assertEquals(Protocol.MaxReference, Scalar(Protocol.reference(Protocol.MaxReference)).variable)
    }
}
