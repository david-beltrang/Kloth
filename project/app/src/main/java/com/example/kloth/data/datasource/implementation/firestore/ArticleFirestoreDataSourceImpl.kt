package com.example.kloth.data.datasource.implementation.firestore

import android.content.Context
import com.example.kloth.R
import com.example.kloth.data.datasource.services.ArticleRemoteDataSource
import com.example.kloth.data.dto.ArticleDtoGeneric
import com.example.kloth.data.dto.ArticleFirestoreDto
import com.example.kloth.data.dto.CreateArticleDto
import com.example.kloth.data.dto.ReviewDtoGeneric
import com.example.kloth.data.dto.ReviewFirestoreDto
import com.example.kloth.data.dto.UpdateArticleDto
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.tasks.await

class ArticleFirestoreDataSourceImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FirebaseFirestore
): ArticleRemoteDataSource{
    override suspend fun getAllArticles(): List<ArticleDtoGeneric> {
        val snapshot = db.collection("articles").get().await()

        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(ArticleFirestoreDto::class.java)?.copy(articleId = doc.id)
        }
    }

    override suspend fun getArticleById(id: String): ArticleDtoGeneric {
        val doc = db.collection("articles").document(id).get().await()
        return doc.toObject(ArticleFirestoreDto::class.java)?.copy(articleId = doc.id)
            ?: throw Exception(context.getString(R.string.detail_not_found_title))
    }

    override suspend fun createArticle(article: CreateArticleDto){
        db.collection("articles").add(article).await()
    }

    override suspend fun getArticleReviews(id: String): List<ReviewDtoGeneric> {
        val snapshot = db.collection("reviews")
            .whereEqualTo("articleId", id)
            .get()
            .await()

        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(ReviewFirestoreDto::class.java)?.copy(reviewId = doc.id)
        }
    }

    override suspend fun updateArticle(id: String, article: UpdateArticleDto) {
        db.collection("articles").document(id).set(article, SetOptions.merge()).await()
    }

    override suspend fun updateArticleAiSummary(id: String, summary: String, reviewCount: Int) {
        val map = mapOf(
            "aiSummary" to summary,
            "summaryReviewCount" to reviewCount
        )
        db.collection("articles").document(id).set(map, SetOptions.merge()).await()
    }

    override suspend fun deleteArticle(id: String) {
        // NoSQL no tiene ON DELETE CASCADE: se eliminan primero las reseñas asociadas
        db.collection("reviews")
            .whereEqualTo("articleId", id)
            .get()
            .await()
            .documents
            .forEach { review -> review.reference.delete().await() }

        db.collection("articles").document(id).delete().await()
    }

}
