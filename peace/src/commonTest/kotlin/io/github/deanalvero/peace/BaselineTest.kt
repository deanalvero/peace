package io.github.deanalvero.peace

import io.github.deanalvero.peace.internal.Playback
import io.github.deanalvero.peace.internal.Scalar
import kotlin.test.Test
import kotlin.test.assertEquals

internal class BaselineFixture {
    private val stream = mutableListOf<Byte>()
    val codes = mutableSetOf<Int>()

    private fun octets(vararg values: Int) {
        for (value in values) stream.add(value.toByte())
    }

    private fun word(value: Int) = octets(value ushr 24, value ushr 16, value ushr 8, value)

    private fun emit(operation: Int, vararg args: Int) {
        codes.add(operation)
        octets(operation)
        args.forEach(::word)
    }

    private fun block(operation: Int, vararg args: Int, body: () -> Unit) {
        emit(operation, *args)
        body()
        emit(214)
    }

    private fun ref(id: Int) = Scalar.reference(id).bits
    private val Int.f get() = toFloat().toBits()

    fun build(api: Int): ByteArray {
        stream.clear()
        codes.clear()
        emit(0, 0x048c0001, api - 6, 0, 0)
        resources()
        expressions()
        programs()
        drawing()
        layouts()
        return stream.toByteArray()
    }

    private fun resources() {
        emit(185, 1)
        octets(65)
        emit(102, 60, 1)
        octets(65)
        emit(103, 60)
        emit(80, 61, 12.f)
        emit(137, 61, 1, 1)
        octets(88)
        emit(138, 62, -1)
        emit(140, 63, 0)
        emit(143, 64)
        octets(1)
        emit(148, 65, 0, 2000)
        emit(146, 66, 1, 60)
        emit(147, 0x200001, 2, 0, 1.f)
        emit(145, 67, 1, 1)
        octets(65, 0)
        word(60)
        emit(101, 68, 0x30001, 1, 4, -1)
        emit(167, 69, 1, 1)
        octets(65)
        listOf(68, 0, 0, 0x10001).forEach(::word)
        emit(123, 70, 9, ref(10), 0, 0, ref(11), 0, 0, 2.f, 3.f, ref(16))
        emit(159, 71, 0, 0)
        emit(160, 71, 6, ref(11), 0, 0, 4.f, 8.f, ref(16))
        emit(158, 72, 70, 71, 0)
        emit(175, 73, 70, 71)
        octets(3)
    }

    private fun expressions() {
        emit(81, 74, 3, ref(61), 2.f, ref(0x310003))
        emit(144, 75, 0, 1, 3)
        emit(134, 76, 0, 0, -1, 1.f)
        emit(135, 77, ref(74), 0x30000, 5)
        emit(136, 78, 60, 77)
        emit(150, 0, 10, 79)
        emit(151, 80, 66, 0)
        emit(153, 81, 66, 63)
        emit(154, 82, 67, 60)
        emit(155, 83, 60, 0)
        emit(156, 84, 60)
        emit(170, 85, 60, 6 shl 16)
        emit(171, 86, 68, 0)
        emit(172, 87, 65, 6 shl 16)
        emit(180, 88, 62)
        octets(0, 0)
        emit(186, 89, 0, 16, *IntArray(16) { if (it % 5 == 0) 1.f else 0 })
        emit(187, 90, 0, 3, 12.f, 24.f, ref(0x320008))
        emit(188)
        octets(0, 0)
        listOf(90, 2, 91, 92, 2, 1.f, 1.f).forEach(::word)
    }

    private fun programs() {
        emit(161, 93, 1, 1, 94, 1, 0)
        block(163, 93, 0, 1, 1, 2.f) { emit(46, ref(94), 2.f, 1.f) }
        block(164, 1.f, 0) {
            block(165) { emit(124, 70) }
        }
        block(168, 95, 1, 96) { emit(46, ref(96), 0, 1.f) }
        block(215, 97, 0, 1.f, 2.f) {
            emit(178)
            octets(4)
            word(ref(97))
            word(0)
            emit(166, 95, 1, ref(97))
            emit(214)
        }
        emit(179, 60, ref(61), 0)
    }

    private fun drawing() {
        emit(63, -1)
        emit(64, 1, 60, 0, 0, 10.f, 10.f, 60)
        emit(130)
        emit(38, 70)
        emit(39, 0, 0, 10.f, 10.f)
        emit(40, 2, 4, -1)
        emit(42, 0, 0, 10.f, 10.f)
        emit(43, 60, 0, 1, 0, 1, 2.f, 10.f)
        octets(0)
        emit(44, 68, 0, 0, 10.f, 10.f, 60)
        emit(47, 0, 0, 10.f, 10.f)
        emit(48, 60, 69, 0, 1, 2.f, 10.f)
        emit(51, 0, 0, 10.f, 10.f, 2.f, 2.f)
        emit(52, 0, 0, 10.f, 10.f, 0, 90.f)
        emit(53, 60, 70, 0, 0)
        emit(56, 0, 0, 10.f, 10.f)
        emit(66, 68, 0, 0, 1, 1, 0, 0, 10, 10, 60)
        emit(125, 70, 71, 0, 0, 1.f)
        emit(126, 1.f, 1.f, 0, 0)
        emit(127, 0, 1.f)
        emit(128, 0, 1.f)
        emit(129, 30.f, 0, 0)
        emit(131)
        emit(133, 60, 15.f, 15.f, 0, 0, 0)
        emit(149, 68, 0, 0, 1.f, 1.f, 0, 0, 10.f, 10.f, 5, 1.f, 60)
        emit(152, 0, 0, 10.f, 10.f, 0, 90.f)
    }

    private fun layouts() {
        block(2, 0, 9, 1.f, 1.f) { emit(124, 70) }
        block(200, 10) {
            block(204, 11, -1, 1, 4, 0) {
                emit(14, -1, 0, 0, 300.f, 1, 1, 1)
                emit(16, 1, 1.f)
                emit(67, 1, 1.f)
                emit(54, 1.f, 1.f, 1.f, 1.f)
                emit(55, 0, 0, 0, 0, 0, 0, 0, 1.f, 0)
                emit(58, 1.f, 1.f, 1.f, 1.f)
                emit(107, 0, 0, 0, 0, 1.f, 1.f, 0, 0, 0, 1.f, 0)
                emit(108)
                emit(157, 98, 0, 0, 10.f, Float.NaN.toBits(), 0, 1, ref(13), 1 shl 16, 0)
                emit(174)
                block(173) { emit(139) }
                emit(211, 64)
                emit(221, 0, 0)
                emit(223, 0)
                emit(224, 1, 1024, 1.f)
                block(226, 0, 0, 0, 0) {}
                emit(228, 1, 0, 0, 0, 0, 10.f)
                emit(229)
                emit(231, 0, 100.f)
                emit(232, 0, 100.f)
                emit(235, 0, 1.f)
                emit(250, 60)
                octets(0)
                word(0)
                word(0)
                octets(2, 1, 1)
                actions()
                block(201, 12) {
                    block(202, 13, -1, 2, 2) {}
                    block(203, 14, -1, 1, 2, 0) {}
                    block(205, 15, -1) {
                        block(201, 24) { block(207, 16) { emit(124, 70) } }
                    }
                    block(208, 17, -1, 60, -1, 14.f, 0, 400.f, 1, 1, 3, 1) {}
                    block(217, 18, -1, 2, 2, 63) {}
                    block(176, 19, -1, 2, 2) {}
                    block(230, 20, -1, 1, 2, 0) {}
                    block(233, 21, -1, 1, 4, 0) {}
                    block(234, 22, -1, 68, 0, 1.f) {}
                }
            }
        }
    }

    private fun actions() {
        block(59) {
            emit(177, 1)
            emit(209, 7)
            emit(210, 60, -1, -1)
            emit(212, 63, 1)
            emit(213, 60, 78)
            emit(216, 7, 60)
            emit(218, 0, 63, 0, 75)
            emit(222, 61, 1.f)
            emit(227, 61, 74)
            block(236) { emit(209, 1) }
        }
        block(219) { emit(209, 2) }
        block(220) { emit(209, 3) }
        block(225) { emit(209, 4) }
    }
}

class BaselineTest {
    @Test
    fun apiSevenAndEightReadEveryBaselineOpcode() {
        for (api in 7..8) {
            val fixture = BaselineFixture()
            val player = Playback(CoreDocument.decode(fixture.build(api)))
            assertEquals(126, fixture.codes.size)
            assertEquals(api, player.document.apiLevel)
            assertEquals(0, player.document.profiles)
            assertEquals("A", player.text(82))
            assertEquals(24f, player.number(Scalar.reference(74)))
            assertEquals(13f, player.number(Scalar.reference(91)))
            assertEquals(25f, player.number(Scalar.reference(92)))
            assertEquals(9, player.scene.root.children.last().content.children.single().content.children.size)
        }
    }
}
