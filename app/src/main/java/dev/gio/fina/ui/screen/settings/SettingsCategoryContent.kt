package dev.gio.fina.ui.screen.settings

import dev.gio.fina.ui.theme.LookConfig
import dev.gio.fina.ui.theme.HomeLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.gio.fina.ui.component.coui.SegmentedColumn
import dev.gio.fina.ui.component.coui.SegmentedDropdownItem
import dev.gio.fina.ui.component.coui.CouiListItem
import dev.gio.fina.ui.component.coui.SegmentedSliderItem
import dev.gio.fina.ui.component.coui.SegmentedSwitchItem
import dev.gio.fina.ui.theme.FontConfig
import dev.gio.fina.ui.theme.FontMode
import dev.gio.androidfakerxposed.R
import dev.gio.androidfakerxposed.ui.SoundConfig
import dev.gio.androidfakerxposed.ui.SoundPreset
import dev.gio.androidfakerxposed.ui.UiSounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val GroupModifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 13.dp)

/** What taps sound and feel like. */
@Composable
internal fun GeneralCategoryContent() {
    SegmentedColumn(modifier = GroupModifier) {
        item {
            SegmentedSwitchItem(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                title = stringResource(R.string.settings_sounds),
                checked = SoundConfig.sounds,
                onCheckedChange = { SoundConfig.sounds = it },
            )
        }
        item(visible = SoundConfig.sounds) {
            SegmentedDropdownItem(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.settings_sound_style),
                items = SoundPreset.entries.map { it.label },
                selectedIndex = SoundConfig.preset.ordinal,
                onItemSelected = { UiSounds.choose(SoundPreset.entries[it]) },
            )
        }
        item {
            SegmentedSwitchItem(
                icon = Icons.Filled.Vibration,
                title = stringResource(R.string.settings_vibration),
                checked = SoundConfig.haptics,
                onCheckedChange = { SoundConfig.haptics = it },
            )
        }
    }
}

@Composable
internal fun AppearanceCategoryContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickFont = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) { FontConfig.saveFontFile(uri) }
            if (!saved) Toast.makeText(context, R.string.font_apply_failed, Toast.LENGTH_SHORT).show()
        }
    }
    SegmentedColumn(modifier = GroupModifier) {
        item {
            SegmentedDropdownItem(
                icon = Icons.Filled.GridView,
                title = stringResource(R.string.settings_home_layout),
                items = HomeLayout.entries.map { stringResource(it.label) },
                selectedIndex = LookConfig.homeLayout.ordinal,
                onItemSelected = { LookConfig.homeLayout = HomeLayout.entries[it] },
            )
        }
        item {
            SegmentedDropdownItem(
                icon = Icons.Filled.FontDownload,
                title = stringResource(R.string.font_title),
                items = FontMode.entries.map { stringResource(it.label) },
                selectedIndex = FontConfig.fontMode.ordinal,
                onItemSelected = { index ->
                    if (FontMode.entries[index] == FontMode.CUSTOM && FontConfig.customFontFilename == null) pickFont.launch("*/*")
                    else FontConfig.use(FontMode.entries[index])
                },
            )
        }
        item(visible = FontConfig.fontMode == FontMode.CUSTOM) {
            CouiListItem(
                onClick = { pickFont.launch("*/*") },
                headlineContent = { Text(stringResource(R.string.font_select_file)) },
                leadingContent = { Icon(Icons.Filled.FolderOpen, null) },
            )
        }
        item {
            SegmentedSliderItem(
                icon = Icons.Rounded.AspectRatio,
                title = stringResource(R.string.settings_page_scale),
                value = LookConfig.pageScale,
                valueRange = 0.8f..1.1f,
                steps = 14,
                onValueChangeFinished = { LookConfig.pageScale = it },
            )
        }
    }
}
