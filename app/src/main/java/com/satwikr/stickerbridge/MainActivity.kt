package com.satwikr.stickerbridge

import android.content.Intent
import android.net.Uri
import java.io.File
import android.os.Bundle
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import coil.compose.AsyncImage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { StickerBridgeApp() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerBridgeApp() {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("sticker_bridge", 0) }
    val library = remember { mutableStateListOf<Uri>() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var generatedSticker by remember { mutableStateOf<Uri?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var processingMessage by remember { mutableStateOf<String?>(null) }
    var importedPacks by remember { mutableStateOf<List<StickerPackStore.Pack>>(emptyList()) }
    var importMessage by remember { mutableStateOf<String?>(null) }
    var cloudApiKey by remember { mutableStateOf("") }
    var packToRemove by remember { mutableStateOf<StickerPackStore.Pack?>(null) }
    val scope = rememberCoroutineScope()
    val addPackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        importMessage = when {
            data?.getBooleanExtra("add_successful", false) == true -> "Sticker pack added to WhatsApp."
            data?.getBooleanExtra("already_added", false) == true -> "This sticker pack is already in WhatsApp."
            data?.hasExtra("validation_error") == true -> "WhatsApp rejected this sticker pack. Check its format and try again."
            result.resultCode == android.app.Activity.RESULT_CANCELED -> "WhatsApp was closed or the add request was cancelled. You can try again below."
            else -> "WhatsApp returned without confirming the pack was added."
        }
    }

    fun addPackToWhatsApp(pack: StickerPackStore.Pack) {
        val addIntent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", pack.id)
            putExtra("sticker_pack_authority", context.packageName + StickerPackContentProvider.AUTHORITY_SUFFIX)
            putExtra("sticker_pack_name", pack.name)
        }
        try {
            addPackLauncher.launch(addIntent)
        } catch (_: android.content.ActivityNotFoundException) {
            importMessage = "WhatsApp was not found. Install WhatsApp, then tap Add to WhatsApp."
        }
    }

    LaunchedEffect(Unit) {
        val saved = preferences.getStringSet("library_uris", emptySet()).orEmpty()
        library.addAll(saved.map { Uri.parse(it) })
        importedPacks = StickerPackStore.all(context)
        cloudApiKey = CloudApiKeyVault.get(context).orEmpty()

        val activity = context as? ComponentActivity
        val incoming = activity?.intent
        val clipUris = (0 until (incoming?.clipData?.itemCount ?: 0))
            .mapNotNull { index -> incoming?.clipData?.getItemAt(index)?.uri }
        val sources: List<Uri> = when (incoming?.action) {
            Intent.ACTION_VIEW -> listOfNotNull(incoming.data)
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                listOfNotNull(incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)).ifEmpty { clipUris }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                incoming.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty().ifEmpty { clipUris }
            }
            else -> emptyList()
        }.distinct()
        if (sources.isNotEmpty()) {
            val imageSources = sources.filter { uri ->
                incoming?.type?.startsWith("image/") == true ||
                    context.contentResolver.getType(uri)?.startsWith("image/") == true
            }
            val zipSources = sources - imageSources.toSet()
            val imported = mutableListOf<StickerPackStore.Pack>()
            val failures = mutableListOf<String>()
            if (imageSources.size >= 3) {
                importMessage = "Building a sticker pack from ${imageSources.size} shared images…"
                runCatching {
                    withContext(Dispatchers.IO) { StickerPackImporter.importImages(context, imageSources) }
                }.onSuccess { imported.addAll(it) }
                    .onFailure { failures += (it.message ?: "Could not build a pack from these images.") }
            } else if (imageSources.isNotEmpty()) {
                val copied = withContext(Dispatchers.IO) {
                    imageSources.mapIndexed { index, uri ->
                        val mime = context.contentResolver.getType(uri).orEmpty()
                        val extension = when (mime) {
                            "image/png" -> "png"
                            "image/webp" -> "webp"
                            "image/gif" -> "gif"
                            else -> "jpg"
                        }
                        val directory = File(context.filesDir, "library/imported").apply { mkdirs() }
                        val destination = File(directory, "shared-${System.currentTimeMillis()}-$index.$extension")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            destination.outputStream().use { input.copyTo(it) }
                        } ?: error("Could not open the shared image.")
                        destination
                    }
                }
                copied.forEach { file ->
                    val uri = Uri.fromFile(file)
                    if (!library.contains(uri)) library.add(0, uri)
                }
                selectedImage = copied.firstOrNull()?.let(Uri::fromFile)
                selectedTab = 0
                preferences.edit().putStringSet("library_uris", library.map { it.toString() }.toSet()).apply()
                importMessage = "Added ${copied.size} image(s) to the library. Share at least 3 images together to build a WhatsApp pack."
            }
            if (zipSources.isNotEmpty()) {
                importMessage = "Importing ${zipSources.size} ZIP file(s)…"
                for (source in zipSources) {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { StickerPackImporter.importZip(context, source) }
                    }
                    result.onSuccess { imported.addAll(it) }
                        .onFailure { failures += (it.message ?: "One ZIP could not be imported.") }
                }
            }
            importedPacks = StickerPackStore.all(context)
            if (imported.isNotEmpty()) {
                importMessage = "Ready: ${imported.size} new sticker pack(s). WhatsApp will ask you to confirm each pack." +
                    if (failures.isNotEmpty()) " Some files were skipped: ${failures.joinToString("; ")}" else ""
                imported.firstOrNull()?.let { addPackToWhatsApp(it) }
            } else if (failures.isNotEmpty()) {
                importMessage = failures.joinToString("; ")
            }
        }
    }

    fun removeImportedPack(pack: StickerPackStore.Pack) {
        packToRemove = pack
    }

    fun confirmRemoveImportedPack(pack: StickerPackStore.Pack) {
        if (StickerPackStore.delete(context, pack.id)) {
            importedPacks = StickerPackStore.all(context)
            importMessage = "Removed ${pack.name} from Sticker Bridge."
        }
        packToRemove = null
    }

    fun persistLibrary() {
        preferences.edit().putStringSet("library_uris", library.map { it.toString() }.toSet()).apply()
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(30)
    ) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (!library.contains(uri)) library.add(0, uri)
        }
        persistLibrary()
        if (uris.isNotEmpty()) {
            selectedImage = uris.first()
            selectedTab = 0
        }
    }

    fun pickImages() {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    fun shareImage(uri: Uri) {
        val shareUri = if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } else uri
        val send = Intent(Intent.ACTION_SEND).apply {
            type = if (uri.scheme == "file") when {
                uri.path?.endsWith(".png", true) == true -> "image/png"
                uri.path?.endsWith(".gif", true) == true -> "image/gif"
                uri.path?.endsWith(".jpg", true) == true || uri.path?.endsWith(".jpeg", true) == true -> "image/jpeg"
                else -> "image/webp"
            } else context.contentResolver.getType(uri) ?: "image/*"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            clipData = android.content.ClipData.newUri(context.contentResolver, "Sticker", shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share sticker"))
    }

    fun createSticker() {
        val source = selectedImage ?: return
        if (isProcessing) return
        isProcessing = true
        processingMessage = "Creating 512×512 WebP sticker…"
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    StickerImageProcessor.createStaticSticker(context, source)
                }
            }
            result.onSuccess { file ->
                val stickerUri = Uri.fromFile(file)
                if (!library.contains(stickerUri)) library.add(0, stickerUri)
                persistLibrary()
                generatedSticker = stickerUri
                processingMessage = "Sticker created and saved to your library."
            }.onFailure { error ->
                processingMessage = error.message ?: "Could not create this sticker."
            }
            isProcessing = false
        }
    }

    fun removeBackground() {
        val source = selectedImage ?: return
        if (isProcessing) return
        isProcessing = true
        processingMessage = "Removing person background on this device…"
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    BackgroundRemovalProcessor.removePersonBackground(context, source)
                }
            }
            result.onSuccess { file ->
                val stickerUri = Uri.fromFile(file)
                if (!library.contains(stickerUri)) library.add(0, stickerUri)
                persistLibrary()
                generatedSticker = stickerUri
                selectedImage = stickerUri
                processingMessage = "Person cut-out created offline. Tap Create sticker to make the WhatsApp-sized version."
            }.onFailure { error ->
                processingMessage = error.message ?: "Could not remove the background."
            }
            isProcessing = false
        }
    }

    fun removeBackgroundCloud() {
        val source = selectedImage ?: return
        val key = CloudApiKeyVault.get(context)
        if (key.isNullOrBlank()) {
            processingMessage = "Save a remove.bg API key below before using cloud removal."
            return
        }
        if (isProcessing) return
        isProcessing = true
        processingMessage = "Uploading image for cloud background removal…"
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    CloudBackgroundRemovalProcessor.removeBackground(context, source, key)
                }
            }
            result.onSuccess { file ->
                val stickerUri = Uri.fromFile(file)
                if (!library.contains(stickerUri)) library.add(0, stickerUri)
                persistLibrary()
                generatedSticker = stickerUri
                selectedImage = stickerUri
                processingMessage = "Cloud cut-out saved. The source image was processed by remove.bg. Tap Create sticker to make the WhatsApp-sized version."
            }.onFailure { error ->
                processingMessage = error.message ?: "Cloud background removal failed."
            }
            isProcessing = false
        }
    }

    fun saveCloudApiKey() {
        runCatching { CloudApiKeyVault.save(context, cloudApiKey.trim()) }
            .onSuccess { processingMessage = if (cloudApiKey.isBlank()) "Cloud API key cleared." else "Cloud API key saved encrypted on this device." }
            .onFailure { processingMessage = "Could not securely save the API key." }
    }

    Box {
        Scaffold(
        topBar = { TopAppBar(title = { Text("Sticker Bridge") }) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Image, contentDescription = null) }, label = { Text("Create") })
                NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Collections, contentDescription = null) }, label = { Text("Library") })
                NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Share, contentDescription = null) }, label = { Text("Share") })
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> CreateScreen(Modifier.padding(padding), selectedImage, generatedSticker, library.size,
                isProcessing, processingMessage, ::pickImages, ::createSticker, ::removeBackground,
                cloudApiKey, { cloudApiKey = it }, ::saveCloudApiKey, ::removeBackgroundCloud,
                { generatedSticker?.let(::shareImage) }, { selectedTab = 1 },
                importedPacks, ::addPackToWhatsApp, ::removeImportedPack, importMessage)
            1 -> LibraryScreen(Modifier.padding(padding), library, ::pickImages,
                { selectedImage = it; selectedTab = 0 }, {
                    library.remove(it)
                    if (it.scheme == "file") it.path?.let { path -> File(path).delete() }
                    persistLibrary()
                    if (selectedImage == it) selectedImage = null
                })
            else -> ShareScreen(Modifier.padding(padding), library, ::shareImage, {
                selectedTab = 0
                pickImages()
            })
        }
        packToRemove?.let { pack ->
            AlertDialog(
                onDismissRequest = { packToRemove = null },
                title = { Text("Remove sticker pack?") },
                text = { Text("Removing this pack from Sticker Bridge can make its existing WhatsApp copy unavailable. Continue?") },
                confirmButton = {
                    TextButton(onClick = { confirmRemoveImportedPack(pack) }) { Text("Remove") }
                },
                dismissButton = {
                    TextButton(onClick = { packToRemove = null }) { Text("Cancel") }
                }
            )
        }
    }
    }
}

@Composable
private fun CreateScreen(
    modifier: Modifier,
    selectedImage: Uri?,
    generatedSticker: Uri?,
    libraryCount: Int,
    isProcessing: Boolean,
    processingMessage: String?,
    onPick: () -> Unit,
    onCreateSticker: () -> Unit,
    onRemoveBackground: () -> Unit,
    cloudApiKey: String,
    onCloudApiKeyChange: (String) -> Unit,
    onSaveCloudApiKey: () -> Unit,
    onCloudRemoveBackground: () -> Unit,
    onShare: () -> Unit,
    onOpenLibrary: () -> Unit,
    importedPacks: List<StickerPackStore.Pack>,
    onAddPack: (StickerPackStore.Pack) -> Unit,
    onRemovePack: (StickerPackStore.Pack) -> Unit,
    importMessage: String?
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Create stickers", style = MaterialTheme.typography.headlineMedium)
        Text("Choose a photo, remove a person's background with on-device AI, and create a transparent 512×512 WebP sticker.")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (selectedImage != null) {
                    AsyncImage(model = selectedImage, contentDescription = "Selected source image",
                        modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Fit)
                    Text("Original image", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onCreateSticker, enabled = !isProcessing, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isProcessing) "Creating sticker…" else "Create sticker")
                    }
                    Button(onClick = onRemoveBackground, enabled = !isProcessing, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isProcessing) "Processing…" else "AI remove person background (offline)")
                    }
                } else {
                    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(44.dp))
                            Text("Choose a photo to get started")
                        }
                    }
                }
                if (processingMessage != null) {
                    Text(processingMessage, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(
                    value = cloudApiKey,
                    onValueChange = onCloudApiKeyChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Optional remove.bg API key") },
                    placeholder = { Text("Enter API key for cloud removal") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                Button(onClick = onSaveCloudApiKey, modifier = Modifier.fillMaxWidth()) {
                    Text("Save cloud API key securely")
                }
                Button(onClick = onCloudRemoveBackground, enabled = !isProcessing && selectedImage != null,
                    modifier = Modifier.fillMaxWidth()) {
                    Text("Cloud AI remove background (uploads image)")
                }
                Text("Cloud removal uses remove.bg and may consume paid API credits. The key is encrypted with Android Keystore. On-device person removal stays offline.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (generatedSticker != null) {
                    Text("Sticker preview", style = MaterialTheme.typography.titleMedium)
                    AsyncImage(model = generatedSticker, contentDescription = "Generated WebP sticker",
                        modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Fit)
                    Button(onClick = onShare, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Text("  Share sticker")
                    }
                }
                Button(onClick = onPick, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("  Import images")
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Sticker library", style = MaterialTheme.typography.titleMedium)
                    Text("$libraryCount saved images and stickers")
                }
                Button(onClick = onOpenLibrary) { Text("Open") }
            }
        }
        if (importMessage != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(importMessage, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        importedPacks.forEach { pack ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(pack.name, style = MaterialTheme.typography.titleMedium)
                    Text("${pack.stickers.size} stickers • ${if (pack.animated) "Animated WebP" else "Static WebP"}")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onAddPack(pack) }, modifier = Modifier.weight(1f)) {
                            Text("Add to WhatsApp")
                        }
                        Button(onClick = { onRemovePack(pack) }) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
        Text("Open a ZIP or share 3+ sticker images from Gemini or Files with Sticker Bridge. Animated WebP and GIF stickers are supported; video conversion is not yet supported.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LibraryScreen(
    modifier: Modifier,
    images: List<Uri>,
    onPick: () -> Unit,
    onSelect: (Uri) -> Unit,
    onDelete: (Uri) -> Unit
) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Sticker library", style = MaterialTheme.typography.headlineMedium)
                Text("${images.size} saved images")
            }
            Button(onClick = onPick) { Icon(Icons.Default.Add, contentDescription = null); Text(" Import") }
        }
        if (images.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No images yet. Import a few to get started.")
            }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(images, key = { it.toString() }) { uri ->
                    Card {
                        Column {
                            AsyncImage(model = uri, contentDescription = "Saved image",
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onSelect(uri) },
                                contentScale = ContentScale.Crop)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Preview", style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clickable { onSelect(uri) }.padding(vertical = 12.dp))
                                IconButton(onClick = { onDelete(uri) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove image")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareScreen(modifier: Modifier, images: List<Uri>, onShare: (Uri) -> Unit, onCreate: () -> Unit) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Share", style = MaterialTheme.typography.headlineMedium)
        Text("Send an image to WhatsApp or another app using Android's share sheet.")
        if (images.isEmpty()) {
            Text("Import images first to see them here.")
            Button(onClick = onCreate) { Text("Import images") }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(2), verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(images, key = { it.toString() }) { uri ->
                    Card(modifier = Modifier.clickable { onShare(uri) }) {
                        Column {
                            AsyncImage(model = uri, contentDescription = "Share image",
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f), contentScale = ContentScale.Crop)
                            Text("Share", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}
