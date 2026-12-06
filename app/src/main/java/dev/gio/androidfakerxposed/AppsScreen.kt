package dev.gio.androidfakerxposed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.gio.androidfakerxposed.core.Fields
import dev.gio.androidfakerxposed.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val FILTER_ON = 2

@Composable
internal fun AppsTab(m: AppModel, padding: PaddingValues, openApp: (String) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(if (m.state.active.isNotEmpty()) FILTER_ON else 0) }
    val apps = m.apps.filter { app ->
        val shown = when (filter) {
            0 -> !app.system
            1 -> app.system
            else -> app.pkg in m.state.active
        }
        shown && (search.isBlank() || app.label.contains(search, true) || app.pkg.contains(search, true))
    }

    val unscoped = m.outOfScope?.toSet()

    Page(padding) {
        item { PageTitle("Apps") }
        item {
            ChipRow {
                Chip(Glyphs.CHECK, "${m.state.active.size} on")
            }
        }
        item { GroupLabel("Your apps") }
        item { SearchField(search, { search = it }, "Search apps") }
        item {
            ChoiceGroup(
                listOf(Choice("Installed"), Choice("System"), Choice("On")),
                filter,
                { filter = it },
                Modifier.padding(top = 12.dp),
            )
        }
        item {
            Caption(
                "Tap an app to edit its fake IDs. Apps must also be in AndroidFakerXposed’s LSPosed scope.",
                Modifier.padding(start = 8.dp, top = 14.dp, end = 8.dp, bottom = 8.dp),
            )
        }
        if (m.loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(32.dp))
                }
            }
        }
        itemsIndexed(apps, key = { _, app -> app.pkg }) { i, app ->
            val on = app.pkg in m.state.active
            val ids = m.identity(app.pkg)?.enabled?.size
            SettingRow(
                app.label,
                rowShape(i, apps.size),
                supporting = when {
                    !on || ids == null -> "Off"
                    unscoped?.contains(app.pkg) == true -> "On · Not in LSPosed scope"
                    else -> "On · $ids of ${Fields.ALL.size} fake IDs"
                },
                leading = { AppIcon(m, app.pkg, app.label) },
                trailing = { FakerSwitch(on, { m.setEnabled(app.pkg, it) }, glyph = Glyphs.MASK) },
                onClick = { openApp(app.pkg) },
            )
        }
        if (apps.isEmpty() && !m.loading) {
            item {
                val none = filter == FILTER_ON
                SettingRow(
                    if (none) "No apps are on" else "No matching apps",
                    rowShape(0, 1),
                    glyph = Glyphs.SEARCH,
                    supporting = if (none) "Switch to Installed to choose an app." else "Try a different search.",
                )
            }
        }
    }
}

@Composable
private fun AppIcon(m: AppModel, pkg: String, label: String) {
    val image by produceState(m.icons.get(pkg), pkg) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    m.activity.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
                }.getOrNull()
            }
        }
        value?.let { m.icons.put(pkg, it) }
    }
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(c.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize())
        } else {
            Text(
                label.take(1).uppercase(),
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = c.onSurfaceVariant,
            )
        }
    }
}

/** One app's fake IDs. Apps are turned on and off from the Apps list. */
@Composable
internal fun AppPage(m: AppModel, pkg: String, padding: PaddingValues) {
    var field by remember { mutableStateOf<Fields.Spec?>(null) }
    var preset by remember { mutableStateOf<String?>(null) }
    val on = pkg in m.state.active
    val identity = m.identity(pkg)

    Page(padding) {
        item { PageTitle(m.label(pkg)) }
        item {
            ChipRow {
                Chip(Glyphs.MASK, if (on) "On" else "Off")
                if (identity != null) {
                    Chip(Glyphs.ID_CARD, "${identity.enabled.size} of ${Fields.ALL.size} fake IDs on")
                }
            }
        }
        if (on && m.outOfScope?.contains(pkg) == true) {
            item {
                SettingRow(
                    "Not in LSPosed scope",
                    rowShape(0, 1),
                    Modifier.padding(top = 12.dp),
                    glyph = Glyphs.WARNING,
                    supporting = "Its fake IDs are not used yet. In LSPosed, open AndroidFakerXposed, tick " +
                        "${m.label(pkg)} in its scope, then reopen ${m.label(pkg)}.",
                )
            }
        }
        if (on && identity != null) {
            identityFields(m, pkg, identity, onEdit = { field = it }, onPreset = { preset = it })
        } else {
            item {
                SettingRow(
                    "AndroidFakerXposed is off for this app",
                    rowShape(0, 1),
                    Modifier.padding(top = 12.dp),
                    glyph = Glyphs.MASK,
                    supporting = "Turn it on in the Apps list to give it fake IDs.",
                )
            }
        }
    }

    if (identity == null) return
    field?.let { spec ->
        FieldEditor(
            spec,
            identity.values[spec.key].orEmpty(),
            save = { if (m.setValue(pkg, spec.key, it)) field = null },
            dismiss = { field = null },
        )
    }
    when (preset) {
        "device" -> Drawer(
            { preset = null },
            "Device preset",
            "Updates the model and product details for ${m.label(pkg)}.",
        ) {
            for (d in devicePresets) {
                DrawerOption(d.name, Glyphs.PHONE, d.values["model"]) {
                    m.applyPreset(pkg, d.values, d.values.keys, d.name)
                    preset = null
                }
            }
        }
        "carrier" -> Drawer(
            { preset = null },
            "Carrier preset",
            "Updates the reported carrier and a matching subscriber ID for ${m.label(pkg)}.",
        ) {
            for (c in carrierPresets) {
                DrawerOption(c.name, Glyphs.TOWER, c.code) {
                    val imsi = c.code + Fields.random("imsi").takeLast(15 - c.code.length)
                    val values = mapOf(
                        "operator" to c.code,
                        "operator_name" to c.name,
                        "country" to c.iso,
                        "imsi" to imsi,
                    )
                    m.applyPreset(pkg, values, setOf("operator", "operator_name", "country"), c.name)
                    preset = null
                }
            }
        }
    }
}

private val FIELD_GROUPS = listOf(
    "Identity" to listOf("Identity"),
    "SIM & carrier" to listOf("Mobile", "Carrier"),
    "Wi-Fi & Bluetooth" to listOf("Network"),
    "Device details" to listOf("Device"),
)

private fun glyphFor(group: String) = when (group) {
    "Identity" -> Glyphs.IDENTITY
    "Mobile", "Carrier" -> Glyphs.SIM
    "Network" -> Glyphs.WIFI
    else -> Glyphs.PHONE
}

/** Presets, then every field grouped, each with a switch and a tap-to-edit value. */
private fun LazyListScope.identityFields(
    m: AppModel,
    pkg: String,
    identity: Identity,
    onEdit: (Fields.Spec) -> Unit,
    onPreset: (String) -> Unit,
) {
    item { GroupLabel("Presets") }
    item {
        CardGrid(
            listOf(
                CardItem(
                    Glyphs.PHONE,
                    "Device preset",
                    identity.values["model"].orEmpty(),
                    onClick = { onPreset("device") },
                ),
                CardItem(
                    Glyphs.TOWER,
                    "Carrier preset",
                    identity.values["operator_name"].orEmpty(),
                    onClick = { onPreset("carrier") },
                ),
            )
        )
    }
    for ((title, groups) in FIELD_GROUPS) {
        val specs = Fields.ALL.filter { it.group in groups }
        item(key = "header-$title") { SettingsHeader(title) }
        itemsIndexed(specs, key = { _, spec -> spec.key }) { i, spec ->
            SettingRow(
                spec.title,
                rowShape(i, specs.size),
                supporting = identity.values[spec.key].orEmpty(),
                supportingMono = true,
                trailing = {
                    FakerSwitch(
                        spec.key in identity.enabled,
                        { on -> m.toggleField(pkg, spec.key, on) },
                        glyph = glyphFor(spec.group),
                    )
                },
                onClick = { onEdit(spec) },
            )
        }
    }
}

@Composable
private fun FieldEditor(spec: Fields.Spec, initial: String, save: (String) -> Unit, dismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val validated = runCatching { Fields.normalize(spec.key, text) }
    Drawer(
        dismiss,
        spec.title,
        spec.hint,
        actions = {
            FakerButton(
                "Save",
                { save(validated.getOrThrow()) },
                Modifier.weight(1f),
                enabled = validated.isSuccess,
                medium = true,
            )
        },
    ) {
        OutlinedTextField(
            text,
            { text = it },
            Modifier.fillMaxWidth(),
            label = { Text("Reported value") },
            isError = validated.isFailure,
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            supportingText = { validated.exceptionOrNull()?.message?.let { Text(it) } },
        )
        if (Fields.canRandomize(spec.key)) {
            FakerButton(
                "Generate a value",
                { text = Fields.random(spec.key) },
                Modifier.fillMaxWidth(),
                kind = ButtonKind.OUTLINED,
                glyph = Glyphs.SHUFFLE,
            )
        }
    }
}
