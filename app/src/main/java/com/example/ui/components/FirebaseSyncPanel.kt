package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.viewmodel.MusicPlayerViewModel

@Composable
fun FirebaseSyncPanel(
    viewModel: MusicPlayerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themeColors = com.example.ui.theme.LocalPlayerTheme.current
    val isEnabled by viewModel.isFirebaseEnabled.collectAsState()
    val status by viewModel.firebaseStatus.collectAsState()
    val email by viewModel.userEmail.collectAsState()
    val error by viewModel.authError.collectAsState()
    val isLoading by viewModel.isAuthLoading.collectAsState()

    var inputName by remember { mutableStateOf("") }
    var inputEmail by remember { mutableStateOf("") }
    var inputPassword by remember { mutableStateOf("") }
    var isSignUpMode by remember { mutableStateOf(false) }

    GlassmorphicSurface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 0.dp, bottomEnd = 0.dp),
        elevation = 16.dp,
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Pill Pull Handle
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .background(themeColors.textSecondary.copy(alpha = 0.3f), RoundedCornerShape(2.dp))
            )

            // Header Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MuZik Account",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textPrimary,
                    fontFamily = FontFamily.SansSerif
                )
                Text(
                    text = "Dismiss",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = themeColors.textSecondary,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.clickable { onClose() }
                )
            }

            // Connection Indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(themeColors.surface, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Status: ${if (email != null) "Logged In & Synced" else "Not Signed In"}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (email != null) Color(0xFF4CAF50) else themeColors.textSecondary,
                        fontFamily = FontFamily.SansSerif
                    )
                    Text(
                        text = status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        color = themeColors.textSecondary,
                        fontFamily = FontFamily.SansSerif
                    )
                }
            }

            if (email != null) {
                // Logged In Status
                Text(
                    text = "Signed in as:",
                    fontSize = 12.sp,
                    color = themeColors.textSecondary,
                    fontFamily = FontFamily.SansSerif
                )
                Text(
                    text = email ?: "",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeColors.textPrimary,
                    fontFamily = FontFamily.SansSerif
                )

                Spacer(modifier = Modifier.height(8.dp))

                val logoutInteraction = remember { MutableInteractionSource() }
                val isLogoutPressed by logoutInteraction.collectIsPressedAsState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(
                            elevation = if (isLogoutPressed) 1.dp else 4.dp,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                            spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                        )
                        .background(themeColors.cardBg, RoundedCornerShape(18.dp))
                        .clickable(interactionSource = logoutInteraction, indication = null) {
                            viewModel.signOut()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sign Out",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = themeColors.textPrimary
                    )
                }
                if (viewModel.isOwnerAccount) {
                    val stats by viewModel.adminStats.collectAsState()
                    Text(
                        text = stats ?: "Tap to load user stats",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        color = themeColors.primary, textAlign = TextAlign.Center,
                        modifier = Modifier.clickable { viewModel.loadAdminStats() }
                    )
                }
                Text(
                    text = "Delete account",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clickable { viewModel.deleteAccount() }
                )
            } else {
                // Auth form inputs
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isSignUpMode) {
                        OutlinedTextField(
                            value = inputName,
                            onValueChange = { inputName = it },
                            label = { Text("Your Name") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = themeColors.primary,
                                focusedLabelColor = themeColors.primary,
                                unfocusedBorderColor = themeColors.textSecondary.copy(alpha = 0.5f),
                                unfocusedLabelColor = themeColors.textSecondary,
                                focusedTextColor = themeColors.textPrimary,
                                unfocusedTextColor = themeColors.textPrimary
                            ),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = inputEmail,
                        onValueChange = { inputEmail = it },
                        label = { Text("Email Address") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = themeColors.primary,
                            focusedLabelColor = themeColors.primary,
                            unfocusedBorderColor = themeColors.textSecondary.copy(alpha = 0.5f),
                            unfocusedLabelColor = themeColors.textSecondary,
                            focusedTextColor = themeColors.textPrimary,
                            unfocusedTextColor = themeColors.textPrimary
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = inputPassword,
                        onValueChange = { inputPassword = it },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = themeColors.primary,
                            focusedLabelColor = themeColors.primary,
                            unfocusedBorderColor = themeColors.textSecondary.copy(alpha = 0.5f),
                            unfocusedLabelColor = themeColors.textSecondary,
                            focusedTextColor = themeColors.textPrimary,
                            unfocusedTextColor = themeColors.textPrimary
                        ),
                        singleLine = true
                    )
                }

                if (!error.isNullOrEmpty()) {
                    Text(
                        text = error ?: "",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val actionInteraction = remember { MutableInteractionSource() }
                val isActionPressed by actionInteraction.collectIsPressedAsState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .shadow(
                            elevation = if (isActionPressed) 1.dp else 4.dp,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0),
                            spotColor = if (themeColors.isDark) Color.Black else Color(0xFFAEAEC0)
                        )
                        .background(themeColors.cardBg, RoundedCornerShape(18.dp))
                        .clickable(
                            interactionSource = actionInteraction,
                            indication = null,
                            enabled = !isLoading
                        ) {
                            if (isSignUpMode) {
                                viewModel.signUpWithEmailAndPassword(inputName, inputEmail.trim(), inputPassword)
                            } else {
                                viewModel.signInWithEmailAndPassword(inputEmail.trim(), inputPassword)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = themeColors.primary)
                    } else {
                        Text(
                            text = if (isSignUpMode) "Create Account" else "Sign In",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = themeColors.textPrimary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSignUpMode) "Already have an account? " else "Don't have an account? ",
                        fontSize = 12.sp,
                        color = themeColors.textSecondary
                    )
                    Text(
                        text = if (isSignUpMode) "Sign In" else "Sign Up",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = themeColors.primary,
                        modifier = Modifier.clickable { isSignUpMode = !isSignUpMode }
                    )
                }
                if (!isSignUpMode) {
                    Text(
                        text = "Forgot password?",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = themeColors.primary,
                        modifier = Modifier.clickable { viewModel.sendPasswordReset(inputEmail) }
                    )
                }
                Text(
                    text = "Continue without account",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    color = themeColors.textSecondary,
                    modifier = Modifier.clickable { onClose() }
                )
                Text(
                    text = "Music is never locked behind login. Account only syncs likes & playlists.",
                    fontSize = 11.sp, color = themeColors.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
}
