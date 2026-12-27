package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.Announcement
import com.example.data.model.AppNotification
import com.example.data.model.CastMember
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryScope
import com.example.data.model.DownloadRecord
import com.example.data.model.Episode
import com.example.data.model.FavoriteItem
import com.example.data.model.MediaItem
import com.example.data.model.MediaType
import com.example.data.model.UserProfile
import com.example.data.model.VideoSourceType
import com.example.data.model.WatchHistory
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.google.firebase.firestore.toObjects
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CatalogSyncItem(
    val item: MediaItem,
    val isDeleted: Boolean = false
)

class FirestoreRepository(
    private val context: Context,
    private val firestoreOverride: FirebaseFirestore? = null,
    private val authOverride: FirebaseAuth? = null
) {

    @Volatile
    private var cachedDb: FirebaseFirestore? = firestoreOverride

    @Volatile
    private var cachedAuth: FirebaseAuth? = authOverride

    private fun getFirestoreDb(): FirebaseFirestore? {
        firestoreOverride?.let { return it }
        cachedDb?.let { return it }
        synchronized(this) {
            cachedDb?.let { return it }
            return try {
                val app = if (FirebaseApp.getApps(context).isEmpty()) {
                    FirebaseApp.initializeApp(context.applicationContext)
                        ?: FirebaseApp.initializeApp(context)
                        ?: FirebaseApp.initializeApp(
                            context.applicationContext,
                            com.google.firebase.FirebaseOptions.Builder()
                                .setApplicationId("1:414243950868:android:fdbe12e0249d5384c83201")
                                .setApiKey("AIzaSyAlDfyUdWVvVpgtim6QQ_u7FudKMPieCJg")
                                .setProjectId("gen-lang-client-0998109348")
                                .setStorageBucket("gen-lang-client-0998109348.firebasestorage.app")
                                .setGcmSenderId("414243950868")
                                .build()
                        )
                } else {
                    FirebaseApp.getInstance()
                }
                val dbId = try {
                    context.applicationContext.getString(R.string.firestore_database_id)
                } catch (_: Throwable) {
                    "ai-studio-android-xtreamgo-ef2d4b08-7dcf-4bf0-bcc6-57605d942ff3"
                }.ifBlank {
                    "ai-studio-android-xtreamgo-ef2d4b08-7dcf-4bf0-bcc6-57605d942ff3"
                }
                val instance = try {
                    FirebaseFirestore.getInstance(app, dbId)
                } catch (_: Throwable) {
                    FirebaseFirestore.getInstance(dbId)
                }
                try {
                    val settings = com.google.firebase.firestore.firestoreSettings {
                        setLocalCacheSettings(
                            com.google.firebase.firestore.persistentCacheSettings {
                                setSizeBytes(50L * 1024L * 1024L)
                            }
                        )
                    }
                    instance.firestoreSettings = settings
                } catch (_: Throwable) {}
                cachedDb = instance
                instance
            } catch (e: Throwable) {
                Log.e("FirestoreRepo", "Error initializing named Firestore instance", e)
                null
            }
        }
    }

    private fun getFirebaseAuth(): FirebaseAuth? {
        authOverride?.let { return it }
        cachedAuth?.let { return it }
        synchronized(this) {
            cachedAuth?.let { return it }
            return try {
                val instance = Firebase.auth
                cachedAuth = instance
                instance
            } catch (_: Throwable) {
                try {
                    val fallback = FirebaseAuth.getInstance()
                    cachedAuth = fallback
                    fallback
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    private val db: FirebaseFirestore?
        get() = getFirestoreDb()

    private val auth: FirebaseAuth?
        get() = getFirebaseAuth()

    private fun getUserId(): String? {
        return try { auth?.currentUser?.uid } catch (_: Throwable) { null }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }
    }

    // Profile Operations
    suspend fun getUserProfile(): UserProfile? {
        val uid = getUserId() ?: return null
        val database = db ?: return null
        return try {
            val doc = database.collection("users").document(uid).get().await()
            if (doc.exists()) {
                doc.toObject(UserProfile::class.java)
            } else {
                val currentFbUser = auth?.currentUser
                val newProfile = UserProfile(
                    userId = uid,
                    displayName = currentFbUser?.displayName ?: "XtreamGO Viewer",
                    email = currentFbUser?.email ?: "",
                    avatarUrl = currentFbUser?.photoUrl?.toString() ?: ""
                )
                database.collection("users").document(uid).set(newProfile).await()
                newProfile
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e("FirestoreRepo", "Error getting user profile", e)
            null
        }
    }

    suspend fun updateUserProfile(profile: UserProfile) {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            val docRef = database.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeEmail = profile.email.ifBlank { auth?.currentUser?.email.orEmpty() }.take(320)
            val safeName = profile.displayName.ifBlank {
                auth?.currentUser?.displayName?.ifBlank { null }
                    ?: safeEmail.substringBefore("@").ifBlank { "XtreamGO Viewer" }
            }.take(120)
            val safeAvatar = profile.avatarUrl.ifBlank { auth?.currentUser?.photoUrl?.toString().orEmpty() }.take(2048)
            val safeMembership = profile.membership.ifBlank { "XtreamGO Elite (Free)" }.take(100)
            if (!snap.exists()) {
                val createMap = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "avatarUrl" to safeAvatar,
                    "bio" to profile.bio.take(240),
                    "membership" to safeMembership,
                    "streamingQuality" to profile.streamingQuality.take(60),
                    "audioLanguage" to profile.audioLanguage.take(80),
                    "parentalControlsEnabled" to profile.parentalControlsEnabled,
                    "parentalPin" to profile.parentalPin.take(16),
                    "isActivated" to profile.isActivated,
                    "emailVerified" to profile.emailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createMap).await()
            } else {
                val updateMap = mapOf(
                    "userId" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "avatarUrl" to safeAvatar,
                    "bio" to profile.bio.take(240),
                    "membership" to safeMembership,
                    "streamingQuality" to profile.streamingQuality.take(60),
                    "audioLanguage" to profile.audioLanguage.take(80),
                    "parentalControlsEnabled" to profile.parentalControlsEnabled,
                    "parentalPin" to profile.parentalPin.take(16),
                    "isActivated" to profile.isActivated,
                    "emailVerified" to profile.emailVerified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error updating profile", e)
        }
    }

    suspend fun updateUserActivation(userId: String, isActivated: Boolean): Result<Unit> {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return Result.failure(IllegalArgumentException("Invalid userId"))
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            database.collection("users").document(cleanId)
                .update(
                    mapOf(
                        "isActivated" to isActivated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeAllUsers(): Flow<List<UserProfile>> {
        if (getUserId() == null) return emptyFlow()
        val database = db ?: return emptyFlow()
        return try {
            database.collection("users")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        try {
                            doc.toObject(UserProfile::class.java)?.let { p ->
                                if (p.userId.isBlank()) p.copy(userId = doc.id) else p
                            }
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeAllUsers note: ${e.message}")
                    emit(emptyList())
                }
        } catch (_: Throwable) {
            emptyFlow()
        }
    }

    suspend fun deleteUserDocument(userId: String): Result<Unit> {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid userId"))
        }
        val database = db ?: return Result.failure(IllegalStateException("Firestore not initialized"))
        return try {
            val userRef = database.collection("users").document(cleanId)
            for (sub in listOf("favorites", "history", "downloads")) {
                try {
                    val subDocs = userRef.collection(sub).get().await()
                    for (doc in subDocs.documents) {
                        doc.reference.delete().await()
                    }
                } catch (_: Throwable) {}
            }
            userRef.delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w("FirestoreRepo", "deleteUserDocument note: ${t.message}")
            Result.failure(t)
        }
    }

    // Favorites Observation
    fun observeFavorites(): Flow<List<FavoriteItem>> {
        val uid = getUserId() ?: return emptyFlow()
        val database = db ?: return emptyFlow()
        return try {
            database.collection("users").document(uid).collection("favorites")
                .snapshots()
                .map { it.toObjects<FavoriteItem>() }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeFavorites error caught safely: ${e.message}")
                    emit(emptyList())
                }
        } catch (_: Throwable) {
            emptyFlow()
        }
    }

    suspend fun addFavorite(fav: FavoriteItem) {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            val docId = sanitizeDocId(fav.id)
            val docRef = database.collection("users").document(uid).collection("favorites").document(docId)
            val data = mapOf(
                "id" to docId,
                "userId" to uid,
                "title" to fav.title,
                "category" to fav.category,
                "posterUrl" to fav.posterUrl,
                "rating" to fav.rating,
                "year" to fav.year,
                "genre" to fav.genre,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(data).await()
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error adding favorite", e)
        }
    }

    suspend fun removeFavorite(favId: String) {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            database.collection("users").document(uid).collection("favorites").document(sanitizeDocId(favId)).delete().await()
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error removing favorite", e)
        }
    }

    // Watch History Observation
    fun observeHistory(): Flow<List<WatchHistory>> {
        val uid = getUserId() ?: return emptyFlow()
        val database = db ?: return emptyFlow()
        return try {
            database.collection("users").document(uid).collection("history")
                .snapshots()
                .map { it.toObjects<WatchHistory>() }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeHistory error caught safely: ${e.message}")
                    emit(emptyList())
                }
        } catch (_: Throwable) {
            emptyFlow()
        }
    }

    suspend fun recordWatchProgress(
        itemId: String,
        title: String,
        category: String,
        posterUrl: String,
        positionMs: Long,
        durationMs: Long,
        episodeTitle: String = "",
        seasonNumber: Int = 1,
        episodeNumber: Int = 1
    ) {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            val docId = sanitizeDocId(itemId)
            val docRef = database.collection("users").document(uid).collection("history").document(docId)
            val data = mapOf(
                "id" to docId,
                "userId" to uid,
                "itemId" to itemId,
                "title" to title,
                "category" to category,
                "posterUrl" to posterUrl,
                "playbackPositionMs" to positionMs,
                "durationMs" to durationMs,
                "episodeTitle" to episodeTitle,
                "seasonNumber" to seasonNumber,
                "episodeNumber" to episodeNumber,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(data).await()
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error recording watch progress", e)
        }
    }

    suspend fun clearHistory() {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            val docs = database.collection("users").document(uid).collection("history").get().await()
            for (doc in docs) {
                doc.reference.delete()
            }
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error clearing history", e)
        }
    }

    // Offline Downloads Observation
    fun observeDownloads(): Flow<List<DownloadRecord>> {
        val uid = getUserId() ?: return emptyFlow()
        val database = db ?: return emptyFlow()
        return try {
            database.collection("users").document(uid).collection("downloads")
                .snapshots()
                .map { it.toObjects<DownloadRecord>() }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeDownloads error caught safely: ${e.message}")
                    emit(emptyList())
                }
        } catch (_: Throwable) {
            emptyFlow()
        }
    }

    suspend fun recordDownload(record: DownloadRecord) {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            val docId = sanitizeDocId(record.id)
            val docRef = database.collection("users").document(uid).collection("downloads").document(docId)
            val data = mapOf(
                "id" to docId,
                "userId" to uid,
                "itemId" to record.itemId,
                "title" to record.title,
                "quality" to record.quality,
                "sizeBytes" to record.sizeBytes,
                "status" to record.status,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(data).await()
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error recording download", e)
        }
    }

    suspend fun removeDownload(downloadId: String) {
        val uid = getUserId() ?: return
        val database = db ?: return
        try {
            database.collection("users").document(uid).collection("downloads").document(sanitizeDocId(downloadId)).delete().await()
        } catch (e: Exception) {
            Log.e("FirestoreRepo", "Error removing download", e)
        }
    }

    // Admin Cloud Catalog Sync: Movies & Short Dramas (/catalog/{mediaId})
    suspend fun upsertCatalogItem(item: MediaItem, isDeleted: Boolean = false): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            val docId = sanitizeDocId(item.id)
            val safeType = when (item.type) {
                MediaType.SHORT_DRAMA -> MediaType.SHORT_DRAMA.name
                MediaType.MOVIE, MediaType.LIVE_TV -> MediaType.MOVIE.name
            }
            val episodesPayload = item.episodes.take(100).mapIndexed { index, ep ->
                val epNum = if (ep.episodeNumber > 0) ep.episodeNumber else index + 1
                hashMapOf<String, Any>(
                    "id" to ep.id.ifBlank { "${docId}_ep$epNum" }.take(128),
                    "episodeNumber" to epNum,
                    "seasonNumber" to ep.seasonNumber.coerceAtLeast(1),
                    "title" to ep.title.ifBlank { "Part $epNum" }.take(200),
                    "duration" to ep.duration.ifBlank { "3m" }.take(60),
                    "streamUrl" to ep.streamUrl.ifBlank { item.videoUrl }.take(2048),
                    "thumbnail" to ep.thumbnail.ifBlank { item.backdropUrl.ifBlank { item.posterUrl } }.take(2048)
                )
            }
            val castMembersPayload = item.castMembers
                .filter { it.name.isNotBlank() }
                .distinctBy { it.name.trim().lowercase() }
                .map { member ->
                    hashMapOf<String, Any>(
                        "name" to member.name.trim().take(120),
                        "role" to member.role.trim().take(160),
                        "imageUrl" to member.imageUrl.trim().take(2048)
                    )
                }
            val mergedCastNames = (item.cast + item.castMembers.map { it.name })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val cleanCategories = item.categories
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(15)
            val nowMs = System.currentTimeMillis()
            val safeCreatedAt = if (item.createdAtMs > 0L) item.createdAtMs else nowMs
            val safePinSection = if (item.pinSection.equals("SPOTLIGHT", ignoreCase = true)) "SPOTLIGHT" else "HERO"
            val payload = hashMapOf<String, Any>(
                "id" to docId,
                "title" to item.title.ifBlank { "Untitled" }.take(200),
                "type" to safeType,
                "posterUrl" to item.posterUrl.take(2048),
                "backdropUrl" to item.backdropUrl.ifBlank { item.posterUrl }.take(2048),
                "rating" to item.rating.coerceIn(0.0, 10.0),
                "year" to item.year.take(20),
                "releaseDate" to item.releaseDate.ifBlank { item.year }.take(40),
                "duration" to item.duration.take(60),
                "synopsis" to item.synopsis.take(2000),
                "genres" to item.genres.map { it.trim() }.filter { it.isNotBlank() }.take(15),
                "categories" to cleanCategories,
                "director" to item.director.take(240),
                "producers" to item.producers.map { it.trim() }.filter { it.isNotBlank() }.take(15),
                "language" to item.language.ifBlank { "English" }.take(60),
                "cast" to mergedCastNames,
                "castMembers" to castMembersPayload,
                "videoUrl" to item.videoUrl.ifBlank { item.episodes.firstOrNull()?.streamUrl.orEmpty() }.take(2048),
                "sourceType" to item.sourceType.name,
                "externalPackageName" to item.externalPackageName.take(200),
                "fallbackUrl" to item.fallbackUrl.take(2048),
                "episodes" to episodesPayload,
                "provider" to item.provider.take(60),
                "showFirstOnHome" to item.showFirstOnHome,
                "homePriority" to item.homePriority,
                "pinSection" to safePinSection,
                "pinOrder" to item.pinOrder.coerceIn(0, 1000),
                "isDeleted" to isDeleted,
                "createdAtMs" to safeCreatedAt,
                "updatedAtMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            database.collection("catalog").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Catalog cloud sync note: ${e.message}")
            Result.failure(e)
        }
    }

    // Admin Cloud Live Channel Sync (/channels/{channelId})
    suspend fun upsertLiveChannel(channel: MediaItem, isDeleted: Boolean = false): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            val docId = sanitizeDocId(channel.id)
            val cleanCategories = channel.categories
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(15)
            val nowMs = System.currentTimeMillis()
            val safeCreatedAt = if (channel.createdAtMs > 0L) channel.createdAtMs else nowMs
            val safePinSection = if (channel.pinSection.equals("SPOTLIGHT", ignoreCase = true)) "SPOTLIGHT" else "HERO"
            val payload = hashMapOf<String, Any>(
                "id" to docId,
                "name" to channel.title.ifBlank { "Live Channel" }.take(200),
                "streamUrl" to channel.videoUrl.take(2048),
                "category" to (cleanCategories.firstOrNull() ?: channel.genres.firstOrNull() ?: "Entertainment").take(60),
                "categories" to cleanCategories,
                "country" to channel.country.ifBlank { "IN" }.take(20),
                "logo" to channel.posterUrl.take(2048),
                "language" to channel.language.ifBlank { "Hindi" }.take(60),
                "channelNumber" to channel.channelNumber.take(20),
                "rating" to channel.rating.coerceIn(0.0, 10.0),
                "provider" to channel.provider.ifBlank { "Xtream" }.take(60),
                "networkOwner" to channel.networkOwner.ifBlank { channel.provider }.take(120),
                "currentShow" to channel.currentShow.take(180),
                "nextShow" to channel.nextShow.take(180),
                "synopsis" to channel.synopsis.take(1000),
                "isLive" to channel.isLive,
                "showFirstOnHome" to channel.showFirstOnHome,
                "homePriority" to channel.homePriority,
                "pinSection" to safePinSection,
                "pinOrder" to channel.pinOrder.coerceIn(0, 1000),
                "isDeleted" to isDeleted,
                "createdAtMs" to safeCreatedAt,
                "updatedAtMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            database.collection("channels").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Channel cloud sync note: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeCatalogItems(onError: ((Throwable) -> Unit)? = null): Flow<List<CatalogSyncItem>> {
        val database = db ?: return flow {
            onError?.invoke(IllegalStateException("Cloud database unavailable"))
        }
        return try {
            database.collection("catalog")
                .snapshots(MetadataChanges.INCLUDE)
                .filter { snap -> !(snap.metadata.isFromCache && snap.isEmpty) }
                .map { snap -> snap.documents.mapNotNull { parseCatalogDocument(it) } }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeCatalogItems error: ${e.message}")
                    onError?.invoke(e)
                }
        } catch (t: Throwable) {
            onError?.invoke(t)
            emptyFlow()
        }
    }

    fun observeChannels(onError: ((Throwable) -> Unit)? = null): Flow<List<CatalogSyncItem>> {
        val database = db ?: return flow {
            onError?.invoke(IllegalStateException("Cloud database unavailable"))
        }
        return try {
            database.collection("channels")
                .snapshots(MetadataChanges.INCLUDE)
                .filter { snap -> !(snap.metadata.isFromCache && snap.isEmpty) }
                .map { snap -> snap.documents.mapNotNull { parseChannelDocument(it) } }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeChannels error: ${e.message}")
                    onError?.invoke(e)
                }
        } catch (t: Throwable) {
            onError?.invoke(t)
            emptyFlow()
        }
    }

    suspend fun fetchCatalogSnapshot(preferServer: Boolean = true): Result<List<CatalogSyncItem>> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val snap = database.collection("catalog")
                .get(if (preferServer) Source.SERVER else Source.DEFAULT)
                .await()
            Result.success(snap.documents.mapNotNull { parseCatalogDocument(it) })
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchChannelsSnapshot(preferServer: Boolean = true): Result<List<CatalogSyncItem>> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val snap = database.collection("channels")
                .get(if (preferServer) Source.SERVER else Source.DEFAULT)
                .await()
            Result.success(snap.documents.mapNotNull { parseChannelDocument(it) })
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Admin Dynamic Categories (/categories/{categoryId})
    fun observeCategories(onError: ((Throwable) -> Unit)? = null): Flow<List<CategoryItem>> {
        val database = db ?: return flow {
            onError?.invoke(IllegalStateException("Cloud database unavailable"))
        }
        return try {
            database.collection("categories")
                .snapshots(MetadataChanges.INCLUDE)
                .filter { snap -> !(snap.metadata.isFromCache && snap.isEmpty) }
                .map { snap ->
                    snap.documents.mapNotNull { parseCategoryDocument(it) }
                        .sortedWith(compareBy<CategoryItem> { it.order }.thenBy { it.createdAtMs })
                }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeCategories error: ${e.message}")
                    onError?.invoke(e)
                }
        } catch (t: Throwable) {
            onError?.invoke(t)
            emptyFlow()
        }
    }

    suspend fun fetchCategoriesSnapshot(preferServer: Boolean = true): Result<List<CategoryItem>> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val snap = database.collection("categories")
                .get(if (preferServer) Source.SERVER else Source.DEFAULT)
                .await()
            val list = snap.documents.mapNotNull { parseCategoryDocument(it) }
                .sortedWith(compareBy<CategoryItem> { it.order }.thenBy { it.createdAtMs })
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertCategory(category: CategoryItem): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            val docId = sanitizeDocId(category.id)
            val nowMs = System.currentTimeMillis()
            val payload = hashMapOf<String, Any>(
                "id" to docId,
                "name" to category.name.trim().ifBlank { "Category" }.take(60),
                "scope" to category.scope.name,
                "order" to category.order.coerceIn(0, 10000),
                "isDeleted" to category.isDeleted,
                "createdAtMs" to if (category.createdAtMs > 0L) category.createdAtMs else nowMs,
                "updatedAtMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            database.collection("categories").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Category sync note: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            database.collection("categories").document(sanitizeDocId(categoryId)).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Category delete note: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun upsertBannerAnnouncement(banner: Announcement): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            val payload = hashMapOf<String, Any>(
                "id" to "banner",
                "title" to banner.title.take(120),
                "message" to banner.message.take(500),
                "active" to banner.active,
                "timestamp" to banner.timestamp,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            database.collection("app_config").document("banner").set(payload).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Banner cloud sync note: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeBannerAnnouncement(onError: ((Throwable) -> Unit)? = null): Flow<Announcement?> {
        val database = db ?: return flow {
            onError?.invoke(IllegalStateException("Cloud database unavailable"))
        }
        return try {
            database.collection("app_config").document("banner")
                .snapshots(MetadataChanges.INCLUDE)
                .filter { doc -> !(doc.metadata.isFromCache && !doc.exists()) }
                .map { doc ->
                    if (!doc.exists()) return@map null
                    val title = doc.getString("title") ?: ""
                    val message = doc.getString("message") ?: ""
                    val active = doc.getBoolean("active") ?: true
                    val timestamp = doc.getLong("timestamp") ?: 0L
                    Announcement(
                        id = doc.getString("id") ?: "banner",
                        title = title,
                        message = message,
                        active = active,
                        timestamp = timestamp
                    )
                }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeBannerAnnouncement error: ${e.message}")
                    onError?.invoke(e)
                }
        } catch (t: Throwable) {
            onError?.invoke(t)
            emptyFlow()
        }
    }

    suspend fun fetchBannerAnnouncementSnapshot(preferServer: Boolean = true): Result<Announcement?> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val doc = database.collection("app_config").document("banner")
                .get(if (preferServer) Source.SERVER else Source.DEFAULT)
                .await()
            if (!doc.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    Announcement(
                        id = doc.getString("id") ?: "banner",
                        title = doc.getString("title") ?: "",
                        message = doc.getString("message") ?: "",
                        active = doc.getBoolean("active") ?: true,
                        timestamp = doc.getLong("timestamp") ?: 0L
                    )
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseCatalogDocument(doc: DocumentSnapshot): CatalogSyncItem? {
        return try {
            val id = doc.getString("id") ?: doc.id
            val title = doc.getString("title") ?: return null
            val typeStr = doc.getString("type") ?: MediaType.MOVIE.name
            val mediaType = when (typeStr.uppercase()) {
                MediaType.SHORT_DRAMA.name -> MediaType.SHORT_DRAMA
                MediaType.MOVIE.name -> MediaType.MOVIE
                else -> return null
            }
            val posterUrl = doc.getString("posterUrl") ?: ""
            val backdropUrl = (doc.getString("backdropUrl") ?: "").ifBlank { posterUrl }
            val videoUrl = doc.getString("videoUrl") ?: ""
            val duration = doc.getString("duration") ?: "2h 15m"
            val rating = doc.getDouble("rating") ?: 8.5
            val year = doc.getString("year") ?: "2026"
            val releaseDate = (doc.getString("releaseDate") ?: "").ifBlank { year }
            val synopsis = doc.getString("synopsis") ?: ""
            val provider = doc.getString("provider") ?: "Xtream"
            val director = doc.getString("director") ?: ""
            val producers = (doc.get("producers") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val language = (doc.getString("language") ?: "").ifBlank { "Hindi" }
            val sourceType = VideoSourceType.fromName(doc.getString("sourceType"))
            val externalPackageName = doc.getString("externalPackageName") ?: ""
            val fallbackUrl = doc.getString("fallbackUrl") ?: ""
            val genres = (doc.get("genres") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val categories = (doc.get("categories") as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: emptyList()
            val parsedCastMembers = (doc.get("castMembers") as? List<*>)?.mapNotNull { raw ->
                val map = raw as? Map<*, *> ?: return@mapNotNull null
                val actorName = (map["name"] as? String)?.trim().orEmpty()
                if (actorName.isBlank()) return@mapNotNull null
                val actorRole = (map["role"] as? String)?.trim().orEmpty()
                val actorImg = (map["imageUrl"] as? String)?.trim().orEmpty()
                CastMember(name = actorName, role = actorRole, imageUrl = actorImg)
            }?.distinctBy { it.name.lowercase() }.orEmpty()
            val rawCast = (doc.get("cast") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val cast = (rawCast + parsedCastMembers.map { it.name })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val showFirstOnHome = doc.getBoolean("showFirstOnHome") ?: false
            val homePriority = doc.getLong("homePriority") ?: 0L
            val pinSection = (doc.getString("pinSection") ?: "HERO").ifBlank { "HERO" }
            val pinOrder = (doc.getLong("pinOrder") ?: 0L).toInt()
            val estimatedServerTime = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L
            val createdAtMs = doc.getLong("createdAtMs") ?: estimatedServerTime
            val updatedAtMs = doc.getLong("updatedAtMs") ?: estimatedServerTime
            val isDeleted = doc.getBoolean("isDeleted") ?: false

            val parsedEpisodes = (doc.get("episodes") as? List<*>)?.mapIndexedNotNull { idx, raw ->
                val map = raw as? Map<*, *> ?: return@mapIndexedNotNull null
                val epNum = (map["episodeNumber"] as? Number)?.toInt()?.takeIf { it > 0 } ?: (idx + 1)
                val seasonNum = (map["seasonNumber"] as? Number)?.toInt()?.takeIf { it > 0 } ?: 1
                val epId = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: "${id}_ep$epNum"
                val epTitle = (map["title"] as? String)?.takeIf { it.isNotBlank() } ?: "$title - Part $epNum"
                val epDuration = (map["duration"] as? String)?.takeIf { it.isNotBlank() } ?: duration.ifBlank { "3m" }
                val epStreamUrl = (map["streamUrl"] as? String)?.takeIf { it.isNotBlank() } ?: videoUrl
                val epThumb = (map["thumbnail"] as? String)?.takeIf { it.isNotBlank() } ?: backdropUrl
                Episode(
                    id = epId,
                    episodeNumber = epNum,
                    seasonNumber = seasonNum,
                    title = epTitle,
                    duration = epDuration,
                    streamUrl = epStreamUrl,
                    thumbnail = epThumb
                )
            }?.sortedBy { it.episodeNumber }.orEmpty()

            val autoEpisodes = when {
                parsedEpisodes.isNotEmpty() -> parsedEpisodes
                mediaType == MediaType.SHORT_DRAMA -> listOf(
                    Episode(
                        id = "${id}_ep1",
                        episodeNumber = 1,
                        seasonNumber = 1,
                        title = "$title - Part 1",
                        duration = duration.ifBlank { "3m" },
                        streamUrl = videoUrl,
                        thumbnail = backdropUrl
                    )
                )
                else -> emptyList()
            }

            CatalogSyncItem(
                item = MediaItem(
                    id = id,
                    title = title,
                    type = mediaType,
                    posterUrl = posterUrl,
                    backdropUrl = backdropUrl,
                    rating = rating,
                    year = year,
                    releaseDate = releaseDate,
                    duration = duration,
                    synopsis = synopsis,
                    genres = genres,
                    categories = categories,
                    director = director,
                    producers = producers,
                    language = language,
                    cast = cast,
                    castMembers = parsedCastMembers,
                    videoUrl = videoUrl,
                    sourceType = sourceType,
                    externalPackageName = externalPackageName,
                    fallbackUrl = fallbackUrl,
                    episodes = autoEpisodes,
                    isLive = false,
                    provider = provider,
                    showFirstOnHome = showFirstOnHome,
                    homePriority = homePriority,
                    pinSection = pinSection,
                    pinOrder = pinOrder,
                    createdAtMs = createdAtMs,
                    updatedAtMs = updatedAtMs
                ),
                isDeleted = isDeleted
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseChannelDocument(doc: DocumentSnapshot): CatalogSyncItem? {
        return try {
            val id = doc.getString("id") ?: doc.id
            val name = doc.getString("name") ?: return null
            val streamUrl = doc.getString("streamUrl") ?: ""
            val category = doc.getString("category") ?: "Entertainment"
            val categories = (doc.get("categories") as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
                ?.ifEmpty { listOf(category) }
                ?: listOf(category)
            val country = doc.getString("country") ?: "IN"
            val logo = doc.getString("logo") ?: ""
            val language = doc.getString("language") ?: if (country == "NP") "Nepali" else "Hindi"
            val channelNumber = doc.getString("channelNumber") ?: ""
            val rating = doc.getDouble("rating") ?: 8.9
            val provider = doc.getString("provider") ?: "XtreamGO Live"
            val networkOwner = (doc.getString("networkOwner") ?: "").ifBlank { provider }
            val currentShow = (doc.getString("currentShow") ?: "").ifBlank { "24/7 Live $category Broadcast" }
            val nextShow = (doc.getString("nextShow") ?: "").ifBlank { "Continuous Free-to-Air Program" }
            val synopsis = (doc.getString("synopsis") ?: "").ifBlank { "Live channel $name managed via XtreamGO Admin Console." }
            val showFirstOnHome = doc.getBoolean("showFirstOnHome") ?: false
            val homePriority = doc.getLong("homePriority") ?: 0L
            val pinSection = (doc.getString("pinSection") ?: "HERO").ifBlank { "HERO" }
            val pinOrder = (doc.getLong("pinOrder") ?: 0L).toInt()
            val estimatedServerTime = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L
            val createdAtMs = doc.getLong("createdAtMs") ?: estimatedServerTime
            val updatedAtMs = doc.getLong("updatedAtMs") ?: estimatedServerTime
            val isDeleted = doc.getBoolean("isDeleted") ?: false
            val isChannelLive = doc.getBoolean("isLive") ?: true
            val countryGenre = if (country == "NP") "Nepal 🇳🇵" else if (country == "IN") "India 🇮🇳" else "Global"
            val combinedGenres = (categories + listOf(category, countryGenre)).distinct()

            CatalogSyncItem(
                item = MediaItem(
                    id = id,
                    title = name,
                    type = MediaType.LIVE_TV,
                    posterUrl = logo,
                    backdropUrl = logo,
                    rating = rating,
                    year = "Live",
                    duration = "24/7 Live",
                    synopsis = synopsis,
                    genres = combinedGenres,
                    categories = categories,
                    videoUrl = streamUrl,
                    isLive = isChannelLive,
                    country = country,
                    channelNumber = channelNumber,
                    language = language,
                    currentShow = currentShow,
                    nextShow = nextShow,
                    provider = provider,
                    networkOwner = networkOwner,
                    showFirstOnHome = showFirstOnHome,
                    homePriority = homePriority,
                    pinSection = pinSection,
                    pinOrder = pinOrder,
                    createdAtMs = createdAtMs,
                    updatedAtMs = updatedAtMs
                ),
                isDeleted = isDeleted
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseCategoryDocument(doc: DocumentSnapshot): CategoryItem? {
        return try {
            val id = doc.getString("id") ?: doc.id
            val name = doc.getString("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val scope = CategoryScope.fromName(doc.getString("scope"))
            val order = (doc.getLong("order") ?: 0L).toInt()
            val isDeleted = doc.getBoolean("isDeleted") ?: false
            val estimatedTime = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0L
            val createdAtMs = doc.getLong("createdAtMs") ?: estimatedTime
            val updatedAtMs = doc.getLong("updatedAtMs") ?: estimatedTime
            CategoryItem(
                id = id,
                name = name,
                scope = scope,
                order = order,
                isDeleted = isDeleted,
                createdAtMs = createdAtMs,
                updatedAtMs = updatedAtMs
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun upsertNotification(notification: AppNotification): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            val docId = sanitizeDocId(notification.id.ifBlank { "notif_${System.currentTimeMillis()}" })
            val payload = hashMapOf<String, Any>(
                "id" to docId,
                "subject" to notification.subject.trim().take(180),
                "salutation" to notification.salutation.trim().take(160),
                "mainBody" to notification.mainBody.trim().take(3000),
                "endingLines" to notification.endingLines.trim().take(400),
                "senderName" to notification.senderName.trim().ifBlank { "XtreamGO Developer" }.take(120),
                "timestampMs" to if (notification.timestampMs > 0L) notification.timestampMs else System.currentTimeMillis(),
                "active" to notification.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            database.collection("notifications").document(docId).set(payload).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Notification cloud sync note: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (getUserId() == null) return Result.failure(IllegalStateException("Unauthenticated"))
        return try {
            database.collection("notifications").document(sanitizeDocId(notificationId)).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w("FirestoreRepo", "Notification delete note: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeNotifications(onError: ((Throwable) -> Unit)? = null): Flow<List<AppNotification>> {
        val database = db ?: return flow {
            onError?.invoke(IllegalStateException("Cloud database unavailable"))
        }
        return try {
            database.collection("notifications")
                .snapshots(MetadataChanges.INCLUDE)
                .filter { snap -> !(snap.metadata.isFromCache && snap.isEmpty) }
                .map { snap ->
                    snap.documents.mapNotNull { parseNotificationDocument(it) }
                        .filter { it.active }
                        .sortedByDescending { it.timestampMs }
                }
                .catch { e ->
                    Log.w("FirestoreRepo", "observeNotifications error: ${e.message}")
                    onError?.invoke(e)
                }
        } catch (t: Throwable) {
            onError?.invoke(t)
            emptyFlow()
        }
    }

    suspend fun fetchNotificationsSnapshot(preferServer: Boolean = true): Result<List<AppNotification>> {
        val database = db ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        return try {
            val snap = database.collection("notifications")
                .get(if (preferServer) Source.SERVER else Source.DEFAULT)
                .await()
            val list = snap.documents.mapNotNull { parseNotificationDocument(it) }
                .filter { it.active }
                .sortedByDescending { it.timestampMs }
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseNotificationDocument(doc: DocumentSnapshot): AppNotification? {
        return try {
            val id = doc.getString("id") ?: doc.id
            val subject = doc.getString("subject")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val mainBody = doc.getString("mainBody")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val salutation = doc.getString("salutation") ?: "Dear XtreamGO Viewer,"
            val endingLines = doc.getString("endingLines") ?: "Warm regards,\nXtreamGO Developer"
            val senderName = doc.getString("senderName") ?: "XtreamGO Developer"
            val ts = doc.getLong("timestampMs")
                ?: doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
                ?: 0L
            val active = doc.getBoolean("active") ?: true
            AppNotification(
                id = id,
                subject = subject,
                salutation = salutation,
                mainBody = mainBody,
                endingLines = endingLines,
                senderName = senderName,
                timestampMs = ts,
                active = active
            )
        } catch (_: Throwable) {
            null
        }
    }
}
