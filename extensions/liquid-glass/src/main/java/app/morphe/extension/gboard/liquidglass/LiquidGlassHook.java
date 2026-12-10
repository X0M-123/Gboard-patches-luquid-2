package app.morphe.extension.gboard.liquidglass;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/**
 * Runtime Liquid Glass engine for Gboard.
 * Makes keyboard & header backgrounds translucent with real-time Android 12+ blur,
 * frosted glass specular highlights, luminous borders, and glass press ripples
 * while keeping all key letters, labels, and icons 100% opaque and crisp.
 */
@SuppressWarnings("unused")
public final class LiquidGlassHook {

    private static final int TAG_GLASS_HOOKED = 0x51A55001;
    private static WeakReference<View> lastRootView = new WeakReference<>(null);

    private LiquidGlassHook() {
    }

    // =========================================================================
    // Configurable getters patched at build-time by LiquidGlassPatch.kt
    // =========================================================================

    /** Blur radius in pixels (Android 12+ / API 31+). Default: 34 */
    public static int getBlurRadius() {
        return 34;
    }

    /** Background alpha (0 = fully clear, 255 = solid). Default: 72 (~28% opacity) */
    public static int getGlassAlpha() {
        return 72;
    }

    /** Corner radius of the top keyboard edge in dp. Default: 22 */
    public static int getCornerRadiusDp() {
        return 22;
    }

    /** Draw luminous liquid-glass border stroke around the keyboard. */
    public static boolean isBorderEnabled() {
        return true;
    }

    /** Apply glass translucent styling to suggestion bar, header, and clipboard strip. */
    public static boolean isTransparentHeaderEnabled() {
        return true;
    }

    /** Add subtle luminous glass ripple on key press without dimming letters. */
    public static boolean isRippleEnabled() {
        return true;
    }

    // =========================================================================
    // Bytecode Hook Entry Points
    // =========================================================================

    public static void onWindowShown(InputMethodService service) {
        if (service == null) return;
        try {
            applyWindowGlass(service);
            View root = lastRootView.get();
            if (root != null) {
                applyViewTreeGlass(root);
            } else {
                Dialog dialog = service.getWindow();
                if (dialog != null && dialog.getWindow() != null) {
                    View decor = dialog.getWindow().getDecorView();
                    applyViewTreeGlass(decor);
                }
            }
        } catch (Throwable ignored) {
            // Never crash the IME process
        }
    }

    public static void onSetInputView(InputMethodService service, View inputView) {
        if (service == null || inputView == null) return;
        try {
            lastRootView = new WeakReference<>(inputView);
            applyWindowGlass(service);
            applyViewTreeGlass(inputView);
            attachLayoutWatcher(inputView);
        } catch (Throwable ignored) {
        }
    }

    // =========================================================================
    // Window Transparency & Real-Time Blur (Android 12+)
    // =========================================================================

    private static void applyWindowGlass(InputMethodService service) {
        Dialog dialog = service.getWindow();
        if (dialog == null) return;

        Window window = dialog.getWindow();
        if (window == null) return;

        // Make window canvas fully transparent so apps/wallpaper behind show through
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);

        // Transparent navigation bar under the keyboard
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setNavigationBarContrastEnforced(false);
        }

        // Enable real-time SurfaceFlinger background blur on Android 12+ (API 31+)
        int blurRadius = getBlurRadius();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurRadius > 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            if (lp != null) {
                lp.setBlurBehindRadius(blurRadius);
                window.setAttributes(lp);
            }
            window.setBackgroundBlurRadius(blurRadius);
        }

        View decorView = window.getDecorView();
        if (decorView != null) {
            decorView.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    // =========================================================================
    // View Hierarchy Styling (Background Glass ONLY, Letters Stay 100% Crisp)
    // =========================================================================

    private static void attachLayoutWatcher(final View root) {
        if (Boolean.TRUE.equals(root.getTag(TAG_GLASS_HOOKED))) {
            return;
        }
        root.setTag(TAG_GLASS_HOOKED, Boolean.TRUE);
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                try {
                    applyViewTreeGlass(root);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void applyViewTreeGlass(View root) {
        if (root == null) return;
        Context ctx = root.getContext();
        boolean isDark = isDarkTheme(ctx);
        applyRecursive(root, ctx, isDark, false);
    }

    private static void applyRecursive(View view, Context ctx, boolean isDark, boolean mainGlassApplied) {
        if (view == null) return;

        // NEVER alter TextView or ImageView drawables/alpha -> letters and icons remain 100% solid & sharp
        if (view instanceof TextView || view instanceof ImageView) {
            view.setAlpha(1.0f);
            return;
        }

        String name = getSafeResourceName(view);
        boolean appliedHere = mainGlassApplied;

        if (isMainKeyboardContainer(name)) {
            if (!mainGlassApplied) {
                view.setBackground(createLiquidGlassDrawable(ctx, isDark, false));
                appliedHere = true;
            } else {
                // Prevent stacked opaque backgrounds inside nested containers
                view.setBackgroundColor(Color.TRANSPARENT);
            }
        } else if (isTransparentHeaderEnabled() && isHeaderOrClipboardContainer(name)) {
            view.setBackground(createLiquidGlassDrawable(ctx, isDark, true));
        } else if (isInnerOpaqueBackdrop(name)) {
            view.setBackgroundColor(Color.TRANSPARENT);
        } else if (isRippleEnabled() && isKeySurface(name)) {
            applySubtleGlassRipple(view, ctx, isDark);
        } else if (view.getBackground() instanceof ColorDrawable) {
            // Strip solid opaque ColorDrawables from generic Gboard wrapper frames
            ColorDrawable cd = (ColorDrawable) view.getBackground();
            int color = cd.getColor();
            if (Color.alpha(color) >= 240) {
                if (!appliedHere && view instanceof ViewGroup) {
                    view.setBackground(createLiquidGlassDrawable(ctx, isDark, false));
                    appliedHere = true;
                } else {
                    view.setBackgroundColor(Color.TRANSPARENT);
                }
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                applyRecursive(group.getChildAt(i), ctx, isDark, appliedHere);
            }
        }
    }

    // =========================================================================
    // Liquid Glass Drawable Factory
    // =========================================================================

    private static Drawable createLiquidGlassDrawable(Context ctx, boolean isDark, boolean isHeader) {
        int baseAlpha = clamp(getGlassAlpha(), 16, 200);
        if (isHeader) {
            baseAlpha = Math.max(12, (int) (baseAlpha * 0.78f));
        }

        float cornerPx = dpToPx(ctx, getCornerRadiusDp());
        float[] radii = new float[]{cornerPx, cornerPx, cornerPx, cornerPx, 0f, 0f, 0f, 0f};

        // Top specular glare -> smooth translucent frosted tint -> subtle depth tint
        int topColor;
        int midColor;
        int bottomColor;
        if (isDark) {
            topColor = Color.argb(clamp(baseAlpha + 26, 0, 220), 42, 48, 62);
            midColor = Color.argb(baseAlpha, 18, 20, 28);
            bottomColor = Color.argb(clamp(baseAlpha + 16, 0, 220), 10, 12, 18);
        } else {
            topColor = Color.argb(clamp(baseAlpha + 32, 0, 230), 255, 255, 255);
            midColor = Color.argb(baseAlpha, 238, 244, 255);
            bottomColor = Color.argb(clamp(baseAlpha + 14, 0, 225), 222, 232, 248);
        }

        GradientDrawable body = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topColor, midColor, bottomColor}
        );
        body.setCornerRadii(radii);

        if (!isBorderEnabled()) {
            return body;
        }

        // Luminous glass rim / border stroke
        GradientDrawable rim = new GradientDrawable();
        rim.setColor(Color.TRANSPARENT);
        rim.setCornerRadii(radii);
        int strokeWidth = Math.max(1, (int) dpToPx(ctx, 1.0f));
        int strokeColor = isDark
                ? Color.argb(72, 255, 255, 255)
                : Color.argb(135, 255, 255, 255);
        rim.setStroke(strokeWidth, strokeColor);

        return new LayerDrawable(new Drawable[]{body, rim});
    }

    private static void applySubtleGlassRipple(View view, Context ctx, boolean isDark) {
        Drawable existing = view.getBackground();
        if (existing instanceof RippleDrawable) {
            return;
        }
        int rippleColor = isDark
                ? Color.argb(75, 255, 255, 255)
                : Color.argb(65, 160, 195, 255);

        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dpToPx(ctx, 8f));

        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                existing,
                mask
        );
        view.setBackground(ripple);
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private static boolean isDarkTheme(Context ctx) {
        int nightFlags = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return nightFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    private static String getSafeResourceName(View view) {
        int id = view.getId();
        if (id == View.NO_ID) return "";
        try {
            return view.getResources().getResourceEntryName(id).toLowerCase();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean isMainKeyboardContainer(String name) {
        return name.contains("keyboard_holder")
                || name.contains("keyboard_area")
                || name.contains("input_area")
                || name.contains("keyboard_background");
    }

    private static boolean isHeaderOrClipboardContainer(String name) {
        return name.contains("keyboard_header")
                || name.contains("suggestion_strip")
                || name.contains("candidates")
                || name.contains("clipboard")
                || name.contains("access_points_bar");
    }

    private static boolean isInnerOpaqueBackdrop(String name) {
        return name.contains("keyboard_body_area")
                || name.contains("keyboard_base_area")
                || name.contains("background_image_view")
                || name.contains("input_view");
    }

    private static boolean isKeySurface(String name) {
        return name.contains("softkey")
                || name.startsWith("key_pos_")
                || name.contains("key_background");
    }

    private static float dpToPx(Context ctx, float dp) {
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
