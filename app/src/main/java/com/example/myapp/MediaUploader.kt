package com.example.myapp

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextAlign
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
            viewModel.clearResults()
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
        Text(
            text = "AI Scanner",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold
        )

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

        when {
            viewModel.isScanning -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Uploading to Heroku...", fontWeight = FontWeight.Medium)
                }
            }

            viewModel.showHistoryMessage -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(40.dp))
                        Text("Upload Successful!", fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20))
                        Text(
                            text = "Analysis started. Please check the History tab in a few minutes.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Button(
                            onClick = {
                                mediaUri = null
                                viewModel.clearResults()
                            },
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            Text("Scan Another")
                        }
                    }
                }
            }

            else -> {
                Button(
                    onClick = { showBottomSheet = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Select Media")
                }

                AnimatedVisibility(visible = mediaUri != null) {
                    Button(
                        onClick = {
                            mediaUri?.let { viewModel.checkDeepFake(context.contentResolver, it, mediaType!!) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text("Run Analysis")
                    }
                }
            }
        }

        viewModel.errorMessage?.let { error ->
            Text(text = error, color = Color.Red, style = MaterialTheme.typography.bodySmall)
        }
    }

    if (showBottomSheet) {
        ModalBottomSheet(onDismissRequest = { showBottomSheet = false }, sheetState = sheetState) {
            Column(modifier = Modifier.padding(bottom = 32.dp, start = 16.dp, end = 16.dp)) {
                ListItem(
                    headlineContent = { Text("Upload Image") },
                    leadingContent = { Icon(Icons.Default.Image, null) },
                    modifier = Modifier.clickable { mediaLauncher.launch("image/*") }
                )
                ListItem(
                    headlineContent = { Text("Upload Video") },
                    leadingContent = { Icon(Icons.Default.Videocam, null) },
                    modifier = Modifier.clickable { mediaLauncher.launch("video/*") }
                )
            }
        }
    }
}

@Composable
fun MediaDisplay(uri: Uri, type: MediaType) {
    if (type == MediaType.IMAGE) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    } else {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Videocam, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Video Selected", style = MaterialTheme.typography.labelMedium)
        }
    }
}