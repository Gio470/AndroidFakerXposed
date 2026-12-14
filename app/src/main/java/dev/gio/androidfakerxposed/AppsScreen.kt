package dev.gio.androidfakerxposed

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CellTower
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.TheaterComedy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.gio.androidfakerxposed.core.Fields
import dev.gio.androidfakerxposed.ui.*
import dev.gio.fina.ui.component.coui.CouiSegmentedBar
import dev.gio.fina.ui.component.coui.SegmentedColumn
import dev.gio.fina.ui.component.coui.SegmentedDropdownItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val FILTERS = listOf("Installed", "System", "On")
private const val FILTER_ON = 2

@Composable
internal fun AppsPage(m: AppModel, openApp: (String) -> Unit) {
    val view = LocalView.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(if (m.state.active.isNotEmpty()) FILTER_ON else 0) }
    val shown = m.apps.filter { app ->
        when (filter) {
            0 -> !app.system
            1 -> app.system
            else -> app.pkg in m.state.active
        }
    }
    val unscoped = m.outOfScope.orEmpty().toSet()

    fun LazyListScope.apps(list: List<InstalledApp>) =
        itemsIndexed(list, key = { _, app -> app.pkg }, contentType = { _, _ -> "app" }) { i, app ->
            val on = app.pkg in m.state.active
            FakerRow(
                i,
                list.size,
                app.label,
                when {
                    !on -> "Off"
                    app.pkg in unscoped -> "On · Not in LSPosed scope"
                    else -> "On · ${m.identity(app.pkg)?.enabled?.size ?: 0} of ${Fields.ALL.size} fake IDs"
                },
                onClick = { openApp(app.pkg) },
                leading = { AppIcon(m, app.pkg) },
                leadingSize = AppIconSize,
                trailing = { FakerSwitch(on, { m.setEnabled(app.pkg, it) }, app.label) },
            )
        }

    FakerSearchPage(
        "Apps",
        "Search apps",
        query,
        { query = it },
        results = {
            val text = query.trim()
            val found = if (text.isEmpty()) {
                emptyList()
            } else {
                m.apps.filter { it.label.contains(text, true) || it.pkg.contains(text, true) }
            }
            if (text.isNotEmpty() && found.isEmpty()) item("none") { FakerEmptyMessage("No apps found") }
            apps(found)
        },
    ) {
        item("filter") {
            CouiSegmentedBar(
                FILTERS,
                filter,
                {
                    filter = it
                    Feedback.tap(view)
                },
                Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
            )
        }
        if (shown.isEmpty() && !m.loading) {
            item("empty") {
                FakerEmptyMessage(if (filter == FILTER_ON) "No apps are on" else "No apps", Icons.Outlined.GridView)
            }
        }
        apps(shown)
    }
}

private val AppIconSize = 40.dp

@Composable
private fun AppIcon(m: AppModel, pkg: String) {
    val image by produceState(m.icons.get(pkg), pkg) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    m.activity.packageManager.getApplicationIcon(pkg).toBitmap(120, 120).asImageBitmap()
                }.getOrNull()
            }
        }
        value?.let { m.icons.put(pkg, it) }
    }
    Box(Modifier.size(AppIconSize).clip(CircleShape)) { image?.let { Image(it, null, Modifier.fillMaxSize()) } }
}

private val FIELD_GROUPS = listOf(
    "Identity" to listOf("Identity"),
    "SIM & carrier" to listOf("Mobile", "Carrier"),
    "Wi-Fi & Bluetooth" to listOf("Network"),
    "Device details" to listOf("Device"),
)

/** One app's fake IDs. */
@Composable
internal fun AppPage(m: AppModel, pkg: String) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val label = m.label(pkg)
    val identity = m.identity(pkg)

    FakerPage(label, spacing = 0.dp) {
        if (pkg !in m.state.active || identity == null) {
            item {
                FakerStart(Icons.Outlined.TheaterComedy, "Off", "Turn it on to give $label fake IDs.") {
                    FakerButton({ m.setEnabled(pkg, true) }, Modifier.fillMaxWidth()) { Text("Turn on") }
                }
            }
            return@FakerPage
        }
        if (m.outOfScope?.contains(pkg) == true) {
            item("scope") {
                FakerCard(Modifier.padding(bottom = 12.dp), fakerColors.tint) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Outlined.ErrorOutline, null)
                        Text("Its fake IDs are not used yet. Add $label to AndroidFakerXposed's scope in LSPosed, then reopen it.")
                    }
                }
            }
        }
        item("presets") { Presets(m, pkg, identity) }
        for ((title, groups) in FIELD_GROUPS) {
            val specs = Fields.ALL.filter { it.group in groups }
            item("title-$title") { FakerGroupTitle(title) }
            itemsIndexed(specs, key = { _, spec -> spec.key }, contentType = { _, _ -> "field" }) { i, spec ->
                FakerRow(
                    i,
                    specs.size,
                    spec.title,
                    identity.values[spec.key].orEmpty(),
                    onClick = { editing = spec.key },
                    mono = true,
                    trailing = {
                        FakerSwitch(spec.key in identity.enabled, { m.toggleField(pkg, spec.key, it) }, spec.title)
                    },
                )
            }
        }
    }

    editing?.let { key ->
        FieldEditor(
            Fields.get(key),
            identity?.values?.get(key).orEmpty(),
            save = { if (m.setValue(pkg, key, it)) editing = null },
            dismiss = { editing = null },
        )
    }
}

@Composable
private fun Presets(m: AppModel, pkg: String, identity: Identity) {
    SegmentedColumn(content = {
        item {
            SegmentedDropdownItem(
                Icons.Outlined.PhoneAndroid,
                "Device preset",
                devicePresets.map { it.name },
                devicePresets.indexOfFirst { preset -> preset.values.all { (key, value) -> identity.values[key] == value } },
                identity.values["model"].orEmpty(),
            ) {
                val preset = devicePresets[it]
                m.applyPreset(pkg, preset.values, preset.values.keys, preset.name)
            }
        }
        item {
            SegmentedDropdownItem(
                Icons.Outlined.CellTower,
                "Carrier preset",
                carrierPresets.map { it.name },
                carrierPresets.indexOfFirst {
                    identity.values["operator"] == it.code && identity.values["operator_name"] == it.name
                },
                identity.values["operator_name"].orEmpty(),
            ) {
                val preset = carrierPresets[it]
                val values = mapOf(
                    "operator" to preset.code,
                    "operator_name" to preset.name,
                    "country" to preset.iso,
                    "imsi" to preset.code + Fields.random("imsi").takeLast(15 - preset.code.length),
                )
                m.applyPreset(pkg, values, setOf("operator", "operator_name", "country"), preset.name)
            }
        }
    })
}

@Composable
private fun FieldEditor(spec: Fields.Spec, initial: String, save: (String) -> Unit, dismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val value = runCatching { Fields.normalize(spec.key, text) }
    FakerDialog(
        dismiss,
        spec.title,
        confirmAction("Save", enabled = value.isSuccess) { save(value.getOrThrow()) },
        dismissAction("Cancel", onClick = dismiss),
    ) {
        Text(value.exceptionOrNull()?.message ?: spec.hint, color = if (value.isSuccess) fakerColors.summary else MaterialTheme.colorScheme.error)
        FakerField(text, { text = it }, "Reported value")
        if (Fields.canRandomize(spec.key)) {
            FakerTonalButton({ text = Fields.random(spec.key) }, Modifier.fillMaxWidth()) { Text("Generate a value") }
        }
    }
}
