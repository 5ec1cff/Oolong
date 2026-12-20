package oolong.client.ui.designsystem

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PostMenuLayoutTest {
    private val safe = IntRect(12, 36, 388, 788)

    private fun layout(x: Int, y: Int, element: IntSize = IntSize(120, 100), post: IntSize = IntSize(190, 300)) =
        layoutPostMenus(safe, IntOffset(x, y), element, post, fingerGap = 20, menuGap = 12, rowHeight = 56)

    @Test
    fun `the narrow menu centers on the finger and the wide menu follows its left edge`() {
        val menus = layout(200, 400)
        assertEquals(IntRect(140, 420, 260, 520), menus.element)
        assertEquals(IntRect(140, 80, 330, 380), menus.post)
        assertFalse(menus.elementAbove)
        assertTrue(menus.postAbove)
    }

    @Test
    fun `at either margin the wider menu aligns to the edge that fits`() {
        val left = layout(0, 100)
        assertEquals(safe.left, left.element.left)
        assertEquals(safe.left, left.post.left)
        val right = layout(395, 400, element = IntSize(220, 100))
        assertEquals(safe.right, right.post.right)
        assertEquals(safe.right, right.element.right)
        val inside = layout(300, 400)
        assertEquals(360, inside.element.right)
        assertEquals(360, inside.post.right)
    }

    @Test
    fun `a post that fits exactly goes opposite and one pixel less room puts it on the same side`() {
        val opposite = layout(200, 356)
        assertEquals(safe.top, opposite.post.top)
        val together = layout(200, 355)
        assertEquals(together.element.bottom + 12, together.post.top)
        assertFalse(together.postAbove)
    }

    @Test
    fun `element goes above only when it no longer fits below`() {
        assertFalse(layout(200, 668).elementAbove)
        val menus = layout(200, 669)
        assertTrue(menus.elementAbove && menus.postAbove)
        assertEquals(649, menus.element.bottom)
        assertEquals(menus.element.top - 12, menus.post.bottom)
        val small = layout(200, 669, post = IntSize(160, 80))
        assertTrue(small.elementAbove)
        assertFalse(small.postAbove)
        assertEquals(689, small.post.top)
    }

    @Test
    fun `a long post scrolls in the remaining space without moving the element`() {
        val menus = layout(200, 400, post = IntSize(190, 900))
        assertEquals(IntRect(140, 420, 260, 520), menus.element)
        assertEquals(IntRect(140, 532, 330, safe.bottom), menus.post)
    }

    @Test
    fun `short windows leave room for both menus to scroll inside the safe bounds`() {
        val menus = layoutPostMenus(
            IntRect(12, 24, 388, 212), IntOffset(280, 100),
            IntSize(120, 144), IntSize(190, 300), fingerGap = 20, menuGap = 12, rowHeight = 56,
        )
        assertEquals(24, menus.post.top)
        assertEquals(56, menus.post.height)
        assertEquals(12, menus.element.top - menus.post.bottom)
        assertEquals(56, menus.element.height)
        assertTrue(menus.element.bottom <= 212)
    }
}
