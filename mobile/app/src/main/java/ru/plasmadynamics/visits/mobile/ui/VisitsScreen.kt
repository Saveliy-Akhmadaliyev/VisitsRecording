package ru.plasmadynamics.visits.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.plasmadynamics.visits.mobile.App
import ru.plasmadynamics.visits.mobile.db.SyncStatus
import ru.plasmadynamics.visits.mobile.db.VisitEntity
import ru.plasmadynamics.visits.mobile.net.UserOut

/**
 * Главный экран: вкладки «Запланированные / Ожидают отправки / Завершённые»,
 * плашка синхронизации + кнопка «Обновить».
 */
@Composable
fun VisitsScreen(onOpenVisit: (String) -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val scope = rememberCoroutineScope()

    val visits by container.db.visitDao().observeAll().collectAsState(initial = emptyList())
    var syncing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var inspectorChosen by remember { mutableStateOf(container.prefs.inspectorId != null) }

    if (!inspectorChosen) {
        InspectorPicker(onPicked = {
            container.prefs.inspectorId = it
            inspectorChosen = true
        })
        return
    }

    val planned = visits.filter { it.isPlanned() }
    val pending = visits.filter { it.syncStatus == SyncStatus.PENDING_SYNC }
    val done = visits.filter { it.isDone() }

    var tab by remember { mutableStateOf(0) }
    val tabs = listOf(
        "Запланированные" to planned.size,
        "Ожидают отправки" to pending.size,
        "Завершённые" to done.size,
    )

    Column(Modifier.fillMaxSize()) {
        // Шапка: статус синхронизации + «Обновить»
        AppHeader(
            title = "Визиты",
            subtitle = "Синхронизировано: " +
                (container.prefs.lastSyncedAt?.let { formatIsoShort(it) } ?: "ещё не было"),
        ) {
            FilledTonalButton(
                enabled = !syncing,
                onClick = {
                    scope.launch {
                        syncing = true
                        error = null
                        error = runCatching { container.syncRepository.syncNow() }
                            .exceptionOrNull()?.message
                        syncing = false
                    }
                },
            ) {
                if (syncing) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Обновить")
                }
            }
        }
        error?.let {
            Text(
                it,
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Вкладки-счётчики
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, (title, count) ->
                val selected = tab == i
                Surface(
                    selected = selected,
                    onClick = { tab = i },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                ) {
                    Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), style = MaterialTheme.typography.titleLarge)
                        Text(title, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, minLines = 2)
                    }
                }
            }
        }

        val list = when (tab) {
            0 -> planned
            1 -> pending
            else -> done
        }
        if (list.isEmpty()) {
            Text(
                "Нет визитов",
                Modifier.fillMaxWidth().padding(32.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.id }) { visit ->
                    VisitCard(visit, onClick = { onOpenVisit(visit.id) })
                }
            }
        }
    }
}

@Composable
private fun VisitCard(visit: VisitEntity, onClick: () -> Unit) {
    Panel(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(visit.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            StatusChip(visit.status)
        }
        Text(visit.locationName, style = MaterialTheme.typography.bodyMedium)
        Text(
            formatMillis(visit.scheduledAt) +
                if (visit.syncStatus == SyncStatus.PENDING_SYNC) ", ожидает отправки" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * DEV-заглушка вместо экрана входа: аутентификации на беке ещё нет, поэтому
 * инспектор выбирается из списка (TODO: заменить на логин/пароль + JWT).
 */
@Composable
private fun InspectorPicker(onPicked: (String) -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    var users by remember { mutableStateOf<List<UserOut>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            val all = container.api.users()
            users = all.filter { it.role == "INSPECTOR" && it.isActive }
        } catch (e: Exception) {
            error = e.message
        }
    }

    Column(Modifier.fillMaxSize()) {
        AppHeader("Выберите инспектора", "Временный экран: аутентификация появится позже")
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when (val list = users) {
                null -> if (error == null) CircularProgressIndicator()
                else -> list.forEach { user ->
                    Panel(Modifier.clip(RoundedCornerShape(14.dp)).clickable { onPicked(user.id) }) {
                        Text(user.fullName, style = MaterialTheme.typography.titleMedium)
                        Text(user.login, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun formatIsoShort(iso: String): String = try {
    formatMillis(java.time.Instant.parse(iso).toEpochMilli())
} catch (e: Exception) {
    iso
}
