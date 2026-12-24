package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class PersistedSession(
    val userId: String,
    val displayName: String,
    val email: String,
    val membership: String,
    val isAdmin: Boolean,
    val avatarUrl: String = "",
    val bio: String = ""
)

data class AppUserDirectoryEntry(
    val userId: String,
    val username: String,
    val email: String,
    val passwordDisplay: String,
    val membership: String = "XtreamGO Elite (Free)",
    val authMethod: String = "Email & Password",
    val lastActiveMs: Long = System.currentTimeMillis(),
    val isActivated: Boolean = true,
    val emailVerified: Boolean = false
)

class AuthRepository(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "xtream_auth_session"
        private const val USERS_DIR_PREFS_NAME = "xtream_registered_users_dir"
        private const val KEY_USERS_LIST = "users_directory_v1"
        private const val KEY_DELETED_USER_KEYS = "deleted_user_keys_v1"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_EMAIL = "email"
        private const val KEY_MEMBERSHIP = "membership"
        private const val KEY_IS_ADMIN = "is_admin"
        private const val KEY_AVATAR_URL = "avatar_url"
        private const val KEY_BIO = "bio"
        private const val KEY_PARENTAL_CONFIGURED = "parental_control_configured"
        private const val KEY_PARENTAL_ENABLED = "parental_control_enabled"
        private const val KEY_PARENTAL_PASSWORD = "parental_control_password"

        fun isValidEmailFormat(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.contains(" ") || !trimmed.contains("@")) return false
            val parts = trimmed.split("@")
            if (parts.size != 2 || parts[0].isBlank() || !parts[1].contains(".")) return false
            return try {
                android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
            } catch (_: Throwable) {
                Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(trimmed)
            }
        }

        fun extractEmailResetCode(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return ""
            val oobMatch = Regex("[?&]oobCode=([^&#\\s]+)").find(trimmed)
            if (oobMatch != null) {
                return try {
                    java.net.URLDecoder.decode(oobMatch.groupValues[1], "UTF-8").trim()
                } catch (_: Throwable) {
                    oobMatch.groupValues[1].trim()
                }
            }
            return trimmed
        }
    }

    private val sessionPrefs by lazy {
        try {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun getPersistedSession(): PersistedSession? {
        return try {
            val prefs = sessionPrefs ?: return null
            if (!prefs.getBoolean(KEY_IS_LOGGED_IN, false)) return null
            PersistedSession(
                userId = prefs.getString(KEY_USER_ID, "") ?: "",
                displayName = prefs.getString(KEY_DISPLAY_NAME, "XtreamGO Member") ?: "XtreamGO Member",
                email = prefs.getString(KEY_EMAIL, "") ?: "",
                membership = prefs.getString(KEY_MEMBERSHIP, "XtreamGO Elite (Free)") ?: "XtreamGO Elite (Free)",
                isAdmin = prefs.getBoolean(KEY_IS_ADMIN, false),
                avatarUrl = prefs.getString(KEY_AVATAR_URL, "") ?: "",
                bio = prefs.getString(KEY_BIO, "") ?: ""
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun savePersistedSession(session: PersistedSession) {
        try {
            sessionPrefs?.edit()
                ?.putBoolean(KEY_IS_LOGGED_IN, true)
                ?.putString(KEY_USER_ID, session.userId)
                ?.putString(KEY_DISPLAY_NAME, session.displayName)
                ?.putString(KEY_EMAIL, session.email)
                ?.putString(KEY_MEMBERSHIP, session.membership)
                ?.putBoolean(KEY_IS_ADMIN, session.isAdmin)
                ?.putString(KEY_AVATAR_URL, session.avatarUrl)
                ?.putString(KEY_BIO, session.bio)
                ?.commit()
        } catch (_: Throwable) {}
    }

    fun hasParentalControlConfigured(): Boolean {
        return try {
            sessionPrefs?.getBoolean(KEY_PARENTAL_CONFIGURED, false) ?: false
        } catch (_: Throwable) {
            false
        }
    }

    fun isParentalControlEnabled(): Boolean {
        return try {
            val prefs = sessionPrefs ?: return false
            prefs.getBoolean(KEY_PARENTAL_ENABLED, false) &&
                !prefs.getString(KEY_PARENTAL_PASSWORD, "").isNullOrBlank()
        } catch (_: Throwable) {
            false
        }
    }

    fun getParentalControlPassword(): String {
        return try {
            sessionPrefs?.getString(KEY_PARENTAL_PASSWORD, "") ?: ""
        } catch (_: Throwable) {
            ""
        }
    }

    fun saveParentalControl(enabled: Boolean, password: String) {
        try {
            val cleanPassword = if (enabled) password.trim() else ""
            sessionPrefs?.edit()
                ?.putBoolean(KEY_PARENTAL_CONFIGURED, true)
                ?.putBoolean(KEY_PARENTAL_ENABLED, enabled && cleanPassword.isNotBlank())
                ?.putString(KEY_PARENTAL_PASSWORD, cleanPassword)
                ?.commit()
        } catch (_: Throwable) {}
    }

    private val usersDirPrefs by lazy {
        try {
            context.applicationContext.getSharedPreferences(USERS_DIR_PREFS_NAME, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            try {
                context.getSharedPreferences(USERS_DIR_PREFS_NAME, Context.MODE_PRIVATE)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private val usersDirMoshi by lazy {
        com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
    }

    private val usersListType = com.squareup.moshi.Types.newParameterizedType(
        List::class.java,
        AppUserDirectoryEntry::class.java
    )

    private val _deletedUserKeys = MutableStateFlow<Set<String>>(loadDeletedUserKeysInternal())
    val deletedUserKeys: StateFlow<Set<String>> = _deletedUserKeys.asStateFlow()

    private val _recordedUsers = MutableStateFlow<List<AppUserDirectoryEntry>>(loadRecordedUsersInternal())
    val recordedUsers: StateFlow<List<AppUserDirectoryEntry>> = _recordedUsers.asStateFlow()

    private fun loadDeletedUserKeysInternal(): Set<String> {
        return try {
            usersDirPrefs?.getStringSet(KEY_DELETED_USER_KEYS, emptySet())
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: emptySet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun loadRecordedUsersInternal(): List<AppUserDirectoryEntry> {
        return try {
            val raw = usersDirPrefs?.getString(KEY_USERS_LIST, null) ?: return emptyList()
            if (raw.isBlank()) return emptyList()
            val deleted = _deletedUserKeys.value
            val adapter = usersDirMoshi.adapter<List<AppUserDirectoryEntry>>(usersListType)
            adapter.fromJson(raw)?.filter { entry ->
                entry.email.isNotBlank() &&
                    entry.email.lowercase() !in deleted &&
                    entry.userId.lowercase() !in deleted
            } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun recordAppUser(
        userId: String,
        username: String,
        email: String,
        membership: String,
        authMethod: String,
        passwordLengthHint: Int? = null,
        isActivated: Boolean? = null,
        emailVerified: Boolean? = null
    ) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || cleanEmail == "guest@xtreamgo.app") return
        val cleanUsername = username.trim().ifBlank { cleanEmail.substringBefore("@").ifBlank { "XtreamGO User" } }
        val cleanUserId = userId.trim().ifBlank { "user_${cleanEmail.hashCode()}" }
        val cleanedDeleted = _deletedUserKeys.value
            .filterNot { it == cleanEmail || it == cleanUserId.lowercase() }
            .toSet()
        if (cleanedDeleted.size != _deletedUserKeys.value.size) {
            _deletedUserKeys.value = cleanedDeleted
            try {
                usersDirPrefs?.edit()?.putStringSet(KEY_DELETED_USER_KEYS, cleanedDeleted)?.apply()
            } catch (_: Throwable) {}
        }
        val previous = _recordedUsers.value.firstOrNull {
            it.userId == cleanUserId || it.email.equals(cleanEmail, ignoreCase = true)
        }
        val maskedPassword = when {
            authMethod.contains("Google", ignoreCase = true) -> "Google OAuth (No Password)"
            passwordLengthHint != null && passwordLengthHint > 0 ->
                "•".repeat(passwordLengthHint.coerceIn(6, 14)) + " (Firebase Encrypted)"
            else -> "•••••••• (Firebase Encrypted)"
        }
        val entry = AppUserDirectoryEntry(
            userId = cleanUserId,
            username = cleanUsername,
            email = cleanEmail,
            passwordDisplay = maskedPassword,
            membership = membership.ifBlank { "XtreamGO Elite (Free)" },
            authMethod = authMethod,
            lastActiveMs = System.currentTimeMillis(),
            isActivated = isActivated ?: previous?.isActivated ?: true,
            emailVerified = emailVerified ?: previous?.emailVerified ?: false
        )
        val current = _recordedUsers.value.filterNot {
            it.userId == cleanUserId || it.email.equals(cleanEmail, ignoreCase = true)
        }
        val updated = listOf(entry) + current
        _recordedUsers.value = updated
        try {
            val adapter = usersDirMoshi.adapter<List<AppUserDirectoryEntry>>(usersListType)
            usersDirPrefs?.edit()?.putString(KEY_USERS_LIST, adapter.toJson(updated))?.apply()
        } catch (_: Throwable) {}
    }

    fun setUserActivation(userId: String, email: String, activated: Boolean) {
        val cleanId = userId.trim()
        val cleanEmail = email.trim().lowercase()
        val updated = _recordedUsers.value.map { entry ->
            val matches = (cleanId.isNotBlank() && entry.userId.equals(cleanId, ignoreCase = true)) ||
                (cleanEmail.isNotBlank() && entry.email.equals(cleanEmail, ignoreCase = true))
            if (matches) entry.copy(isActivated = activated) else entry
        }
        _recordedUsers.value = updated
        try {
            val adapter = usersDirMoshi.adapter<List<AppUserDirectoryEntry>>(usersListType)
            usersDirPrefs?.edit()?.putString(KEY_USERS_LIST, adapter.toJson(updated))?.apply()
        } catch (_: Throwable) {}
    }

    fun deleteRecordedUser(userId: String, email: String) {
        val cleanEmail = email.trim().lowercase()
        val cleanId = userId.trim()
        val updatedDeleted = buildSet {
            addAll(_deletedUserKeys.value)
            if (cleanEmail.isNotBlank()) add(cleanEmail)
            if (cleanId.isNotBlank()) add(cleanId.lowercase())
        }
        _deletedUserKeys.value = updatedDeleted

        val updatedList = _recordedUsers.value.filterNot { entry ->
            (cleanId.isNotBlank() && entry.userId.equals(cleanId, ignoreCase = true)) ||
                (cleanEmail.isNotBlank() && entry.email.equals(cleanEmail, ignoreCase = true))
        }
        _recordedUsers.value = updatedList
        try {
            val adapter = usersDirMoshi.adapter<List<AppUserDirectoryEntry>>(usersListType)
            usersDirPrefs?.edit()
                ?.putString(KEY_USERS_LIST, adapter.toJson(updatedList))
                ?.putStringSet(KEY_DELETED_USER_KEYS, updatedDeleted)
                ?.apply()
        } catch (_: Throwable) {}
    }

    fun clearPersistedSession() {
        try {
            sessionPrefs?.edit()?.clear()?.commit()
        } catch (_: Throwable) {}
    }

    @Volatile
    private var cachedAuth: FirebaseAuth? = null

    fun getFirebaseAuth(): FirebaseAuth? {
        cachedAuth?.let { return it }
        synchronized(this) {
            cachedAuth?.let { return it }
            return try {
                if (FirebaseApp.getApps(context).isEmpty()) {
                    val app = FirebaseApp.initializeApp(context.applicationContext) ?: FirebaseApp.initializeApp(context)
                    if (app == null) {
                        val options = com.google.firebase.FirebaseOptions.Builder()
                            .setApplicationId("1:414243950868:android:fdbe12e0249d5384c83201")
                            .setApiKey("AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg")
                            .setProjectId("gen-lang-client-0998109348")
                            .setStorageBucket("gen-lang-client-0998109348.firebasestorage.app")
                            .setGcmSenderId("414243950868")
                            .build()
                        FirebaseApp.initializeApp(context.applicationContext, options)
                    }
                }
                val instance = Firebase.auth
                cachedAuth = instance
                instance
            } catch (e: Throwable) {
                Log.e("AuthRepository", "Failed to get Firebase.auth, trying fallback", e)
                try {
                    val app = if (FirebaseApp.getApps(context).isNotEmpty()) {
                        FirebaseApp.getInstance()
                    } else {
                        val options = com.google.firebase.FirebaseOptions.Builder()
                            .setApplicationId("1:414243950868:android:fdbe12e0249d5384c83201")
                            .setApiKey("AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg")
                            .setProjectId("gen-lang-client-0998109348")
                            .setStorageBucket("gen-lang-client-0998109348.firebasestorage.app")
                            .setGcmSenderId("414243950868")
                            .build()
                        FirebaseApp.initializeApp(context.applicationContext, options)
                    }
                    val instance = FirebaseAuth.getInstance(app)
                    cachedAuth = instance
                    instance
                } catch (t: Throwable) {
                    Log.e("AuthRepository", "Critical: All FirebaseAuth initialization methods failed", t)
                    null
                }
            }
        }
    }

    private val auth: FirebaseAuth?
        get() = getFirebaseAuth()

    private val credentialManager: CredentialManager? by lazy {
        try {
            CredentialManager.create(context)
        } catch (e: Throwable) {
            Log.w("AuthRepository", "CredentialManager unavailable", e)
            null
        }
    }

    @Volatile
    private var authListenerAttached = false

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    fun attemptAutoSignIn(scope: CoroutineScope) {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val a = getFirebaseAuth() ?: return@launch
                val user = try { a.currentUser } catch (_: Throwable) { null }
                if (user != null) {
                    _currentUser.value = user
                }
                if (!authListenerAttached) {
                    synchronized(this@AuthRepository) {
                        if (!authListenerAttached) {
                            authListenerAttached = true
                            a.addAuthStateListener { firebaseAuth ->
                                _currentUser.value = try { firebaseAuth.currentUser } catch (_: Throwable) { null }
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.w("AuthRepository", "Background auth initialization skipped: ${e.message}")
            }
        }
    }

    fun signInWithGoogle(
        activity: Activity,
        scope: CoroutineScope,
        onSuccess: (FirebaseUser) -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit
    ) {
        val a = auth
        if (a == null) {
            onError("Authentication backend is initializing. Please try again.")
            return
        }
        val cm = credentialManager
        if (cm == null) {
            onError("Credential Manager is unavailable on this device. Please sign up with email below.")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Throwable) {
            onError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val result = cm.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    val authResult = a.signInWithCredential(authCredential).await()
                    val user = authResult.user
                    if (user != null) {
                        _currentUser.value = user
                        onSuccess(user)
                    } else {
                        onError("Google registration could not establish user session.")
                    }
                } else {
                    onError("Unexpected credential format received.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("AuthRepository", "Google Sign-In cancelled or dismissed: ${e.message}", e)
                onCancelled()
            } catch (e: androidx.credentials.exceptions.NoCredentialException) {
                Log.w("AuthRepository", "No Google account configured on device", e)
                onError("No Google account detected on this device. Please add a Google account in Android settings or sign up with email below.")
            } catch (e: Throwable) {
                Log.e("AuthRepository", "Google Sign-In failed", e)
                val msg = e.localizedMessage ?: ""
                val friendlyMsg = when {
                    msg.contains("16:") || msg.contains("Cannot find a matching credential") || msg.contains("No credentials") ->
                        "No Google account found on device. Please sign up with your email below."
                    msg.contains("network", ignoreCase = true) ->
                        "Network error connecting to Google. Please check your internet connection."
                    msg.contains("developer", ignoreCase = true) || msg.contains("10:") ->
                        "Google Play Services configuration error. Please update Google Play Services or sign up with email."
                    else -> e.localizedMessage ?: "Google Sign-In could not be completed. Please try with email."
                }
                onError(friendlyMsg)
            }
        }
    }

    suspend fun signInWithEmail(email: String, pass: String): Result<FirebaseUser> {
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmailFormat(cleanEmail)) {
            return Result.failure(Exception("Please enter a valid email address (e.g. name@example.com)."))
        }
        val a = auth ?: return Result.failure(Exception("Authentication backend is initializing. Please try again."))

        return try {
            val result = a.signInWithEmailAndPassword(cleanEmail, pass).await()
            val user = result.user ?: throw Exception("Session could not be established.")
            _currentUser.value = user
            Result.success(user)
        } catch (_: com.google.firebase.auth.FirebaseAuthInvalidUserException) {
            Result.failure(Exception("No account found with this email ($cleanEmail). Please sign up first."))
        } catch (e: com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) {
            val msg = e.message?.lowercase() ?: ""
            when {
                msg.contains("password") ->
                    Result.failure(Exception("Incorrect password entered. Please check your password and try again."))
                msg.contains("email") || msg.contains("badly") ->
                    Result.failure(Exception("Invalid email format entered. Please verify and try again."))
                msg.contains("credential") || msg.contains("malformed") || msg.contains("expired") ->
                    Result.failure(Exception("Incorrect email or password, or account not registered yet. Check your credentials, tap Forgot Password, or Sign Up."))
                else ->
                    Result.failure(Exception("Incorrect email or password entered. Please verify and try again."))
            }
        } catch (e: com.google.firebase.auth.FirebaseAuthException) {
            when (e.errorCode) {
                "ERROR_USER_NOT_FOUND" -> Result.failure(Exception("No account found with this email ($cleanEmail). Please sign up."))
                "ERROR_WRONG_PASSWORD" -> Result.failure(Exception("Incorrect password entered. Please try again."))
                "ERROR_USER_DISABLED" -> Result.failure(Exception("This account has been disabled. Please contact support."))
                "ERROR_TOO_MANY_REQUESTS" -> Result.failure(Exception("Too many failed login attempts. Access temporarily blocked."))
                "ERROR_INVALID_EMAIL" -> Result.failure(Exception("Invalid email format entered."))
                else -> Result.failure(Exception(e.localizedMessage ?: "Invalid credentials."))
            }
        } catch (_: com.google.firebase.FirebaseNetworkException) {
            Result.failure(Exception("Network error. Please check your internet connection."))
        } catch (e: Throwable) {
            val msg = e.message?.lowercase() ?: ""
            if (msg.contains("password")) {
                Result.failure(Exception("Incorrect password entered."))
            } else if (msg.contains("user-not-found") || msg.contains("no user record")) {
                Result.failure(Exception("No account registered with this email address."))
            } else {
                Result.failure(Exception(e.localizedMessage ?: "Authentication failed. Please verify credentials."))
            }
        }
    }

    suspend fun signUpWithEmail(email: String, pass: String, displayName: String): Result<FirebaseUser> {
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmailFormat(cleanEmail)) {
            return Result.failure(Exception("Please enter a valid email address (e.g. name@example.com)."))
        }
        val a = auth ?: return Result.failure(Exception("Authentication backend is initializing. Please try again."))
        return try {
            val result = a.createUserWithEmailAndPassword(cleanEmail, pass).await()
            val user = result.user ?: throw Exception("User creation could not be completed.")
            try {
                val profileChange = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                    .setDisplayName(displayName)
                    .build()
                user.updateProfile(profileChange).await()
            } catch (_: Throwable) {}
            _currentUser.value = user
            Result.success(user)
        } catch (_: com.google.firebase.auth.FirebaseAuthUserCollisionException) {
            Result.failure(Exception("An account already exists with this email address ($cleanEmail). Please sign in instead."))
        } catch (_: com.google.firebase.auth.FirebaseAuthWeakPasswordException) {
            Result.failure(Exception("Password is too weak. Please use at least 6 characters with letters and numbers."))
        } catch (_: com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) {
            Result.failure(Exception("Invalid email format entered."))
        } catch (e: com.google.firebase.auth.FirebaseAuthException) {
            when (e.errorCode) {
                "ERROR_EMAIL_ALREADY_IN_USE" -> Result.failure(Exception("Email already in use. Please sign in instead."))
                "ERROR_WEAK_PASSWORD" -> Result.failure(Exception("Password must be at least 6 characters."))
                "ERROR_INVALID_EMAIL" -> Result.failure(Exception("Invalid email format entered."))
                "ERROR_OPERATION_NOT_ALLOWED" -> Result.failure(Exception("Email/Password registration is not enabled in Firebase Console."))
                else -> Result.failure(Exception(e.localizedMessage ?: "Registration failed."))
            }
        } catch (_: com.google.firebase.FirebaseNetworkException) {
            Result.failure(Exception("Network error. Please check your internet connection."))
        } catch (e: Throwable) {
            Result.failure(Exception(e.localizedMessage ?: "Sign up failed. Please try again."))
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<String> {
        val cleanEmail = email.trim().lowercase()
        if (!isValidEmailFormat(cleanEmail)) {
            return Result.failure(Exception("Please enter a valid registered email address."))
        }
        val a = auth ?: return Result.failure(Exception("Authentication backend is initializing. Please try again."))
        return try {
            a.sendPasswordResetEmail(cleanEmail).await()
            Result.success(
                "Password reset link sent to $cleanEmail. Check your email Inbox or Spam folder to reset your password."
            )
        } catch (_: com.google.firebase.auth.FirebaseAuthInvalidUserException) {
            Result.failure(Exception("No registered account found with $cleanEmail."))
        } catch (_: com.google.firebase.auth.FirebaseAuthInvalidCredentialsException) {
            Result.failure(Exception("Invalid email format entered. Please check and try again."))
        } catch (e: com.google.firebase.auth.FirebaseAuthException) {
            when (e.errorCode) {
                "ERROR_USER_NOT_FOUND" -> Result.failure(Exception("No registered account found with $cleanEmail."))
                "ERROR_INVALID_EMAIL" -> Result.failure(Exception("Invalid email format entered."))
                "ERROR_TOO_MANY_REQUESTS" -> Result.failure(Exception("Too many reset requests. Please wait a few minutes and try again."))
                "ERROR_OPERATION_NOT_ALLOWED" -> Result.failure(Exception("Password reset is disabled on the authentication server."))
                else -> Result.failure(Exception(e.localizedMessage ?: "Could not send password reset link."))
            }
        } catch (_: com.google.firebase.FirebaseNetworkException) {
            Result.failure(Exception("Network error. Please check your internet connection."))
        } catch (e: Throwable) {
            Result.failure(Exception(e.localizedMessage ?: "Could not send password reset link."))
        }
    }

    suspend fun reloadCurrentUser(): Result<Boolean> {
        val a = auth ?: return Result.failure(Exception("Authentication backend is unavailable."))
        val user = a.currentUser ?: return Result.success(false)
        return try {
            user.reload().await()
            _currentUser.value = a.currentUser
            Result.success(a.currentUser?.isEmailVerified == true)
        } catch (e: Throwable) {
            Result.failure(Exception(e.localizedMessage ?: "Could not refresh account status."))
        }
    }

    fun signOut(scope: CoroutineScope, onComplete: () -> Unit) {
        clearPersistedSession()
        try {
            auth?.signOut()
        } catch (e: Throwable) {
            Log.e("AuthRepository", "Error signing out from auth", e)
        }
        _currentUser.value = null
        scope.launch {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Throwable) {
                Log.e("AuthRepository", "Failed to clear credential state", e)
            } finally {
                onComplete()
            }
        }
    }
}
