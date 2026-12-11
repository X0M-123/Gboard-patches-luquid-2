package app.morphe.patches.gboard.liquidglass

import app.morphe.patcher.fingerprint

internal val getBlurRadiusFingerprint = fingerprint {
    returns("I")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;" &&
            method.name == "getBlurRadius"
    }
}

internal val getGlassAlphaFingerprint = fingerprint {
    returns("I")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;" &&
            method.name == "getGlassAlpha"
    }
}

internal val getCornerRadiusDpFingerprint = fingerprint {
    returns("I")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;" &&
            method.name == "getCornerRadiusDp"
    }
}

internal val isBorderEnabledFingerprint = fingerprint {
    returns("Z")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;" &&
            method.name == "isBorderEnabled"
    }
}

internal val isTransparentHeaderEnabledFingerprint = fingerprint {
    returns("Z")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;" &&
            method.name == "isTransparentHeaderEnabled"
    }
}

internal val isRippleEnabledFingerprint = fingerprint {
    returns("Z")
    parameters()
    custom { method, classDef ->
        classDef.type == "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;" &&
            method.name == "isRippleEnabled"
    }
}
