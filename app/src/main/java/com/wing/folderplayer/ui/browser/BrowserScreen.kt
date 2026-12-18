package com.wing.folderplayer.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wing.folderplayer.data.source.MusicFile
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun BrowserScreen(
    onFolderPlay: (SourceConfig, String, String?) -> Unit,
    onCustomPlay: (SourceConfig, List<MusicFile>, Int) -> Unit,
    onCuePlay: (SourceConfig, String) -> Unit,
    allPlaylists: List<com.wing.folderplayer.data.playlist.Playlist> = emptyList(),
    onAddToPlaylist: (String, List<MusicFile>) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    viewModel: BrowserViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollTrigger by remember { derivedStateOf { uiState.scrollTrigger } }
    
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddSourceMenu by remember { mutableStateOf(false) }
    var sourceToEdit by remember { mutableStateOf<SourceConfig?>(null) }
    var folderActionTarget by remember { mutableStateOf<MusicFile?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val localFolderPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val docId = android.provider.DocumentsContract.getTreeDocumentId(uri)
            val parts = docId.split(":", limit = 2)
            val volume = parts.getOrElse(0) { "" }
            val relPath = parts.getOrElse(1) { "" }.trimStart('/')
            val resolvedPath = if (volume.equals("primary", ignoreCase = true)) {
                val root = android.os.Environment.getExternalStorageDirectory().absolutePath
                if (relPath.isEmpty()) root else "$root/$relPath"
            } else if (volume.isNotEmpty()) {
                if (relPath.isEmpty()) "/storage/$volume" else "/storage/$volume/$relPath"
            } else {
                ""
            }
            if (resolvedPath.isNotEmpty()) {
                val folderName = java.io.File(resolvedPath).name.ifBlank { "本地文件夹" }
                val added = viewModel.addLocalFolderSource(folderName, resolvedPath)
                val msg = if (added) "已添加本地文件夹: $folderName" else "该文件夹已在列表中"
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                android.widget.Toast.makeText(context, "无法解析所选文件夹路径", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    // 1. Back Navigation: Folder Up instead of Minimize
    androidx.activity.compose.BackHandler(enabled = true) {
        if (uiState.currentPath != "ROOT") {
            viewModel.navigateUp()
        } else {
            onBack()
        }
    }
    
    if (showAddDialog) {
        AddWebDavDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, url, path, user, pass ->
                viewModel.addWebDavSource(name, url, path, user, pass)
                showAddDialog = false
            }
        )
    }

    if (sourceToEdit != null) {
        AddWebDavDialog(
            initialSource = sourceToEdit,
            onDismiss = { sourceToEdit = null },
            onConfirm = { name, url, path, user, pass ->
                viewModel.editWebDavSource(sourceToEdit!!.id, name, url, path, user, pass)
                sourceToEdit = null
            }
        )
    }

    if (folderActionTarget != null) {
        val targetFolder = folderActionTarget!!
        FolderActionBottomSheet(
            folderName = targetFolder.name,
            onPinToSources = {
                val added = viewModel.pinFolderToSources(targetFolder)
                val msg = if (added) "已添加到文件夹页: ${targetFolder.name}" else "该文件夹已在列表中"
                android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                folderActionTarget = null
            },
            onAddToPlaylist = {
                folderActionTarget = null
                viewModel.onFileLongClick(targetFolder)
            },
            onDismiss = { folderActionTarget = null }
        )
    }

    if (uiState.selectedFileForPlaylist != null) {
        PlaylistSelectBottomSheet(
            playlists = allPlaylists,
            onPlaylistSelected = { playlistId ->
                onAddToPlaylist(playlistId, listOf(uiState.selectedFileForPlaylist!!))
                viewModel.onAddToPlaylistDone()
            },
            onDismiss = { viewModel.closePlaylistDialog() }
        )
    }

    val horizontalSafePadding = WindowInsets.displayCutout.asPaddingValues().let { 
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        maxOf(it.calculateLeftPadding(layoutDirection), it.calculateRightPadding(layoutDirection))
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = horizontalSafePadding)
        ) {
            Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        if (uiState.currentPath == "ROOT") "音乐与文件夹源" 
                        else {
                            val lastPart = uiState.currentPath.trimEnd('/').substringAfterLast('/')
                            val decoded = try { java.net.URLDecoder.decode(lastPart, "UTF-8") } catch(e: Exception) { lastPart }
                            "${uiState.currentSource?.name ?: "源"} > $decoded"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { 
                        if (uiState.currentPath != "ROOT") {
                            viewModel.exitSource()
                        } else {
                            onBack()
                        }
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back to Sources")
                    }
                },
                actions = {
                    if (uiState.currentPath == "ROOT") {
                        Box {
                            IconButton(onClick = { showAddSourceMenu = true }) {
                                Icon(Icons.Default.Add, contentDescription = "添加源")
                            }
                            DropdownMenu(
                                expanded = showAddSourceMenu,
                                onDismissRequest = { showAddSourceMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("添加本地文件夹") },
                                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                    onClick = {
                                        showAddSourceMenu = false
                                        localFolderPickerLauncher.launch(null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("添加 WebDAV 网盘") },
                                    leadingIcon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                                    onClick = {
                                        showAddSourceMenu = false
                                        showAddDialog = true
                                    }
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = {
                            val (added, folderName) = viewModel.pinCurrentFolderToSources()
                            val msg = when {
                                folderName.isBlank() -> "无法添加当前目录"
                                added -> "已添加到文件夹页: $folderName"
                                else -> "「$folderName」已在文件夹页列表中"
                            }
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = "添加到文件夹页")
                        }
                        IconButton(onClick = { viewModel.shufflePlay(onFolderPlay, onCustomPlay) }) {
                            Icon(Icons.Default.Shuffle, contentDescription = "随机播放")
                        }
                        IconButton(onClick = { viewModel.refresh() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val listState = rememberLazyListState()
        val scrollbarColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)

        // Save scroll position
        LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
            viewModel.saveScrollPosition(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
        
        // Restore scroll position
        LaunchedEffect(scrollTrigger) {
            if (scrollTrigger > 0) {
                listState.scrollToItem(uiState.scrollToIndex, uiState.scrollToOffset)
            }
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            val playbackPrefs = remember { com.wing.folderplayer.data.prefs.PlaybackPreferences(context) }
            val lastFolderMedia = remember(uiState.currentPath, uiState.files, uiState.currentlyPlayingPath) {
                if (uiState.currentPath != "ROOT") playbackPrefs.getFolderLastMedia(uiState.currentPath) else null
            }
            val lastPlayedFile = remember(lastFolderMedia, uiState.files) {
                if (lastFolderMedia != null) {
                    uiState.files.find { file ->
                        !file.isDirectory && (file.path == lastFolderMedia || file.path.trimEnd('/') == lastFolderMedia.trimEnd('/'))
                    }
                } else null
            }

            if (uiState.currentPath != "ROOT") {
                SortHeader(
                    currentField = uiState.sortField,
                    ascending = uiState.sortAscending,
                    onSortClick = { viewModel.sortFiles(it) }
                )
                if (lastPlayedFile != null && lastPlayedFile.path != uiState.currentlyPlayingPath) {
                    val savedPosMs = remember(lastPlayedFile.path, uiState.currentlyPlayingPath) {
                        playbackPrefs.getFilePosition(lastPlayedFile.path)
                    }
                    Surface(
                        onClick = { viewModel.onFileClicked(lastPlayedFile, onFolderPlay, onCustomPlay, onCuePlay) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.PlayCircleFilled,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "续播: ${lastPlayedFile.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (savedPosMs > 0L) "上次听到 ${formatProgressMs(savedPosMs)} · 点击继续" else "上次播放到此文件 · 点击继续",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                if (uiState.currentPath == "ROOT") {
                    SourceList(
                        sources = uiState.availableSources,
                        getFolderLastMedia = { source ->
                            val folderPath = if (source.type == SourceType.LOCAL) {
                                source.url
                            } else {
                                if (!source.path.isNullOrBlank()) {
                                    "${source.url.trimEnd('/')}/${source.path.trimStart('/')}"
                                } else source.url
                            }
                            playbackPrefs.getFolderLastMedia(folderPath)
                        },
                        getSavedPosition = { mediaKey -> playbackPrefs.getFilePosition(mediaKey) },
                        onResumeSource = { source, lastMedia ->
                            val folderPath = if (source.type == SourceType.LOCAL) {
                                source.url
                            } else {
                                if (!source.path.isNullOrBlank()) {
                                    "${source.url.trimEnd('/')}/${source.path.trimStart('/')}"
                                } else source.url
                            }
                            onFolderPlay(source, folderPath, lastMedia)
                        },
                        onSourceClick = { viewModel.selectSource(it) },
                        onEditSource = { sourceToEdit = it },
                        onDeleteSource = { viewModel.removeSource(it.id) },
                        onDuplicateSource = { viewModel.duplicateWebDavSource(it.id) },
                        onMoveUp = { viewModel.moveSourceUp(it.id) },
                        onMoveDown = { viewModel.moveSourceDown(it.id) }
                    )
                } else {
                    FileList(
                        files = uiState.files,
                        currentlyPlayingPath = uiState.currentlyPlayingPath,
                        lastPlayedPath = lastPlayedFile?.path,
                        getSavedPosition = { path -> playbackPrefs.getFilePosition(path) },
                        getFolderLastMedia = { folderPath -> playbackPrefs.getFolderLastMedia(folderPath) },
                        onResumeFolder = { folder, lastMedia ->
                            val currentSource = uiState.currentSource
                            if (currentSource != null) {
                                onFolderPlay(currentSource, folder.path, lastMedia)
                            }
                        },
                        onFileClick = { viewModel.onFileClicked(it, onFolderPlay, onCustomPlay, onCuePlay) },
                        onFileLongClick = { file ->
                            if (file.isDirectory) {
                                folderActionTarget = file
                            } else {
                                viewModel.onFileLongClick(file)
                            }
                        },
                        modifier = Modifier.drawWithContent {
                            drawContent()
                            val first = listState.firstVisibleItemIndex
                            val total = uiState.files.size
                            if (total > 0) {
                                val height = size.height * (listState.layoutInfo.visibleItemsInfo.size.toFloat() / total)
                                val offset = size.height * (first.toFloat() / total)
                                drawRect(scrollbarColor, Offset(size.width - 4.dp.toPx(), offset), androidx.compose.ui.geometry.Size(4.dp.toPx(), height))
                            }
                        },
                        listState = listState
                    )
                }
            }
        }
    }
}
}
}

@Composable
fun SortHeader(currentField: String, ascending: Boolean, onSortClick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("NAME" to "名称", "DATE" to "日期", "SIZE" to "大小").forEach { (field, label) ->
            val isSelected = currentField == field
            Surface(
                onClick = { onSortClick(field) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    if (isSelected) {
                        Icon(
                            if (ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp).padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddWebDavDialog(
    initialSource: SourceConfig? = null,
    onDismiss: () -> Unit, 
    onConfirm: (String, String, String?, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialSource?.name ?: "我的 NAS") }
    var url by remember { mutableStateOf(initialSource?.url ?: "http://192.168.2.10:5244/dav") }
    var path by remember { mutableStateOf(initialSource?.path ?: "") }
    var user by remember { mutableStateOf(initialSource?.username ?: "") }
    var pass by remember { mutableStateOf(initialSource?.password ?: "") }
    var passVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialSource == null) "添加 WebDAV 网盘源" else "编辑源") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, 
                    onValueChange = { name = it }, 
                    label = { Text("名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                OutlinedTextField(
                    value = url, 
                    onValueChange = { url = it }, 
                    label = { Text("服务器地址 (URL)") },
                    placeholder = { Text("http://192.168.x.x:5244/dav") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
                )
                OutlinedTextField(
                    value = path, 
                    onValueChange = { path = it }, 
                    label = { Text("子路径 (可选)") },
                    placeholder = { Text("例如 /Music/Pop") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                OutlinedTextField(
                    value = user, 
                    onValueChange = { user = it }, 
                    label = { Text("用户名") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                )
                OutlinedTextField(
                    value = pass, 
                    onValueChange = { pass = it }, 
                    label = { Text("密码") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    trailingIcon = {
                        IconButton(onClick = { passVisible = !passVisible }) {
                            Icon(
                                if (passVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null
                            )
                        }
                    }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name, url, path.ifBlank { null }, user, pass) }) {
                Text(if (initialSource == null) "添加" else "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun FolderResumeActionsRow(
    lastMediaName: String,
    savedPosMs: Long,
    onResume: () -> Unit,
    onEnter: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 56.dp, end = 16.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (savedPosMs > 0L) "上次听到: $lastMediaName (${formatProgressMs(savedPosMs)})" else "上次播放: $lastMediaName",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onResume,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("继播")
            }
            OutlinedButton(
                onClick = onEnter,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("进入")
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SourceList(
    sources: List<SourceConfig>, 
    getFolderLastMedia: (SourceConfig) -> String? = { null },
    getSavedPosition: (String) -> Long = { 0L },
    onResumeSource: (SourceConfig, String) -> Unit = { _, _ -> },
    onSourceClick: (SourceConfig) -> Unit, 
    onEditSource: (SourceConfig) -> Unit,
    onDeleteSource: (SourceConfig) -> Unit,
    onDuplicateSource: (SourceConfig) -> Unit,
    onMoveUp: (SourceConfig) -> Unit,
    onMoveDown: (SourceConfig) -> Unit
) {
    var expandedSourceId by remember { mutableStateOf<String?>(null) }

    LazyColumn {
        items(sources) { source ->
            var showMenu by remember { mutableStateOf(false) }
            val lastMedia = remember(source.id, source.url, source.path) { getFolderLastMedia(source) }
            val isExpanded = expandedSourceId == source.id && lastMedia != null
            
            Column {
                Box {
                    val isCustomSource = !source.id.startsWith("builtin_")
                    ListItem(
                        headlineContent = { Text(source.name) },
                        supportingContent = { Text(source.url) },
                        leadingContent = { Icon(if (source.type == SourceType.LOCAL) Icons.Default.Folder else Icons.Default.Cloud, contentDescription = null) },
                        modifier = Modifier.combinedClickable(
                            onClick = {
                                if (lastMedia != null) {
                                    expandedSourceId = if (expandedSourceId == source.id) null else source.id
                                } else {
                                    onSourceClick(source)
                                }
                            },
                            onLongClick = { if (isCustomSource) showMenu = true }
                        )
                    )
                    
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (source.type == SourceType.WEBDAV) {
                            DropdownMenuItem(
                                text = { Text("编辑") }, 
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = { onEditSource(source); showMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("复制") }, 
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                onClick = { onDuplicateSource(source); showMenu = false }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("上移") }, 
                            leadingIcon = { Icon(Icons.Default.ArrowUpward, contentDescription = null) },
                            onClick = { onMoveUp(source); showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("下移") }, 
                            leadingIcon = { Icon(Icons.Default.ArrowDownward, contentDescription = null) },
                            onClick = { onMoveDown(source); showMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = MaterialTheme.colorScheme.error) }, 
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { onDeleteSource(source); showMenu = false }
                        )
                    }
                }
                if (isExpanded && lastMedia != null) {
                    val lastName = lastMedia.substringBefore("#").substringAfterLast('/')
                    val savedPosMs = remember(lastMedia) { getSavedPosition(lastMedia) }
                    FolderResumeActionsRow(
                        lastMediaName = lastName,
                        savedPosMs = savedPosMs,
                        onResume = {
                            expandedSourceId = null
                            onResumeSource(source, lastMedia)
                        },
                        onEnter = {
                            expandedSourceId = null
                            onSourceClick(source)
                        }
                    )
                }
                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FileList(
    files: List<MusicFile>,
    currentlyPlayingPath: String?,
    lastPlayedPath: String? = null,
    getSavedPosition: (String) -> Long = { 0L },
    getFolderLastMedia: (String) -> String? = { null },
    onResumeFolder: (MusicFile, String) -> Unit = { _, _ -> },
    onFileClick: (MusicFile) -> Unit,
    onFileLongClick: (MusicFile) -> Unit = {},
    modifier: Modifier = Modifier,
    listState: androidx.compose.foundation.lazy.LazyListState
) {
    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    var expandedFolderPath by remember { mutableStateOf<String?>(null) }
    
    LazyColumn(state = listState, modifier = modifier) {
        items(files) { file ->
            val isPlaying = currentlyPlayingPath == file.path
            val isLastPlayed = !isPlaying && lastPlayedPath == file.path
            val savedPosMs = remember(file.path, currentlyPlayingPath) {
                if (!file.isDirectory) getSavedPosition(file.path) else 0L
            }
            val folderLastMedia = remember(file.path, currentlyPlayingPath) {
                if (file.isDirectory) getFolderLastMedia(file.path) else null
            }
            val isExpanded = file.isDirectory && expandedFolderPath == file.path && folderLastMedia != null
            
            // Highlight folder if it contains the playing song
            val isParentOfPlaying = remember(file.path, currentlyPlayingPath) {
                file.isDirectory && currentlyPlayingPath != null && 
                currentlyPlayingPath.startsWith(file.path.trimEnd('/'))
            }

            val isUnsupported = !file.isDirectory && !isMusic(file.name)
            
            Column {
                Box(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = { 
                            Text(
                                file.name, 
                                color = when {
                                    isPlaying -> MaterialTheme.colorScheme.primary
                                    isLastPlayed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    isParentOfPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f) // Highlight parent folder
                                    isUnsupported -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    else -> Color.Unspecified
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isPlaying || isLastPlayed || isParentOfPlaying) androidx.compose.ui.text.font.FontWeight.Bold else null
                            ) 
                        },
                        supportingContent = { 
                            if (!file.isDirectory) {
                                val baseInfo = "${formatSize(file.size)} • ${file.name.substringAfterLast('.', "").uppercase()}"
                                val progressHint = when {
                                    savedPosMs > 0L -> " • 已播至 ${formatProgressMs(savedPosMs)}"
                                    isLastPlayed -> " • 上次播放"
                                    else -> ""
                                }
                                Text(
                                    baseInfo + progressHint,
                                    color = if (isUnsupported) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else Color.Unspecified
                                )
                            }
                        },
                        leadingContent = { 
                            val icon = when {
                                isPlaying -> Icons.Default.PlayCircleFilled
                                isLastPlayed -> Icons.Default.History
                                file.isDirectory -> Icons.Default.Folder
                                file.name.endsWith(".cue", ignoreCase = true) -> Icons.Default.Description
                                isMusic(file.name) -> Icons.Default.MusicNote
                                else -> Icons.Default.InsertDriveFile // Generic file icon
                            }
                            
                            val tint = when {
                                isPlaying || isLastPlayed || isParentOfPlaying -> MaterialTheme.colorScheme.primary
                                isUnsupported -> LocalContentColor.current.copy(alpha = 0.3f)
                                else -> LocalContentColor.current
                            }
                            
                            Icon(icon, contentDescription = null, tint = tint)
                        },
                        modifier = Modifier.combinedClickable(
                            enabled = !isUnsupported,
                            onClick = {
                                if (file.isDirectory && folderLastMedia != null) {
                                    expandedFolderPath = if (expandedFolderPath == file.path) null else file.path
                                } else {
                                    onFileClick(file)
                                }
                            },
                            onLongClick = { onFileLongClick(file) }
                        )
                    )
                    
                    // Modification Date at bottom-right
                    if (file.lastModified > 0) {
                        Text(
                            text = dateFormatter.format(Date(file.lastModified)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isUnsupported) 0.2f else 0.4f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 4.dp)
                        )
                    }
                }
                if (isExpanded && folderLastMedia != null) {
                    val lastName = folderLastMedia.substringBefore("#").substringAfterLast('/')
                    val folderSavedPosMs = remember(folderLastMedia) { getSavedPosition(folderLastMedia) }
                    FolderResumeActionsRow(
                        lastMediaName = lastName,
                        savedPosMs = folderSavedPosMs,
                        onResume = {
                            expandedFolderPath = null
                            onResumeFolder(file, folderLastMedia)
                        },
                        onEnter = {
                            expandedFolderPath = null
                            onFileClick(file)
                        }
                    )
                }
                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            }
        }
    }
}

private fun formatProgressMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600
    val minutes = (totalSec % 3600) / 60
    val seconds = totalSec % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

private fun isMusic(name: String): Boolean {
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext in listOf("mp3", "flac", "m4a", "wav", "ogg", "aac", "opus", "ape", "cue", "dsf", "dff")
}

fun formatSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format("%.1f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistSelectBottomSheet(
    playlists: List<com.wing.folderplayer.data.playlist.Playlist>,
    onPlaylistSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
        ) {
            Text(
                "Add to Playlist",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(16.dp)
            )
            LazyColumn {
                items(playlists) { playlist ->
                    ListItem(
                        headlineContent = { Text(playlist.name) },
                        leadingContent = { 
                            Icon(
                                if (playlist.id == "default") Icons.Default.Audiotrack else Icons.Default.PlaylistPlay, 
                                contentDescription = null
                            ) 
                        },
                        modifier = Modifier.clickable { onPlaylistSelected(playlist.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderActionBottomSheet(
    folderName: String,
    onPinToSources: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
        ) {
            Text(
                folderName,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(16.dp)
            )
            ListItem(
                headlineContent = { Text("添加到文件夹页 (Music Sources)") },
                supportingContent = { Text("固定到源列表，方便下次直接选择打开") },
                leadingContent = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                modifier = Modifier.clickable { onPinToSources() }
            )
            ListItem(
                headlineContent = { Text("添加到播放列表 (Add to Playlist)") },
                supportingContent = { Text("将该文件夹内的音频加入播放列表") },
                leadingContent = { Icon(Icons.Default.PlaylistAdd, contentDescription = null) },
                modifier = Modifier.clickable { onAddToPlaylist() }
            )
        }
    }
}
