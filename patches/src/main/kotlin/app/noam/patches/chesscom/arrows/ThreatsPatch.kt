package app.noam.patches.chesscom.arrows

import app.morphe.patcher.patch.bytecodePatch
import app.noam.patches.chesscom.arcade.arcadePatch
import app.noam.patches.chesscom.misc.settings.settingsPatch
import app.noam.patches.chesscom.shared.Constants
import app.noam.patches.chesscom.shared.markFeaturePatched

/**
 * After a move, the red squares the moved piece can legally go to. Its hook is in the arcade
 * patch's move handler and its board side in the arrows core, so both are applied with it; the
 * arcade animations themselves stay behind their own switch.
 */
@Suppress("unused")
val threatsPatch = bytecodePatch(
    name = "Threat highlights",
    description = "After a move, marks in red where the moved piece can legally go, green when you can take it, " +
        "and blue for your pieces that hang. Switch it in Quwi's Patches.",
) {
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(settingsPatch, arrowsCorePatch, arcadePatch)

    execute {
        markFeaturePatched("threatsPatched")
    }
}
