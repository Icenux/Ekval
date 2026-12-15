package io.github.icenux.ekval.ui.presets

import io.github.icenux.ekval.data.model.BuiltInPreset
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.PostEq
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.model.Profile
import org.junit.Assert.assertEquals
import org.junit.Test

class PickerStateTest {
    private val boosted = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, 3.0))))
    private val cut = Profile(postEq = PostEq(left = listOf(EqNode(1000.0, -3.0))))
    private val evening = Preset("evening", "Evening", boosted)

    @Test
    fun theActivePresetIsNamedUntilTheSoundChanges() {
        assertEquals(PickerState("evening", modified = false), pickerState("evening", listOf(evening), boosted))
        assertEquals(PickerState("evening", modified = true), pickerState("evening", listOf(evening), cut))
    }

    @Test
    fun aChangedBuiltInPresetStaysNamed() {
        val bass = BuiltInPreset.BASS.appliedTo(Profile())
        val id = BuiltInPreset.BASS.id
        assertEquals(PickerState(id, modified = false), pickerState(id, emptyList(), bass))
        assertEquals(PickerState(id, modified = true), pickerState(id, emptyList(), cut))
    }

    @Test
    fun withoutAnActivePresetTheMatchingOneIsNamed() {
        assertEquals(PickerState("evening", modified = false), pickerState(null, listOf(evening), boosted))
        assertEquals(PickerState(null, modified = false), pickerState(null, listOf(evening), cut))
    }

    @Test
    fun aDeletedPresetNamesNothing() {
        assertEquals(PickerState(null, modified = false), pickerState("gone", listOf(evening), cut))
    }
}
