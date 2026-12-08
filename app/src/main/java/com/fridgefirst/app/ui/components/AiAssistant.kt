package com.fridgefirst.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.data.*
import com.fridgefirst.app.i18n.LocalLang
import com.fridgefirst.app.ui.theme.FF
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The fridge assistant: a draggable mascot bubble that floats over every screen and opens a chat panel.
 * The quick-question chips are answered on the phone from the user's own fridge data: what's expiring,
 * what to cook, what to buy, how to store things. When signed in, free-text questions go to the cloud
 * assistant (Claude, via a Cloud Function); if that fails or the user is offline, the on-phone answers are used.
 */

/** Where the assistant can send the user. */
class AiActions(
    val openFood: (String) -> Unit,
    val openRecipe: (String) -> Unit,
    val openRecipes: () -> Unit,
    val openShopping: () -> Unit,
    val addFood: () -> Unit,
    /** Cloud assistant for typed questions: (question, previous turns as fromUser/text) -> answer, or null if unreachable. */
    val askCloud: (suspend (String, List<Pair<Boolean, String>>) -> String?)? = null,
)

private data class ChatAction(val label: String, val run: () -> Unit)
private data class ChatMsg(val fromUser: Boolean, val text: String, val actions: List<ChatAction> = emptyList())

private enum class Topic { EXPIRING, COOK, SHOP, TIPS, INVENTORY, UNKNOWN }

/** Floating bubble + the chat sheet. Place it last inside a full-screen Box so it draws on top. */
@Composable
fun BoxScope.AiFridgeAssistant(state: AppState, visible: Boolean, actions: AiActions) {
    var open by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    var area by remember { mutableStateOf(IntOffsetSize(0, 0)) }
    val bubblePx = with(density) { 56.dp.toPx() }
    val marginPx = with(density) { 10.dp.toPx() }
    // Position in px from the top-left; starts at the right edge, a bit below the middle.
    var placed by remember { mutableStateOf(false) }
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val urgent = state.foods.count { it.status(state.settings.remindDays) != FreshStatus.FRESH }

    Box(Modifier.matchParentSize().onSizeChanged {
        area = IntOffsetSize(it.width, it.height)
        if (!placed && it.width > 0) {
            placed = true
            scope.launch { x.snapTo(it.width - bubblePx - marginPx); y.snapTo(it.height * 0.72f) }
        }
    })

    AnimatedVisibility(
        visible && placed && !open,
        enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = 400f)) + fadeIn(),
        exit = androidx.compose.animation.scaleOut() + androidx.compose.animation.fadeOut(),
        modifier = Modifier.offset { IntOffset(x.value.roundToInt(), y.value.roundToInt()) },
    ) {
        AiBubble(
            urgent = urgent,
            modifier = Modifier.pointerInput(area) {
                detectDragGestures(
                    onDragEnd = {
                        // Snap to the nearest side, like a chat head.
                        val toLeft = x.value + bubblePx / 2 < area.w / 2
                        scope.launch { x.animateTo(if (toLeft) marginPx else area.w - bubblePx - marginPx, spring(dampingRatio = 0.6f, stiffness = 300f)) }
                    },
                ) { change, drag ->
                    change.consume()
                    scope.launch {
                        x.snapTo((x.value + drag.x).coerceIn(0f, area.w - bubblePx))
                        y.snapTo((y.value + drag.y).coerceIn(bubblePx, area.h - bubblePx * 1.6f))
                    }
                }
            },
            onClick = { open = true },
        )
    }

    if (open) AiChatSheet(state, actions, onDismiss = { open = false })
}

private data class IntOffsetSize(val w: Int, val h: Int)

@Composable
private fun AiBubble(urgent: Int, modifier: Modifier, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "ai")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "spin")
    val halo by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearOutSlowInEasing)), label = "halo")
    val sparkle by t.animateFloat(0.75f, 1.15f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "sparkle")
    val ring = listOf(Color(0xFF43A047), Color(0xFF26C6DA), Color(0xFF7E57C2), Color(0xFFFFB300), Color(0xFF43A047))
    Box(modifier.size(56.dp).floaty(4.dp, 2400), contentAlignment = Alignment.Center) {
        // Expanding "listening" halo.
        Box(
            Modifier.size(56.dp).graphicsLayer { scaleX = 1f + 0.35f * halo; scaleY = scaleX; alpha = 0.45f * (1f - halo) }
                .clip(CircleShape).background(Color(0xFF66BB6A)),
        )
        // Spinning gradient ring = the "AI" glow.
        Box(
            Modifier.size(52.dp).shadow(8.dp, CircleShape).rotate(spin).clip(CircleShape)
                .background(Brush.sweepGradient(ring)),
        )
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(Color.White).bouncyClick(pressedScale = 0.88f, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedMascot(Modifier.size(34.dp))
        }
        Text(
            "✨", fontSize = 15.sp,
            modifier = Modifier.align(Alignment.TopStart).offset(x = (-2).dp, y = (-2).dp).graphicsLayer { scaleX = sparkle; scaleY = sparkle },
        )
        Text(
            "AI", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 4.dp).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(Color(0xFF7E57C2), Color(0xFF26A69A))))
                .padding(horizontal = 7.dp, vertical = 1.dp),
        )
        if (urgent > 0) Box(
            Modifier.align(Alignment.TopEnd).wiggle(true).size(20.dp).clip(CircleShape).background(FF.colors.danger)
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(if (urgent > 9) "9+" else "$urgent", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
    }
}

// ------------------------------------------------------------------ Chat sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiChatSheet(state: AppState, actions: AiActions, onDismiss: () -> Unit) {
    val vi = LocalLang.current == AppLanguage.VI
    val brain = remember(state, vi) { FridgeBrain(state, vi, actions, onDismiss) }
    val messages = remember { mutableStateListOf<ChatMsg>() }
    var typing by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()

    fun ask(question: String, topic: Topic? = null) {
        if (typing || question.isBlank()) return
        val history = messages.map { it.fromUser to it.text }
        messages += ChatMsg(true, question.trim())
        scope.launch {
            typing = true
            val cloudAnswer = if (topic == null) actions.askCloud?.invoke(question.trim(), history) else null
            if (cloudAnswer.isNullOrBlank()) delay(650L + (question.length * 8L).coerceAtMost(500L))
            typing = false
            messages += if (!cloudAnswer.isNullOrBlank()) ChatMsg(false, cloudAnswer) else brain.answer(topic ?: brain.route(question))
        }
    }
    LaunchedEffect(Unit) {
        typing = true; delay(700); typing = false
        messages += brain.greeting()
    }
    LaunchedEffect(messages.size, typing) {
        val last = messages.size + (if (typing) 1 else 0) - 1
        if (last >= 0) list.animateScrollToItem(last)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.82f).imePadding()) {
            // Header
            Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                    AnimatedMascot(Modifier.size(40.dp), wink = typing)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (vi) "Trợ lý Tủ lạnh" else "Fridge Assistant", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "AI ✨", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF7E57C2), Color(0xFF26A69A))))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        if (typing) (if (vi) "đang suy nghĩ..." else "thinking...") else (if (vi) "Hỏi mình về tủ lạnh của bạn" else "Ask me about your fridge"),
                        style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext,
                    )
                }
            }
            HorizontalDivider(color = FF.colors.outline)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), state = list,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(messages) { _, m -> Bubble(m) }
                if (typing) item { TypingDots() }
            }
            // Quick questions
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(brain.quickQuestions) { (label, topic) ->
                    Text(
                        label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(FF.colors.mint)
                            .bouncyClick { ask(label, topic) }.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text(if (vi) "Hỏi gì đó... vd: tối nay nấu gì?" else "Ask something... e.g. what to cook?") },
                    singleLine = true, shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { ask(input); input = "" }),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(50.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF43A047), Color(0xFF26A69A))))
                        .bouncyClick { ask(input); input = "" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.Send, null, tint = Color.White) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bubble(m: ChatMsg) {
    Row(Modifier.fillMaxWidth().appear(0, 14.dp), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        if (!m.fromUser) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(FF.colors.mint), contentAlignment = Alignment.Center) {
                FridgeMascot(Modifier.size(22.dp), wink = false)
            }
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 290.dp)) {
            Text(
                m.text,
                color = if (m.fromUser) Color.White else FF.colors.text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp, 18.dp, if (m.fromUser) 4.dp else 18.dp, if (m.fromUser) 18.dp else 4.dp))
                    .background(if (m.fromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
            if (m.actions.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    m.actions.take(2).forEach { a ->
                        Text(
                            a.label, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary)
                                .bouncyClick(onClick = a.run).padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingDots() {
    val t = rememberInfiniteTransition(label = "typing")
    Row(
        Modifier.padding(start = 38.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(3) { i ->
            val y by t.animateFloat(
                0f, 1f,
                infiniteRepeatable(keyframes { durationMillis = 900; 0f at 0; 1f at 150 + i * 120; 0f at 450 + i * 120 }),
                label = "d$i",
            )
            Box(Modifier.graphicsLayer { translationY = -y * 6.dp.toPx() }.size(8.dp).clip(CircleShape).background(FF.colors.subtext))
        }
    }
}

// ------------------------------------------------------------------ The "brain" (on-device, rule based)

private class FridgeBrain(val s: AppState, val vi: Boolean, val act: AiActions, val close: () -> Unit) {
    private val remind = s.settings.remindDays
    private fun L(v: String, e: String) = if (vi) v else e
    private fun go(label: String, f: () -> Unit) = ChatAction(label) { close(); f() }

    val quickQuestions: List<Pair<String, Topic>> = listOf(
        L("⏰ Món nào sắp hết hạn?", "⏰ What's expiring?") to Topic.EXPIRING,
        L("🍳 Hôm nay nấu gì?", "🍳 What should I cook?") to Topic.COOK,
        L("🛒 Cần mua gì?", "🛒 What to buy?") to Topic.SHOP,
        L("💡 Mẹo bảo quản", "💡 Storage tips") to Topic.TIPS,
        L("🧊 Tủ lạnh có gì?", "🧊 What's in my fridge?") to Topic.INVENTORY,
    )

    fun route(q: String): Topic {
        val f = q.fold()
        fun has(vararg k: String) = k.any { f.contains(it) }
        return when {
            has("het han", "hong", "sap het", "expir", "spoil", "bad") -> Topic.EXPIRING
            has("nau", "an gi", "mon gi", "cong thuc", "cook", "recipe", "dinner", "lunch", "toi nay", "trua") -> Topic.COOK
            has("mua", "shop", "buy", "cho", "sieu thi", "grocer") -> Topic.SHOP
            has("bao quan", "meo", "tip", "store", "giu", "lau hon", "keep") -> Topic.TIPS
            has("co gi", "bao nhieu", "con gi", "ton", "inventory", "have", "what's in", "whats in") -> Topic.INVENTORY
            else -> Topic.UNKNOWN
        }
    }

    private fun left(f: FoodItem): String {
        val d = f.daysLeft()
        return when {
            d < -1 -> L("hết hạn ${-d} ngày rồi", "expired ${-d} days ago")
            d == -1L -> L("hết hạn hôm qua", "expired yesterday")
            d == 0L -> L("hết hạn hôm nay", "expires today")
            d == 1L -> L("còn 1 ngày", "1 day left")
            else -> L("còn $d ngày", "$d days left")
        }
    }

    fun greeting(): ChatMsg {
        val expired = s.foods.count { it.status(remind) == FreshStatus.EXPIRED }
        val expiring = s.foods.count { it.status(remind) == FreshStatus.EXPIRING }
        val name = s.settings.userName.takeIf { it.isNotBlank() && it != Settings().userName }?.let { " $it" }.orEmpty()
        val status = when {
            s.foods.isEmpty() -> L("Tủ lạnh đang trống trơn. Thêm vài món để mình giúp bạn theo dõi nhé!", "Your fridge is empty. Add some food and I'll keep an eye on it!")
            expired + expiring == 0 -> L("Tủ lạnh có ${s.foods.size} món và tất cả đều còn tươi 🥬✨", "You have ${s.foods.size} items and everything is fresh 🥬✨")
            else -> L(
                "Tủ lạnh có ${s.foods.size} món: $expiring món sắp hết hạn" + (if (expired > 0) " và $expired món đã hết hạn" else "") + ". Dùng sớm kẻo phí nha!",
                "You have ${s.foods.size} items: $expiring expiring soon" + (if (expired > 0) " and $expired expired" else "") + ". Let's use them up!",
            )
        }
        return ChatMsg(false, L("Xin chào$name! 👋 Mình là trợ lý tủ lạnh.\n", "Hi$name! 👋 I'm your fridge assistant.\n") + status +
            L("\n\nBấm một câu hỏi bên dưới hoặc gõ câu hỏi của bạn.", "\n\nTap a question below or type your own."),
            if (s.foods.isEmpty()) listOf(go(L("➕ Thêm đồ ăn", "➕ Add food"), act.addFood)) else emptyList())
    }

    fun answer(topic: Topic): ChatMsg = when (topic) {
        Topic.EXPIRING -> {
            val list = s.foods.filter { it.status(remind) != FreshStatus.FRESH }.sortedBy { it.expiryDate }
            if (list.isEmpty()) ChatMsg(false, L("Tin vui: không có món nào sắp hết hạn 🎉 Mọi thứ vẫn tươi ngon!", "Good news: nothing is about to expire 🎉"))
            else ChatMsg(
                false,
                L("Những món cần chú ý:\n", "Keep an eye on these:\n") +
                    list.take(6).joinToString("\n") { "${it.emoji} ${it.name} – ${left(it)}" } +
                    (if (list.size > 6) L("\n…và ${list.size - 6} món nữa", "\n…and ${list.size - 6} more") else "") +
                    L("\n\nMón đã hết hạn thì kiểm tra kỹ trước khi dùng nhé.", "\n\nCheck expired items carefully before eating."),
                listOf(go(L("Xem ${list.first().name}", "Open ${list.first().name}")) { act.openFood(list.first().id) },
                    go(L("🍳 Nấu gì với chúng?", "🍳 Cook with them"), act.openRecipes)),
            )
        }
        Topic.COOK -> {
            val ideas = suggestRecipes(s.foods, remind).take(3)
            if (ideas.isEmpty()) ChatMsg(false, L("Mình chưa tìm được món hợp với đồ trong tủ. Thêm vài nguyên liệu nữa nhé!", "I couldn't find a recipe for what you have yet. Add a few more ingredients!"),
                listOf(go(L("➕ Thêm đồ ăn", "➕ Add food"), act.addFood)))
            else {
                val lang = if (vi) AppLanguage.VI else AppLanguage.EN
                ChatMsg(
                    false,
                    L("Gợi ý cho bạn, ưu tiên đồ sắp hết hạn:\n", "Ideas that use up what's expiring first:\n") +
                        ideas.joinToString("\n\n") { m ->
                            "${m.recipe.emoji} ${m.recipe.name(lang)} (${m.recipe.minutes} ${L("phút", "min")})\n" +
                                L("   Có sẵn: ", "   You have: ") + m.matched.joinToString(", ") { it.second.name } +
                                (if (m.missing.isNotEmpty()) L("\n   Thiếu: ", "\n   Missing: ") + m.missing.joinToString(", ") { it.label(lang) } else "")
                        },
                    listOf(go(L("Xem ${ideas.first().recipe.name(lang)}", "Open ${ideas.first().recipe.name(lang)}")) { act.openRecipe(ideas.first().recipe.id) },
                        go(L("Tất cả gợi ý", "All ideas"), act.openRecipes)),
                )
            }
        }
        Topic.SHOP -> {
            val toBuy = s.shopping.filter { !it.bought }
            val goneSoon = s.foods.filter { it.status(remind) == FreshStatus.EXPIRED }.map { it.name }.distinct()
            ChatMsg(
                false,
                (if (toBuy.isEmpty()) L("Danh sách mua sắm đang trống.", "Your shopping list is empty.")
                else L("Danh sách cần mua (${toBuy.size}):\n", "On your list (${toBuy.size}):\n") + toBuy.take(8).joinToString("\n") { "• ${it.name}" }) +
                    (if (goneSoon.isNotEmpty()) L("\n\nCó thể cần mua lại vì đã hết hạn: ", "\n\nMaybe restock (expired): ") + goneSoon.take(4).joinToString(", ") else ""),
                listOf(go(L("🛒 Mở danh sách", "🛒 Open list"), act.openShopping)),
            )
        }
        Topic.TIPS -> {
            val focus = s.foods.filter { it.status(remind) != FreshStatus.EXPIRED }.minByOrNull { it.expiryDate }
            val cat = focus?.category ?: Category.VEGETABLES
            ChatMsg(false, (if (focus != null) L("Mẹo cho ${focus.emoji} ${focus.name}:\n", "Tip for ${focus.emoji} ${focus.name}:\n") else "") + tip(cat) +
                L("\n\nMẹo chung: để tủ lạnh ở 1–4°C, ngăn đông ở -18°C, đừng nhét quá đầy để hơi lạnh lưu thông.", "\n\nGeneral: keep the fridge at 1–4°C and the freezer at -18°C, and don't overfill it so cold air can flow."))
        }
        Topic.INVENTORY -> {
            if (s.foods.isEmpty()) ChatMsg(false, L("Tủ lạnh đang trống.", "Your fridge is empty."), listOf(go(L("➕ Thêm đồ ăn", "➕ Add food"), act.addFood)))
            else {
                val byStorage = Storage.entries.joinToString("\n") { st ->
                    "${st.emoji} ${if (vi) mapOf(Storage.FRIDGE to "Ngăn mát", Storage.FREEZER to "Ngăn đông", Storage.PANTRY to "Tủ khô")[st] else st.label}: ${s.foods.count { it.storage == st }}"
                }
                val topCat = s.foods.groupBy { it.category }.maxByOrNull { it.value.size }!!
                ChatMsg(false, L("Bạn đang có ${s.foods.size} món:\n", "You have ${s.foods.size} items:\n") + byStorage +
                    L("\n\nNhiều nhất là ${topCat.key.emoji} (${topCat.value.size} món).", "\n\nMostly ${topCat.key.emoji} ${topCat.key.label} (${topCat.value.size})."))
            }
        }
        Topic.UNKNOWN -> ChatMsg(false, L(
            "Hmm, câu này mình chưa hiểu lắm 😅 Mình giỏi nhất mấy chuyện: món sắp hết hạn, nấu gì hôm nay, cần mua gì, mẹo bảo quản và tủ lạnh có gì. Bạn thử bấm các nút bên dưới nhé!",
            "Hmm, I didn't quite get that 😅 I'm best at: what's expiring, what to cook, what to buy, storage tips and what's in your fridge. Try the buttons below!",
        ))
    }

    private fun tip(c: Category): String = when (c) {
        Category.DAIRY -> L("Để sữa ở ngăn trong cùng (lạnh nhất), không để ở cánh cửa vì nhiệt độ thay đổi liên tục.", "Keep milk at the back of the fridge, not in the door where it's warmest.")
        Category.MEAT -> L("Thịt sống để ngăn dưới cùng, bọc kín. Không dùng trong 1–2 ngày thì cho vào ngăn đông.", "Store raw meat on the bottom shelf, sealed. Freeze it if you won't cook it within 1–2 days.")
        Category.SEAFOOD -> L("Hải sản nên dùng trong 1–2 ngày. Đặt trên khay đá hoặc cấp đông ngay nếu chưa nấu.", "Eat seafood within 1–2 days, or freeze it right away.")
        Category.VEGETABLES -> L("Rau lá bọc khăn giấy rồi cho vào hộp kín ở ngăn rau – giữ tươi lâu gấp đôi.", "Wrap leafy greens in a paper towel inside a box in the crisper – they last twice as long.")
        Category.FRUITS -> L("Để táo, chuối riêng khỏi trái cây khác: chúng toả khí ethylene làm đồ khác chín nhanh.", "Keep apples and bananas apart from other fruit: their ethylene ripens everything faster.")
        Category.BAKERY -> L("Bánh mì để ngoài ở nhiệt độ phòng, ăn không hết thì cấp đông từng lát.", "Keep bread at room temperature and freeze slices you won't eat soon.")
        Category.EGGS -> L("Để trứng trong hộp giấy ở ngăn trong, không để ở cánh cửa tủ.", "Keep eggs in their carton inside the fridge, not in the door.")
        Category.BEVERAGES -> L("Nước ép đã mở nên dùng trong 5–7 ngày, đậy kín nắp.", "Opened juice keeps 5–7 days with the lid on tight.")
        Category.FROZEN -> L("Đồ đông lạnh đã rã đông thì đừng cấp đông lại. Rã đông trong ngăn mát thay vì để ngoài.", "Don't refreeze thawed food; thaw it in the fridge, not on the counter.")
        Category.CONDIMENTS -> L("Nước sốt đã mở để ngăn mát; gia vị khô để nơi khô ráo, tránh ánh nắng.", "Refrigerate opened sauces; keep dry spices somewhere dry and dark.")
        Category.SNACKS -> L("Bánh kẹo đã mở kẹp kín miệng túi để không bị ỉu.", "Clip opened snack bags shut so they don't go stale.")
        Category.OTHER -> L("Ghi ngày mở nắp lên hộp để biết khi nào cần dùng hết.", "Write the opening date on containers so you know when to finish them.")
    }
}
