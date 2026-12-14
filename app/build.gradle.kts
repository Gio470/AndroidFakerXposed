import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import com.android.build.api.instrumentation.InstrumentationScope
import java.util.Properties
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// Release builds are signed with your own private key, which never goes in the repository. CI passes
// these four as environment variables (see .github/workflows/android.yml); a local build reads them
// from keystore.properties at the project root (git-ignored). Without all four, release builds come
// out unsigned. Debug builds keep the Android SDK's debug key.
val signingNames = listOf("SIGNING_STORE_FILE", "SIGNING_STORE_PASSWORD", "SIGNING_KEY_ALIAS", "SIGNING_KEY_PASSWORD")
val localSigning = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.reader()?.use { load(it) }
}
val signing = signingNames.associateWith { name ->
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: localSigning.getProperty(name)?.takeIf { it.isNotBlank() }
}
val hasSigning = signing.values.all { it != null }

android {
    namespace = "dev.gio.androidfakerxposed"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "dev.gio.androidfakerxposed"
        minSdk = 28
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }
    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = rootProject.file(signing.getValue("SIGNING_STORE_FILE")!!)
                storePassword = signing.getValue("SIGNING_STORE_PASSWORD")
                keyAlias = signing.getValue("SIGNING_KEY_ALIAS")
                keyPassword = signing.getValue("SIGNING_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            // Leaves out library code and resources the app doesn't use.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") }
}

/**
 * COUI-Kit is made for Android 12, and this app also runs on Android 9. Most of what the library takes from newer versions sits behind a check
 * of its own. The calls below don't, so they go to OldAndroid.java, which does the checking.
 */
abstract class CouiOnOldAndroid : AsmClassVisitorFactory<InstrumentationParameters.None> {
    override fun isInstrumentable(classData: ClassData) = classData.className.startsWith("com.itos.coui.")

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor =
        object : ClassVisitor(Opcodes.ASM9, nextClassVisitor) {
            override fun visitMethod(access: Int, name: String?, descriptor: String?, signature: String?, exceptions: Array<out String>?) =
                Calls(super.visitMethod(access, name, descriptor, signature, exceptions))
        }

    class Calls(next: MethodVisitor) : MethodVisitor(Opcodes.ASM9, next) {
        private fun safe(name: String, descriptor: String) =
            super.visitMethodInsn(Opcodes.INVOKESTATIC, "dev/gio/androidfakerxposed/ui/OldAndroid", name, descriptor, false)

        override fun visitFieldInsn(opcode: Int, owner: String, name: String, descriptor: String) = when {
            owner == "android/graphics/BlendMode" && opcode == Opcodes.GETSTATIC -> {
                super.visitLdcInsn(name)
                safe("blendMode", "(Ljava/lang/String;)Landroid/graphics/BlendMode;")
            }
            owner == "android/graphics/Shader\$TileMode" && name == "DECAL" -> safe("decal", "()Landroid/graphics/Shader\$TileMode;")
            name == "fontWeightAdjustment" -> safe(name, "(Landroid/content/res/Configuration;)I")
            else -> super.visitFieldInsn(opcode, owner, name, descriptor)
        }

        override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) = when ("$owner.$name") {
            "android/view/Window.setBackgroundBlurRadius" -> safe(name, "(Landroid/view/Window;I)V")
            "android/view/WindowInsets\$Type.statusBars" -> safe(name, descriptor)
            "android/view/WindowInsets.getInsets" -> safe(name, "(Landroid/view/WindowInsets;I)Landroid/graphics/Insets;")
            "com/itos/coui/backdrop/DrawCouiBackdropKt.drawCouiBackdrop" -> safe(name, descriptor)
            "android/graphics/RenderEffect.createBlurEffect" -> safe(name, descriptor)
            "android/graphics/BlendMode.hashCode" -> safe(name, "(Ljava/lang/Object;)I")
            // Blend modes and blurs are null where Android has none. What draws with them is off there.
            "kotlin/jvm/internal/Intrinsics.checkNotNullParameter",
            "kotlin/jvm/internal/Intrinsics.checkNotNullExpressionValue" -> super.visitInsn(Opcodes.POP2)
            else -> super.visitMethodInsn(opcode, owner, name, descriptor, isInterface)
        }
    }
}

androidComponents {
    onVariants { it.instrumentation.transformClassesWith(CouiOnOldAndroid::class.java, InstrumentationScope.ALL) {} }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

// Only needed to read crash reports with shortened names, and proguard-rules.pro keeps the names.
composeCompiler { includeComposeMappingFile = false }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.icons)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.navigationevent)
    implementation(libs.splashscreen)
    implementation(libs.coroutines)
    // The component set that gives FinaSU its look.
    implementation(libs.coui.material3)
    implementation(libs.coui.icons)
    implementation(libs.material.kolor)
    implementation(libs.liquid)
    // LSPosed brings these classes itself.
    compileOnly(libs.xposed)
}
