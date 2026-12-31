package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.MusicPlayerViewModel

/**
 * MuZik account sheet — minimal, natural, professional (v1.8.6).
 * One clean card: title, segmented Sign in / Create account, two or
 * three fields, one primary button, quiet secondary links. Guest mode
 * is always one tap away; music is never locked behind login.
 */
@Composable
fun FirebaseSyncPanel(
    viewModel: MusicPlayerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = com.example.ui.theme.LocalPlayerTheme.current
    val status by viewModel.firebaseStatus.collectAsState()
    val email by viewModel.userEmail.collectAsState()
    val error by viewModel.authError.collectAsState()
    val isLoading by viewModel.isAuthLoading.collectAsState()

    var inputName by remember { mutableStateOf("") }
    var inputEmail by remember { mutableStateOf("") }
    var inputPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSignUpMode by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = theme.primary,
        unfocusedBorderColor = theme.textSecondary.copy(alpha = 0.35f),
        focusedLabelColor = theme.primary,
        unfocusedLabelColor = theme.textSecondary,
        focusedTextColor = theme.textPrimary,
        unfocusedTextColor = theme.textPrimary,
        cursorColor = theme.primary
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(theme.background)
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 24.dp)
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(width = 36.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(theme.textSecondary.copy(alpha = 0.35f))
        )
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (email != null) "Your account" else if (isSignUpMode) "Create account" else "Welcome back",
                    fontSize = 22.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (email != null) "Likes and playlists sync to this account."
                    else "Sync likes and playlists across devices.",
                    fontSize = 13.sp, color = theme.textSecondary
                )
            }
            Text(
                "Close", fontSize = 14.sp, fontWeight = FontWeight.Medium,
                color = theme.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onClose() }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.height(20.dp))

        if (email != null) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(theme.surface).padding(16.dp)
            ) {
                Text("Signed in", fontSize = 12.sp, color = theme.textSecondary)
                Spacer(Modifier.height(4.dp))
                Text(email ?: "", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = theme.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(status, fontSize = 12.sp, color = theme.textSecondary)
            }
            if (viewModel.isOwnerAccount) {
                Spacer(Modifier.height(16.dp))
                val stats by viewModel.adminStats.collectAsState()
                Text(
                    stats ?: "View user stats", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = theme.primary, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.loadAdminStats() }.padding(12.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = { viewModel.signOut() },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Sign out", fontWeight = FontWeight.SemiBold, color = theme.textPrimary) }
            Spacer(Modifier.height(8.dp))
            Text(
                "Delete account", fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable { viewModel.deleteAccount() }.padding(10.dp)
            )
            return@Column
        }

        // Segmented control
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(theme.surface).padding(4.dp)
        ) {
            listOf(false to "Sign in", true to "Create account").forEach { (mode, label) ->
                val selected = isSignUpMode == mode
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                        .background(if (selected) theme.background else Color.Transparent)
                        .clickable { isSignUpMode = mode; localError = null }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) theme.textPrimary else theme.textSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        if (isSignUpMode) {
            OutlinedTextField(
                value = inputName, onValueChange = { inputName = it },
                label = { Text("Name") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), colors = fieldColors,
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
        OutlinedTextField(
            value = inputEmail, onValueChange = { inputEmail = it },
            label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(), colors = fieldColors,
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = inputPassword, onValueChange = { inputPassword = it },
            label = { Text("Password") }, singleLine = true,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                Text(
                    if (showPassword) "Hide" else "Show", fontSize = 13.sp,
                    fontWeight = FontWeight.Medium, color = theme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { showPassword = !showPassword }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            },
            modifier = Modifier.fillMaxWidth(), colors = fieldColors,
            shape = RoundedCornerShape(12.dp)
        )

        val shownError = localError ?: error
        if (!shownError.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                shownError, fontSize = 13.sp, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                    .padding(12.dp)
            )
        }

        if (!isSignUpMode) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "Forgot password?", fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = theme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (inputEmail.isBlank()) localError = "Enter your email first, then tap Forgot password."
                            else viewModel.sendPasswordReset(inputEmail.trim())
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                localError = when {
                    isSignUpMode && inputName.isBlank() -> "Enter your name."
                    !inputEmail.contains("@") -> "Enter a valid email address."
                    inputPassword.length < 6 -> "Password must be at least 6 characters."
                    else -> null
                }
                if (localError == null) {
                    if (isSignUpMode) viewModel.signUpWithEmailAndPassword(inputName.trim(), inputEmail.trim(), inputPassword)
                    else viewModel.signInWithEmailAndPassword(inputEmail.trim(), inputPassword)
                }
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = theme.primary, contentColor = if (theme.isDark) Color.Black else Color.White)
        ) {
            if (isLoading) CircularProgressIndicator(Modifier.size(22.dp), color = if (theme.isDark) Color.Black else Color.White, strokeWidth = 2.dp)
            else Text(if (isSignUpMode) "Create account" else "Sign in", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).height(1.dp).background(theme.textSecondary.copy(alpha = 0.25f)))
            Text("  or  ", fontSize = 12.sp, color = theme.textSecondary)
            Box(Modifier.weight(1f).height(1.dp).background(theme.textSecondary.copy(alpha = 0.25f)))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Continue without account", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = theme.textPrimary,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClose() }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
        Text(
            "Music is never locked behind login.", fontSize = 12.sp,
            color = theme.textSecondary, textAlign = TextAlign.Center
        )
    }
}
