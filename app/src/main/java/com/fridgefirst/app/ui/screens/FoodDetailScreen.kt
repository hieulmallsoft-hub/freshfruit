package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.FoodItem
import com.fridgefirst.app.data.FreshStatus
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF
import com.fridgefirst.app.ui.theme.statusColors

@Composable
fun FoodDetailScreen(
    item: FoodItem,
    remindDays: Int,
    onBack: () -> Unit,
    onUseOne: () -> Unit,
    onMarkUsed: () -> Unit,
    onMoveToShopping: () -> Unit,
    onEdit: () -> Unit,
    onDelete: (wasted: Boolean) -> Unit,
    onShare: () -> Unit,
    onRecipes: () -> Unit,
    onOpened: (Boolean) -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val status = item.status(remindDays)
    val (bannerBg, bannerFg) = statusColors(status)
    val photo = rememberPhoto(item.photoPath)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(260.dp)) {
                Box(Modifier.fillMaxSize().sharedFood(item.id)) {
                    if (photo != null) Image(photo, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Box(
                        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(FF.colors.mint, FF.colors.mintStrong))),
                        contentAlignment = Alignment.Center,
                    ) { Text(item.emoji, fontSize = 120.sp, modifier = Modifier.floaty(5.dp, 2600)) }
                }
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp)) {
                    RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, t("Back"), onBack)
                    Spacer(Modifier.weight(1f))
                    Box {
                        RoundIcon(Icons.Filled.MoreVert, t("More")) { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text(t("Edit")) }, { menu = false; onEdit() }, leadingIcon = { Icon(Icons.Outlined.Edit, null) })
                            DropdownMenuItem({ Text(t("Share")) }, { menu = false; onShare() }, leadingIcon = { Icon(Icons.Outlined.Share, null) })
                            DropdownMenuItem({ Text(t("Delete"), color = FF.colors.danger) }, { menu = false; confirmDelete = true },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = FF.colors.danger) })
                        }
                    }
                }
            }
            Column(
                Modifier.appear(2, 60.dp).offset(y = (-20).dp).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.background).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(item.name, style = MaterialTheme.typography.headlineMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Meta("${item.category.emoji} ${t(item.category.label)}")
                    Meta("${item.storage.emoji} ${t(item.storage.label)}")
                    Meta("⚖️ ${item.quantityText}")
                }
                // Days-left banner
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bannerBg).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Schedule, null, tint = bannerFg)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(daysLeftText(item), style = MaterialTheme.typography.titleLarge, color = bannerFg, fontWeight = FontWeight.ExtraBold)
                        Text(tf(if (status == FreshStatus.EXPIRED) "Expired on %s" else "Expires on %s", item.expiryDate.format(DATE_FMT)), style = MaterialTheme.typography.bodySmall, color = FF.colors.text)
                    }
                }
                if (status == FreshStatus.EXPIRED) {
                    Text(t("This item has expired. Check it before eating, or discard it."), style = MaterialTheme.typography.bodySmall, color = FF.colors.danger)
                }
                OpenedCard(item, onOpened)
                FFCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        InfoRow("🛍️", FF.colors.butter, t("Purchase date"), item.purchaseDate.format(DATE_FMT))
                        InfoRow("📅", FF.colors.pink, t("Expiry date"), item.expiryDate.format(DATE_FMT))
                        if (item.isOpened) {
                            InfoRow("🔓", FF.colors.mint, t("Opened on"), item.openedDate!!.format(DATE_FMT))
                            item.sealedExpiry?.takeIf { it != item.expiryDate }?.let { InfoRow("📦", FF.colors.butter, t("Date on package"), it.format(DATE_FMT)) }
                        }
                        InfoRow(item.storage.emoji, FF.colors.sky, t("Storage location"), t(item.storage.label))
                        InfoRow("⚖️", FF.colors.lavender, t("Quantity"), item.quantityText)
                        InfoRow("📝", FF.colors.peach, t("Notes"), item.notes.ifBlank { "—" })
                    }
                }
                FFCard(Modifier.fillMaxWidth(), color = FF.colors.warnBg, onClick = onRecipes) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("👩‍🍳", fontSize = 26.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tf("What to cook with %s", item.name), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(t("See recipe ideas"), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = FF.colors.warn)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(Modifier.weight(1f), "🥄", t("Use One"), false, onUseOne)
                    ActionTile(Modifier.weight(1f), "✅", t("Mark as Used"), true, onMarkUsed)
                    ActionTile(Modifier.weight(1f), "🛒", t("Move to Shopping"), false, onMoveToShopping)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onEdit, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(50)) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Edit"))
            }
            OutlinedButton(
                { confirmDelete = true }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(50),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = FF.colors.danger),
                border = ButtonDefaults.outlinedButtonBorder(true).copy(brush = androidx.compose.ui.graphics.SolidColor(FF.colors.danger)),
            ) {
                Icon(Icons.Outlined.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("Delete"))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Outlined.Delete, null, tint = FF.colors.danger) },
            title = { Text(tf("Delete %s?", item.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("Why are you removing it? Thrown-away food counts in your waste insights."))
                    Button({ confirmDelete = false; onDelete(true) }, Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = FF.colors.danger)) { Text("🗑️ " + t("I threw it away")) }
                    OutlinedButton({ confirmDelete = false; onDelete(false) }, Modifier.fillMaxWidth()) { Text(t("Added by mistake")) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ confirmDelete = false }) { Text(t("Cancel")) } },
        )
    }
}

/** "Opened it?" card: starts the after-opening timer, or shows it with an undo once started. */
@Composable
private fun OpenedCard(item: FoodItem, onOpened: (Boolean) -> Unit) {
    val days = item.afterOpeningDays ?: return
    if (!item.isOpened) {
        FFCard(Modifier.fillMaxWidth(), color = FF.colors.sky, onClick = { onOpened(true) }) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("📦", fontSize = 26.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Opened it? Tap here"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(tf("Once opened it keeps about %d days, whatever the package says. We'll update the reminder.", days),
                        style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
                }
                Icon(Icons.Outlined.LockOpen, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    } else {
        FFCard(Modifier.fillMaxWidth(), color = FF.colors.mint) {
            Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("🔓", fontSize = 26.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tf("Opened on %s", item.openedDate!!.format(DATE_FMT)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(tf("Use within %d days of opening", days), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
                }
                TextButton({ onOpened(false) }) { Text(t("Undo")) }
            }
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    IconButton(onClick, Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.9f))) {
        Icon(icon, desc, tint = Color(0xFF1C2A1E))
    }
}

@Composable
private fun Meta(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = FF.colors.subtext)
}

@Composable
private fun InfoRow(emoji: String, tint: Color, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        EmojiBadge(emoji, tint, 36.dp)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = FF.colors.subtext, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun ActionTile(modifier: Modifier, emoji: String, label: String, primary: Boolean, onClick: () -> Unit) {
    FFCard(modifier.height(92.dp), color = if (primary) FF.colors.mint else MaterialTheme.colorScheme.surface, onClick = onClick) {
        Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(emoji, fontSize = 26.sp, modifier = Modifier.floaty(2.dp, 1800 + emoji.hashCode() % 600))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (primary) MaterialTheme.colorScheme.primary else FF.colors.text,
                fontWeight = if (primary) FontWeight.ExtraBold else null, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}
