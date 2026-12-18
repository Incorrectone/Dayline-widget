package dev.daybrief.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class LockLookTest {
    private val home = Settings(background = Background.GLASS, glassStyle = GlassStyle.LIQUID, glassAmount = 0.7f)

    @Test fun sharedLockScreenUsesTheHomeLook() {
        assertSame(home, home.lockLook())
    }

    @Test fun separatingStartsFromTheHomeLook() {
        val split = home.withLockLook(home)
        assertFalse(split.lockSameAsHome)
        assertEquals(Background.GLASS, split.lockLook().background)
        assertEquals(GlassStyle.LIQUID, split.lockLook().glassStyle)
        assertEquals(0.7f, split.lockLook().glassAmount, 0f)
    }

    @Test fun lockEditsLeaveTheHomeLookAlone() {
        val split = home.withLockLook(home)
        val edited = split.withLockLook(split.lockLook().copy(background = Background.TRANSPARENT))
        assertEquals(Background.TRANSPARENT, edited.lockLook().background)
        assertEquals(Background.GLASS, edited.background)
        assertEquals(GlassStyle.LIQUID, edited.glassStyle)
    }
}
