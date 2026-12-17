package tw.fridgemates.app

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.clip

internal val BrandFace = FontFamily(Font(R.font.brand))
internal val DisplayFace = FontFamily(Font(R.font.display_tc))

private fun bodyStyle(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontSize = size.sp, lineHeight = line.sp,
        fontWeight = weight, letterSpacing = 0.2.sp)

internal val Forest: Color @Composable get() = if (LocalNight.current) Color(0xFFABDCC4) else LocalScene.current.dark
internal val Sage: Color @Composable get() = if (LocalNight.current) Color(0xFF29473E) else LocalScene.current.wash
internal val Cream: Color @Composable get() = if (LocalNight.current) Color(0xFF111C18) else LocalScene.current.paper
internal val Ink = Color(0xFF192D27)
internal val Muted: Color @Composable get() = if (LocalNight.current) Color(0xFFB6C5BC) else Color(0xFF626961)

@Composable
internal fun FridgeMatesTheme(content: @Composable () -> Unit) {
    SceneProvider {
        val view = androidx.compose.ui.platform.LocalView.current
        val night = LocalNight.current
        val activity = androidx.activity.compose.LocalActivity.current
        androidx.compose.runtime.SideEffect {
            activity?.window?.let { window ->
                val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !night
                controller.isAppearanceLightNavigationBars = !night
            }
        }
        SceneTheme(content)
    }
}

@Composable
private fun SceneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (LocalNight.current) darkColorScheme(
            primary = Forest, onPrimary = Color(0xFF10291E), secondaryContainer = Sage,
            primaryContainer = Sage, onPrimaryContainer = Forest, secondary = Forest,
            surfaceVariant = Color(0xFF263A31), onSurfaceVariant = Muted,
            surfaceContainer = Color(0xFF1E3028), surfaceContainerHigh = Color(0xFF283E34),
            surfaceContainerHighest = Color(0xFF314C40), surfaceContainerLow = Color(0xFF17271F),
            onSecondaryContainer = Forest, background = Cream, surface = Color(0xFF1C2923),
            onBackground = Color(0xFFF1F6EF), onSurface = Color(0xFFF1F6EF),
            outlineVariant = Color(0xFF40524A), tertiary = Color(0xFFFFCC8A), tertiaryContainer = Color(0xFF533A23)
        ) else lightColorScheme(
            primary = Forest, onPrimary = Color.White,
            primaryContainer = Sage, onPrimaryContainer = Forest,
            secondary = Forest, onSecondary = Color.White,
            secondaryContainer = Sage, onSecondaryContainer = Forest,
            tertiary = Color(0xFF884900), tertiaryContainer = Color(0xFFFFF0D6),
            background = Cream, onBackground = Ink,
            surface = Color.White, onSurface = Ink,
            surfaceVariant = Color(0xFFF0EEE6), onSurfaceVariant = Muted,
            surfaceContainer = Color(0xFFF0EEE6),
            surfaceContainerLow = Color.White, surfaceContainerHighest = Cream,
            surfaceContainerHigh = Color(0xFFECEBE2),
            outline = Color(0xFF74847E), outlineVariant = Color(0xFFDFDFD4),
            error = Color(0xFFAF312B), errorContainer = Color(0xFFFFE8E5),
        ),
        typography = Typography(
            headlineLarge = bodyStyle(32, 42, FontWeight.Bold),
            headlineMedium = bodyStyle(26, 36, FontWeight.Bold),
            headlineSmall = bodyStyle(23, 32, FontWeight.Bold),
            titleLarge = bodyStyle(21, 30, FontWeight.Bold),
            titleMedium = bodyStyle(18, 26, FontWeight.SemiBold),
            titleSmall = bodyStyle(16, 24, FontWeight.SemiBold),
            bodyLarge = bodyStyle(16, 25),
            bodyMedium = bodyStyle(15, 23),
            bodySmall = bodyStyle(13, 20),
            labelLarge = bodyStyle(15, 21, FontWeight.SemiBold),
            labelMedium = bodyStyle(13, 19, FontWeight.Medium),
            labelSmall = bodyStyle(12, 18, FontWeight.Medium),
        ),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
        ),
        content = content,
    )
}

@Composable
internal fun BrandHeader(action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        BrandMark(40)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Wordmark()
            Text("一櫃子的日常", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        action()
    }
}

@Composable
internal fun Glyph(@androidx.annotation.DrawableRes id: Int, description: String? = null,
    tint: Color = LocalContentColor.current, size: Int = 22) {
    Icon(androidx.compose.ui.res.painterResource(id), description, Modifier.size(size.dp), tint)
}

@Composable
internal fun SummaryMetric(
    value: Int, label: String, icon: Int, modifier: Modifier, tint: Color,
    selected: Boolean, onSelect: () -> Unit,
) {
    val background = animateColorAsState(
        if (selected) Color.White.copy(alpha = .13f) else Color.Transparent, label = "metric"
    )
    Column(modifier.clip(MaterialTheme.shapes.small).background(background.value)
        .selectable(selected, role = Role.Tab, onClick = onSelect).padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        androidx.compose.animation.AnimatedContent(value, label = "inventory count") { count ->
            Text(count.toString(), fontFamily = BrandFace, fontSize = 30.sp, lineHeight = 34.sp, color = tint)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Glyph(icon, tint = tint, size = 16)
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

internal val Champagne = Color(0xFFFFD99B)

@Composable
internal fun Wordmark() {
    Text("FridgeMates", fontFamily = BrandFace, fontSize = 21.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        color = Forest, letterSpacing = (-0.65).sp)
}

@Composable
internal fun OrchardPanel(title: String, detail: String, customTitle: Boolean = false, scene: Scene = LocalScene.current, content: @Composable () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(
        scene.gradient, MaterialTheme.shapes.large)) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(scene.art),
            null, Modifier.align(Alignment.TopEnd).width(116.dp))
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Column(Modifier.padding(end = 90.dp).heightIn(min = 60.dp), verticalArrangement = Arrangement.Center) {
                Text(title, fontFamily = if (customTitle) FontFamily.SansSerif else DisplayFace,
                    fontWeight = if (customTitle) FontWeight.SemiBold else FontWeight.Normal, fontSize = 26.sp, lineHeight = 36.sp,
                    color = Color(0xFFFFFAEE), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Spacer(Modifier.height(5.dp))
                Text(detail, color = Champagne, style = MaterialTheme.typography.bodySmall)
            }
            content()
        }
    }
}

@Composable
internal fun FridgeEmptyState(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_pantry),
            null, Modifier.size(144.dp, 108.dp))
        Spacer(Modifier.height(6.dp))
        Text(title, fontFamily = DisplayFace, fontSize = 22.sp, lineHeight = 32.sp)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = Muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
internal fun BrandMark(size: Int) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(29)), contentAlignment = Alignment.Center) {
        val art = Modifier.requiredSize((size * 1.48f).dp)
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.launcher_field), null, art)
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.launcher_mark), null, art)
    }
}
