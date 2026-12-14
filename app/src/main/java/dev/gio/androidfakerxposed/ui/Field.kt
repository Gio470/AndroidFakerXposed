package dev.gio.androidfakerxposed.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import com.itos.coui.textfield.TextField
import com.itos.coui.theme.CouiTheme

/** Where an ID is typed. Long ones wrap. */
@Composable
internal fun FakerField(value: String, onValueChange: (String) -> Unit, label: String) = TextField(
    value = value,
    onValueChange = onValueChange,
    modifier = Modifier.fillMaxWidth().clip(FakerShapes.inner).background(fakerColors.fill),
    maxLines = 4,
    dark = CouiTheme.isDark,
    textStyle = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
    title = label,
)
