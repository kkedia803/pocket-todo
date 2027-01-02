package io.github.kkedia803.pockettodo.ui

import androidx.compose.material.icons.filled.Lock
import io.github.kkedia803.pockettodo.notify.ReminderScheduler
import android.app.Activity
import androidx.compose.foundation.layout.heightIn
import io.github.kkedia803.pockettodo.ui.theme.ThemeChoice
import androidx.compose.foundation.Image
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kkedia803.pockettodo.BuildConfig
import io.github.kkedia803.pockettodo.R
import io.github.kkedia803.pockettodo.backup.BackupSettings
import io.github.kkedia803.pockettodo.data.AppSettings
import io.github.kkedia803.pockettodo.data.Reminders
import io.github.kkedia803.pockettodo.data.TaskLists
import io.github.kkedia803.pockettodo.data.TaskRepository
import io.github.kkedia803.pockettodo.notify.Notifier
import io.github.kkedia803.pockettodo.notify.NotifyPrefs
import io.github.kkedia803.pockettodo.notify.NotifySettings
import io.github.kkedia803.pockettodo.ui.theme.AppIcons
import io.github.kkedia803.pockettodo.ui.theme.Look
import kotlinx.coroutines.launch

internal enum class SettingsPage(val title: String) {
    HOME("Settings"),
    APPEARANCE("Appearance"),
    REMINDERS("Reminders"),
    BACKUP("Backup and restore"),
    HISTORY("History and data"),
    HELP("Help and feedback"),
}

/** An overview of five groups, each on its own short page. */
@Composable
internal fun SettingsScreen(onBack: () -> Unit, simple: Boolean, onSimple: (Boolean) -> Unit) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    BackHandler(enabled = page != SettingsPage.HOME) { page = SettingsPage.HOME }
    val back = { if (page == SettingsPage.HOME) onBack() else page = SettingsPage.HOME }
    when (page) {
        SettingsPage.HOME -> Page(page.title, back) { Overview(simple, onSimple) { page = it } }
        SettingsPage.APPEARANCE -> Page(page.title, back) { Appearance(simple, onSimple) }
        SettingsPage.REMINDERS -> Page(page.title, back) { ReminderSettings() }
        SettingsPage.BACKUP -> Page(page.title, back) { BackupSettingsSection() }
        SettingsPage.HISTORY -> Page(page.title, back) { HistorySettings() }
        SettingsPage.HELP -> Page(page.title, back) { Help() }
    }
}

@Composable
internal fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Look.page())) {
        HeaderCard {
            HeaderButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Headline(title, Modifier.padding(top = 12.dp, start = 4.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp), content = content)
    }
}

/** Re-read when the window regains focus, so a visit to Android's settings shows straight away. */
@Composable
private fun notificationsAllowed(context: Context): Boolean {
    val focused = LocalWindowInfo.current.isWindowFocused
    // The screenshot renderer has no notification service; treat that as allowed.
    return remember(focused) { runCatching { Notifier.canPost(context) }.getOrDefault(true) }
}

/** Like [notificationsAllowed], for Android's "Alarms and reminders" switch. */
@Composable
private fun exactAlarmsAllowed(context: Context): Boolean {
    val focused = LocalWindowInfo.current.isWindowFocused
    return remember(focused) { runCatching { ReminderScheduler.canExact(context) }.getOrDefault(true) }
}

@Composable
private fun Overview(simple: Boolean, onSimple: (Boolean) -> Unit, open: (SettingsPage) -> Unit) {
    val context = LocalContext.current
    val use24h = remember { DateFormat.is24HourFormat(context) }
    val allowed = notificationsAllowed(context)
    val exact = exactAlarmsAllowed(context)
    val prefs = remember { NotifySettings.load(context) }
    val folder = remember { BackupSettings.folder(context) }
    val backupError = remember { BackupSettings.lastError(context) }

    StylePicker(simple, onSimple)
    NavRow(AppIcons.Tune, "Appearance", "Theme, list style, home screen widget") { open(SettingsPage.APPEARANCE) }
    NavRow(
        Icons.Filled.Notifications, "Reminders",
        when {
            !allowed -> "Notifications are off"
            !prefs.remindersEnabled -> "Task reminders are off"
            !exact -> "Reminders may arrive late"
            else -> listOfNotNull(
                "Morning " + TaskLists.timeLabel(prefs.morningMinutes, use24h).takeIf { prefs.morningEnabled }.orEmpty(),
                "evening " + TaskLists.timeLabel(prefs.eveningMinutes, use24h).takeIf { prefs.eveningEnabled }.orEmpty(),
            ).filter { !it.endsWith(" ") }.joinToString(" · ").ifEmpty { "Task reminders on" }
        },
        warning = !allowed || (prefs.remindersEnabled && !exact),
    ) { open(SettingsPage.REMINDERS) }
    NavRow(
        AppIcons.Backup, "Backup and restore",
        when {
            folder == null -> "Automatic backup is off"
            backupError != null -> backupError
            else -> "Backs up every day"
        },
        warning = folder == null || backupError != null,
    ) { open(SettingsPage.BACKUP) }
    NavRow(AppIcons.History, "History and data", "Completed tasks kept: " + AppSettings.keepLabel(AppSettings.keepCompletedDays(context)).lowercase()) {
        open(SettingsPage.HISTORY)
    }
    NavRow(Icons.Filled.Info, "Help and feedback", "Late reminders, contact, version") { open(SettingsPage.HELP) }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, status: String, warning: Boolean = false, onClick: () -> Unit) {
    GroupCard {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (warning) RowIcon(icon, Look.Sun, Look.OnSun) else RowIcon(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val color = if (warning) Look.onWarning() else MaterialTheme.colorScheme.onSurfaceVariant
                    if (warning) {
                        Icon(Icons.Filled.Warning, contentDescription = null, Modifier.size(14.dp), tint = color)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(status, fontSize = 13.sp, color = color, fontWeight = if (warning) FontWeight.Bold else FontWeight.Medium)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A row inside a card: what it is, what it does, and an optional value. */
@Composable
internal fun ActionRow(icon: ImageVector, title: String, subtitle: String, value: String = "", onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        if (onClick != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun CardDivider() = Box(Modifier.padding(start = 74.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

/** Something is off that the person probably wants on. */
@Composable
internal fun WarningCard(title: String, body: String, action: String, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Look.warning()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(Icons.Filled.Warning, Look.Sun, Look.OnSun)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Look.onWarning())
                Text(body, fontSize = 13.sp, color = Look.onWarning())
            }
        }
        Box(
            Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp).clip(CircleShape).background(Look.OnSun).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(action, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White) }
    }
}

/** Light, dark or follow the phone. The screen is rebuilt to apply it. */
@Composable
private fun ThemePicker() {
    val context = LocalContext.current
    val chosen = AppSettings.theme(context)
    GroupCard {
        Text("Theme", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
        Row(Modifier.padding(12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppSettings.Theme.entries.forEach { theme ->
                val selected = theme == chosen
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .selectable(selected = selected, role = Role.RadioButton) {
                            if (!selected) {
                                AppSettings.setTheme(context, theme)
                                ThemeChoice.tellSystem(context)
                                (context as? Activity)?.recreate()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(theme.label, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Two small pictures of the list, to choose between. */
@Composable
private fun StylePicker(simple: Boolean, onSimple: (Boolean) -> Unit) {
    GroupCard {
        Text("Task list style", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
        Row(Modifier.padding(12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(false to "Colourful", true to "Simple").forEach { (value, label) ->
                val selected = simple == value
                val shape = RoundedCornerShape(18.dp)
                Column(
                    Modifier.weight(1f).clip(shape)
                        .border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, shape)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onSimple(value) })
                        .padding(10.dp),
                ) {
                    listOf(Look.Coral to Color(0xFFC2410C), Look.Sun to Color(0xFF8A5A00), Look.Mint to Look.Teal).forEach { (fill, ring) ->
                        Row(
                            Modifier.padding(bottom = 5.dp).fillMaxWidth().height(24.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (value) MaterialTheme.colorScheme.surfaceContainer else fill).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(10.dp).border(2.dp, if (value) ring else Look.Ink, CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.width(56.dp).height(4.dp).clip(CircleShape)
                                .background(if (value) MaterialTheme.colorScheme.onSurfaceVariant else Look.Ink.copy(alpha = 0.7f)))
                        }
                    }
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(20.dp).clip(CircleShape)
                                .then(if (selected) Modifier.background(MaterialTheme.colorScheme.onSurface) else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)),
                            contentAlignment = Alignment.Center,
                        ) { if (selected) Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.surface) }
                        Spacer(Modifier.width(8.dp))
                        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Appearance(simple: Boolean, onSimple: (Boolean) -> Unit) {
    val context = LocalContext.current
    ThemePicker()
    StylePicker(simple, onSimple)
    GroupCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("What the colours mean", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            listOf(Triple(Look.Coral, "Orange", "High priority"), Triple(Look.Sun, "Yellow", "Carried over"), Triple(Look.Mint, "Mint", "Everything else"))
                .forEach { (color, name, meaning) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(color))
                        Spacer(Modifier.width(12.dp))
                        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(80.dp))
                        Text(meaning, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
        }
    }
    GroupCard {
        ActionRow(AppIcons.Widgets, "Add widget to home screen", "Or long-press the home screen → Widgets → Pocket Todo") { requestPinWidget(context) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val use24h = remember { DateFormat.is24HourFormat(context) }
    var prefs by remember { mutableStateOf(NotifySettings.load(context)) }
    var editingTime by rememberSaveable { mutableStateOf<String?>(null) }

    fun update(p: NotifyPrefs) {
        prefs = p
        NotifySettings.save(context, p)
        scope.launch { TaskRepository.get(context).onChanged() }
    }

    if (!notificationsAllowed(context)) {
        WarningCard("Notifications are off", "Reminders can't reach you until you turn them on.", "Turn on notifications") {
            openNotificationSettings(context)
        }
    }
    if (!exactAlarmsAllowed(context) && prefs.remindersEnabled) {
        WarningCard("Reminders may arrive late", "Let Pocket Todo set alarms so they come at the exact minute.", "Allow alarms and reminders") {
            ReminderScheduler.requestExact(context)
        }
    }
    GroupCard {
        SwitchRow("Task reminders", "Before a task is due, and if it's still not done", prefs.remindersEnabled) { update(prefs.copy(remindersEnabled = it)) }
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        Text("Default reminder", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
        FlowRow(
            Modifier.padding(12.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Reminders.options.forEach { o ->
                Pill(
                    Reminders.label(o), selected = prefs.defaultReminderMinutes == o,
                    selectedColor = MaterialTheme.colorScheme.inverseSurface, selectedContent = MaterialTheme.colorScheme.inverseOnSurface,
                    color = MaterialTheme.colorScheme.surfaceContainer, content = MaterialTheme.colorScheme.onSurface,
                ) { update(prefs.copy(defaultReminderMinutes = o)) }
            }
        }
    }
    GroupCard {
        SwitchRow("Morning plan", "What's on today", prefs.morningEnabled,
            time = TaskLists.timeLabel(prefs.morningMinutes, use24h), onTime = { editingTime = "morning" }) { update(prefs.copy(morningEnabled = it)) }
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        SwitchRow("Evening check-in", "What's still open", prefs.eveningEnabled,
            time = TaskLists.timeLabel(prefs.eveningMinutes, use24h), onTime = { editingTime = "evening" }) { update(prefs.copy(eveningEnabled = it)) }
    }

    editingTime?.let { which ->
        val initial = if (which == "morning") prefs.morningMinutes else prefs.eveningMinutes
        TimeDialog(which, initial, use24h, onDismiss = { editingTime = null }) { m ->
            update(if (which == "morning") prefs.copy(morningMinutes = m) else prefs.copy(eveningMinutes = m))
        }
    }
}

@Composable
private fun SwitchRow(
    title: String, subtitle: String, checked: Boolean, time: String? = null, onTime: () -> Unit = {}, onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        if (time != null && checked) {
            Pill(
                time, selected = false, selectedColor = Color.Unspecified, selectedContent = Color.Unspecified,
                color = MaterialTheme.colorScheme.surfaceContainer, content = MaterialTheme.colorScheme.primary, onClick = onTime,
            )
            Spacer(Modifier.width(8.dp))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun Help() {
    val context = LocalContext.current
    GroupLabel("Reminders and widget on time")
    GroupCard {
        ActionRow(Icons.Filled.Notifications, "Allow background activity", "So reminders and the widget update on time") {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
        }
        CardDivider()
        ActionRow(Icons.Filled.Info, "Reminders arriving late?", "Some phone makers stop background apps. See the fix for yours") {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(batteryHelpUrl()))) }
        }
    }
    GroupLabel("Feedback")
    GroupCard {
        ActionRow(Icons.Filled.Email, "Email feedback", "Opens a draft in your email app") { emailFeedback(context) }
        CardDivider()
        ActionRow(Icons.Filled.Info, "Report on GitHub", "A public issue, in your browser. Needs a GitHub account") { sendFeedback(context) }
    }
    GroupLabel("Privacy")
    GroupCard {
        ActionRow(Icons.Filled.Lock, "Privacy policy", "What stays on your phone. Opens in your browser") { openPrivacyPolicy(context) }
    }
    AboutFooter()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(which: String, initial: Int, use24h: Boolean, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initial / 60, initial % 60, use24h)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (which == "morning") "Morning plan time" else "Evening check-in time") },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun AboutFooter() {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).background(Look.Ink, CircleShape), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.logo_mark), contentDescription = null, Modifier.size(36.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("Pocket Todo", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text("Version ${BuildConfig.VERSION_NAME} · works offline, no account", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
