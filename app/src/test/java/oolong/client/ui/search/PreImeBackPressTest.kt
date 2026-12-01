package oolong.client.ui.search

import android.view.KeyEvent
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class PreImeBackPressTest {
    @Test
    fun `a full back press exits once on release`() {
        val press = PreImeBackPress()
        var exits = 0
        assertTrue(press.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)) { exits++ })
        assertEquals(0, exits)
        assertTrue(press.onKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 1)) { exits++ })
        assertTrue(press.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)) { exits++ })
        assertEquals(1, exits)
    }

    @Test
    fun `a cancelled back press is consumed without exiting`() {
        val press = PreImeBackPress()
        var exits = 0
        press.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)) { exits++ }
        val cancelled = KeyEvent.changeFlags(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK), KeyEvent.FLAG_CANCELED)
        assertTrue(press.onKeyEvent(cancelled) { exits++ })
        assertEquals(0, exits)
    }

    @Test
    fun `an unmatched release and other keys are left alone`() {
        val press = PreImeBackPress()
        var exits = 0
        assertFalse(press.onKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)) { exits++ })
        assertFalse(press.onKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)) { exits++ })
        assertEquals(0, exits)
    }
}
