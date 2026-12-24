package com.example.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.repository.AuthRepository
import com.example.ui.MainViewModel
import com.example.ui.theme.LiveGreen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextMuted
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AuthStage {
    WELCOME,
    SIGN_IN,
    SIGN_UP,
    FORGOT_PASSWORD
}

@Composable
fun AuthScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var stage by remember { mutableStateOf(AuthStage.WELCOME) }

    // Form inputs (Email-only)
    var fullName by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }

    // reCAPTCHA widget state
    var captchaVerified by remember { mutableStateOf(true) }
    var captchaVerifying by remember { mutableStateOf(false) }

    // Status & Error
    var authError by remember { mutableStateOf<String?>(null) }
    var resetSuccessMessage by remember { mutableStateOf<String?>(null) }
    var isAuthLoading by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    fun submitSignIn() {
        if (isAuthLoading) return
        if (emailInput.isBlank() || password.isBlank()) {
            authError = "Please enter your email address and password."
            return
        }
        focusManager.clearFocus()
        keyboardController?.hide()
        authError = null
        isAuthLoading = true
        viewModel.loginWithCredentials(
            emailInput = emailInput,
            passInput = password,
            rememberMe = rememberMe,
            onAdmin = { isAuthLoading = false },
            onUser = { isAuthLoading = false },
            onError = { err ->
                isAuthLoading = false
                authError = err
            }
        )
    }

    fun submitSignUp() {
        if (isAuthLoading) return
        if (fullName.isBlank()) {
            authError = "Please enter your full name."
            return
        }
        if (!AuthRepository.isValidEmailFormat(emailInput)) {
            authError = "Please enter a valid email address (e.g. name@example.com)."
            return
        }
        if (password.length < 6) {
            authError = "Password must be at least 6 characters."
            return
        }
        if (password != confirmPassword) {
            authError = "Passwords do not match."
            return
        }
        if (!captchaVerified) {
            authError = "Please complete the reCAPTCHA verification."
            return
        }
        focusManager.clearFocus()
        keyboardController?.hide()
        authError = null
        isAuthLoading = true
        viewModel.registerWithCredentials(
            fullName = fullName,
            emailInput = emailInput,
            passInput = password,
            onSuccess = { isAuthLoading = false },
            onError = { err ->
                isAuthLoading = false
                authError = err
            }
        )
    }

    fun submitPasswordReset() {
        if (isAuthLoading) return
        val cleanInput = emailInput.trim()
        if (!AuthRepository.isValidEmailFormat(cleanInput)) {
            authError = "Please enter a valid registered email address (e.g. name@example.com)."
            return
        }
        focusManager.clearFocus()
        keyboardController?.hide()
        authError = null
        resetSuccessMessage = null
        isAuthLoading = true
        viewModel.sendPasswordReset(
            emailInput = cleanInput,
            onSuccess = { msg ->
                isAuthLoading = false
                resetSuccessMessage = msg
            },
            onError = { err ->
                isAuthLoading = false
                authError = err
            }
        )
    }

    BackHandler(enabled = stage != AuthStage.WELCOME) {
        authError = null
        resetSuccessMessage = null
        isAuthLoading = false
        stage = when (stage) {
            AuthStage.FORGOT_PASSWORD -> AuthStage.SIGN_IN
            AuthStage.SIGN_IN, AuthStage.SIGN_UP -> AuthStage.WELCOME
            AuthStage.WELCOME -> AuthStage.WELCOME
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XtreamBlack)
    ) {
        // Upper Section: Cinematic Movie Posters Collage Background (Matching Left Screen of Reference)
        MovieCollageBackdrop(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.60f)
                .align(Alignment.TopCenter)
        )

        // Dark Gradient Vignette Scrim over posters
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.65f)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Black.copy(alpha = 0.65f),
                            XtreamBlack
                        )
                    )
                )
        )

        // Main Bottom Floating Card Container (lifts cleanly above IME keyboard without overlapping inputs)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .imePadding()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                    .border(
                        1.dp,
                        XtreamBorder.copy(alpha = 0.8f),
                        RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                    ),
                color = Color(0xFF101014).copy(alpha = 0.98f)
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "auth_stage_transition"
                ) { currentStage ->
                    when (currentStage) {
                        AuthStage.WELCOME -> {
                            // SCREEN 1 WELCOME CARD (Exact match to reference mockup image)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 28.dp)
                                    .navigationBarsPadding(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Subtle drag handle
                                Box(
                                    modifier = Modifier
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF333344))
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Your Entertainment\nStarts Right Here Today",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = XtreamTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 30.sp
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = "Discover Movies, Short Dramas, and Live TV.\nStream anytime, anywhere effortlessly.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = XtreamTextMuted,
                                    textAlign = TextAlign.Center,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )

                                Spacer(modifier = Modifier.height(26.dp))

                                // Vibrant Amber Pill Button: "Get Started"
                                Button(
                                    onClick = {
                                        authError = null
                                        stage = AuthStage.SIGN_UP
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("get_started_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XtreamAmber,
                                        contentColor = Color.Black
                                    ),
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "Get Started",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black,
                                        fontSize = 16.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Outlined Frosted Pill Button: "Sign In"
                                OutlinedButton(
                                    onClick = {
                                        authError = null
                                        stage = AuthStage.SIGN_IN
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("signin_nav_button"),
                                    shape = CircleShape,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, XtreamBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color(0xFF18181E).copy(alpha = 0.72f),
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text(
                                        text = "Sign In",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        fontSize = 16.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = "XtreamGO • 4K Ultra HD Free Streaming",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XtreamTextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        AuthStage.SIGN_IN, AuthStage.SIGN_UP -> {
                            val isSignUp = currentStage == AuthStage.SIGN_UP
                            val fullNameFocusRequester = remember(currentStage) { FocusRequester() }
                            val emailFocusRequester = remember(currentStage) { FocusRequester() }
                            val passwordFocusRequester = remember(currentStage) { FocusRequester() }
                            val confirmPasswordFocusRequester = remember(currentStage) { FocusRequester() }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 20.dp)
                                    .verticalScroll(rememberScrollState())
                                    .navigationBarsPadding()
                            ) {
                                // Header with Back Arrow
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = {
                                            authError = null
                                            isAuthLoading = false
                                            stage = AuthStage.WELCOME
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(Color(0xFF222230), CircleShape)
                                            .testTag("auth_back_to_welcome")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Text(
                                        text = if (isSignUp) "Create Account" else "Welcome Back",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = XtreamTextPrimary
                                    )

                                    Box(modifier = Modifier.size(48.dp)) // spacer balance
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Text(
                                    text = if (isSignUp) "Register with your email address to start streaming" else "Sign in with your email to access watchlists and streams",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = XtreamTextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                // Error message banner
                                AnimatedVisibility(visible = authError != null) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp),
                                        color = Color(0x33FF3B30),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = authError ?: "",
                                            color = Color(0xFFFF6961),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                // Full Name (Sign Up only)
                                if (isSignUp) {
                                    OutlinedTextField(
                                        value = fullName,
                                        onValueChange = {
                                            fullName = it
                                            authError = null
                                        },
                                        label = { Text("Full Name") },
                                        leadingIcon = {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = XtreamAmber)
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Text,
                                            imeAction = ImeAction.Next
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { emailFocusRequester.requestFocus() },
                                            onDone = { emailFocusRequester.requestFocus() }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 10.dp)
                                            .focusRequester(fullNameFocusRequester)
                                            .testTag("signup_fullname_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedLabelColor = XtreamAmber,
                                            unfocusedLabelColor = XtreamTextMuted,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                }

                                // Email Address Input
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = {
                                        emailInput = it
                                        authError = null
                                    },
                                    label = { Text("Email Address") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Email,
                                            contentDescription = "Email Address",
                                            tint = XtreamAmber
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { passwordFocusRequester.requestFocus() },
                                        onDone = { passwordFocusRequester.requestFocus() }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .focusRequester(emailFocusRequester)
                                        .testTag("auth_email_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedLabelColor = XtreamAmber,
                                        unfocusedLabelColor = XtreamTextMuted,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                // Password field (Sign In: IME Done submits Login automatically; Sign Up: Next -> Confirm Password)
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = {
                                        password = it
                                        authError = null
                                    },
                                    label = { Text("Password") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Lock, contentDescription = null, tint = XtreamAmber)
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Toggle password",
                                                tint = XtreamTextMuted
                                            )
                                        }
                                    },
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        autoCorrectEnabled = false,
                                        imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = {
                                            if (isSignUp) {
                                                confirmPasswordFocusRequester.requestFocus()
                                            }
                                        },
                                        onDone = {
                                            if (isSignUp) {
                                                confirmPasswordFocusRequester.requestFocus()
                                            } else {
                                                submitSignIn()
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = if (isSignUp) 10.dp else 2.dp)
                                        .focusRequester(passwordFocusRequester)
                                        .testTag("auth_password_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedLabelColor = XtreamAmber,
                                        unfocusedLabelColor = XtreamTextMuted,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                // Confirm Password (Sign Up only)
                                if (isSignUp) {
                                    OutlinedTextField(
                                        value = confirmPassword,
                                        onValueChange = {
                                            confirmPassword = it
                                            authError = null
                                        },
                                        label = { Text("Confirm Password") },
                                        leadingIcon = {
                                            Icon(Icons.Default.Lock, contentDescription = null, tint = XtreamAmber)
                                        },
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            autoCorrectEnabled = false,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { submitSignUp() }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp)
                                            .focusRequester(confirmPasswordFocusRequester)
                                            .testTag("signup_confirm_password_input"),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = XtreamAmber,
                                            unfocusedBorderColor = XtreamBorder,
                                            focusedLabelColor = XtreamAmber,
                                            unfocusedLabelColor = XtreamTextMuted,
                                            focusedTextColor = XtreamTextPrimary,
                                            unfocusedTextColor = XtreamTextPrimary
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    )

                                    // reCAPTCHA verification widget
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 14.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, if (captchaVerified) LiveGreen else XtreamBorder, RoundedCornerShape(10.dp)),
                                        color = Color(0xFF101016)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    if (!captchaVerified && !captchaVerifying) {
                                                        captchaVerifying = true
                                                        scope.launch {
                                                            delay(800)
                                                            captchaVerifying = false
                                                            captchaVerified = true
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                                .testTag("recaptcha_widget"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(if (captchaVerified) LiveGreen else Color(0xFF20202A))
                                                        .border(1.dp, if (captchaVerified) LiveGreen else Color(0xFF3F3F50), RoundedCornerShape(4.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (captchaVerifying) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(14.dp),
                                                            color = XtreamAmber,
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else if (captchaVerified) {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = "Verified",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = if (captchaVerified) "Verification Complete" else "I'm not a robot",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (captchaVerified) Color(0xFF81C784) else XtreamTextPrimary,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }

                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = Icons.Default.Security,
                                                    contentDescription = "reCAPTCHA",
                                                    tint = if (captchaVerified) LiveGreen else Color(0xFF4A90E2),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "reCAPTCHA",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = XtreamTextMuted,
                                                    fontSize = 8.sp
                                                )
                                            }
                                        }
                                    }
                                }

                                // Remember Me & Forgot Password (Sign In)
                                if (!isSignUp) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(
                                                checked = rememberMe,
                                                onCheckedChange = { rememberMe = it },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = XtreamAmber,
                                                    uncheckedColor = XtreamTextMuted
                                                )
                                            )
                                            Text(
                                                text = "Remember Me",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = XtreamTextSecondary
                                            )
                                        }

                                        Text(
                                            text = "Forgot Password?",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = XtreamAmber,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clickable {
                                                    authError = null
                                                    resetSuccessMessage = null
                                                    stage = AuthStage.FORGOT_PASSWORD
                                                }
                                                .padding(vertical = 4.dp)
                                                .testTag("forgot_password_button")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Submit Button (Sign In or Sign Up)
                                Button(
                                    onClick = {
                                        if (isSignUp) submitSignUp() else submitSignIn()
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag(if (isSignUp) "signup_button" else "login_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XtreamAmber,
                                        contentColor = Color.Black
                                    ),
                                    shape = CircleShape,
                                    enabled = !isAuthLoading
                                ) {
                                    if (isAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.Black,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = if (isSignUp) "Create Account" else "Sign In",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Switch mode between Sign In and Sign Up
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isSignUp) "Already have an account? " else "New to XtreamGO? ",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = XtreamTextSecondary
                                    )
                                    Text(
                                        text = if (isSignUp) "Sign In" else "Sign Up",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = XtreamAmber,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable {
                                                authError = null
                                                stage = if (isSignUp) AuthStage.SIGN_IN else AuthStage.SIGN_UP
                                            }
                                            .padding(4.dp)
                                            .testTag("auth_mode_toggle")
                                    )
                                }
                            }
                        }

                        AuthStage.FORGOT_PASSWORD -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 24.dp)
                                    .verticalScroll(rememberScrollState())
                                    .navigationBarsPadding(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Header with Back Arrow
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = {
                                            authError = null
                                            resetSuccessMessage = null
                                            isAuthLoading = false
                                            stage = AuthStage.SIGN_IN
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(Color(0xFF222230), CircleShape)
                                            .testTag("forgot_password_back")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Text(
                                        text = "Reset Password",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = XtreamTextPrimary
                                    )

                                    Box(modifier = Modifier.size(48.dp))
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = XtreamAmber,
                                    modifier = Modifier.size(44.dp)
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = "Email Password Reset",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = XtreamTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = "Enter your registered email address to receive a password reset link.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = XtreamTextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Error Banner
                                AnimatedVisibility(visible = authError != null) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp),
                                        color = Color(0x33FF3B30),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = authError ?: "",
                                            color = Color(0xFFFF6961),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                // Success Banner
                                AnimatedVisibility(visible = resetSuccessMessage != null) {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp),
                                        color = Color(0x3334C759),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = resetSuccessMessage ?: "",
                                            color = Color(0xFF81C784),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = {
                                        emailInput = it
                                        authError = null
                                        resetSuccessMessage = null
                                    },
                                    label = { Text("Registered Email Address") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Email,
                                            contentDescription = "Email Address",
                                            tint = XtreamAmber
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        autoCorrectEnabled = false,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { submitPasswordReset() }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 14.dp)
                                        .testTag("reset_password_email_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = XtreamAmber,
                                        unfocusedBorderColor = XtreamBorder,
                                        focusedLabelColor = XtreamAmber,
                                        unfocusedLabelColor = XtreamTextMuted,
                                        focusedTextColor = XtreamTextPrimary,
                                        unfocusedTextColor = XtreamTextPrimary
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                )

                                Button(
                                    onClick = { submitPasswordReset() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("send_reset_link_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = XtreamAmber,
                                        contentColor = Color.Black
                                    ),
                                    shape = CircleShape,
                                    enabled = !isAuthLoading
                                ) {
                                    if (isAuthLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.Black,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = "Send Reset Link",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                TextButton(
                                    onClick = {
                                        authError = null
                                        resetSuccessMessage = null
                                        stage = AuthStage.SIGN_IN
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = "Back to Sign In",
                                        color = XtreamAmber,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MovieCollageBackdrop(modifier: Modifier = Modifier) {
    // 3 columns of tilted poster cards
    val column1 = remember {
        listOf(
            "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?w=500&auto=format&fit=crop&q=80",
            "https://images.unsplash.com/photo-1578632767115-351597cf2477?w=500&auto=format&fit=crop&q=80",
            "https://images.unsplash.com/photo-1534447677768-be436bb09401?w=500&auto=format&fit=crop&q=80"
        )
    }
    val column2 = remember {
        listOf(
            "https://images.unsplash.com/photo-1563089145-599997674d42?w=500&auto=format&fit=crop&q=80",
            "https://images.unsplash.com/photo-1519681393784-d120267933ba?w=500&auto=format&fit=crop&q=80",
            "https://images.unsplash.com/photo-1544735716-392fe2489ffa?w=500&auto=format&fit=crop&q=80"
        )
    }
    val column3 = remember {
        listOf(
            "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=500&auto=format&fit=crop&q=80",
            "https://images.unsplash.com/photo-1607604276583-eef5d076aa5f?w=500&auto=format&fit=crop&q=80",
            "https://images.unsplash.com/photo-1570168007204-dfb528c6958f?w=500&auto=format&fit=crop&q=80"
        )
    }

    Box(
        modifier = modifier
            .rotate(-5f)
            .padding(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CollagePosterColumn(column1, modifier = Modifier.weight(1f))
            CollagePosterColumn(column2, modifier = Modifier.weight(1f).padding(top = 18.dp))
            CollagePosterColumn(column3, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun CollagePosterColumn(posters: List<String>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        posters.forEach { url ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF18181E))
                    .border(0.5.dp, Color(0x3DD4AF37), RoundedCornerShape(14.dp))
            ) {
                val posterReq = remember(context, url) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(300, 420)
                        .crossfade(false)
                        .error(R.drawable.ic_xtreamgo_logo)
                        .fallback(R.drawable.ic_xtreamgo_logo)
                        .build()
                }
                AsyncImage(
                    model = posterReq,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter
                )
            }
        }
    }
}
