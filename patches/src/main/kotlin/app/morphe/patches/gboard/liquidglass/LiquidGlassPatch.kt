package app.morphe.patches.gboard.liquidglass

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import org.w3c.dom.Element
import java.io.File

private const val HOOK_CLASS = "Lapp/morphe/extension/gboard/liquidglass/LiquidGlassHook;"

/**
 * Resource patch:
 * 1. Injects Liquid Glass XML drawables into Gboard resources.
 * 2. Lowers alpha of solid keyboard background color entries in colors.xml
 *    while strictly preserving all letter, text, glyph, and icon colors at 100% opacity.
 */
internal val liquidGlassResourcePatch = resourcePatch(
    description = "Adds Liquid Glass drawables and translucent background color fallbacks.",
) {
    execute {
        // 1. Copy custom Liquid Glass drawables into res/drawable/
        val drawableDir = get("res/drawable").apply { mkdirs() }
        val drawables = listOf(
            "liquid_glass_bg.xml",
            "liquid_glass_header_bg.xml",
            "liquid_glass_key_ripple.xml",
        )
        drawables.forEach { fileName ->
            val stream = this::class.java.classLoader
                ?.getResourceAsStream("liquidglass/drawable/$fileName")
            if (stream != null) {
                File(drawableDir, fileName).writeBytes(stream.readBytes())
            }
        }

        // 2. Patch solid keyboard background colors while protecting letters/icons
        val colorFiles = listOf(
            "res/values/colors.xml",
            "res/values-night/colors.xml",
        )

        colorFiles.forEach { path ->
            val file = get(path)
            if (!file.exists()) return@forEach

            document(path).use { doc ->
                val nodes = doc.getElementsByTagName("color")
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i) as? Element ?: continue
                    val name = el.getAttribute("name").lowercase()

                    // STRICT PROTECTION: never modify letters, labels, icons, or foreground colors
                    val isProtected = name.contains("label") ||
                        name.contains("text") ||
                        name.contains("letter") ||
                        name.contains("icon") ||
                        name.contains("glyph") ||
                        name.contains("foreground") ||
                        name.contains("hint")

                    if (isProtected) continue

                    val isTargetBackground = name.contains("keyboard_background") ||
                        name.contains("keyboard_body") ||
                        name.contains("keyboard_area") ||
                        name.contains("keyboard_header") ||
                        name.contains("suggestion_strip_background") ||
                        name.contains("clipboard_background")

                    if (isTargetBackground) {
                        val raw = el.textContent.trim()
                        if (raw.startsWith("#")) {
                            el.textContent = applyTranslucentHex(raw, "48")
                        }
                    }
                }
            }
        }
    }
}

private fun applyTranslucentHex(hex: String, alphaHex: String): String {
    val clean = hex.removePrefix("#")
    return when (clean.length) {
        6 -> "#$alphaHex$clean"
        8 -> "#$alphaHex${clean.substring(2)}"
        else -> hex
    }
}

/**
 * Main Morphe patch for Gboard: Liquid Glass Background.
 */
@Suppress("unused")
val liquidGlassPatch = bytecodePatch(
    name = "Liquid Glass background",
    description = "Makes the Gboard background semi-transparent like liquid glass with live blur, subtle border glow, transparent header/clipboard, and glass press ripple while keeping letters 100% opaque.",
) {
    dependsOn(liquidGlassResourcePatch)

    compatibleWith(
        Compatibility(
            name = "Gboard",
            packageName = "com.google.android.inputmethod.latin",
        ),
    )

    extendWith("extensions/liquid-glass.mpe")

    val blurRadius by intOption(
        key = "blurRadius",
        default = 34,
        title = "Live blur radius (px)",
        description = "Real-time background blur intensity on Android 12+ (0 disables blur, recommended 24-48).",
    )

    val glassAlpha by intOption(
        key = "glassAlpha",
        default = 72,
        title = "Glass opacity (0-200)",
        description = "Opacity of the frosted glass tint (lower = more see-through, default 72 ~= 28%).",
    )

    val cornerRadiusDp by intOption(
        key = "cornerRadiusDp",
        default = 22,
        title = "Top corner radius (dp)",
        description = "Corner rounding at the top of the liquid glass keyboard surface.",
    )

    val enableBorder by booleanOption(
        key = "enableBorder",
        default = true,
        title = "Luminous glass border",
        description = "Adds a crisp 1dp glowing glass rim around the keyboard surface.",
    )

    val enableTransparentHeader by booleanOption(
        key = "enableTransparentHeader",
        default = true,
        title = "Transparent suggestion & clipboard bar",
        description = "Applies frosted glass styling to the suggestion strip, toolbar, and clipboard panel.",
    )

    val enableRipple by booleanOption(
        key = "enableRipple",
        default = true,
        title = "Glass press ripple",
        description = "Adds a soft luminous ripple highlight when pressing keys without dimming letters.",
    )

    execute {
        // 1. Apply user-configured Morphe Manager options into LiquidGlassHook getters
        overrideIntGetter(getBlurRadiusFingerprint.method, blurRadius ?: 34)
        overrideIntGetter(getGlassAlphaFingerprint.method, glassAlpha ?: 72)
        overrideIntGetter(getCornerRadiusDpFingerprint.method, cornerRadiusDp ?: 22)
        overrideBooleanGetter(isBorderEnabledFingerprint.method, enableBorder ?: true)
        overrideBooleanGetter(
            isTransparentHeaderEnabledFingerprint.method,
            enableTransparentHeader ?: true,
        )
        overrideBooleanGetter(isRippleEnabledFingerprint.method, enableRipple ?: true)

        // 2. Version-resilient hook into Gboard's InputMethodService implementation(s).
        // Android framework callbacks (onWindowShown / setInputView) cannot be obfuscated by R8.
        var hookedCount = 0

        classDefForEach { classDef ->
            val type = classDef.type
            if (type.startsWith("Lapp/morphe/") ||
                type.startsWith("Landroid/") ||
                type.startsWith("Landroidx/") ||
                type.startsWith("Lkotlin/") ||
                type.startsWith("Lkotlinx/") ||
                type.startsWith("Ljava/")
            ) {
                return@classDefForEach
            }

            val hasOnWindowShown = classDef.methods.any {
                it.name == "onWindowShown" && it.parameters.isEmpty() && it.returnType == "V"
            }
            val hasSetInputView = classDef.methods.any {
                it.name == "setInputView" &&
                    it.parameters.size == 1 &&
                    it.parameters[0].type == "Landroid/view/View;" &&
                    it.returnType == "V"
            }

            if (!hasOnWindowShown && !hasSetInputView) return@classDefForEach

            val mutableClass = mutableClassDefBy(classDef)

            if (hasOnWindowShown) {
                mutableClass.methods.firstOrNull {
                    it.name == "onWindowShown" && it.parameters.isEmpty() && it.returnType == "V"
                }?.let { method ->
                    if (method.implementation != null) {
                        method.addInstructions(
                            0,
                            """
                                invoke-static/range { p0 .. p0 }, $HOOK_CLASS->onWindowShown(Landroid/inputmethodservice/InputMethodService;)V
                            """.trimIndent(),
                        )
                        hookedCount++
                    }
                }
            }

            if (hasSetInputView) {
                mutableClass.methods.firstOrNull {
                    it.name == "setInputView" &&
                        it.parameters.size == 1 &&
                        it.parameters[0].type == "Landroid/view/View;" &&
                        it.returnType == "V"
                }?.let { method ->
                    if (method.implementation != null) {
                        method.addInstructions(
                            0,
                            """
                                invoke-static/range { p0 .. p1 }, $HOOK_CLASS->onSetInputView(Landroid/inputmethodservice/InputMethodService;Landroid/view/View;)V
                            """.trimIndent(),
                        )
                        hookedCount++
                    }
                }
            }
        }

        if (hookedCount == 0) {
            throw PatchException(
                "Could not locate InputMethodService.onWindowShown() or setInputView() in this Gboard APK.",
            )
        }
    }
}

private fun overrideIntGetter(method: MutableMethod, value: Int) {
    method.addInstructions(
        0,
        """
            const v0, $value
            return v0
        """.trimIndent(),
    )
}

private fun overrideBooleanGetter(method: MutableMethod, value: Boolean) {
    val flag = if (value) "0x1" else "0x0"
    method.addInstructions(
        0,
        """
            const/4 v0, $flag
            return v0
        """.trimIndent(),
    )
}
