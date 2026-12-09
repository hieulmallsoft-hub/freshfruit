package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class Dlg { NONE, NAME, BACKUP, LANGUAGE, THEME, REMIND, TIME, IMPORT, SAMPLE, CLEAR, ACCOUNT, DELETE_ACCOUNT, FAMILY, JOIN, LEAVE }

/** What the account & family section can do; each runs in the background and reports back. */
class CloudActions(
    val signIn: () -> Unit,
    val signOut: () -> Unit,
    val deleteAccount: () -> Unit,
    val createInvite: (onCode: (String?) -> Unit) -> Unit,
    val shareInvite: (String) -> Unit,
    val join: (code: String, bringItems: Boolean, onDone: (ok: Boolean) -> Unit) -> Unit,
    val leave: () -> Unit,
)

@Composable
fun ProfileScreen(
    state: AppState,
    onBack: () -> Unit,
    onBell: () -> Unit,
    onSettings: ((Settings) -> Settings) -> Unit,
    onExport: () -> Unit,
    onImport: (String) -> Boolean,
    onLoadSample: () -> Unit,
    onClearAll: () -> Unit,
    onShareFridge: () -> Unit,
    onStats: () -> Unit,
    onIntro: () -> Unit,
    cloud: com.fridgefirst.app.cloud.CloudState = com.fridgefirst.app.cloud.CloudState(),
    cloudActions: CloudActions? = null,
) {
    var dlg by remember { mutableStateOf(Dlg.NONE) }
    val s = state.settings
    val used = state.logs.count { it.type == LogType.USED }
    val wasted = state.logs.count { it.type == LogType.DISCARDED }

    Column(Modifier.fillMaxSize()) {
        FFTopBar(t("Profile"), onBack = onBack) {
            IconButton(onBell) { Icon(Icons.Outlined.Notifications, t("Notifications")) }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // User card
            FFCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                        FridgeMascot(Modifier.size(60.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(t("Keep your food fresh and reduce food waste"), style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                    }
                    OutlinedButton({ dlg = Dlg.NAME }, contentPadding = PaddingValues(horizontal = 12.dp), shape = RoundedCornerShape(50)) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(14.dp)); Spacer(Modifier.width(4.dp))
                        Text(t("Edit Profile"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (cloud.available && cloudActions != null) CloudCard(cloud, cloudActions) { dlg = it }
            // Stats
            Row(Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onStats), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat(Modifier.weight(1f), "🧺", "${state.foods.size}", t("In fridge"))
                MiniStat(Modifier.weight(1f), "🍽️", "$used", t("Used up"))
                MiniStat(Modifier.weight(1f), "🗑️", "$wasted", t("Thrown away"))
            }
            // Settings
            FFCard(Modifier.fillMaxWidth()) {
                SettingRow("💾", FF.colors.sky, t("Backup & Data"),
                    if (s.lastBackup > 0) tf("Last backup: %s", fmt(s.lastBackup)) else t("Back up, restore or delete your data")) { dlg = Dlg.BACKUP }
                Divider()
                SettingRow("📤", FF.colors.lavender, t("Share fridge list"), t("Send what's in your fridge to family as a message"), onClick = onShareFridge)
                Divider()
                SettingRow("🔔", FF.colors.butter, t("Notifications"), t("Expiry alerts & reminders"),
                    trailing = { Switch(s.notificationsEnabled, { v -> onSettings { it.copy(notificationsEnabled = v) } }) }) {
                    onSettings { it.copy(notificationsEnabled = !it.notificationsEnabled) }
                }
                Divider()
                SettingRow("📊", FF.colors.mint, t("Waste Insights"), t("Charts of used vs. thrown-away food"), onClick = onStats)
                Divider()
                SettingRow("⏰", FF.colors.peach, t("Remind me"), tf("%d days before expiry", s.remindDays)) { dlg = Dlg.REMIND }
                Divider()
                SettingRow("🕗", FF.colors.pink, t("Reminder time"), tf("Every day at %s", formatTime(s.reminderHour, s.reminderMinute))) { dlg = Dlg.TIME }
                Divider()
                SettingRow("🌏", FF.colors.sky, t("Language"), s.language.label) { dlg = Dlg.LANGUAGE }
                Divider()
                SettingRow("🎨", FF.colors.lavender, t("Appearance"), t(s.theme.label)) { dlg = Dlg.THEME }
                Divider()
                SettingRow("✨", FF.colors.butter, t("View the intro again"), t("The welcome screens from the first launch"), onClick = onIntro)
            }
            Text("FridgeFirst v1.0", Modifier.fillMaxWidth().padding(bottom = 12.dp), color = FF.colors.subtext,
                style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }

    when (dlg) {
        Dlg.NAME -> {
            var name by remember { mutableStateOf(s.userName) }
            AlertDialog(
                onDismissRequest = { dlg = Dlg.NONE },
                title = { Text(t("Edit Profile")) },
                text = { OutlinedTextField(name, { name = it.take(40) }, label = { Text(t("Your name")) }, singleLine = true) },
                confirmButton = { TextButton({ if (name.isNotBlank()) onSettings { it.copy(userName = name.trim()) }; dlg = Dlg.NONE }) { Text(t("Save")) } },
                dismissButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Cancel")) } },
            )
        }
        Dlg.BACKUP -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            icon = { Icon(Icons.Outlined.CloudSync, null) },
            title = { Text(t("Backup & Data")) },
            text = {
                Column {
                    Text(t("Export your data as text and keep it somewhere safe (Drive, email, notes). Paste it back to restore. Photos are not included."),
                        style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton({ onExport(); dlg = Dlg.NONE }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Upload, null); Spacer(Modifier.width(6.dp)); Text(t("Export backup")) }
                    OutlinedButton({ dlg = Dlg.IMPORT }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Download, null); Spacer(Modifier.width(6.dp)); Text(t("Import backup")) }
                    Spacer(Modifier.height(8.dp))
                    TextButton({ dlg = Dlg.SAMPLE }, Modifier.fillMaxWidth()) { Text(t("Try with sample data")) }
                    TextButton({ dlg = Dlg.CLEAR }, Modifier.fillMaxWidth()) { Text(t("Delete all data"), color = FF.colors.danger) }
                }
            },
            confirmButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Close")) } },
        )
        Dlg.IMPORT -> {
            var text by remember { mutableStateOf("") }
            var error by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { dlg = Dlg.NONE },
                title = { Text(t("Import backup")) },
                text = {
                    OutlinedTextField(text, { text = it; error = false }, Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 260.dp),
                        label = { Text(t("Paste backup JSON")) }, isError = error,
                        supportingText = if (error) ({ Text(t("Invalid backup data")) }) else null)
                },
                confirmButton = { TextButton({ if (onImport(text)) dlg = Dlg.NONE else error = true }) { Text(t("Import")) } },
                dismissButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Cancel")) } },
            )
        }
        Dlg.SAMPLE -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            title = { Text(t("Try with sample data")) },
            text = { Text(t("All your food, shopping list and history will be replaced with sample data.")) },
            confirmButton = { TextButton({ onLoadSample(); dlg = Dlg.NONE }) { Text(t("Load sample data"), color = FF.colors.danger) } },
            dismissButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Cancel")) } },
        )
        Dlg.CLEAR -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = FF.colors.danger) },
            title = { Text(t("Delete all data?")) },
            text = { Text(t("All food, photos, the shopping list and your history will be deleted. Your settings are kept. This can't be undone.")) },
            confirmButton = { TextButton({ onClearAll(); dlg = Dlg.NONE }) { Text(t("Delete everything"), color = FF.colors.danger) } },
            dismissButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Cancel")) } },
        )
        Dlg.LANGUAGE -> ChoiceDialog(t("Language"), AppLanguage.entries.map { it.label }, s.language.ordinal, { dlg = Dlg.NONE }) { i ->
            onSettings { it.copy(language = AppLanguage.entries[i]) }
        }
        Dlg.THEME -> ChoiceDialog(t("Appearance"), ThemeMode.entries.map { t(it.label) }, s.theme.ordinal, { dlg = Dlg.NONE }) { i ->
            onSettings { it.copy(theme = ThemeMode.entries[i]) }
        }
        Dlg.TIME -> ReminderTimeDialog(s.reminderHour, s.reminderMinute, { dlg = Dlg.NONE }) { h, m ->
            onSettings { it.copy(reminderHour = h, reminderMinute = m) }; dlg = Dlg.NONE
        }
        Dlg.REMIND -> ChoiceDialog(t("Remind me"), (1..7).map { tf("%d days before expiry", it) }, s.remindDays - 1, { dlg = Dlg.NONE }) { i ->
            onSettings { it.copy(remindDays = i + 1) }
        }
        Dlg.ACCOUNT -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            icon = { Icon(Icons.Outlined.AccountCircle, null) },
            title = { Text(cloud.user?.name ?: t("Account")) },
            text = {
                Column {
                    cloud.user?.email?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(8.dp))
                    Text(t("Your food, shopping list and history are saved to your account and kept in sync on every phone you sign in on."),
                        style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton({ cloudActions?.signOut(); dlg = Dlg.NONE }, Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, null); Spacer(Modifier.width(6.dp)); Text(t("Sign out"))
                    }
                    TextButton({ dlg = Dlg.DELETE_ACCOUNT }, Modifier.fillMaxWidth()) { Text(t("Delete account"), color = FF.colors.danger) }
                }
            },
            confirmButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Close")) } },
        )
        Dlg.DELETE_ACCOUNT -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            icon = { Icon(Icons.Outlined.DeleteForever, null, tint = FF.colors.danger) },
            title = { Text(t("Delete account?")) },
            text = { Text(t("Your account is deleted. If nobody else shares your fridge, its food, photos and history are deleted from the cloud too. This can't be undone.")) },
            confirmButton = { TextButton({ cloudActions?.deleteAccount(); dlg = Dlg.NONE }) { Text(t("Delete account"), color = FF.colors.danger) } },
            dismissButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Cancel")) } },
        )
        Dlg.FAMILY -> {
            var code by remember { mutableStateOf<String?>(null) }
            var loading by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { dlg = Dlg.NONE },
                icon = { Text("👨‍👩‍👧", fontSize = 28.sp) },
                title = { Text(t("Family fridge")) },
                text = {
                    Column {
                        Text(t("Everyone in the family sees and edits the same fridge and shopping list, live."),
                            style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                        Spacer(Modifier.height(10.dp))
                        cloud.members.forEach { m ->
                            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(28.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                                    Text(m.name.take(1).uppercase(), fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(if (m.uid == cloud.user?.uid) tf("%s (you)", m.name) else m.name)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (code != null) {
                            Text(t("Invite code (valid 48 hours)"), style = MaterialTheme.typography.labelMedium)
                            Text(code!!.chunked(3).joinToString(" "), style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, letterSpacing = 3.sp)
                            OutlinedButton({ cloudActions?.shareInvite(code!!) }, Modifier.fillMaxWidth()) {
                                Icon(Icons.Outlined.Share, null); Spacer(Modifier.width(6.dp)); Text(t("Send code"))
                            }
                        } else {
                            Button({ loading = true; cloudActions?.createInvite { code = it; loading = false } }, Modifier.fillMaxWidth(), enabled = !loading) {
                                Icon(Icons.Outlined.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text(t("Invite family"))
                            }
                        }
                        OutlinedButton({ dlg = Dlg.JOIN }, Modifier.fillMaxWidth()) { Text(t("Join with a code")) }
                        if (cloud.members.size > 1) TextButton({ dlg = Dlg.LEAVE }, Modifier.fillMaxWidth()) { Text(t("Leave this family"), color = FF.colors.danger) }
                    }
                },
                confirmButton = { TextButton({ dlg = Dlg.NONE }) { Text(t("Close")) } },
            )
        }
        Dlg.JOIN -> {
            var code by remember { mutableStateOf("") }
            var bring by remember { mutableStateOf(true) }
            var loading by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { dlg = Dlg.NONE },
                title = { Text(t("Join with a code")) },
                text = {
                    Column {
                        OutlinedTextField(code, { code = it.uppercase().take(8) }, label = { Text(t("Invite code")) }, singleLine = true)
                        if (state.foods.isNotEmpty() || state.shopping.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().clickable { bring = !bring }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(bring, { bring = it })
                                Text(tf("Bring my %d items into the family fridge", state.foods.size + state.shopping.size),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton({ loading = true; cloudActions?.join(code, bring) { ok -> loading = false; if (ok) dlg = Dlg.NONE } },
                        enabled = !loading && code.replace(" ", "").length >= 6) { Text(t("Join")) }
                },
                dismissButton = { TextButton({ dlg = Dlg.FAMILY }) { Text(t("Cancel")) } },
            )
        }
        Dlg.LEAVE -> AlertDialog(
            onDismissRequest = { dlg = Dlg.NONE },
            title = { Text(t("Leave this family?")) },
            text = { Text(t("You'll start again with an empty fridge of your own. The family keeps its food and list.")) },
            confirmButton = { TextButton({ cloudActions?.leave(); dlg = Dlg.NONE }) { Text(t("Leave"), color = FF.colors.danger) } },
            dismissButton = { TextButton({ dlg = Dlg.FAMILY }) { Text(t("Cancel")) } },
        )
        Dlg.NONE -> Unit
    }
}

@Composable
private fun CloudCard(cloud: com.fridgefirst.app.cloud.CloudState, actions: CloudActions, open: (Dlg) -> Unit) {
    FFCard(Modifier.fillMaxWidth()) {
        val user = cloud.user
        if (user == null) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EmojiBadge("☁️", FF.colors.sky, 38.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("Sync & share with family"), style = MaterialTheme.typography.titleSmall)
                        Text(t("Keep your fridge safe in the cloud, use it on several phones and share it with your family."),
                            style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(actions.signIn, Modifier.fillMaxWidth(), enabled = !cloud.busy, shape = RoundedCornerShape(14.dp)) {
                    if (cloud.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text("G", fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.width(8.dp)); Text(t("Sign in or create account"))
                }
            }
        } else {
            SettingRow("☁️", FF.colors.sky, t("Account"),
                if (cloud.householdId == null) (cloud.error ?: t("Connecting…")) else tf("Synced · %s", user.email ?: user.name)) { open(Dlg.ACCOUNT) }
            Divider()
            val others = cloud.members.filter { it.uid != user.uid }
            SettingRow("👨‍👩‍👧", FF.colors.peach, t("Family fridge"),
                if (others.isEmpty()) t("Just you. Invite family to share this fridge")
                else tf("Shared with %s", others.joinToString(", ") { it.name })) { open(Dlg.FAMILY) }
        }
    }
}

private fun fmt(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, HH:mm"))

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(start = 66.dp, end = 16.dp), color = FF.colors.outline.copy(alpha = 0.7f))

@Composable
private fun MiniStat(modifier: Modifier, emoji: String, value: String, label: String) {
    FFCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 20.sp)
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext)
        }
    }
}

@Composable
private fun SettingRow(emoji: String, tint: Color, title: String, subtitle: String, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EmojiBadge(emoji, tint, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext)
        }
        if (trailing != null) trailing() else Icon(Icons.Filled.ChevronRight, null, tint = FF.colors.subtext)
    }
}

@Composable
private fun ChoiceDialog(title: String, options: List<String>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { i, o ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .selectable(i == selected) { onPick(i); onDismiss() }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(i == selected, null)
                        Spacer(Modifier.width(8.dp))
                        Text(o)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(t("Close")) } },
    )
}
