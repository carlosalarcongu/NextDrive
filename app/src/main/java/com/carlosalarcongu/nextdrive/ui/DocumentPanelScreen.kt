package com.carlosalarcongu.nextdrive.ui

import android.content.Context
import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.itemsIndexed
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.carlosalarcongu.nextdrive.data.Document
import com.carlosalarcongu.nextdrive.data.DocumentFolder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentPanelScreen(vehicleId: Long, viewModel: NextDriveViewModel, onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val allDocs by viewModel.getDocumentsForVehicle(vehicleId).collectAsState(initial = emptyList())
    val allFolders by viewModel.getFoldersForVehicle(vehicleId).collectAsState(initial = emptyList())

    var currentFolderId by remember { mutableStateOf<Long?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var folderNameText by remember { mutableStateOf("") }

    var showRenameDialog by remember { mutableStateOf<Document?>(null) }
    var docRenameText by remember { mutableStateOf("") }

    // Un documento cuya carpeta se borró vuelve a la lista principal en lugar de perderse de vista
    val docsToShow = allDocs.filter { d -> d.folderId == currentFolderId || (currentFolderId == null && allFolders.none { it.id == d.folderId }) }
    val expenses by viewModel.getExpensesForVehicle(vehicleId).collectAsState(initial = emptyList())
    val tickets = remember(expenses) { expenses.flatMap { e -> attachmentsOf(e).map { e to it } } }
    val prefs = LocalUserPrefs.current
    var viewing by remember { mutableStateOf<Attachment?>(null) }
    var deleting by remember { mutableStateOf<Document?>(null) }
    BackHandler(enabled = currentFolderId != null) { currentFolderId = null }

    val documentLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val mimeType = context.contentResolver.getType(it) ?: "application/octet-stream"
            val name = displayName(context, it) ?: I18n.tr("Nuevo Documento")
            viewModel.addDocument(Document(vehicleId = vehicleId, folderId = currentFolderId, name = name, uriString = it.toString(), mimeType = mimeType))
            Toast.makeText(context, I18n.tr("Guardado"), Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        topBar = {
            NdTopBar(
                title = if (currentFolderId == null) "DOCUMENTACIÓN" else allFolders.find { it.id == currentFolderId }?.name?.uppercase() ?: "CARPETA",
                onBack = { if (currentFolderId != null) currentFolderId = null else onNavigateBack() }
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentFolderId == null) {
                    SmallFloatingActionButton(onClick = { showNewFolderDialog = true }, containerColor = MaterialTheme.colorScheme.secondaryContainer) { Icon(Icons.Default.CreateNewFolder, "Carpeta") }
                }
                ExtendedFloatingActionButton(onClick = { documentLauncher.launch(arrayOf("application/pdf", "image/*")) }, containerColor = MaterialTheme.colorScheme.primary) { Text("SUBIR ARCHIVO") }
            }
        }
    ) { paddingValues ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(paddingValues), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 140.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {

            // Si estamos en la raíz, mostramos las carpetas primero
            if (currentFolderId == null && allFolders.isNotEmpty()) {
                item { Text("Carpetas", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                items(allFolders) { folder ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { currentFolderId = folder.id }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Folder, "", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(folder.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            IconButton(onClick = { viewModel.deleteFolder(folder) }) { Icon(Icons.Default.Delete, "", tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
            }

            if (docsToShow.isEmpty() && (currentFolderId != null || tickets.isEmpty())) item {
                EmptyState(Icons.Default.Folder, "No hay archivos aquí", "Sube el permiso de circulación, el seguro, la ITV… en foto o PDF.")
            }
            items(docsToShow, key = { it.id }) { doc ->
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        AttachmentPreview(doc.asAttachment()) { viewing = doc.asAttachment() }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(doc.name, modifier = Modifier.weight(1f).padding(start = 6.dp), fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            IconButton(onClick = { docRenameText = doc.name; showRenameDialog = doc }) { Icon(Icons.Default.Edit, tr("Renombrar")) }
                            IconButton(onClick = { deleting = doc }) { Icon(Icons.Default.Delete, tr("Borrar"), tint = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            // Los tickets escaneados en repostajes, taller… se ven aquí y se quitan desde su registro
            if (currentFolderId == null && tickets.isNotEmpty()) {
                item { Text("Tickets y adjuntos de tus registros", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
                itemsIndexed(tickets, key = { i, t -> "t$i${t.second.uri}" }) { _, (e, a) ->
                    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            AttachmentPreview(a) { viewing = a }
                            Text(e.title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
                            Text(formatDate(e.dateMillis, prefs) + " · " + formatMoney(e.totalCost, prefs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                        }
                    }
                }
            }
        }

        deleting?.let { doc ->
            AlertDialog(
                onDismissRequest = { deleting = null }, title = { Text("¿Borrar este documento?") }, text = { Text(doc.name) },
                confirmButton = { Button(onClick = { viewModel.deleteDocument(doc); deleting = null }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Borrar") } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } }
            )
        }

        if (showNewFolderDialog) {
            AlertDialog(onDismissRequest = { showNewFolderDialog = false }, title = { Text("Nueva Carpeta") }, text = { OutlinedTextField(value = folderNameText, onValueChange = { folderNameText = it }, singleLine = true) }, confirmButton = { Button(onClick = { viewModel.addFolder(DocumentFolder(vehicleId = vehicleId, name = folderNameText)); showNewFolderDialog = false; folderNameText = "" }) { Text("Crear") } }, dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancelar") } })
        }

        if (showRenameDialog != null) {
            AlertDialog(onDismissRequest = { showRenameDialog = null }, title = { Text("Renombrar") }, text = { OutlinedTextField(value = docRenameText, onValueChange = { docRenameText = it }, singleLine = true) }, confirmButton = { Button(onClick = { viewModel.updateDocument(showRenameDialog!!.copy(name = docRenameText)); showRenameDialog = null }) { Text("Guardar") } }, dismissButton = { TextButton(onClick = { showRenameDialog = null }) { Text("Cancelar") } })
        }
    }
    viewing?.let { AttachmentViewer(it) { viewing = null } }
}

/** Nombre con el que el usuario conoce el archivo, sin extensión (la URI solo trae un código). */
private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
