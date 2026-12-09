package com.fridgefirst.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fridgefirst.app.i18n.t
import com.fridgefirst.app.ui.components.*
import com.fridgefirst.app.ui.theme.FF

/** What the sign-in screen can ask for. Each email action reports back an error message, or null on success. */
class AuthActions(
    val google: () -> Unit,
    val signIn: (email: String, password: String, done: (String?) -> Unit) -> Unit,
    val signUp: (name: String, email: String, password: String, done: (String?) -> Unit) -> Unit,
    val resetPassword: (email: String, done: (String?) -> Unit) -> Unit,
)

/**
 * Sign in with Google, or with an email account (sign in / create).
 * [skipLabel] is shown under the form: on first run the app is fully usable without an account.
 */
@Composable
fun AuthScreen(busy: Boolean, actions: AuthActions, skipLabel: String, onSkip: () -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0 = sign in, 1 = create account
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showPw by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var tried by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val signUp = mode == 1
    val resetSent = t("We sent a reset link to your email")

    val emailOk = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""").matches(email.trim())
    val pwOk = password.length >= 6
    val nameOk = !signUp || name.isNotBlank()
    val emailErr = if (tried && !emailOk) t("That email doesn't look right") else null
    val pwErr = if (tried && !pwOk) t("Password needs at least 6 characters") else null
    val nameErr = if (tried && !nameOk) t("Tell us your name") else null

    fun submit() {
        tried = true; error = null; info = null
        if (!emailOk || !pwOk || !nameOk || busy) return
        focus.clearFocus()
        if (signUp) actions.signUp(name, email, password) { error = it } else actions.signIn(email, password) { error = it }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedMascot(Modifier.size(120.dp), wink = true)
        Text(t("Welcome to FridgeFirst"), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            t("Sign in to keep your fridge safe, use it on every phone and share it with your family."),
            style = MaterialTheme.typography.bodyMedium, color = FF.colors.subtext, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))

        // Google
        OutlinedButton(
            onClick = { error = null; actions.google() }, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(50),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Text("G", color = Color(0xFF4285F4), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            Text(t("Continue with Google"), style = MaterialTheme.typography.titleMedium, color = FF.colors.text)
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f), color = FF.colors.outline)
            Text(t("or with email"), color = FF.colors.subtext, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 12.dp))
            HorizontalDivider(Modifier.weight(1f), color = FF.colors.outline)
        }

        SegmentedToggle(listOf(t("Sign in"), t("Create account")), mode, { mode = it; tried = false; error = null; info = null })
        Spacer(Modifier.height(14.dp))

        AnimatedVisibility(signUp) {
            Column {
                OutlinedTextField(
                    name, { name = it.take(40) }, Modifier.fillMaxWidth(),
                    label = { Text(t("Your name")) }, singleLine = true, isError = nameErr != null,
                    supportingText = nameErr?.let { { Text(it) } },
                    leadingIcon = { Icon(Icons.Outlined.Person, null) }, shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        OutlinedTextField(
            email, { email = it.trim().take(120) }, Modifier.fillMaxWidth(),
            label = { Text(t("Email")) }, singleLine = true, isError = emailErr != null,
            supportingText = emailErr?.let { { Text(it) } },
            leadingIcon = { Icon(Icons.Outlined.Email, null) }, shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            password, { password = it.take(100) }, Modifier.fillMaxWidth(),
            label = { Text(t("Password")) }, singleLine = true, isError = pwErr != null,
            supportingText = { Text(pwErr ?: if (signUp) t("At least 6 characters") else "") },
            leadingIcon = { Icon(Icons.Outlined.Lock, null) }, shape = RoundedCornerShape(16.dp),
            visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton({ showPw = !showPw }) {
                    Icon(if (showPw) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, t(if (showPw) "Hide password" else "Show password"))
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        if (!signUp) {
            TextButton(
                onClick = {
                    error = null; info = null
                    if (!emailOk) { tried = true; return@TextButton }
                    actions.resetPassword(email) { e -> if (e == null) info = resetSent else error = e }
                },
                enabled = !busy, modifier = Modifier.align(Alignment.End),
            ) { Text(t("Forgot password?")) }
        }

        (error ?: info)?.let { msg ->
            Text(
                if (error != null) t(msg) else msg,
                color = if (error != null) FF.colors.danger else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (error != null) FF.colors.dangerBg else FF.colors.mint).padding(10.dp),
            )
            Spacer(Modifier.height(10.dp))
        }

        Button(
            onClick = ::submit, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(50),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
            else Text(t(if (signUp) "Create account" else "Sign in"), style = MaterialTheme.typography.titleMedium)
        }

        Spacer(Modifier.height(18.dp))
        TextButton(onClick = onSkip, enabled = !busy) {
            Text(skipLabel, color = FF.colors.text, style = MaterialTheme.typography.titleSmall)
        }
        Text(
            t("Without an account your food stays on this phone only. You can sign in later in Profile."),
            style = MaterialTheme.typography.bodySmall, color = FF.colors.subtext, textAlign = TextAlign.Center,
        )
    }
}
