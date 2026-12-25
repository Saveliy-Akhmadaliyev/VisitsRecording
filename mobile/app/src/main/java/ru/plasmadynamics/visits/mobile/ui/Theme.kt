package ru.plasmadynamics.visits.mobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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

val Navy = Color(0xFF0F172A)
val NavyMuted = Color(0xFF94A3B8)
private val Accent = Color(0xFF1D4ED8)
private val Ok = Color(0xFF15803D)
private val Warn = Color(0xFFB45309)
private val Danger = Color(0xFFDC2626)
private val Muted = Color(0xFF64748B)

private val Colors = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F0FF),
    onPrimaryContainer = Navy,
    background = Color(0xFFF5F6FA),
    onBackground = Navy,
    surface = Color.White,
    onSurface = Navy,
    onSurfaceVariant = Muted,
    outline = Color(0xFFD4D8E2),
    outlineVariant = Color(0xFFE6E8EF),
    error = Danger,
)

@Composable
fun VisitsTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = Colors,
        typography = base.copy(
            titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
            titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
        ),
    ) {
        Surface(Modifier.fillMaxSize(), color = Colors.background, content = content)
    }
}

fun statusColor(status: String): Color = when (status) {
    "COMPLETED" -> Ok
    "IN_PROGRESS" -> Warn
    "OVERDUE" -> Danger
    "CANCELLED" -> Muted
    else -> Accent
}

/** Тёмная шапка экрана, заходит под статус-бар. */
@Composable
fun AppHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth().background(Navy).statusBarsPadding()
            .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack, contentPadding = PaddingValues(end = 16.dp)) {
                Text("‹  Назад", color = Color.White)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
                subtitle?.let { Text(it, color = NavyMuted, style = MaterialTheme.typography.bodySmall) }
            }
            action()
        }
    }
}

/** Белая карточка с тонкой рамкой. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun StatusChip(status: String) {
    val color = statusColor(status)
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.12f)) {
        Text(
            statusLabel(status),
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Крупная главная кнопка во всю ширину. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(14.dp)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

/** Вариант ответа: выбранный залит, остальные с рамкой. */
@Composable
fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val sized = modifier.heightIn(min = 52.dp)
    val padding = PaddingValues(horizontal = 8.dp)
    if (selected) {
        Button(onClick, sized, shape = shape, contentPadding = padding) { Text(text) }
    } else {
        OutlinedButton(onClick, sized, shape = shape, contentPadding = padding) { Text(text, color = Navy) }
    }
}
