package io.github.icenux.ekval.audio.dsp

import io.github.icenux.ekval.data.model.Correction
import io.github.icenux.ekval.data.model.CorrectionSource

/**
 * How a headphone correction comes out on this device: [target] is the curve of the file,
 * [played] what the effect realises with its bands, [deviation] the difference between them.
 */
class CorrectionPreview(val target: Response, val played: Response, val bandCount: Int, val deviation: Deviation)

fun previewCorrection(source: CorrectionSource, spec: EngineSpec): CorrectionPreview {
    val target = correctionCurve(Correction(name = "", source = source))
    val layout = spec.layout
    val played = layout.realized(layout.sample(target))
    return CorrectionPreview(target, played, layout.bandCount, deviation(target, played))
}
