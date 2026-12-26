package com.daydreaminger.mediaapp.playback

import com.daydreaminger.mediaapp.playback.QueueNavigator.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 队列边界穷举。
 *
 * 这类逻辑用模拟器点按钮验证是不可靠的（要点到边界得先造 3 首以上的歌、还要点到最后一首），
 * 而写成纯函数后，空队列/首曲/末曲/越界四种情况几行就能覆盖。
 */
class QueueNavigatorTest {

    @Test
    fun `empty queue has no next and no previous`() {
        assertNull(QueueNavigator.next(currentIndex = 0, size = 0, repeat = RepeatMode.ALL))
        assertNull(QueueNavigator.previous(currentIndex = 0, size = 0, repeat = RepeatMode.ALL))
    }

    @Test
    fun `next advances inside the queue`() {
        assertEquals(2, QueueNavigator.next(1, 5, RepeatMode.OFF))
        assertEquals(2, QueueNavigator.next(1, 5, RepeatMode.ALL))
    }

    @Test
    fun `next stops at the last item when repeat is off`() {
        assertNull(QueueNavigator.next(currentIndex = 4, size = 5, repeat = RepeatMode.OFF))
    }

    @Test
    fun `next wraps to the first item when repeat is all`() {
        assertEquals(0, QueueNavigator.next(currentIndex = 4, size = 5, repeat = RepeatMode.ALL))
    }

    @Test
    fun `next stays on the same item when repeat is one`() {
        assertEquals(2, QueueNavigator.next(currentIndex = 2, size = 5, repeat = RepeatMode.ONE))
    }

    @Test
    fun `previous stops at the first item when repeat is off`() {
        assertNull(QueueNavigator.previous(currentIndex = 0, size = 5, repeat = RepeatMode.OFF))
    }

    @Test
    fun `previous wraps to the last item when repeat is all`() {
        assertEquals(4, QueueNavigator.previous(currentIndex = 0, size = 5, repeat = RepeatMode.ALL))
    }

    @Test
    fun `single item queue never dead-ends when repeat is all`() {
        assertEquals(0, QueueNavigator.next(0, 1, RepeatMode.ALL))
        assertEquals(0, QueueNavigator.previous(0, 1, RepeatMode.ALL))
    }

    @Test
    fun `out of range index is clamped instead of returning a bogus index`() {
        // 服务端索引与界面快照可能短暂不同步（切歌瞬间），此时不能算出 -1 或 size 这种非法下标
        assertNull(QueueNavigator.next(currentIndex = 99, size = 5, repeat = RepeatMode.OFF))
        assertNull(QueueNavigator.previous(currentIndex = -3, size = 5, repeat = RepeatMode.OFF))
        assertEquals(4, QueueNavigator.previous(currentIndex = -3, size = 5, repeat = RepeatMode.ALL))
    }

    @Test
    fun `repeat mode cycles off to all to one and back`() {
        assertEquals(RepeatMode.ALL, QueueNavigator.nextRepeatMode(RepeatMode.OFF))
        assertEquals(RepeatMode.ONE, QueueNavigator.nextRepeatMode(RepeatMode.ALL))
        assertEquals(RepeatMode.OFF, QueueNavigator.nextRepeatMode(RepeatMode.ONE))
    }
}
