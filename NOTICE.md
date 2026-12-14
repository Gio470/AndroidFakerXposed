# Notices

AndroidFakerXposed is licensed under the GNU General Public License, version 3 ([LICENSE](LICENSE)). Anyone who shares the app has to share
this source code with it, under the same license.

Its interface is a modified version of the Android manager in [FinaSU](https://github.com/LyraVoid/FinaSU), taken over through
[ADBox](https://github.com/Gio470/ADBox).

## What was changed

Modified on 2026-12-14, starting from ADBox 2.0.0, which started from FinaSU commit `caf6a41`:

- The package was renamed from `me.weishu.kernelsu` to `dev.gio.fina`.
- The home page, the tabs, the pages and the texts are this app's.
- The settings are kept in a private file, because LSPosed moves a module's shared preferences.
- Taps go through this app's own sounds and vibration.
- The root features, authentication, wallpapers, music, the profile, theme files, the Material skin and the translations were left out.
- The app has no internet permission.

## What it contains

| Part | License | Source |
| --- | --- | --- |
| FinaSU, in `dev/gio/fina` | GPL-3.0 | https://github.com/LyraVoid/FinaSU |
| KernelSU manager, which FinaSU is based on | GPL-3.0 | https://github.com/tiann/KernelSU |
| ADBox, in `dev/gio/fina` and `dev/gio/androidfakerxposed/ui` | GPL-3.0 | https://github.com/Gio470/ADBox |
| Redmagic Tools: sounds and vibration | | https://github.com/Gio470/Redmagic10Pro-tools-Evolution-X- |
| COUI-Kit | [MPL-2.0](https://www.mozilla.org/MPL/2.0/) | https://github.com/ItosEO/COUI-Kit |
| AndroidX and Jetpack Compose | Apache-2.0 | https://github.com/androidx/androidx |
| Kotlin, coroutines and serialization | Apache-2.0 | https://github.com/JetBrains/kotlin |
| MaterialKolor | MIT, with Apache-2.0 parts | https://github.com/jordond/MaterialKolor |
| Colormath | MIT | https://github.com/ajalt/colormath |
| Liquid | Apache-2.0 | https://github.com/FletchMcKee/liquid |
| Poko annotations | Apache-2.0 | https://github.com/drewhamilton/Poko |

The license texts are in `app/src/main/assets/licenses`, and the app shows them under Settings, About, Open source licenses.
