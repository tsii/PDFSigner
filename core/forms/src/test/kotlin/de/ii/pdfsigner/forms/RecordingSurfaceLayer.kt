package de.ii.pdfsigner.forms

import de.ii.pdfsigner.core.SurfaceLayer

/**
 * T5 — test double for the [SurfaceLayer] contract (D-F2-sigfield): counts
 * [activatePen][RecordingSurfaceLayer.activatePen] calls so the engine's
 * signature-field tap hook is PROVEN to make the contract call (T13 wires the real
 * surface; the emulator tap witness lands with that wiring).
 */
class RecordingSurfaceLayer : SurfaceLayer {
    var activatePenCalls: Int = 0
        private set

    override fun activatePen() {
        activatePenCalls++
    }
}
