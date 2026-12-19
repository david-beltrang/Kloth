package com.example.kloth.data.datasource.implementation.firebase

import android.content.Context
import com.example.kloth.R
import com.example.kloth.data.datasource.services.TryOnRemoteDataSource
import com.example.kloth.data.dto.TryOnResultDto
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class TryOnFirebaseDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val functions: FirebaseFunctions,
    private val auth: FirebaseAuth
) : TryOnRemoteDataSource {
    override suspend fun generateTryOn(
        publicationId: String,
        baseModelPicId: String
    ): TryOnResultDto {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException(context.getString(R.string.try_on_auth_missing))
        // Refresca el token antes de invocar para evitar enviar una sesión vieja (p. ej. tras cambiar
        // entre Debug con emulador y Release con Firebase real). Firebase Functions adjunta el token.
        currentUser.getIdToken(true).await()

        val response = functions
            .getHttpsCallable(FUNCTION_NAME)
            .withTimeout(CALLABLE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .call(
                mapOf(
                    "publicationId" to publicationId,
                    "baseModelPicId" to baseModelPicId
                )
            )
            .await()

        val data = response.getData() as? Map<*, *>
            ?: throw IllegalStateException(context.getString(R.string.try_on_response_invalid))
        val modelPicId = data["modelPicId"] as? String
            ?: throw IllegalStateException(context.getString(R.string.try_on_response_missing_model_pic_id))
        val imageUrl = data["imageUrl"] as? String
            ?: throw IllegalStateException(context.getString(R.string.try_on_response_missing_image_url))

        return TryOnResultDto(modelPicId = modelPicId, imageUrl = imageUrl)
    }

    private companion object {
        const val FUNCTION_NAME = "generateTryOn"
        const val CALLABLE_TIMEOUT_SECONDS = 300L
    }
}
