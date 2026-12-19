package com.example.kloth.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.kloth.R
import com.example.kloth.data.datasource.services.ModelPicRemoteDataSource
import com.example.kloth.data.local.ModelPic
import kotlinx.coroutines.CancellationException
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelPicRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val modelPicDataSource: ModelPicRemoteDataSource,
    private val storageRepository: StorageRepository
) {
    suspend fun getModelPics(userId: String): Result<List<ModelPic>> = try {
        val modelPics = modelPicDataSource.getModelPics(userId)
            .mapNotNull { it.toModelPic(ownerId = userId) }
        Result.success(modelPics)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.e(TAG, "No se pudieron cargar las model pics del usuario $userId", error)
        Result.failure(error)
    }

    suspend fun uploadBaseModelPic(
        userId: String,
        name: String,
        imageUri: Uri,
        contentType: String?
    ): Result<String> = try {
        if (userId.isBlank()) throw IllegalArgumentException(context.getString(R.string.model_pic_user_id_required))
        if (name.isBlank()) throw IllegalArgumentException(context.getString(R.string.model_pic_name_required))

        val uploadedImage = storageRepository.uploadModelPicImage(userId, imageUri, contentType)
            .getOrElse { throw it }

        try {
            val id = modelPicDataSource.createBaseModelPic(
                userId,
                name.trim(),
                uploadedImage.imageUrl,
                uploadedImage.storagePath
            )
            Result.success(id)
        } catch (error: Exception) {
            storageRepository.deleteImage(uploadedImage.imageUrl)
                .exceptionOrNull()
                ?.let(error::addSuppressed)
            throw error
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.e(TAG, "No se pudo subir la model pic base del usuario $userId", error)
        Result.failure(error)
    }

    private companion object {
        const val TAG = "ModelPicRepository"
    }
}
