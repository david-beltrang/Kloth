package com.example.kloth.data.datasource.implementation.firestore

import android.content.Context
import com.example.kloth.R
import com.example.kloth.data.datasource.services.UserRemoteDataSource
import com.example.kloth.data.dto.RegisterUserDto
import com.example.kloth.data.dto.UserDtoGeneric
import com.example.kloth.data.dto.UserFirestoreDto
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.example.kloth.data.dto.ArticleDtoGeneric
import com.example.kloth.data.dto.ArticleFirestoreDto
import com.example.kloth.data.local.UserFollowState
import java.time.Instant
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.tasks.await

class UserFirestoreDataSourceImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FirebaseFirestore
) : UserRemoteDataSource {
    override suspend fun getAllUsers(): List<UserDtoGeneric> {
        return db.collection("users").get().await().documents.mapNotNull { doc ->
            doc.toObject(UserFirestoreDto::class.java)?.copy(userId = doc.id)
        }
    }

    override suspend fun getUserById(id: String): UserDtoGeneric {
        val docRef = db.collection("users").document(id)
        val respuesta = docRef.get().await()
        return respuesta.toObject(UserFirestoreDto::class.java)?.copy(userId = respuesta.id)
            ?: throw Exception(context.getString(R.string.auth_error_user_not_found))
    }

    override suspend fun registerUser(
        registerUserDto: RegisterUserDto,
        userId: String
    ) {
        //Se quiere ingresar a la coleccion de usuarios
        //En la coleccion de usuarios cree un nuevo documento que tendrá como PK el user ID
        //A ese documento insertele el usuario registerUserDto
        val docRef = db.collection("users").document(userId)
        docRef.set(registerUserDto).await()
    }
    override suspend fun getUserArticles(userId: String): List<ArticleDtoGeneric> {
        return db.collection("articles")
            .whereEqualTo("idUser", userId)
            .get()
            .await()
            .documents
            .mapNotNull { doc ->
                doc.toObject(ArticleFirestoreDto::class.java)?.copy(articleId = doc.id)
            }
    }

    override suspend fun updateProfileImage(userId: String, imageUrl: String) {
        db.collection("users").document(userId).update("imageURL", imageUrl).await()
    }

    suspend fun updateFcmToken(userId: String, token: String) {
        db.collection("users").document(userId)
            .set(mapOf("fcmToken" to token), SetOptions.merge())
            .await()
    }

    override suspend fun updateLanguageTag(userId: String, languageTag: String) {
        db.collection("users").document(userId)
            .set(mapOf("languageTag" to languageTag), SetOptions.merge())
            .await()
    }

    override suspend fun updateProfile(
        userId: String,
        username: String,
        biography: String?,
        location: String?,
        website: String?,
        email: String?
    ) {
        // Solo se escriben los campos editables del formulario. El resto del documento
        // (fullName, password, imagen, fechas...) NO se toca: el merge conserva esos valores
        // y por eso los campos que el usuario no editó nunca desaparecen.
        val cambiosBase = mapOf<String, Any>(
            "username" to username.trim(),
            "biography" to (biography?.trim()?.takeIf { it.isNotEmpty() } ?: FieldValue.delete()),
            "location" to (location?.trim()?.takeIf { it.isNotEmpty() } ?: FieldValue.delete()),
            "website" to (website?.trim()?.takeIf { it.isNotEmpty() } ?: FieldValue.delete()),
            "updatedAt" to Instant.now().toString()
        )
        val cambios = if (email.isNullOrBlank()) cambiosBase else cambiosBase + ("email" to email.trim())

        db.collection("users").document(userId).set(cambios, SetOptions.merge()).await()
    }

    suspend fun isFollowing(currentUserId: String, targetUserId: String): Boolean {
        return db.collection("users").document(currentUserId)
            .collection("following").document(targetUserId).get().await().exists()
    }

    suspend fun removeFollower(ownerUserId: String, followerUserId: String) {
        if (ownerUserId == followerUserId) return

        val ownerRef = db.collection("users").document(ownerUserId)
        val followerRef = db.collection("users").document(followerUserId)
        val ownerFollowersRef = ownerRef.collection("followers").document(followerUserId)
        val followerFollowingRef = followerRef.collection("following").document(ownerUserId)

        db.runTransaction { transaction ->
            val ownerSnapshot = transaction.get(ownerRef)
            val followerSnapshot = transaction.get(followerRef)
            val ownerLink = transaction.get(ownerFollowersRef)
            val followerLink = transaction.get(followerFollowingRef)

            if (ownerLink.exists() || followerLink.exists()) {
                transaction.delete(ownerFollowersRef)
                transaction.delete(followerFollowingRef)

                if (ownerSnapshot.exists()) {
                    val count = ownerSnapshot.getLong("followersCount")?.toInt() ?: 0
                    transaction.update(ownerRef, "followersCount", (count - 1).coerceAtLeast(0))
                }
                if (followerSnapshot.exists()) {
                    val count = followerSnapshot.getLong("followingCount")?.toInt() ?: 0
                    transaction.update(followerRef, "followingCount", (count - 1).coerceAtLeast(0))
                }
            }
        }.await()
    }

    suspend fun getFollowingIds(userId: String): Set<String> {
        return db.collection("users").document(userId).collection("following")
            .get().await().documents.map { it.id }.toSet()
    }

    suspend fun getFollowedUsers(userId: String, listType: String): List<UserDtoGeneric> {
        val relationship = if (listType == "followers") "followers" else "following"
        val ids = db.collection("users").document(userId).collection(relationship)
            .get().await().documents.map { it.id }
        return ids.mapNotNull { id ->
            db.collection("users").document(id).get().await()
                .toObject(UserFirestoreDto::class.java)?.copy(userId = id)
        }
    }

    suspend fun followOrUnfollowUser(currentUserId: String, targetUserId: String): UserFollowState {
        val currentUserRef = db.collection("users").document(currentUserId)
        val targetUserRef = db.collection("users").document(targetUserId)
        val followingRef = currentUserRef.collection("following").document(targetUserId)
        val followersRef = targetUserRef.collection("followers").document(currentUserId)

        return db.runTransaction { transaction ->
            val followingSnapshot = transaction.get(followingRef)
            val targetSnapshot = transaction.get(targetUserRef)
            val currentFollowersCount = targetSnapshot.getLong("followersCount")?.toInt() ?: 0
            if (followingSnapshot.exists()) {
                transaction.delete(followingRef)
                transaction.delete(followersRef)
                transaction.update(currentUserRef, "followingCount", FieldValue.increment(-1))
                transaction.update(targetUserRef, "followersCount", FieldValue.increment(-1))
                UserFollowState(
                    isFollowing = false,
                    followersCount = currentFollowersCount - 1
                )
            } else {
                val data = mapOf("timestamp" to FieldValue.serverTimestamp())
                transaction.set(followingRef, data)
                transaction.set(followersRef, data)
                transaction.update(currentUserRef, "followingCount", FieldValue.increment(1))
                transaction.update(targetUserRef, "followersCount", FieldValue.increment(1))
                UserFollowState(isFollowing = true, followersCount = currentFollowersCount + 1)
            }
        }.await()
    }
}
