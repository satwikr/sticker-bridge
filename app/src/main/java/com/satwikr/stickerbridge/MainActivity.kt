package com.satwikr.stickerbridge

import android.content.Intent
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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

    LaunchedEffect(Unit) {
        val saved = preferences.getStringSet("library_uris", emptySet()).orEmpty()
        library.addAll(saved.map { Uri.parse(it) })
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
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share sticker image"))
    }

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
            0 -> CreateScreen(Modifier.padding(padding), selectedImage, library.size, ::pickImages,
                { selectedImage?.let(::shareImage) }, { selectedTab = 1 })
            1 -> LibraryScreen(Modifier.padding(padding), library, ::pickImages,
                { selectedImage = it; selectedTab = 0 }, {
                    library.remove(it)
                    persistLibrary()
                    if (selectedImage == it) selectedImage = null
                })
            else -> ShareScreen(Modifier.padding(padding), library, ::shareImage, {
                selectedTab = 0
                pickImages()
            })
        }
    }
}

@Composable
private fun CreateScreen(
    modifier: Modifier,
    selectedImage: Uri?,
    libraryCount: Int,
    onPick: () -> Unit,
    onShare: () -> Unit,
    onOpenLibrary: () -> Unit
) {
    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Create stickers", style = MaterialTheme.typography.headlineMedium)
        Text("Choose images from the phone, preview them, and keep them in the local sticker library.")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (selectedImage != null) {
                    AsyncImage(model = selectedImage, contentDescription = "Selected sticker image",
                        modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Fit)
                    Text("Image preview", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onShare, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Text("  Share image")
                    }
                } else {
                    Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(44.dp))
                            Text("Your preview appears here")
                        }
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
                    Text("$libraryCount images saved on this device")
                }
                Button(onClick = onOpenLibrary) { Text("Open") }
            }
        }
        Text("Next: background removal, sticker cropping, pack builder, animated stickers and WhatsApp's native sticker-pack integration.",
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
