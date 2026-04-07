package com.ashley.azurephotosync

data class PhotoItem(
    val name: String,
    val url: String,
    val contentType: String? = null,
    val size: Long? = null,
    val lastModified: String? = null
)

data class PhotosResponse(
    val photos: List<PhotoItem>
)

data class UploadUrlRequest(
    val filename: String,
    val contentType: String
)

data class UploadUrlResponse(
    val blobName: String,
    val uploadUrl: String
)