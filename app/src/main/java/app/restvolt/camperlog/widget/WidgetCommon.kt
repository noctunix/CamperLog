package app.restvolt.camperlog.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.restvolt.camperlog.ui.theme.AccentColor

internal fun AccentColor.widgetColors() = ColorProviders(light = light, dark = dark)

/** Hintergrund, Rundung und Innenabstand, die alle Widgets der App teilen; [verticalPadding] verkleinert ihn für einzeilige Widgets. */
@Composable
internal fun GlanceModifier.widgetSurface(verticalPadding: Dp = 8.dp): GlanceModifier = this
    .fillMaxSize()
    .appWidgetBackground()
    .background(GlanceTheme.colors.widgetBackground)
    .cornerRadius(20.dp)
    .padding(horizontal = 12.dp, vertical = verticalPadding)

@Composable
internal fun WidgetText(text: String, bold: Boolean = false, secondary: Boolean = false, maxLines: Int = 1) {
    Text(
        text = text,
        style = TextStyle(
            color = if (secondary) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
            fontSize = if (bold) 16.sp else 13.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
        maxLines = maxLines,
    )
}

@Composable
internal fun ErrorText(text: String) {
    Text(text = text, style = TextStyle(color = GlanceTheme.colors.error, fontSize = 13.sp, fontWeight = FontWeight.Normal), maxLines = 1)
}
