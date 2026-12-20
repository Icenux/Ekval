package io.github.icenux.ekval.audio.engine

import io.github.icenux.ekval.audio.dsp.BuiltInConfig
import io.github.icenux.ekval.audio.dsp.EngineSpec
import io.github.icenux.ekval.audio.dsp.LimiterConfig
import io.github.icenux.ekval.audio.dsp.composeEngineConfig
import io.github.icenux.ekval.data.model.BassBoost
import io.github.icenux.ekval.data.model.Effects
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.Loudness
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Profile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EffectBackendTest {
    private class FakeEffect(val session: Int, val shape: EffectShape, override val channelCount: Int) : EngineEffect {
        val inputGain = HashMap<Int, Float>()
        val bands = HashMap<Triple<EqStage, Int, Int>, Pair<Float, Float>>()
        val mbc = HashMap<Pair<Int, Int>, io.github.icenux.ekval.audio.dsp.MbcBandConfig>()
        var lastLimiter: LimiterConfig? = null
        var lastEnabled: Boolean? = null
        var released = false
        var calls = 0
        var failNextCall = false
        var lost: (() -> Unit)? = null

        private fun call() {
            calls++
            if (failNextCall) {
                failNextCall = false
                error("effect died")
            }
        }

        override fun setInputGain(channel: Int, gainDb: Float) {
            call()
            inputGain[channel] = gainDb
        }

        override fun setEqBand(stage: EqStage, channel: Int, band: Int, cutoffHz: Float, gainDb: Float) {
            call()
            bands[Triple(stage, channel, band)] = cutoffHz to gainDb
        }

        override fun setLimiter(limiter: LimiterConfig) {
            call()
            lastLimiter = limiter
        }

        override fun setMbcBand(channel: Int, band: Int, config: io.github.icenux.ekval.audio.dsp.MbcBandConfig) {
            call()
            mbc[channel to band] = config
        }

        override fun setEnabled(enabled: Boolean) {
            call()
            lastEnabled = enabled
        }

        override fun setOnLost(listener: (() -> Unit)?) {
            lost = listener
        }

        override fun release() {
            released = true
        }
    }

    private class FakeFactory : EngineEffectFactory {
        val created = ArrayList<FakeEffect>()
        var failures = 0
        var channels = 2

        override fun create(session: Int, shape: EffectShape): EngineEffect {
            if (failures > 0) {
                failures--
                error("Cannot initialize effect engine Error: -3")
            }
            return FakeEffect(session, shape, channels).also { created.add(it) }
        }

        fun live(session: Int): FakeEffect = created.last { it.session == session && !it.released }
    }

    /** A built-in effect as the platform would hand it out. */
    private class FakeHandle {
        val values = ArrayList<Any>()
        var released = false
    }

    /** The platform's built-in effects: refuses to create the first [refusals] and can fail a set. */
    private class FakeBuiltIns : BuiltInFactory {
        val handles = ArrayList<FakeHandle>()
        var refusals = 0
        var creations = 0
        var failNextSet = false

        private fun create(): FakeHandle {
            creations++
            if (refusals > 0) {
                refusals--
                error("Cannot initialize effect engine Error: -3")
            }
            return FakeHandle().also { handles.add(it) }
        }

        private fun set(handle: FakeHandle, value: Any) {
            if (failNextSet) {
                failNextSet = false
                error("effect died")
            }
            handle.values.add(value)
        }

        override fun create(session: Int): BuiltInSession = object : BuiltInSession {
            val bass = BuiltInSlot(::create, { handle, value: Short -> set(handle, value) }) { it.released = true }
            val loudness = BuiltInSlot(::create, { handle, value: Int -> set(handle, value) }) { it.released = true }

            override val failed: Set<BuiltInKind>
                get() = buildSet {
                    if (bass.refused) add(BuiltInKind.BASS_BOOST)
                    if (loudness.refused) add(BuiltInKind.LOUDNESS)
                }

            override fun apply(config: BuiltInConfig, active: Boolean, retryRefused: Boolean) = buildSet {
                val wanted = if (active) config else BuiltInConfig()
                if (bass.sync(wanted.bassBoostStrength, retryRefused)) add(BuiltInKind.BASS_BOOST)
                if (loudness.sync(wanted.loudnessGainMb, retryRefused)) add(BuiltInKind.LOUDNESS)
            }

            override fun release() {
                bass.drop()
                loudness.drop()
            }
        }

        fun live(): List<FakeHandle> = handles.filter { !it.released }
    }

    private val spec = EngineSpec(sampleRate = 48_000, frameDurationMs = 40f)
    private val flat = composeEngineConfig(Profile(), spec)
    private val boosted = composeEngineConfig(Profile(postEq = PostEq(left = listOf(EqNode(1000.0, 6.0)))), spec)

    private fun TestScope.backend(factory: FakeFactory) = EffectBackend(factory, backgroundScope)

    private fun TestScope.backend(
        factory: FakeFactory,
        builtIns: FakeBuiltIns,
        supported: Set<BuiltInKind> = BuiltInKind.entries.toSet()
    ) = EffectBackend(factory, backgroundScope, builtIns) { supported }

    private fun withBuiltIns(bassStrength: Int = 50, eq: Double = 0.0) = composeEngineConfig(
        Profile(
            postEq = PostEq(left = listOf(EqNode(1000.0, eq))),
            effects = Effects(
                bassBoost = BassBoost(enabled = true, strength = bassStrength),
                loudness = Loudness(enabled = true, gainDb = 3.0)
            )
        ),
        spec
    )

    @Test
    fun nothingHappensUntilBothConfigAndSessionsAreKnown() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        runCurrent()
        assertTrue(factory.created.isEmpty())
        assertTrue(backend.state.value.sessions.isEmpty())
        backend.update(flat, active = true)
        runCurrent()
        assertEquals(1, factory.created.size)
        assertEquals(mapOf(7 to SessionStatus.ATTACHED), backend.state.value.sessions)
    }

    @Test
    fun aNewEffectReceivesEveryParameterAndIsEnabled() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(boosted, active = true)
        runCurrent()
        val effect = factory.live(7)
        assertEquals(EffectShape(40f, boosted.bandCount), effect.shape)
        assertEquals(boosted.bandCount * 4, effect.bands.size)
        assertEquals(boosted.inputGainDb[0], effect.inputGain[0])
        assertEquals(boosted.inputGainDb[1], effect.inputGain[1])
        val band = boosted.bandCount / 2
        assertEquals(boosted.cutoffsHz[band] to boosted.postEqDb[0][band], effect.bands[Triple(EqStage.POST, 0, band)])
        assertEquals(boosted.cutoffsHz[band] to boosted.preEqDb[1][band], effect.bands[Triple(EqStage.PRE, 1, band)])
        assertEquals(boosted.limiter, effect.lastLimiter)
        assertEquals(true, effect.lastEnabled)
    }

    @Test
    fun onlyChangedParametersAreSentAgain() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(flat, active = true)
        runCurrent()
        val effect = factory.live(7)
        val before = effect.calls
        backend.update(flat, active = true)
        runCurrent()
        assertEquals(before, effect.calls)
        backend.update(boosted, active = true)
        runCurrent()
        val changedBands = (0 until flat.bandCount).count { flat.postEqDb[0][it] != boosted.postEqDb[0][it] }
        assertTrue(changedBands in 1 until flat.bandCount)
        assertEquals(before + changedBands * 2 + 2, effect.calls)
        assertEquals(1, factory.created.size)
    }

    @Test
    fun switchingOffDisablesTheEffectButKeepsItAttached() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(boosted, active = true)
        runCurrent()
        backend.update(boosted, active = false)
        runCurrent()
        val effect = factory.live(7)
        assertEquals(false, effect.lastEnabled)
        assertFalse(effect.released)
        assertEquals(mapOf(7 to SessionStatus.ATTACHED), backend.state.value.sessions)
        backend.update(boosted, active = true)
        runCurrent()
        assertEquals(true, effect.lastEnabled)
        assertEquals(1, factory.created.size)
    }

    @Test
    fun aDifferentShapeCreatesTheEffectAgain() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(flat, active = true)
        runCurrent()
        val first = factory.live(7)
        val finer = composeEngineConfig(Profile(), EngineSpec(sampleRate = 48_000, frameDurationMs = 80f))
        backend.update(finer, active = true)
        runCurrent()
        assertTrue(first.released)
        assertEquals(2, factory.created.size)
        assertEquals(80f, factory.live(7).shape.frameDurationMs)
        assertEquals(finer.bandCount * 4, factory.live(7).bands.size)
    }

    @Test
    fun sessionsAreAttachedAndDetachedAsTheSetChanges() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.update(flat, active = true)
        backend.setSessions(setOf(1, 2))
        runCurrent()
        assertEquals(2, backend.state.value.attachedCount)
        val first = factory.live(1)
        backend.setSessions(setOf(2, 3))
        runCurrent()
        assertTrue(first.released)
        assertEquals(setOf(2, 3), backend.state.value.sessions.keys)
        backend.setSessions(emptySet())
        runCurrent()
        assertTrue(factory.created.all { it.released })
        assertTrue(backend.state.value.sessions.isEmpty())
    }

    @Test
    fun aRefusedEffectIsReportedAndRetriedWithAGrowingDelay() = runTest {
        val factory = FakeFactory().apply { failures = 2 }
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(flat, active = true)
        runCurrent()
        assertEquals(mapOf(7 to SessionStatus.FAILED), backend.state.value.sessions)
        assertTrue(backend.state.value.hasFailure)
        assertNotNull(backend.state.value.lastError)
        advanceTimeBy(499)
        runCurrent()
        assertEquals(1, factory.failures)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(0, factory.failures)
        assertEquals(mapOf(7 to SessionStatus.FAILED), backend.state.value.sessions)
        // The second attempt ran at 500 ms, so the third is due at 1500 ms.
        advanceTimeBy(998)
        runCurrent()
        assertTrue(factory.created.isEmpty())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(mapOf(7 to SessionStatus.ATTACHED), backend.state.value.sessions)
        assertFalse(backend.state.value.hasFailure)
    }

    @Test
    fun aLostEffectIsCreatedAgainWithTheFullConfiguration() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(boosted, active = true)
        runCurrent()
        val first = factory.live(7)
        first.lost!!.invoke()
        runCurrent()
        assertTrue(first.released)
        assertNull(first.lost)
        val second = factory.live(7)
        assertEquals(boosted.bandCount * 4, second.bands.size)
        assertEquals(true, second.lastEnabled)
        assertEquals(mapOf(7 to SessionStatus.ATTACHED), backend.state.value.sessions)
    }

    @Test
    fun anEffectThatDiesWhileBeingSetIsReplaced() = runTest {
        val factory = FakeFactory()
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(flat, active = true)
        runCurrent()
        val first = factory.live(7)
        first.failNextCall = true
        backend.update(boosted, active = true)
        runCurrent()
        assertTrue(first.released)
        assertEquals(mapOf(7 to SessionStatus.FAILED), backend.state.value.sessions)
        advanceTimeBy(501)
        runCurrent()
        val second = factory.live(7)
        assertEquals(
            boosted.postEqDb[0].max(),
            second.bands.filterKeys {
                it.first == EqStage.POST
            }.values.maxOf { it.second }
        )
        assertEquals(mapOf(7 to SessionStatus.ATTACHED), backend.state.value.sessions)
    }

    @Test
    fun everyChannelOfAMultichannelOutputIsSet() = runTest {
        val factory = FakeFactory().apply { channels = 4 }
        val backend = backend(factory)
        val split = composeEngineConfig(
            Profile(
                postEq = PostEq(
                    linked = false,
                    left = listOf(EqNode(1000.0, 6.0)),
                    right = listOf(EqNode(1000.0, -6.0))
                ),
                balance = 0.5
            ),
            spec
        )
        backend.setSessions(setOf(7))
        backend.update(split, active = true)
        runCurrent()
        val effect = factory.live(7)
        assertEquals(split.bandCount * 2 * 4, effect.bands.size)
        val band = split.bandCount / 2
        for (channel in 0 until 4) {
            val source = channel % 2
            assertEquals(split.inputGainDb[source], effect.inputGain[channel])
            assertEquals(split.postEqDb[source][band], effect.bands[Triple(EqStage.POST, channel, band)]!!.second)
        }
    }

    @Test
    fun aMonoOutputPlaysTheLeftSettings() = runTest {
        val factory = FakeFactory().apply { channels = 1 }
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(boosted, active = true)
        runCurrent()
        val effect = factory.live(7)
        assertEquals(boosted.bandCount * 2, effect.bands.size)
        assertEquals(boosted.inputGainDb[0], effect.inputGain[0])
    }

    @Test
    fun builtInEffectsAreSentOnlyWhatChanged() = runTest {
        val builtIns = FakeBuiltIns()
        val backend = backend(FakeFactory(), builtIns)
        backend.setSessions(setOf(7))
        backend.update(withBuiltIns(), active = true)
        runCurrent()
        assertEquals(2, builtIns.live().size)
        val (bass, loudness) = builtIns.live()
        assertEquals(listOf<Any>(500.toShort()), bass.values)
        assertEquals(listOf<Any>(300), loudness.values)
        // A band drag changes nothing the built-in effects play.
        backend.update(withBuiltIns(eq = 4.0), active = true)
        runCurrent()
        assertEquals(1, bass.values.size)
        assertEquals(1, loudness.values.size)
        backend.update(withBuiltIns(bassStrength = 70, eq = 4.0), active = true)
        runCurrent()
        assertEquals(listOf<Any>(500.toShort(), 700.toShort()), bass.values)
        assertEquals(1, loudness.values.size)
        assertEquals(2, builtIns.creations)
    }

    @Test
    fun aRefusedBuiltInEffectIsRetriedWithAGrowingDelay() = runTest {
        val builtIns = FakeBuiltIns().apply { refusals = 3 }
        val backend = backend(FakeFactory(), builtIns, supported = setOf(BuiltInKind.BASS_BOOST))
        backend.setSessions(setOf(7))
        backend.update(withBuiltIns(), active = true)
        runCurrent()
        assertEquals(setOf(BuiltInKind.BASS_BOOST), backend.state.value.refusedBuiltIns)
        // A change elsewhere does not count as a retry.
        backend.update(withBuiltIns(eq = 2.0), active = true)
        runCurrent()
        assertEquals(1, builtIns.creations)
        advanceTimeBy(501)
        runCurrent()
        assertEquals(2, builtIns.creations)
        // The second attempt ran at 500 ms, so the third is due at 1500 ms.
        advanceTimeBy(998)
        runCurrent()
        assertEquals(2, builtIns.creations)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(3, builtIns.creations)
        advanceTimeBy(2001)
        runCurrent()
        assertEquals(4, builtIns.creations)
        assertTrue(backend.state.value.refusedBuiltIns.isEmpty())
        assertEquals(listOf<Any>(500.toShort()), builtIns.live().single().values)
    }

    @Test
    fun aBuiltInEffectThatIsAlwaysRefusedIsGivenUp() = runTest {
        val builtIns = FakeBuiltIns().apply { refusals = Int.MAX_VALUE }
        val backend = backend(FakeFactory(), builtIns, supported = setOf(BuiltInKind.BASS_BOOST))
        backend.setSessions(setOf(7))
        backend.update(withBuiltIns(), active = true)
        runCurrent()
        advanceTimeBy(60 * 60 * 1000L)
        runCurrent()
        assertEquals(EffectBackend.MAX_BUILT_IN_ATTEMPTS, builtIns.creations)
        assertEquals(setOf(BuiltInKind.BASS_BOOST), backend.state.value.refusedBuiltIns)
        // A new value is still tried at once.
        backend.update(withBuiltIns(bassStrength = 80), active = true)
        runCurrent()
        assertEquals(EffectBackend.MAX_BUILT_IN_ATTEMPTS + 1, builtIns.creations)
    }

    @Test
    fun aBuiltInEffectThatFailsBeingSetIsReleased() = runTest {
        val builtIns = FakeBuiltIns().apply { failNextSet = true }
        val backend = backend(FakeFactory(), builtIns, supported = setOf(BuiltInKind.BASS_BOOST))
        backend.setSessions(setOf(7))
        backend.update(withBuiltIns(), active = true)
        runCurrent()
        assertEquals(1, builtIns.handles.size)
        assertTrue(builtIns.handles.single().released)
        assertEquals(setOf(BuiltInKind.BASS_BOOST), backend.state.value.refusedBuiltIns)
        advanceTimeBy(501)
        runCurrent()
        assertEquals(1, builtIns.live().size)
        assertTrue(backend.state.value.refusedBuiltIns.isEmpty())
    }

    @Test
    fun builtInEffectsTheDeviceLacksAreNeverCreated() = runTest {
        val builtIns = FakeBuiltIns()
        val backend = backend(FakeFactory(), builtIns, supported = emptySet())
        backend.setSessions(setOf(7))
        backend.update(withBuiltIns(), active = true)
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(0, builtIns.creations)
        assertTrue(backend.state.value.refusedBuiltIns.isEmpty())
    }

    @Test
    fun builtInEffectsAreReleasedWithTheirSession() = runTest {
        val builtIns = FakeBuiltIns()
        val backend = backend(FakeFactory(), builtIns)
        backend.setSessions(setOf(7))
        backend.update(withBuiltIns(), active = true)
        runCurrent()
        backend.setSessions(emptySet())
        runCurrent()
        assertTrue(builtIns.live().isEmpty())
    }

    @Test
    fun anUnexpectedErrorDoesNotStopTheEngine() = runTest {
        var throwChecked = true
        val factory = FakeFactory()
        val failing = EngineEffectFactory { session, shape ->
            if (throwChecked) {
                throwChecked = false
                throw java.io.IOException("http://example.invalid/secret")
            }
            factory.create(session, shape)
        }
        val backend = EffectBackend(failing, backgroundScope)
        backend.setSessions(setOf(7))
        backend.update(flat, active = true)
        runCurrent()
        assertEquals("IOException", backend.state.value.lastError)
        backend.update(boosted, active = true)
        runCurrent()
        assertEquals(mapOf(7 to SessionStatus.ATTACHED), backend.state.value.sessions)
    }

    @Test
    fun theLastErrorNamesOnlyTheKind() = runTest {
        val factory = FakeFactory().apply { failures = 1 }
        val backend = backend(factory)
        backend.setSessions(setOf(7))
        backend.update(flat, active = true)
        runCurrent()
        assertEquals("IllegalStateException", backend.state.value.lastError)
    }
}
