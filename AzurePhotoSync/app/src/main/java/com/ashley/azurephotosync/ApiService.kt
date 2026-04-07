package com.ashley.azurephotosync

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface ApiService {
    @GET("api/photos")
    suspend fun getPhotos(): PhotosResponse

    @POST("api/upload-url")
    suspend fun getUploadUrl(
        @Body request: UploadUrlRequest
    ): UploadUrlResponse
}