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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

private enum class PasscodeStep { VERIFY_CURRENT, ENTER_NEW, CONFIRM_NEW }

private const val MIN_PARENTAL_PASSCODE_LENGTH = 4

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

    // Parental passcode: this whole screen is gated behind it once it is set.
    var authorized by remember { mutableStateOf(!parentalControls.isParentalPasscodeSet()) }
    var passcodeStep by remember { mutableStateOf<PasscodeStep?>(null) }

    // Status card reads the live enforcement state.
    val scheduleActiveNow = parentalControls.isScheduleRestrictionActive()
    val lockoutRemainingMillis = parentalControls.getLockoutRemainingMillis()

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    if (!authorized) {
        ParentalGateScreen(
            parentalControls = parentalControls,
            onAuthenticated = { authorized = true },
            onCancelled = { navController.popBackStack() }
        )
        return
    }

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

            item {
                SettingsGroup(
                    items = listOf(
                        ActionSettingItem(
                            icon = Icons.Default.Password,
                            title = stringResource(R.string.parental_passcode_title),
                            subtitle = if (parentalControls.isParentalPasscodeSet())
                                stringResource(R.string.parental_passcode_set)
                            else
                                stringResource(R.string.parental_passcode_not_set),
                            onClick = {
                                passcodeStep =
                                    if (parentalControls.isParentalPasscodeSet())
                                        PasscodeStep.VERIFY_CURRENT
                                    else PasscodeStep.ENTER_NEW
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
                                // Weighted chips share the row width, so all
                                // seven days stay visible on any screen size
                                // instead of the last chip being clipped.
                                DAY_LABELS.forEachIndexed { index, label ->
                                    val dayBit = 1 shl index
                                    FilterChip(
                                        modifier = Modifier.weight(1f),
                                        selected = (daysBitmask and dayBit) != 0,
                                        onClick = {
                                            val newMask = daysBitmask xor dayBit
                                            daysBitmask = newMask
                                            parentalControls.setScheduleDays(newMask)
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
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

    passcodeStep?.let { step ->
        ParentalPasscodeDialog(
            step = step,
            parentalControls = parentalControls,
            onStepChange = { passcodeStep = it },
            onDismiss = { passcodeStep = null }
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

@Composable
private fun ParentalGateScreen(
    parentalControls: ParentalControlsRepository,
    onAuthenticated: () -> Unit,
    onCancelled: () -> Unit
) {
    var passcode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val wrongMessage = stringResource(R.string.parental_passcode_wrong)

    val lockoutRemainingMillis = parentalControls.getLockoutRemainingMillis()
    val lockedOut = lockoutRemainingMillis > 0L

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            Text(
                text = stringResource(R.string.parental_gate_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.parental_gate_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            OutlinedTextField(
                value = passcode,
                onValueChange = {
                    passcode = it
                    error = null
                },
                label = { Text(stringResource(R.string.parental_passcode_title)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = error != null,
                supportingText = {
                    when {
                        lockedOut -> Text(
                            stringResource(
                                R.string.parental_lockout_toast,
                                (lockoutRemainingMillis + 999) / 1000
                            ),
                            color = MaterialTheme.colorScheme.error
                        )
                        error != null -> Text(
                            error!!,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCancelled) {
                    Text(stringResource(R.string.cancel_button))
                }
                Button(
                    enabled = !lockedOut && passcode.isNotEmpty(),
                    onClick = {
                        if (parentalControls.validateParentalPasscode(passcode)) {
                            parentalControls.resetFailedAttempts()
                            onAuthenticated()
                        } else {
                            parentalControls.registerFailedAttempt()
                            error = wrongMessage
                            passcode = ""
                        }
                    }
                ) {
                    Text(stringResource(R.string.confirm_button))
                }
            }
        }
    }
}

@Composable
private fun ParentalPasscodeDialog(
    step: PasscodeStep,
    parentalControls: ParentalControlsRepository,
    onStepChange: (PasscodeStep) -> Unit,
    onDismiss: () -> Unit
) {
    var fieldValue by remember { mutableStateOf("") }
    var pendingNew by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(step) {
        fieldValue = ""
        error = null
    }

    val wrongMessage = stringResource(R.string.parental_passcode_wrong)
    val mismatchMessage = stringResource(R.string.parental_passcode_mismatch)
    val tooShortMessage = stringResource(R.string.parental_passcode_too_short)

    fun proceedFromEnterNew() {
        if (fieldValue.length < MIN_PARENTAL_PASSCODE_LENGTH) {
            error = tooShortMessage
        } else {
            pendingNew = fieldValue
            onStepChange(PasscodeStep.CONFIRM_NEW)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (step) {
                    PasscodeStep.VERIFY_CURRENT -> stringResource(R.string.parental_passcode_enter_title)
                    PasscodeStep.ENTER_NEW -> stringResource(R.string.parental_passcode_new_title)
                    PasscodeStep.CONFIRM_NEW -> stringResource(R.string.parental_passcode_confirm_title)
                }
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = {
                        fieldValue = it
                        error = null
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = error != null,
                    supportingText = error?.let { msg -> { Text(msg) } },
                    singleLine = true
                )
                if (step == PasscodeStep.VERIFY_CURRENT) {
                    TextButton(
                        onClick = {
                            if (parentalControls.validateParentalPasscode(fieldValue)) {
                                parentalControls.clearParentalPasscode()
                                onDismiss()
                            } else {
                                error = wrongMessage
                                fieldValue = ""
                            }
                        }
                    ) {
                        Text(stringResource(R.string.parental_passcode_remove))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = fieldValue.isNotEmpty(),
                onClick = {
                    when (step) {
                        PasscodeStep.VERIFY_CURRENT -> {
                            if (parentalControls.validateParentalPasscode(fieldValue)) {
                                onStepChange(PasscodeStep.ENTER_NEW)
                            } else {
                                error = wrongMessage
                                fieldValue = ""
                            }
                        }
                        PasscodeStep.ENTER_NEW -> proceedFromEnterNew()
                        PasscodeStep.CONFIRM_NEW -> {
                            if (fieldValue == pendingNew) {
                                parentalControls.setParentalPasscode(pendingNew)
                                onDismiss()
                            } else {
                                error = mismatchMessage
                                onStepChange(PasscodeStep.ENTER_NEW)
                            }
                        }
                    }
                }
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
