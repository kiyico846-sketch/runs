package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.RunsRepository
import com.example.data.local.GoalEntity
import com.example.data.local.HabitEntity
import com.example.ui.RunsUiState
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RunsTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(
    state: RunsUiState,
    openCreateTrigger: Int,
    onAddGoal: (String, String, String) -> Unit,
    onToggleGoal: (GoalEntity) -> Unit,
    onDeleteGoal: (GoalEntity) -> Unit,
    onAddHabit: (String, String, Int) -> Unit,
    onCheckInHabit: (HabitEntity) -> Unit,
    onDeleteHabit: (HabitEntity) -> Unit
) {
    val haptics = rememberRunsHaptics()
    var filter by remember { mutableIntStateOf(0) }
    var showCreateSheet by remember { mutableStateOf(false) }

    LaunchedEffect(openCreateTrigger) {
        if (openCreateTrigger > 0) showCreateSheet = true
    }

    val bestStreak = state.habits.maxOfOrNull { it.bestStreak } ?: 0
    val completedGoalsCount = state.goals.count { it.isCompleted }
    val habitsDoneToday = state.habits.count { it.lastCompletedEpochDay == RunsRepository.currentEpochDay() }
    val progressRatio = if (state.goals.isEmpty()) 0f else completedGoalsCount.toFloat() / state.goals.size.toFloat()
    val todayEpochDay = RunsRepository.currentEpochDay()

    val filteredGoals = when (filter) {
        2 -> emptyList()
        else -> state.goals
    }
    val filteredHabits = if (filter == 1) emptyList() else state.habits

    val statusTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(modifier = Modifier.fillMaxSize()) {
        Ios27AmbientOrbBackdrop(
            primaryOrb = RunsTheme.colors.skyAccent,
            secondaryOrb = RunsTheme.colors.coach,
            tertiaryOrb = RunsTheme.colors.success
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp + statusTopInset, bottom = 112.dp + navBottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Hábitos",
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Disciplina digital um dia por vez",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = {
                        haptics.confirm()
                        showCreateSheet = true
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("habits_new_button")
                ) {
                    Icon(RunsSymbols.PlusThin, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Novo")
                }
            }
        }

        item {
            Ios27GlassCard(
                modifier = Modifier.runsStaggeredEntrance(0),
                cornerRadius = 28.dp,
                tintAccent = if (progressRatio >= 0.5f) RunsTheme.colors.success else MaterialTheme.colorScheme.primary,
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Progresso de hoje", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                        Text(
                            text = "$completedGoalsCount de ${state.goals.size} metas concluídas",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(label = "Recorde · ${bestStreak}d", dotColor = RunsTheme.colors.warning)
                }
                Spacer(modifier = Modifier.height(14.dp))
                Ios27IridescentProgressBar(
                    progress = progressRatio,
                    startLabel = "0",
                    endLabel = "${state.goals.size}"
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$completedGoalsCount/${state.goals.size}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Text("Metas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "$habitsDoneToday/${state.habits.size}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Text("Hábitos hoje", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${bestStreak}d",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = RunsTheme.colors.warning
                                )
                                Text("Recorde", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .runsStaggeredEntrance(1)
            ) {
                val filterLabels = listOf("Todos", "Metas", "Hábitos")
                filterLabels.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = filter == idx,
                        onClick = {
                            haptics.tick()
                            filter = idx
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = filterLabels.size),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("habits_filter_$idx")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }

        if (filteredGoals.isEmpty() && filteredHabits.isEmpty()) {
            item {
                Box(modifier = Modifier.runsStaggeredEntrance(2)) {
                    EmptyStatePanel(
                        icon = RunsSymbols.TargetDiamond,
                        title = "Comece sua rotina de disciplina",
                        description = "Adicione metas diárias, semanais ou hábitos recorrentes para o Winners celebrar com você.",
                        actionLabel = "Criar meta ou hábito",
                        onAction = { showCreateSheet = true }
                    )
                }
            }
        }

        if (filteredGoals.isNotEmpty()) {
            item {
                InsetGroupedSection(
                    title = "Metas",
                    modifier = Modifier.runsStaggeredEntrance(2)
                ) {
                    filteredGoals.forEachIndexed { idx, goal ->
                        if (idx > 0) InsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleGoal(goal) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (goal.isCompleted) RunsSymbols.DiamondCheck else RunsSymbols.OpenRing,
                                contentDescription = "Alternar meta",
                                tint = if (goal.isCompleted) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = goal.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    textDecoration = if (goal.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                )
                                Text(
                                    text = (if (goal.frequency == "semanal") "Semanal" else "Diária") +
                                        if (goal.description.isNotBlank()) " · ${goal.description}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteGoal(goal) }) {
                                Icon(RunsSymbols.TrashThin, contentDescription = "Excluir meta ${goal.title}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        if (filteredHabits.isNotEmpty()) {
            item {
                InsetGroupedSection(
                    title = "Hábitos & sequências",
                    modifier = Modifier.runsStaggeredEntrance(3)
                ) {
                    filteredHabits.forEachIndexed { idx, habit ->
                        if (idx > 0) InsetDivider()
                        val doneToday = habit.lastCompletedEpochDay == todayEpochDay
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCheckInHabit(habit) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (doneToday) RunsTheme.colors.successContainer else RunsTheme.colors.warningContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (doneToday) RunsSymbols.TrendCheck else RunsSymbols.StreakSpark,
                                        contentDescription = "Check-in do hábito",
                                        tint = if (doneToday) RunsTheme.colors.success else RunsTheme.colors.warning,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(habit.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Sequência: ${habit.currentStreak}d · Recorde: ${habit.bestStreak}d",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (doneToday) RunsTheme.colors.successContainer else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (doneToday) "Feito" else "Marcar",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                    color = if (doneToday) RunsTheme.colors.success else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteHabit(habit) }) {
                                Icon(RunsSymbols.TrashThin, contentDescription = "Excluir hábito ${habit.title}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showCreateSheet) {
        var isHabit by remember { mutableStateOf(false) }
        var title by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var frequency by remember { mutableStateOf("diaria") }
        var category by remember { mutableStateOf("disciplina") }
        var targetPerWeek by remember { mutableFloatStateOf(7f) }

        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isHabit) "Novo hábito recorrente" else "Nova meta",
                    style = MaterialTheme.typography.headlineMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !isHabit, onClick = { isHabit = false }, shape = RoundedCornerShape(999.dp), label = { Text("Meta") }, modifier = Modifier.heightIn(min = 48.dp))
                    FilterChip(selected = isHabit, onClick = { isHabit = true }, shape = RoundedCornerShape(999.dp), label = { Text("Hábito") }, modifier = Modifier.heightIn(min = 48.dp))
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título") },
                    placeholder = { Text(if (isHabit) "Ex.: Desligar telas às 22h30" else "Ex.: 2 sessões de foco profundo") },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_title_input")
                )
                if (!isHabit) {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Detalhes (opcional)") },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = frequency == "diaria", onClick = { frequency = "diaria" }, shape = RoundedCornerShape(999.dp), label = { Text("Diária") }, modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = frequency == "semanal", onClick = { frequency = "semanal" }, shape = RoundedCornerShape(999.dp), label = { Text("Semanal") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("disciplina" to "Disciplina", "foco" to "Foco", "sono" to "Sono").forEach { (key, label) ->
                            FilterChip(selected = category == key, onClick = { category = key }, shape = RoundedCornerShape(999.dp), label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                    Text("Frequência semanal: ${targetPerWeek.toInt()}x/semana", style = MaterialTheme.typography.bodySmall)
                    Slider(value = targetPerWeek, onValueChange = { targetPerWeek = it }, valueRange = 1f..7f, steps = 5)
                }
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            if (isHabit) onAddHabit(title, category, targetPerWeek.toInt())
                            else onAddGoal(title, description, frequency)
                            showCreateSheet = false
                        }
                    },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("create_save_button")
                ) { Text("Salvar") }
            }
        }
    }
}
