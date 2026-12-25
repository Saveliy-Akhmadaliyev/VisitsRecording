package ru.plasmadynamics.visits.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ru.plasmadynamics.visits.mobile.db.TemplateFieldEntity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ru.plasmadynamics.visits.mobile.App

/**
 * Детали визита: объект, адрес, плановое время, маршрут в навигатор,
 * ответы (если заполнены) и кнопка «Начать проверку».
 */
@Composable
fun VisitDetailsScreen(visitId: String, onBack: () -> Unit, onStartCheck: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val data by container.db.visitDao().observeWithChecklist(visitId).collectAsState(initial = null)

    val visit = data?.visit

    // Названия пунктов шаблона, чтобы ответы читались как «вопрос: ответ».
    var fields by remember { mutableStateOf<List<TemplateFieldEntity>>(emptyList()) }
    LaunchedEffect(visit?.templateId) {
        visit?.templateId?.let { id ->
            fields = container.db.templateDao().getById(id)?.fields?.sortedBy { it.orderIndex } ?: emptyList()
        }
    }
    if (visit == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) { Text("Загрузка…") }
        return
    }

    Column(Modifier.fillMaxSize()) {
        AppHeader(visit.name, visit.locationName, onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Panel {
                StatusChip(visit.status)
                Info("Объект", visit.locationName)
                Info("Адрес", visit.locationAddress)
                Info("План", formatMillis(visit.scheduledAt))
                visit.completedAt?.let { Info("Закрыт", formatMillis(it)) }

                // Маршрут в навигатор (если у объекта заданы координаты)
                val lat = visit.targetLat
                val lon = visit.targetLon
                if (lat != null && lon != null) {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(visit.locationName)})")
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        },
                    ) { Text("Построить маршрут") }
                }
            }

            val answers = data?.answers.orEmpty()
            if (answers.isNotEmpty()) {
                Text("Ответы", style = MaterialTheme.typography.titleMedium)
                answers.sortedBy { a -> fields.indexOfFirst { it.id == a.fieldId } }.forEach { answer ->
                    val photos = data?.mediaFiles.orEmpty().count { it.answerId == answer.id }
                    val value = when (answer.value) {
                        "YES" -> "Да"
                        "NO" -> "Нет"
                        null -> "—"
                        else -> answer.value
                    }
                    Panel {
                        Info(fields.find { it.id == answer.fieldId }?.title ?: "Пункт", value.orEmpty())
                        if (answer.hasIssue) {
                            Text(
                                "Проблема" + (answer.comment?.let { ": $it" } ?: ""),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        if (photos > 0) Text("Фото: $photos", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (visit.status in setOf("PLANNED", "OVERDUE", "IN_PROGRESS")) {
            Box(Modifier.navigationBarsPadding().padding(12.dp)) {
                PrimaryButton(
                    if (visit.status == "IN_PROGRESS") "Продолжить проверку" else "Начать проверку",
                    onStartCheck,
                )
            }
        }
    }
}

@Composable
private fun Info(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
