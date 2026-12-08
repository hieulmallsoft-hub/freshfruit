package com.fridgefirst.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.LocalLang
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.i18n.tf
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF

@Composable
fun RecipesScreen(state: AppState, focusFood: FoodItem?, onBack: () -> Unit, onRecipe: (String) -> Unit, onClearFocus: () -> Unit) {
    val matches = remember(state.foods, state.settings.remindDays, focusFood?.id) {
        suggestRecipes(state.foods, state.settings.remindDays, focusFood?.id)
    }
    Column(Modifier.fillMaxSize()) {
        FFTopBar(t("Recipe Ideas"), onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GradientHeader(Modifier.fillMaxWidth().height(104.dp)) {
                    Column(Modifier.align(Alignment.CenterStart).padding(20.dp).fillMaxWidth(0.7f)) {
                        Text(t("Cook before it spoils"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Text(t("Recipes that use what's expiring first"), style = MaterialTheme.typography.bodySmall, color = FF.colors.text)
                    }
                    Text("👩‍🍳", fontSize = 52.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp))
                }
            }
            if (focusFood != null) {
                item {
                    InputChip(
                        selected = true, onClick = onClearFocus,
                        label = { Text(tf("With %s", focusFood.name)) },
                        leadingIcon = { Text(focusFood.emoji) },
                        trailingIcon = { Text("✕") },
                    )
                }
            }
            if (matches.isEmpty()) {
                item {
                    EmptyState("🍳", t("No recipe ideas yet"),
                        if (focusFood != null) t("No saved recipe uses this item. Try clearing the filter.")
                        else t("Add more food to your fridge and we'll suggest what to cook."))
                }
            }
            items(matches, key = { it.recipe.id }) { m -> RecipeRow(m, state.settings.remindDays) { onRecipe(m.recipe.id) } }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun RecipeRow(m: RecipeMatch, remind: Int, onClick: () -> Unit) {
    val lang = LocalLang.current
    FFCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                Text(m.recipe.emoji, fontSize = 34.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(m.recipe.name(lang), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(13.dp), tint = FF.colors.subtext)
                    Spacer(Modifier.width(3.dp))
                    Text(tf("%d min", m.recipe.minutes), style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
                    Text("  ·  " + tf("%d/%d ingredients", m.matched.count { !it.first.optional }, m.recipe.ings.count { !it.optional }),
                        style = MaterialTheme.typography.labelMedium, color = FF.colors.subtext)
                }
                Spacer(Modifier.height(4.dp))
                val urgent = m.matched.filter { it.second.status(remind) == FreshStatus.EXPIRING }
                if (urgent.isNotEmpty()) {
                    Text("⏳ " + tf("Uses %s", urgent.joinToString(", ") { it.second.name }),
                        style = MaterialTheme.typography.labelMedium, color = FF.colors.warn, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Text("✓ " + tf("Uses %s", m.matched.joinToString(", ") { it.second.name }),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (m.missing.isNotEmpty()) {
                    Text(tf("Missing: %s", m.missing.joinToString(", ") { it.label(lang) }),
                        style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(Icons.Filled.ChevronRight, null, tint = FF.colors.subtext)
        }
    }
}

/** Compact card for horizontal lists (Home). */
@Composable
fun RecipeMiniCard(m: RecipeMatch, onClick: () -> Unit) {
    val lang = LocalLang.current
    FFCard(Modifier.width(158.dp), onClick = onClick) {
        Column(Modifier.padding(10.dp)) {
            Box(
                Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(FF.colors.warnBg, FF.colors.mint))),
                contentAlignment = Alignment.Center,
            ) { Text(m.recipe.emoji, fontSize = 38.sp) }
            Spacer(Modifier.height(8.dp))
            Text(m.recipe.name(lang), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (m.urgent > 0) "⏳ " + tf("Uses %d expiring", m.urgent) else tf("%d min", m.recipe.minutes),
                style = MaterialTheme.typography.labelSmall,
                color = if (m.urgent > 0) FF.colors.warn else FF.colors.subtext, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun RecipeDetailScreen(
    state: AppState,
    recipeId: String,
    onBack: () -> Unit,
    onCook: (List<String>) -> Unit,
    onAddMissing: (List<Pair<String, Category>>) -> Unit,
) {
    val lang = LocalLang.current
    val recipe = RECIPES.firstOrNull { it.id == recipeId } ?: return
    val match = remember(state.foods, recipeId) {
        suggestRecipes(state.foods, state.settings.remindDays).firstOrNull { it.recipe.id == recipeId }
    }
    val matched = match?.matched.orEmpty()
    var confirmCook by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        FFTopBar(recipe.name(lang), onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(FF.colors.warnBg, FF.colors.mint, FF.colors.mintStrong))),
                contentAlignment = Alignment.Center,
            ) { Text(recipe.emoji, fontSize = 84.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("⏱ " + tf("%d min", recipe.minutes), style = MaterialTheme.typography.labelLarge, color = FF.colors.subtext)
                Text("🧺 " + tf("%d ingredients", recipe.ings.size), style = MaterialTheme.typography.labelLarge, color = FF.colors.subtext)
            }

            SectionTitle(t("Ingredients"))
            FFCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    recipe.ings.forEach { ing ->
                        val food = matched.firstOrNull { it.first == ing }?.second
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (food != null) Icon(Icons.Filled.CheckCircle, t("In your fridge"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            else Icon(Icons.Outlined.RadioButtonUnchecked, t("Missing"), tint = FF.colors.subtext, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(ing.label(lang) + if (ing.optional) " (${t("optional")})" else "", style = MaterialTheme.typography.bodyMedium)
                                if (food != null) Text("${food.emoji} ${food.name} · ${food.quantityText}", style = MaterialTheme.typography.labelSmall, color = FF.colors.subtext)
                            }
                            if (food != null) StatusLine(food, state.settings.remindDays)
                        }
                    }
                }
            }

            SectionTitle(t("Steps"))
            recipe.steps(lang).forEachIndexed { i, step ->
                Row {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 3.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        val missing = recipe.ings.filter { ing -> !ing.optional && matched.none { it.first == ing } }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                { onAddMissing(missing.map { it.label(lang) to it.category }) },
                Modifier.weight(1f).height(52.dp), enabled = missing.isNotEmpty(), shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Outlined.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(if (missing.isEmpty()) t("Have everything") else tf("Buy %d missing", missing.size), maxLines = 1)
            }
            Button({ confirmCook = true }, Modifier.weight(1f).height(52.dp), enabled = matched.isNotEmpty(), shape = RoundedCornerShape(50)) {
                Icon(Icons.Outlined.Restaurant, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("I cooked this"))
            }
        }
    }

    if (confirmCook) {
        AlertDialog(
            onDismissRequest = { confirmCook = false },
            title = { Text(t("I cooked this")) },
            text = {
                Column {
                    Text(t("We'll use one portion of each of these:"))
                    Spacer(Modifier.height(8.dp))
                    matched.forEach { (_, f) -> Text("${f.emoji} ${f.name} · ${f.quantityText}") }
                }
            },
            confirmButton = { TextButton({ confirmCook = false; onCook(matched.map { it.second.id }) }) { Text(t("Confirm")) } },
            dismissButton = { TextButton({ confirmCook = false }) { Text(t("Cancel")) } },
        )
    }
}
