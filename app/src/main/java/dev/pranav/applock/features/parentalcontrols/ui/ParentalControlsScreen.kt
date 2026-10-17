package dev.pranav.applock.features.parentalcontrols.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.pranav.applock.R
import dev.pranav.applock.data.repository.ParentalControlsRepository
import dev.pranav.applock.features.settings.ui.ActionSettingItem
import dev.pranav.applock.features.settings.ui.SectionTitle
import dev.pranav.applock.features.settings.ui.SettingsCard
import dev.pranav.applock.features.settings.ui.SettingsGroup
import dev.pranav.applock.features.settings.ui.ToggleSettingItem

private val DAY_LABELS = listOf("S", "M", "T", "W", "T", "F", "S")

private fun formatMinuteOfDay(minute: Int): String =
    String.format("%02d:%02d", minute / 60, minute % 60)

private fun formatSeconds(totalSeconds: Int): String =
    if (totalSeconds % 60 == 0 && totalSeconds >= 60) {
        "${totalSeconds / 60} min"
    } else {
        "$totalSeconds sec"
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentalControlsScreen(
    navController: NavController
) {
    val context = LocalContext.current
    val parentalControls = remember { ParentalControlsRepository(context) }

    var enabled by remember { mutableStateOf(parentalControls.isParentalControlsEnabled()) }
    var daysBitmask by remember { mutableIntStateOf(parentalControls.getScheduleDays()) }
    var startMinute by remember { mutableIntStateOf(parentalControls.getScheduleStartMinute()) }
    var endMinute by remember { mutableIntStateOf(parentalControls.getScheduleEndMinute()) }
    var maxAttempts by remember { mutableIntStateOf(parentalControls.getMaxFailedAttempts()) }
    var lockoutSeconds by remember { mutableIntStateOf(parentalControls.getLockoutDurationSeconds()) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showAttemptsPicker by remember { mutableStateOf(false) }
    var showLockoutPicker by remember { mutableStateOf(false) }

    // Status card reads the live enforcement state.
    val scheduleActiveNow = parentalControls.isScheduleRestrictionActive()
    val lockoutRemainingMillis = parentalControls.getLockoutRemainingMillis()

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.parental_controls_title)) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_screen_back_cd)
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding(),
                bottom = innerPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                StatusCard(
                    enabled = enabled,
                    scheduleActiveNow = scheduleActiveNow,
                    lockoutRemainingMillis = lockoutRemainingMillis
                )
            }

            item {
                SettingsGroup(
                    items = listOf(
                        ToggleSettingItem(
                            icon = Icons.Default.FamilyRestroom,
                            title = stringResource(R.string.parental_controls_enable_title),
                            subtitle = stringResource(R.string.parental_controls_enable_desc),
                            checked = enabled,
                            enabled = true,
                            onCheckedChange = { isChecked ->
                                enabled = isChecked
                                parentalControls.setParentalControlsEnabled(isChecked)
                            }
                        )
                    )
                )
            }

            if (enabled) {
                item {
                    SectionTitle(text = stringResource(R.string.parental_controls_schedule_title))
                }

                item {
                    SettingsGroup(
                        items = listOf(
                            ActionSettingItem(
                                icon = Icons.Default.Schedule,
                                title = stringResource(R.string.parental_controls_start_time_title),
                                subtitle = formatMinuteOfDay(startMinute),
                                onClick = { showStartPicker = true }
                            ),
                            ActionSettingItem(
                                icon = Icons.Default.Timer,
                                title = stringResource(R.string.parental_controls_end_time_title),
                                subtitle = formatMinuteOfDay(endMinute),
                                onClick = { showEndPicker = true }
                            )
                        )
                    )
                }

                item {
                    SettingsCard(index = 0, listSize = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.parental_controls_days_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DAY_LABELS.forEachIndexed { index, label ->
                                    val dayBit = 1 shl index
                                    FilterChip(
                                        selected = (daysBitmask and dayBit) != 0,
                                        onClick = {
                                            val newMask = daysBitmask xor dayBit
                                            daysBitmask = newMask
                                            parentalControls.setScheduleDays(newMask)
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SectionTitle(text = stringResource(R.string.parental_controls_lockout_title))
                }

                item {
                    SettingsGroup(
                        items = listOf(
                            ActionSettingItem(
                                icon = Icons.Default.Block,
                                title = stringResource(R.string.parental_controls_max_attempts_title),
                                subtitle = stringResource(
                                    R.string.parental_controls_max_attempts_desc,
                                    maxAttempts
                                ),
                                onClick = { showAttemptsPicker = true }
                            ),
                            ActionSettingItem(
                                icon = Icons.Default.HourglassTop,
                                title = stringResource(R.string.parental_controls_lockout_duration_title),
                                subtitle = stringResource(
                                    R.string.parental_controls_lockout_duration_desc,
                                    formatSeconds(lockoutSeconds)
                                ),
                                onClick = { showLockoutPicker = true }
                            )
                        )
                    )
                }
            }
        }
    }

    if (showStartPicker) {
        TimePickerDialog(
            title = stringResource(R.string.parental_controls_start_time_title),
            initialMinute = startMinute,
            onDismiss = { showStartPicker = false },
            onConfirm = { minute ->
                startMinute = minute
                parentalControls.setScheduleStartMinute(minute)
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        TimePickerDialog(
            title = stringResource(R.string.parental_controls_end_time_title),
            initialMinute = endMinute,
            onDismiss = { showEndPicker = false },
            onConfirm = { minute ->
                endMinute = minute
                parentalControls.setScheduleEndMinute(minute)
                showEndPicker = false
            }
        )
    }

    if (showAttemptsPicker) {
        OptionPickerDialog(
            title = stringResource(R.string.parental_controls_max_attempts_title),
            options = listOf(3, 5, 10),
            selected = maxAttempts,
            label = { attempts -> context.getString(R.string.parental_controls_attempts_option, attempts) },
            onDismiss = { showAttemptsPicker = false },
            onConfirm = { value ->
                maxAttempts = value
                parentalControls.setMaxFailedAttempts(value)
                showAttemptsPicker = false
            }
        )
    }

    if (showLockoutPicker) {
        OptionPickerDialog(
            title = stringResource(R.string.parental_controls_lockout_duration_title),
            options = listOf(30, 60, 300, 900, 1800),
            selected = lockoutSeconds,
            label = { formatSeconds(it) },
            onDismiss = { showLockoutPicker = false },
            onConfirm = { value ->
                lockoutSeconds = value
                parentalControls.setLockoutDurationSeconds(value)
                showLockoutPicker = false
            }
        )
    }
}

@Composable
private fun StatusCard(
    enabled: Boolean,
    scheduleActiveNow: Boolean,
    lockoutRemainingMillis: Long
) {
    SettingsCard(index = 0, listSize = 1) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = when {
                    lockoutRemainingMillis > 0 ->
                        stringResource(
                            R.string.parental_controls_status_lockout,
                            (lockoutRemainingMillis + 999) / 1000
                        )
                    scheduleActiveNow ->
                        stringResource(R.string.parental_controls_status_active)
                    enabled ->
                        stringResource(R.string.parental_controls_status_enabled)
                    else ->
                        stringResource(R.string.parental_controls_status_disabled)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (lockoutRemainingMillis > 0 || scheduleActiveNow) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.parental_controls_status_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(state.hour * 60 + state.minute) }
            ) {
                Text(stringResource(R.string.confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

@Composable
private fun <T> OptionPickerDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onDismiss: () -> Unit,
    onConfirm: (T) -> Unit
) {
    var current by remember { mutableStateOf(selected) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(
                            selected = option == current,
                            onClick = { current = option }
                        )
                        Text(
                            text = label(option),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }) {
                Text(stringResource(R.string.confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
