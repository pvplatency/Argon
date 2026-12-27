package dev.qborder.argon.gui.options

import net.fabricmc.loader.api.FabricLoader

data class ModRule(val modId: String, val modName: String) {
    val isLoaded: Boolean get() = FabricLoader.getInstance().isModLoaded(modId)
}

sealed class SupportStatus(val isSupported: Boolean, val reason: String? = null) {
    data object Supported : SupportStatus(true)
    class UnsupportedRenderer(reasonKey: String) : SupportStatus(false, reasonKey)
    class UnsupportedHardware(reasonKey: String) : SupportStatus(false, reasonKey)
    class HandledByMod(val modName: String) : SupportStatus(false)
    class ConflictsWithMod(val modName: String) : SupportStatus(false)
    class TurnsOffWithMod(val modName: String) : SupportStatus(false)
    class RequiresMod(val modName: String) : SupportStatus(false)
    class Deprecated(val reasonKey: String) : SupportStatus(true, reasonKey)
}
