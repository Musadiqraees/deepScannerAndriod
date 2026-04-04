package com.example.myapp

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.myapp.data.model.MediaType
import com.example.myapp.viewmodel.DeepFakeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaUploader(viewModel: DeepFakeViewModel) {
    val context = LocalContext.current
    var mediaUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var mediaType by rememberSaveable { mutableStateOf<MediaType?>(null) }
    var showBottomSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            mediaUri = it
            val mimeType = context.contentResolver.getType(it)
            mediaType = when {
                mimeType?.startsWith("image") == true -> MediaType.IMAGE
                mimeType?.startsWith("video") == true -> MediaType.VIDEO
                else -> MediaType.AUDIO
            }
        }
        showBottomSheet = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text("AI Scanner", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (mediaUri == null) {
                Icon(Icons.Default.CloudUpload, null, modifier = Modifier.size(48.dp), tint = Color.Gray)
            } else {
                MediaDisplay(uri = mediaUri!!, type = mediaType!!)
            }
        }

        Button(onClick = { showBottomSheet = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Select Media")
        }

        AnimatedVisibility(visible = mediaUri != null) {
            Button(
                onClick = {
                    mediaUri?.let { viewModel.checkDeepFake(context.contentResolver, it, mediaType!!) }
                },
                enabled = !viewModel.isScanning,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (viewModel.isScanning) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                else Text("Run Analysis")
            }
        }
    }

    if (showBottomSheet) {
        ModalBottomSheet(onDismissRequest = { showBottomSheet = false }, sheetState = sheetState) {
            Column(modifier = Modifier.padding(16.dp)) {
                TextButton(onClick = { mediaLauncher.launch("image/*") }) { Text("Image") }
                TextButton(onClick = { mediaLauncher.launch("video/*") }) { Text("Video") }
            }
        }
    }
}

@Composable
fun MediaDisplay(uri: Uri, type: MediaType) {
    if (type == MediaType.IMAGE) {
        AsyncImage(model = uri, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
        Icon(Icons.Default.Videocam, null, modifier = Modifier.size(64.dp))
    }
}