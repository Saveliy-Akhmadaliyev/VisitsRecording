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
import ru.plasmadynamics.visits.mobile.net.UnauthorizedException

/**
 * Главный экран: вкладки «Запланированные / Ожидают отправки / Завершённые»,
 * плашка синхронизации + кнопка «Обновить» и «Выйти».
 */
@Composable
fun VisitsScreen(onOpenVisit: (String) -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as App).container
    val scope = rememberCoroutineScope()

    val visits by container.db.visitDao().observeAll().collectAsState(initial = emptyList())
    var syncing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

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
        // Шапка: имя инспектора + статус синхронизации; «Обновить» и «Выйти».
        AppHeader(
            title = "Визиты",
            subtitle = listOfNotNull(
                container.authStore.fullName,
                "Синхронизировано: " +
                    (container.prefs.lastSyncedAt?.let { formatIsoShort(it) } ?: "ещё не было"),
            ).joinToString(" · "),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    enabled = !syncing,
                    onClick = {
                        scope.launch {
                            syncing = true
                            error = null
                            val failure = runCatching { container.syncRepository.syncNow() }
                                .exceptionOrNull()
                            if (failure is UnauthorizedException) {
                                container.authRepository.handleUnauthorized()
                                onLogout()
                            } else {
                                error = failure?.message
                            }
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
                TextButton(
                    onClick = {
                        scope.launch {
                            container.authRepository.logout()
                            onLogout()
                        }
                    },
                ) {
                    Text("Выйти", color = Color.White)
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

private fun formatIsoShort(iso: String): String = try {
    formatMillis(java.time.Instant.parse(iso).toEpochMilli())
} catch (e: Exception) {
    iso
}
