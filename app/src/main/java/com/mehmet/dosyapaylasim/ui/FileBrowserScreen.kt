package com.mehmet.dosyapaylasim.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ViewComfyAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mehmet.dosyapaylasim.storage.ShareStorageProvider
import com.mehmet.dosyapaylasim.storage.SharedItem
import com.mehmet.dosyapaylasim.util.FileOpenHelper
import com.mehmet.dosyapaylasim.util.NetworkUtils
import com.mehmet.dosyapaylasim.util.ThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SortOption(val label: String) {
    NAME("İsme göre"),
    DATE("Tarihe göre"),
    SIZE("Boyuta göre"),
    TYPE("Türüne göre")
}

private enum class ViewMode(val label: String) {
    DETAILED_LIST("Ayrıntılı"),
    SMALL_GRID("Küçük Simge"),
    LARGE_GRID("Büyük Simge")
}

private enum class FileCategory(val label: String) {
    ALL("Tümü"),
    FOLDER("Klasör"),
    IMAGE("Resim"),
    VIDEO("Video"),
    AUDIO("Müzik"),
    APK("APK"),
    DOC("Belge")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    storageProvider: ShareStorageProvider?,
    onPickSafFolder: () -> Unit,
    onSelectDirectDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (storageProvider == null) {
        EmptyFolderPrompt(
            onPickSafFolder = onPickSafFolder,
            onSelectDirectDownloads = onSelectDirectDownloads,
            modifier = modifier
        )
        return
    }

    var currentPath by remember(storageProvider) { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<SharedItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    // Sort, filter & view mode
    var sortOption by remember { mutableStateOf(SortOption.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var activeCategory by remember { mutableStateOf(FileCategory.ALL) }
    var viewMode by remember { mutableStateOf(ViewMode.DETAILED_LIST) }
    var showSortMenu by remember { mutableStateOf(false) }

    // Multi-selection state
    var selectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Separate windows / modals for file operations
    var actionSheetItem by remember { mutableStateOf<SharedItem?>(null) }
    var itemToRename by remember { mutableStateOf<SharedItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<SharedItem>>(emptyList()) }
    var moveTargets by remember { mutableStateOf<List<SharedItem>>(emptyList()) }
    var itemToEditText by remember { mutableStateOf<SharedItem?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }

    // Hardware back: exit selection mode first, otherwise go to parent folder
    BackHandler(enabled = selectionMode || currentPath.isNotEmpty()) {
        if (selectionMode) {
            selectionMode = false
            selectedPaths = emptySet()
        } else {
            currentPath = currentPath.substringBeforeLast('/', "")
        }
    }

    LaunchedEffect(storageProvider, currentPath, refreshTrigger) {
        isLoading = true
        val loaded = withContext(Dispatchers.IO) {
            storageProvider.list(currentPath) ?: emptyList()
        }
        items = loaded
        // Prune stale selections
        val valid = loaded.map { it.relativePath }.toSet()
        selectedPaths = selectedPaths.intersect(valid)
        if (selectedPaths.isEmpty() && selectionMode && loaded.isEmpty()) {
            selectionMode = false
        }
        isLoading = false
    }

    val displayedItems = remember(items, searchQuery, activeCategory, sortOption, sortAscending) {
        val q = searchQuery.trim().lowercase()
        val filtered = items.filter { item ->
            val matchesQuery = q.isEmpty() || item.name.lowercase().contains(q)
            val matchesCat = activeCategory == FileCategory.ALL || categoryOf(item) == activeCategory
            matchesQuery && matchesCat
        }
        val comparator = Comparator<SharedItem> { a, b ->
            if (a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            val raw = when (sortOption) {
                SortOption.NAME -> a.name.lowercase().compareTo(b.name.lowercase())
                SortOption.DATE -> a.lastModified.compareTo(b.lastModified)
                SortOption.SIZE -> a.size.compareTo(b.size)
                SortOption.TYPE -> {
                    val ta = "${categoryOf(a).ordinal}:${a.name.substringAfterLast('.', "").lowercase()}"
                    val tb = "${categoryOf(b).ordinal}:${b.name.substringAfterLast('.', "").lowercase()}"
                    ta.compareTo(tb)
                }
            }
            val tieBroken = if (raw != 0) raw else a.name.lowercase().compareTo(b.name.lowercase())
            if (sortAscending) tieBroken else -tieBroken
        }
        filtered.sortedWith(comparator)
    }

    fun toggleSelect(path: String) {
        val next = if (path in selectedPaths) selectedPaths - path else selectedPaths + path
        selectedPaths = next
        if (next.isEmpty()) selectionMode = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top Header OR Multi-Select Action Bar
        if (selectionMode) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            selectionMode = false
                            selectedPaths = emptySet()
                        }
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Seçimi kapat")
                    }
                    Text(
                        text = "${selectedPaths.size} seçildi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val visiblePaths = displayedItems.map { it.relativePath }.toSet()
                            selectedPaths = if (selectedPaths.containsAll(visiblePaths) && visiblePaths.isNotEmpty()) {
                                emptySet()
                            } else {
                                visiblePaths
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.SelectAll, contentDescription = "Tümünü seç")
                    }
                    IconButton(
                        enabled = selectedPaths.isNotEmpty(),
                        onClick = {
                            moveTargets = items.filter { it.relativePath in selectedPaths }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = "Seçilenleri taşı")
                    }
                    IconButton(
                        enabled = selectedPaths.isNotEmpty(),
                        onClick = {
                            deleteTargets = items.filter { it.relativePath in selectedPaths }
                        }
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Seçilenleri sil",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (currentPath.isNotEmpty()) {
                        IconButton(
                            onClick = { currentPath = currentPath.substringBeforeLast('/', "") }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Üst klasör"
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (currentPath.isEmpty()) storageProvider.displayName()
                            else currentPath.substringAfterLast('/'),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${displayedItems.size} / ${items.size} öğe",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(onClick = { selectionMode = true }) {
                        Icon(Icons.Rounded.Checklist, contentDescription = "Çoklu seçim")
                    }
                    IconButton(onClick = { showNewFileDialog = true }) {
                        Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = "Yeni metin dosyası")
                    }
                    IconButton(onClick = { showNewFolderDialog = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "Yeni klasör")
                    }
                    IconButton(onClick = { refreshTrigger++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Yenile")
                    }
                }
            }
        }

        // Search + Sort + View Mode controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Ara...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )

            // Sort dropdown button
            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.clickable { showSortMenu = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sırala",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when (sortOption) {
                                SortOption.NAME -> "Ad"
                                SortOption.DATE -> "Tarih"
                                SortOption.SIZE -> "Boyut"
                                SortOption.TYPE -> "Tür"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    SortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    fontWeight = if (option == sortOption) FontWeight.Bold else FontWeight.Normal,
                                    color = if (option == sortOption) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                if (sortOption == option) {
                                    sortAscending = !sortAscending
                                } else {
                                    sortOption = option
                                    sortAscending = option == SortOption.NAME || option == SortOption.TYPE
                                }
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            // Ascending / Descending toggle
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.clickable { sortAscending = !sortAscending }
            ) {
                Box(modifier = Modifier.padding(13.dp)) {
                    Icon(
                        imageVector = if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                        contentDescription = if (sortAscending) "Artan" else "Azalan",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // View Mode cycle button (Detailed -> Small Grid -> Large Grid)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.clickable {
                    viewMode = when (viewMode) {
                        ViewMode.DETAILED_LIST -> ViewMode.SMALL_GRID
                        ViewMode.SMALL_GRID -> ViewMode.LARGE_GRID
                        ViewMode.LARGE_GRID -> ViewMode.DETAILED_LIST
                    }
                }
            ) {
                Box(modifier = Modifier.padding(13.dp)) {
                    Icon(
                        imageVector = when (viewMode) {
                            ViewMode.DETAILED_LIST -> Icons.AutoMirrored.Rounded.ViewList
                            ViewMode.SMALL_GRID -> Icons.Rounded.ViewComfyAlt
                            ViewMode.LARGE_GRID -> Icons.Rounded.GridView
                        },
                        contentDescription = viewMode.label,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Category filter chips + quick view indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileCategory.entries.forEach { cat ->
                FilterChip(
                    selected = activeCategory == cat,
                    onClick = { activeCategory = cat },
                    label = { Text(cat.label, fontSize = 12.sp) }
                )
            }
        }

        // File content area (List / Small Grid / Large Grid)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                displayedItems.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank() || activeCategory != FileCategory.ALL) {
                                "Filtrenizle eşleşen dosya bulunamadı."
                            } else {
                                "Bu klasör boş. Yukarıdan yeni dosya veya klasör oluşturabilirsiniz."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                viewMode == ViewMode.DETAILED_LIST -> {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items = displayedItems, key = { it.relativePath }) { item ->
                            val isSelected = item.relativePath in selectedPaths
                            DetailedFileRow(
                                storageProvider = storageProvider,
                                item = item,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        toggleSelect(item.relativePath)
                                    } else if (item.isDirectory) {
                                        searchQuery = ""
                                        currentPath = item.relativePath
                                    } else if (FileOpenHelper.isTextEditable(item)) {
                                        itemToEditText = item
                                    } else {
                                        scope.launch {
                                            FileOpenHelper.openFile(context, storageProvider, item)
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedPaths = setOf(item.relativePath)
                                    } else {
                                        toggleSelect(item.relativePath)
                                    }
                                },
                                onMoreClick = { actionSheetItem = item }
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
                else -> {
                    val isLarge = viewMode == ViewMode.LARGE_GRID
                    val columns = if (isLarge) 2 else 3
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items = displayedItems, key = { it.relativePath }) { item ->
                            val isSelected = item.relativePath in selectedPaths
                            GridFileTile(
                                storageProvider = storageProvider,
                                item = item,
                                isLarge = isLarge,
                                selectionMode = selectionMode,
                                isSelected = isSelected,
                                onClick = {
                                    if (selectionMode) {
                                        toggleSelect(item.relativePath)
                                    } else if (item.isDirectory) {
                                        searchQuery = ""
                                        currentPath = item.relativePath
                                    } else if (FileOpenHelper.isTextEditable(item)) {
                                        itemToEditText = item
                                    } else {
                                        scope.launch {
                                            FileOpenHelper.openFile(context, storageProvider, item)
                                        }
                                    }
                                },
                                onLongClick = {
                                    if (!selectionMode) {
                                        selectionMode = true
                                        selectedPaths = setOf(item.relativePath)
                                    } else {
                                        toggleSelect(item.relativePath)
                                    }
                                },
                                onMoreClick = { actionSheetItem = item }
                            )
                        }
                    }
                }
            }
        }
    }

    // Separate Action Sheet window for single item operations
    val sheetItem = actionSheetItem
    if (sheetItem != null) {
        val isApk = !sheetItem.isDirectory && sheetItem.name.lowercase().endsWith(".apk")
        val isText = FileOpenHelper.isTextEditable(sheetItem)
        ModalBottomSheet(onDismissRequest = { actionSheetItem = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val (ico, tint) = iconAndColorFor(sheetItem)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(ico, contentDescription = null, tint = tint)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sheetItem.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (sheetItem.isDirectory) "Klasör" else NetworkUtils.formatBytes(sheetItem.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                ListItem(
                    headlineContent = {
                        Text(
                            when {
                                sheetItem.isDirectory -> "Klasörü Aç"
                                isApk -> "APK Kur / Aç"
                                else -> "Aç"
                            }
                        )
                    },
                    leadingContent = {
                        Icon(
                            if (sheetItem.isDirectory) Icons.Rounded.FolderOpen
                            else Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null
                        )
                    },
                    modifier = Modifier.clickable {
                        actionSheetItem = null
                        if (sheetItem.isDirectory) {
                            searchQuery = ""
                            currentPath = sheetItem.relativePath
                        } else {
                            scope.launch {
                                FileOpenHelper.openFile(context, storageProvider, sheetItem)
                            }
                        }
                    }
                )

                if (!sheetItem.isDirectory && !isApk) {
                    ListItem(
                        headlineContent = {
                            Text(if (isText) "Düzenle (Metin Düzenleyici)" else "Uygulama ile Düzenle")
                        },
                        supportingContent = {
                            Text(
                                if (isText) "Ayrı pencerede içeriği değiştirip kaydedin"
                                else "Cihazdaki uygun düzenleyici uygulama ile açar"
                            )
                        },
                        leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        modifier = Modifier.clickable {
                            actionSheetItem = null
                            if (isText) {
                                itemToEditText = sheetItem
                            } else {
                                scope.launch {
                                    FileOpenHelper.editExternally(context, storageProvider, sheetItem)
                                }
                            }
                        }
                    )
                }

                ListItem(
                    headlineContent = { Text("Başka Klasöre Taşı") },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        actionSheetItem = null
                        moveTargets = listOf(sheetItem)
                    }
                )

                ListItem(
                    headlineContent = { Text("Adını Değiştir") },
                    leadingContent = {
                        Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        actionSheetItem = null
                        itemToRename = sheetItem
                    }
                )

                if (!sheetItem.isDirectory) {
                    ListItem(
                        headlineContent = { Text("Paylaş") },
                        leadingContent = { Icon(Icons.Rounded.Share, contentDescription = null) },
                        modifier = Modifier.clickable {
                            actionSheetItem = null
                            scope.launch {
                                FileOpenHelper.shareFile(context, storageProvider, sheetItem)
                            }
                        }
                    )
                }

                ListItem(
                    headlineContent = { Text("Sil", color = MaterialTheme.colorScheme.error) },
                    leadingContent = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier.clickable {
                        actionSheetItem = null
                        deleteTargets = listOf(sheetItem)
                    }
                )
            }
        }
    }

    // Move Destination Picker Window (single or multi-select)
    if (moveTargets.isNotEmpty()) {
        MoveDestinationDialog(
            storageProvider = storageProvider,
            initialBrowsePath = currentPath,
            targets = moveTargets,
            onDismiss = { moveTargets = emptyList() },
            onConfirmMove = { destDir ->
                val toMove = moveTargets
                moveTargets = emptyList()
                scope.launch {
                    var movedCount = 0
                    var failedCount = 0
                    withContext(Dispatchers.IO) {
                        for (item in toMove) {
                            if (storageProvider.move(item.relativePath, destDir)) movedCount++
                            else failedCount++
                        }
                    }
                    selectionMode = false
                    selectedPaths = emptySet()
                    refreshTrigger++
                    val msg = when {
                        failedCount == 0 -> "$movedCount öğe taşındı"
                        movedCount == 0 -> "Taşıma başarısız (aynı klasör veya aynı isimde dosya olabilir)"
                        else -> "$movedCount taşındı, $failedCount taşınamadı"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    // Rename dialog
    val targetRename = itemToRename
    if (targetRename != null) {
        var newName by remember(targetRename) { mutableStateOf(targetRename.name) }
        AlertDialog(
            onDismissRequest = { itemToRename = null },
            title = { Text("Adını Değiştir") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Yeni ad") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty() && trimmed != targetRename.name) {
                            itemToRename = null
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    storageProvider.rename(targetRename.relativePath, trimmed)
                                }
                                Toast.makeText(
                                    context,
                                    if (ok) "Ad değiştirildi: $trimmed" else "Ad değiştirilemedi",
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (ok) refreshTrigger++
                            }
                        } else {
                            itemToRename = null
                        }
                    }
                ) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { itemToRename = null }) { Text("İptal") }
            }
        )
    }

    // Delete confirmation dialog (single or multiple!)
    if (deleteTargets.isNotEmpty()) {
        val targets = deleteTargets
        AlertDialog(
            onDismissRequest = { deleteTargets = emptyList() },
            title = {
                Text(if (targets.size == 1) "Silinsin mi?" else "${targets.size} öğe silinsin mi?")
            },
            text = {
                Text(
                    if (targets.size == 1) "\"${targets.first().name}\" kalıcı olarak silinecek."
                    else "Seçilen ${targets.size} öğe kalıcı olarak silinecek."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTargets = emptyList()
                        scope.launch {
                            var deleted = 0
                            var failed = 0
                            withContext(Dispatchers.IO) {
                                for (it in targets) {
                                    if (storageProvider.delete(it.relativePath)) deleted++ else failed++
                                }
                            }
                            selectionMode = false
                            selectedPaths = emptySet()
                            refreshTrigger++
                            val msg = if (failed == 0) "$deleted öğe silindi"
                            else "$deleted silindi, $failed silinemedi"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Sil", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargets = emptyList() }) { Text("İptal") }
            }
        )
    }

    // New folder dialog
    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Yeni Klasör") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Klasör adı") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = folderName.trim()
                        if (trimmed.isNotEmpty()) {
                            showNewFolderDialog = false
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    storageProvider.createDirectory(currentPath, trimmed)
                                }
                                Toast.makeText(
                                    context,
                                    if (ok) "Klasör oluşturuldu" else "Klasör oluşturulamadı",
                                    Toast.LENGTH_SHORT
                                ).show()
                                if (ok) refreshTrigger++
                            }
                        }
                    }
                ) { Text("Oluştur") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("İptal") }
            }
        )
    }

    // New text file dialog
    if (showNewFileDialog) {
        var fileName by remember { mutableStateOf("not.txt") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Yeni Metin Dosyası") },
            text = {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Dosya adı (ör. not.txt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = fileName.trim()
                        if (trimmed.isNotEmpty()) {
                            showNewFileDialog = false
                            scope.launch {
                                val created = withContext(Dispatchers.IO) {
                                    storageProvider.createOrReplaceFile(currentPath, trimmed, "text/plain")
                                        ?.use { it.write(ByteArray(0)) } != null
                                }
                                if (created) {
                                    refreshTrigger++
                                    val relPath = if (currentPath.isEmpty()) trimmed else "$currentPath/$trimmed"
                                    itemToEditText = SharedItem(
                                        name = trimmed,
                                        relativePath = relPath,
                                        isDirectory = false,
                                        size = 0L,
                                        lastModified = System.currentTimeMillis(),
                                        mimeType = "text/plain"
                                    )
                                } else {
                                    Toast.makeText(context, "Dosya oluşturulamadı", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) { Text("Oluştur ve Düzenle") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("İptal") }
            }
        )
    }

    // Full-screen in-app text editor window
    val editingItem = itemToEditText
    if (editingItem != null) {
        TextEditorWindow(
            storageProvider = storageProvider,
            item = editingItem,
            onSaved = { refreshTrigger++ },
            onDismiss = { itemToEditText = null }
        )
    }
}

@Composable
private fun rememberFileThumbnail(
    storageProvider: ShareStorageProvider,
    item: SharedItem,
    maxSizePx: Int
): Bitmap? {
    val context = LocalContext.current
    val supports = remember(item.relativePath, item.mimeType, item.isDirectory) {
        ThumbnailLoader.supportsThumbnail(item)
    }
    val bmp by produceState<Bitmap?>(
        initialValue = null,
        key1 = item.relativePath,
        key2 = item.lastModified,
        key3 = maxSizePx
    ) {
        value = if (supports) {
            withContext(Dispatchers.IO) {
                ThumbnailLoader.getBitmap(context, storageProvider, item, maxSizePx)
            }
        } else {
            null
        }
    }
    return bmp
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailedFileRow(
    storageProvider: ShareStorageProvider,
    item: SharedItem,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val (icon, tint) = iconAndColorFor(item)
    val thumb = rememberFileThumbnail(storageProvider, item, 128)
    val dateFormatter = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    val subText = remember(item) {
        val dateStr = if (item.lastModified > 0) dateFormatter.format(Date(item.lastModified)) else ""
        if (item.isDirectory) {
            if (dateStr.isNotEmpty()) "Klasör • $dateStr" else "Klasör"
        } else {
            val ext = item.name.substringAfterLast('.', "").uppercase()
            val extTag = if (ext.isNotEmpty() && ext != item.name.uppercase()) "$ext • " else ""
            val sizeStr = NetworkUtils.formatBytes(item.size)
            if (dateStr.isNotEmpty()) "$extTag$sizeStr • $dateStr" else "$extTag$sizeStr"
        }
    }

    val rowBg = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onClick() },
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!selectionMode) {
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Dosya işlemleri",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridFileTile(
    storageProvider: ShareStorageProvider,
    item: SharedItem,
    isLarge: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    val (icon, tint) = iconAndColorFor(item)
    val thumb = rememberFileThumbnail(storageProvider, item, if (isLarge) 320 else 180)
    val ext = remember(item.name) {
        val raw = item.name.substringAfterLast('.', "")
        if (!item.isDirectory && raw.isNotEmpty() && raw != item.name) raw.uppercase().take(5) else ""
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isLarge) 136.dp else 86.dp)
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(if (isLarge) 44.dp else 32.dp)
                    )
                }

                // Selection indicator in top-left
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckBox
                            else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (isSelected) Color(0xFF14B8A6) else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onMoreClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(30.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.42f))
                                .padding(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "İşlemler",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Extension badge in bottom-right
                if (ext.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.68f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = ext,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.name,
                    style = if (isLarge) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.isDirectory) "Klasör" else NetworkUtils.formatBytes(item.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MoveDestinationDialog(
    storageProvider: ShareStorageProvider,
    initialBrowsePath: String,
    targets: List<SharedItem>,
    onDismiss: () -> Unit,
    onConfirmMove: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var browsePath by remember { mutableStateOf(initialBrowsePath) }
    var subdirs by remember { mutableStateOf<List<SharedItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var showCreateDir by remember { mutableStateOf(false) }

    val excludedPaths = remember(targets) { targets.map { it.relativePath }.toSet() }

    LaunchedEffect(browsePath, refreshKey) {
        loading = true
        val list = withContext(Dispatchers.IO) {
            storageProvider.list(browsePath).orEmpty().filter { dir ->
                dir.isDirectory && dir.relativePath !in excludedPaths
            }
        }
        subdirs = list
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (targets.size == 1) "Taşı: ${targets.first().name}"
                else "${targets.size} öğeyi taşı",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (browsePath.isNotEmpty()) {
                            IconButton(
                                onClick = { browsePath = browsePath.substringBeforeLast('/', "") },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Üst klasör",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (browsePath.isEmpty()) storageProvider.displayName()
                            else "${storageProvider.displayName()}/$browsePath",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showCreateDir = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CreateNewFolder,
                                contentDescription = "Yeni klasör",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    when {
                        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp))
                        }
                        subdirs.isEmpty() -> Box(
                            Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Burada alt klasör yok. Bu konuma taşıyabilir veya yeni klasör oluşturabilirsiniz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(subdirs, key = { it.relativePath }) { dir ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { browsePath = dir.relativePath }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = dir.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(onClick = { onConfirmMove(browsePath) }) {
                Text("Buraya Taşı")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )

    if (showCreateDir) {
        var dirName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDir = false },
            title = { Text("Yeni Klasör") },
            text = {
                OutlinedTextField(
                    value = dirName,
                    onValueChange = { dirName = it },
                    label = { Text("Klasör adı") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = dirName.trim()
                        if (trimmed.isNotEmpty()) {
                            showCreateDir = false
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    storageProvider.createDirectory(browsePath, trimmed)
                                }
                                if (ok) refreshKey++
                                else Toast.makeText(context, "Klasör oluşturulamadı", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("Oluştur") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDir = false }) { Text("İptal") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextEditorWindow(
    storageProvider: ShareStorageProvider,
    item: SharedItem,
    onSaved: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var content by remember(item) { mutableStateOf("") }
    var originalContent by remember(item) { mutableStateOf("") }
    var loading by remember(item) { mutableStateOf(true) }
    var saving by remember(item) { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasChanges = !loading && content != originalContent

    LaunchedEffect(item) {
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val pair = storageProvider.openInputStream(item.relativePath) ?: return@runCatching ""
                pair.first.use { it.bufferedReader(Charsets.UTF_8).readText() }
            }.getOrDefault("")
        }
        content = loaded
        originalContent = loaded
        loading = false
    }

    Dialog(
        onDismissRequest = {
            if (hasChanges) showDiscardDialog = true else onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (hasChanges) showDiscardDialog = true else onDismiss()
                            }
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Kapat")
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = item.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (hasChanges) "Kaydedilmemiş değişiklikler" else "Metin Düzenleyici",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasChanges) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            enabled = !loading && !saving,
                            onClick = {
                                saving = true
                                scope.launch {
                                    val parentDir = item.relativePath.substringBeforeLast('/', "")
                                    val ok = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val out = storageProvider.createOrReplaceFile(
                                                parentDir,
                                                item.name,
                                                item.mimeType
                                            ) ?: return@runCatching false
                                            out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                                            true
                                        }.getOrDefault(false)
                                    }
                                    saving = false
                                    if (ok) {
                                        originalContent = content
                                        onSaved()
                                        Toast.makeText(context, "Kaydedildi", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Kaydetme başarısız oldu", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = "Kaydet")
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(12.dp),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    ),
                    placeholder = { Text("Dosya içeriğini buraya yazın...") }
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Kaydedilmemiş değişiklikler") },
            text = { Text("Değişiklikleri kaydetmeden çıkmak istiyor musunuz?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) {
                    Text("Kaydetmeden Çık", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Düzenlemeye Dön") }
            }
        )
    }
}

@Composable
private fun EmptyFolderPrompt(
    onPickSafFolder: () -> Unit,
    onSelectDirectDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = "Henüz klasör seçilmedi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Klasör içeriğini görmek, sıralamak, önizlemek, taşımak, düzenlemek veya silmek için bir klasör seçin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = onPickSafFolder) { Text("Klasör Seç") }
                OutlinedButton(onClick = onSelectDirectDownloads) { Text("Downloads") }
            }
        }
    }
}

private fun categoryOf(item: SharedItem): FileCategory {
    if (item.isDirectory) return FileCategory.FOLDER
    val mime = item.mimeType.lowercase()
    val name = item.name.lowercase()
    return when {
        name.endsWith(".apk") || mime == "application/vnd.android.package-archive" -> FileCategory.APK
        mime.startsWith("image/") -> FileCategory.IMAGE
        mime.startsWith("video/") -> FileCategory.VIDEO
        mime.startsWith("audio/") -> FileCategory.AUDIO
        name.endsWith(".pdf") || mime == "application/pdf" || mime.startsWith("text/") ||
            name.endsWith(".doc") || name.endsWith(".docx") || name.endsWith(".xls") ||
            name.endsWith(".xlsx") || name.endsWith(".ppt") || name.endsWith(".pptx") ||
            name.endsWith(".txt") || name.endsWith(".md") -> FileCategory.DOC
        else -> FileCategory.ALL
    }
}

private fun iconAndColorFor(item: SharedItem): Pair<ImageVector, Color> {
    if (item.isDirectory) return Icons.Rounded.Folder to Color(0xFFF59E0B)
    val mime = item.mimeType.lowercase()
    val name = item.name.lowercase()
    return when {
        name.endsWith(".apk") || mime == "application/vnd.android.package-archive" ->
            Icons.Rounded.Android to Color(0xFF10B981)
        mime.startsWith("image/") ->
            Icons.Rounded.Image to Color(0xFF38BDF8)
        mime.startsWith("audio/") ->
            Icons.Rounded.MusicNote to Color(0xFFA855F7)
        mime.startsWith("video/") ->
            Icons.Rounded.Movie to Color(0xFFF43F5E)
        name.endsWith(".pdf") || mime == "application/pdf" || mime.startsWith("text/") ->
            Icons.Rounded.Description to Color(0xFFFB923C)
        name.endsWith(".zip") || name.endsWith(".rar") || name.endsWith(".7z") ||
            name.endsWith(".tar") || name.endsWith(".gz") ->
            Icons.Rounded.FolderZip to Color(0xFF64748B)
        else ->
            Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF14B8A6)
    }
}
