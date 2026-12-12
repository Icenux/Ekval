package io.github.icenux.ekval.ui.outputs

import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Profile
import io.github.icenux.ekval.data.model.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class ProfileCopyTest {
    private val boosted = Profile(postEq = PostEq(left = listOf(EqNode(100.0, 4.0))), balance = 0.2)
    private val settings = Settings(profiles = mapOf(OutputType.BLUETOOTH to boosted))

    @Test
    fun copyingGivesTheTargetTheSameProfile() {
        val copied = settings.copyProfile(from = OutputType.BLUETOOTH, to = OutputType.WIRED)
        assertEquals(boosted, copied.profileFor(OutputType.WIRED))
        assertEquals(boosted, copied.profileFor(OutputType.BLUETOOTH))
    }

    @Test
    fun copyingFromAnOutputThatWasNeverSetUpChangesNothing() {
        assertSame(settings, settings.copyProfile(from = OutputType.USB, to = OutputType.BLUETOOTH))
    }

    @Test
    fun resetMakesTheOutputPlayWithoutEffect() {
        val reset = settings.resetProfile(OutputType.BLUETOOTH)
        assertFalse(OutputType.BLUETOOTH in reset.profiles)
        assertEquals(Profile(), reset.profileFor(OutputType.BLUETOOTH))
    }
}
