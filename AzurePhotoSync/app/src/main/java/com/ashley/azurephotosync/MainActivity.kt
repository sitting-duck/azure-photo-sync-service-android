package com.ashley.azurephotosync

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ashley.azurephotosync.ui.theme.AzurePhotoSyncTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AzurePhotoSyncTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    PhotoGalleryScreen(
                        context = this,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun PhotoGalleryScreen(
    context: Context,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isLoading by remember { mutableStateOf(true) }
    var isUploading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var photos by remember { mutableStateOf<List<PhotoItem>>(emptyList()) }

    suspend fun loadPhotos() {
        isLoading = true
        error = null
        try {
            val response = Api.service.getPhotos()
            println("PHOTO COUNT = ${response.photos.size}")
            response.photos.forEach {
                println("PHOTO ITEM = ${it.name} url=${it.url}")
            }
            photos = response.photos
        } catch (t: Throwable) {
            t.printStackTrace()
            error = "${t::class.java.simpleName}: ${t.message}"
        } finally {
            isLoading = false
        }
    }

    suspend fun uploadPhoto(uri: Uri) {
        isUploading = true
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "image/jpeg"
            val filename = getDisplayName(context, uri) ?: "photo.jpg"
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected file")

            val uploadInfo = Api.service.getUploadUrl(
                UploadUrlRequest(
                    filename = filename,
                    contentType = mimeType
                )
            )

            Api.uploadToSasUrl(
                uploadUrl = uploadInfo.uploadUrl,
                bytes = bytes,
                contentType = mimeType
            )

            println("UPLOAD URL USED = ${uploadInfo.uploadUrl}")
            println("UPLOAD BLOB NAME = ${uploadInfo.blobName}")

            loadPhotos()
            snackbarHostState.showSnackbar("Upload complete")
        } catch (t: Throwable) {
            t.printStackTrace()
            snackbarHostState.showSnackbar(
                "Upload failed: ${t::class.java.simpleName}: ${t.message ?: "no message"}"
            )
        } finally {
            isUploading = false
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                uploadPhoto(uri)
            }
        }
    }

    LaunchedEffect(Unit) {
        loadPhotos()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (!isUploading) {
                        photoPicker.launch("image/*")
                    }
                }
            ) {
                Text("+")
            }
        }
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Error: $error")
                }
            }

            photos.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    if (isUploading) {
                        CircularProgressIndicator()
                    } else {
                        Text("No photos yet")
                    }
                }
            }

            else -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 140.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(photos, key = { it.name }) { photo ->
                            Box(
                                modifier = Modifier.aspectRatio(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = photo.url,
                                    contentDescription = photo.name,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    onSuccess = {
                                        println("IMAGE LOAD SUCCESS for ${photo.url}")
                                    },
                                    onError = {
                                        println("IMAGE LOAD ERROR for ${photo.url}: ${it.result.throwable}")
                                    }
                                )
                            }
                        }
                    }

                    if (isUploading) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }
}

fun getDisplayName(context: Context, uri: Uri): String? {
    val resolver = context.contentResolver
    val cursor = resolver.query(uri, null, null, null, null) ?: return null
    cursor.use {
        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && it.moveToFirst()) {
            return it.getString(index)
        }
    }
    return null
}