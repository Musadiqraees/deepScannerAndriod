package com.example.myapp

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.myapp.data.model.DeepFakeResult
import com.example.myapp.data.model.MediaType
import com.example.myapp.data.model.ScanResult
import com.example.myapp.data.model.Verdict
import com.example.myapp.ui.theme.MyAppTheme
import com.example.myapp.viewmodel.DeepFakeViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: DeepFakeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MediaUploader(viewModel = viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaUploader(viewModel: DeepFakeViewModel) {
    var mediaUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var mediaType by rememberSaveable { mutableStateOf<MediaType?>(null) }
    var showBottomSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState()

    val context = LocalContext.current
    val (hasAudioPermission, permissionLauncher) = rememberAudioPermission()

    val mediaLauncher = rememberMediaLauncher(context) { uri, type ->
        mediaUri = uri
        mediaType = type
        showBottomSheet = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        MediaTitle()
        MediaPreview(mediaUri, mediaType)
        ActionButtons(
            hasMedia = mediaUri != null,
            mediaType = mediaType,
            onAddClick = { showBottomSheet = true },
            onRemoveClick = {
                mediaUri = null
                mediaType = null
                viewModel.clearResults()
            }
        )

        AnimatedVisibility(visible = mediaUri != null) {
            CheckDeepFakeButton(
                isScanning = viewModel.isScanning,
                onClick = {
                    mediaUri?.let { uri ->
                        mediaType?.let { type ->
                            viewModel.checkDeepFake(uri, type)
                        }
                    }
                }
            )
        }
    }

    if (viewModel.finalResult != null) {
        DeepFakeResultsDialog(
            result = viewModel.finalResult!!,
            onDismiss = { viewModel.clearResults() }
        )
    }

    if (viewModel.isScanning) {
        ScanningProgressDialog()
    }

    viewModel.errorMessage?.let { error ->
        LaunchedEffect(error) {
            delay(3000)
            viewModel.clearResults()
        }

        Snackbar(
            modifier = Modifier.padding(16.dp),
            action = {
                TextButton(onClick = { viewModel.clearResults() }) {
                    Text("Dismiss")
                }
            }
        ) {
            Text(error)
        }
    }

    if (showBottomSheet) {
        MediaSourceBottomSheet(
            sheetState = sheetState,
            hasAudioPermission = hasAudioPermission,
            onDismiss = { showBottomSheet = false },
            onImageClick = { mediaLauncher.launch("image/*") },
            onVideoClick = { mediaLauncher.launch("video/*") },
            onAudioClick = {
                if (hasAudioPermission) {
                    mediaLauncher.launch("audio/*")
                } else {
                    permissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                }
            }
        )
    }
}

@Composable
fun CheckDeepFakeButton(
    isScanning: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = !isScanning,
        modifier = Modifier.fillMaxWidth(0.7f),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
        )
    ) {
        if (isScanning) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        } else {
            Icon(
                imageVector = Icons.Default.Verified,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(if (isScanning) "Scanning..." else "Check Deep Fake")
    }
}

@Composable
fun DeepFakeResultsDialog(
    result: DeepFakeResult,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (result.overallVerdict) {
                    Verdict.AUTHENTIC -> "✅ Likely Authentic"
                    Verdict.LIKELY_FAKE -> "⚠️ Possibly Fake"
                    Verdict.DEFINITELY_FAKE -> "🚨 Likely Deep Fake"
                },
                color = when (result.overallVerdict) {
                    Verdict.AUTHENTIC -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.error
                }
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Consensus: ${(result.consensusScore * 100).toInt()}% confidence",
                    style = MaterialTheme.typography.titleMedium
                )

                Spacer(modifier = Modifier.height(16.dp))

                result.individualResults.forEach { scan ->
                    ScanResultCard(scan)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ScanResultCard(scan: ScanResult) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                scan.error -> MaterialTheme.colorScheme.surfaceVariant
                scan.isDeepFake -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    scan.serviceName,
                    style = MaterialTheme.typography.titleSmall
                )
                if (scan.error) {
                    Text(
                        "⚠️ Error",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        if (scan.isDeepFake) "🚨 Fake" else "✅ Real",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (scan.isDeepFake) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!scan.error) {
                Text(
                    "Confidence: ${(scan.confidence * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (scan.details.isNotEmpty()) {
                Text(
                    scan.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun ScanningProgressDialog() {
    AlertDialog(
        onDismissRequest = { },
        title = { Text("Scanning with AI Services") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text("Analyzing with 5 different AI models...")
                Text(
                    "This may take 30-60 seconds",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { }
    )
}

@Composable
fun MediaTitle() {
    Text(
        text = "Deep Fake Detector",
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
fun MediaPreview(mediaUri: Uri?, mediaType: MediaType?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (mediaType == MediaType.AUDIO) Modifier.height(280.dp)
                else Modifier.aspectRatio(16f / 9f)
            ),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (mediaType == MediaType.AUDIO)
                MaterialTheme.colorScheme.primaryContainer
            else Color.Black
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when {
                mediaUri == null -> EmptyMediaPlaceholder()
                mediaType == MediaType.IMAGE -> AsyncImage(
                    model = mediaUri,
                    contentDescription = "Selected image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
                mediaType == MediaType.VIDEO -> VideoPlayerWithControls(mediaUri)
                mediaType == MediaType.AUDIO -> AudioPlayerWithControls(mediaUri)
            }
        }
    }
}

@Composable
fun EmptyMediaPlaceholder() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Icon(
            imageVector = Icons.Default.PermMedia,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "No media selected\nTap 'Add Media' to choose",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun VideoPlayerWithControls(videoUri: Uri) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekPosition by remember { mutableStateOf(0f) }

    var videoView: VideoView? by remember { mutableStateOf(null) }

    if (hasError) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Error loading video", color = MaterialTheme.colorScheme.error)
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                VideoView(context).apply {
                    setVideoURI(videoUri)

                    setOnPreparedListener { mp ->
                        isPrepared = true
                        duration = mp.duration
                        mp.isLooping = false
                        if (isPlaying) mp.start()
                    }

                    setOnErrorListener { _, _, _ ->
                        hasError = true
                        true
                    }

                    setOnCompletionListener {
                        isPlaying = false
                        currentPosition = duration
                    }

                    videoView = this
                }
            },
            update = { view ->
                if (!isSeeking) {
                    if (isPlaying && !view.isPlaying) view.start()
                    else if (!isPlaying && view.isPlaying) view.pause()
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isPrepared) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatTime(currentPosition),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(50.dp)
                    )

                    Slider(
                        value = if (isSeeking) seekPosition else (currentPosition.toFloat() / duration.coerceAtLeast(1)),
                        onValueChange = {
                            isSeeking = true
                            seekPosition = it
                        },
                        onValueChangeFinished = {
                            val newPosition = (seekPosition * duration).toInt()
                            videoView?.seekTo(newPosition)
                            currentPosition = newPosition
                            isSeeking = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.Gray
                        )
                    )

                    Text(
                        text = formatTime(duration),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(50.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            videoView?.let {
                                it.pause()
                                it.seekTo(0)
                                isPlaying = false
                                currentPosition = 0
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            videoView?.let {
                                it.seekTo(0)
                                if (!isPlaying) isPlaying = true
                                it.start()
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Replay,
                            contentDescription = "Restart",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }

        if (!isPrepared && !hasError) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 4.dp
            )
        }
    }

    LaunchedEffect(isPlaying, isSeeking) {
        while (isPlaying && !isSeeking) {
            videoView?.let { currentPosition = it.currentPosition }
            delay(100)
        }
    }
}

@Composable
fun AudioPlayerWithControls(audioUri: Uri) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekPosition by remember { mutableStateOf(0f) }

    DisposableEffect(audioUri) {
        val player = MediaPlayer().apply {
            try {
                setDataSource(context, audioUri)
                prepareAsync()

                setOnPreparedListener {
                    isPrepared = true
                    duration = it.duration
                    mediaPlayer = this
                }

                setOnErrorListener { _, _, _ ->
                    hasError = true
                    true
                }

                setOnCompletionListener {
                    isPlaying = false
                    currentPosition = duration
                }
            } catch (e: Exception) {
                hasError = true
            }
        }

        onDispose {
            player.release()
            mediaPlayer = null
        }
    }

    LaunchedEffect(isPlaying, isSeeking) {
        while (isPlaying && !isSeeking) {
            mediaPlayer?.let { currentPosition = it.currentPosition }
            delay(100)
        }
    }

    if (hasError) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Error loading audio", color = MaterialTheme.colorScheme.error)
        }
        return
    }

    if (!isPrepared) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(100.dp)
                .background(
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Audiotrack,
                contentDescription = null,
                modifier = Modifier.size(50.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )

            if (isPlaying) {
                CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.3f),
                    strokeWidth = 4.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Audio File",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(currentPosition),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.width(50.dp)
            )

            Slider(
                value = if (isSeeking) seekPosition else (currentPosition.toFloat() / duration.coerceAtLeast(1)),
                onValueChange = {
                    isSeeking = true
                    seekPosition = it
                },
                onValueChangeFinished = {
                    val newPosition = (seekPosition * duration).toInt()
                    mediaPlayer?.seekTo(newPosition)
                    currentPosition = newPosition
                    isSeeking = false
                },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    activeTrackColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    inactiveTrackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.3f)
                )
            )

            Text(
                text = formatTime(duration),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.width(50.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    mediaPlayer?.let {
                        it.pause()
                        it.seekTo(0)
                        isPlaying = false
                        currentPosition = 0
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Stop",
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            FilledIconButton(
                onClick = {
                    mediaPlayer?.let {
                        if (isPlaying) it.pause() else it.start()
                        isPlaying = !isPlaying
                    }
                },
                modifier = Modifier.size(64.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    contentColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(40.dp)
                )
            }

            IconButton(
                onClick = {
                    mediaPlayer?.let {
                        it.seekTo(0)
                        if (!isPlaying) {
                            isPlaying = true
                            it.start()
                        }
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Replay,
                    contentDescription = "Restart",
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

fun formatTime(ms: Int): String {
    val seconds = ms / 1000
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return "%d:%02d".format(minutes, remainingSeconds)
}

@Composable
fun ActionButtons(
    hasMedia: Boolean,
    mediaType: MediaType?,
    onAddClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val buttonText = when {
        !hasMedia -> "Add Media"
        mediaType == MediaType.IMAGE -> "Change Image"
        mediaType == MediaType.VIDEO -> "Change Video"
        mediaType == MediaType.AUDIO -> "Change Audio"
        else -> "Change Media"
    }

    val icon = when {
        !hasMedia -> Icons.Default.Add
        mediaType == MediaType.IMAGE -> Icons.Default.PhotoLibrary
        mediaType == MediaType.VIDEO -> Icons.Default.Videocam
        mediaType == MediaType.AUDIO -> Icons.Default.Audiotrack
        else -> Icons.Default.PermMedia
    }

    Button(
        onClick = onAddClick,
        modifier = Modifier.fillMaxWidth(0.7f),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = buttonText)
    }

    AnimatedVisibility(visible = hasMedia) {
        OutlinedButton(
            onClick = onRemoveClick,
            modifier = Modifier.fillMaxWidth(0.7f),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            )
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Remove Media")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaSourceBottomSheet(
    sheetState: SheetState,
    hasAudioPermission: Boolean,
    onDismiss: () -> Unit,
    onImageClick: () -> Unit,
    onVideoClick: () -> Unit,
    onAudioClick: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text = "Select Media Type",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 24.dp)
            )

            SourceOption(
                icon = Icons.Default.PhotoLibrary,
                title = "Image",
                subtitle = "Choose from gallery",
                onClick = onImageClick
            )

            Spacer(modifier = Modifier.height(12.dp))

            SourceOption(
                icon = Icons.Default.Videocam,
                title = "Video",
                subtitle = "Choose from gallery",
                onClick = onVideoClick
            )

            Spacer(modifier = Modifier.height(12.dp))

            SourceOption(
                icon = Icons.Default.Audiotrack,
                title = "Audio",
                subtitle = if (hasAudioPermission) "Choose from gallery" else "Permission required - tap to grant",
                onClick = onAudioClick
            )

            Spacer(modifier = Modifier.height(32.dp))

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancel")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun SourceOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun rememberAudioPermission(): Pair<Boolean, androidx.activity.result.ActivityResultLauncher<String>> {
    val context = LocalContext.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
    }

    return hasPermission to launcher
}

@Composable
fun rememberMediaLauncher(
    context: android.content.Context,
    onResult: (Uri, MediaType) -> Unit
): androidx.activity.result.ActivityResultLauncher<String> {
    return rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            val mimeType = context.contentResolver.getType(it)
            val type = when {
                mimeType?.startsWith("video/") == true -> MediaType.VIDEO
                mimeType?.startsWith("audio/") == true -> MediaType.AUDIO
                else -> MediaType.IMAGE
            }
            onResult(it, type)
        }
    }
}

@Composable
fun ScanningProgressDialog(progress: Int) {
    AlertDialog(
        onDismissRequest = { },
        title = { Text("Analyzing Media") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))

                // Progress bar
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text("$progress%")

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    when {
                        progress < 20 -> "Uploading to server..."
                        progress < 50 -> "Processing with AI models..."
                        progress < 80 -> "Analyzing results..."
                        else -> "Finalizing..."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { }
    )
}