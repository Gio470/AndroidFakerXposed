package dev.gio.androidfakerxposed.ui;

import android.content.res.Configuration;
import android.graphics.BlendMode;
import android.graphics.Insets;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.Window;
import android.view.WindowInsets;
import androidx.compose.runtime.Composer;
import androidx.compose.ui.Modifier;
import androidx.compose.ui.graphics.Shape;
import androidx.compose.ui.graphics.drawscope.DrawScope;
import com.itos.coui.backdrop.CouiBackdrop;
import com.itos.coui.backdrop.CouiBackdropEffectScope;
import com.itos.coui.backdrop.DrawCouiBackdropKt;
import java.util.Objects;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.functions.Function2;

/** What COUI-Kit calls without checking whether the phone's Android has it. app/build.gradle.kts sends those calls here. */
@SuppressWarnings("unused")
public final class OldAndroid {
    public static int fontWeightAdjustment(Configuration configuration) {
        return Build.VERSION.SDK_INT >= 31 ? configuration.fontWeightAdjustment : 0;
    }

    public static void setBackgroundBlurRadius(Window window, int radius) {
        if (Build.VERSION.SDK_INT >= 31) window.setBackgroundBlurRadius(radius);
    }

    public static int statusBars() {
        return Build.VERSION.SDK_INT >= 30 ? WindowInsets.Type.statusBars() : 0;
    }

    /** The library takes null as no insets. */
    public static Insets getInsets(WindowInsets insets, int type) {
        if (Build.VERSION.SDK_INT >= 30) return insets.getInsets(type);
        return Build.VERSION.SDK_INT >= 29 ? insets.getSystemWindowInsets() : null;
    }

    /** The blurred page behind a top bar. Android 12 is the first that can blur. */
    public static Modifier drawCouiBackdrop(
            Modifier modifier, CouiBackdrop backdrop, Function0<? extends Shape> shape,
            Function1<? super CouiBackdropEffectScope, Unit> effects, Function1<? super DrawScope, Unit> surface,
            Function2<? super DrawScope, ? super Function1<? super DrawScope, Unit>, Unit> draw,
            Composer composer, int changed, int defaults) {
        if (Build.VERSION.SDK_INT < 31) return TopBarFadeKt.topBarFade(modifier, composer, 0);
        return DrawCouiBackdropKt.drawCouiBackdrop(modifier, backdrop, shape, effects, surface, draw, composer, changed, defaults);
    }

    public static Shader.TileMode decal() {
        return Build.VERSION.SDK_INT >= 31 ? Shader.TileMode.DECAL : Shader.TileMode.CLAMP;
    }

    public static RenderEffect createBlurEffect(float radiusX, float radiusY, Shader.TileMode edge) {
        return Build.VERSION.SDK_INT >= 31 ? RenderEffect.createBlurEffect(radiusX, radiusY, edge) : null;
    }

    public static BlendMode blendMode(String name) {
        return Build.VERSION.SDK_INT >= 29 ? BlendMode.valueOf(name) : null;
    }

    public static int hashCode(Object blendMode) {
        return Objects.hashCode(blendMode);
    }

    private OldAndroid() {
    }
}
