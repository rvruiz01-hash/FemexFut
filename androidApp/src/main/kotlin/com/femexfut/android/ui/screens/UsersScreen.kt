package com.femexfut.android.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.femexfut.android.ui.viewmodel.UsersViewModel
import com.femexfut.network.ManagedUserDto

private val ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

private fun roleLabel(role: String): String = when (role) {
    "ADMIN_L2" -> "L2"
    "DT" -> "DT"
    "ARBITRO" -> "Arbitro"
    "VISOR" -> "Visor"
    else -> role
}

private fun roleColor(role: String): Color = when (role) {
    "ADMIN_L2" -> Color(0xFF7E57C2)
    "DT" -> Color(0xFF1976D2)
    "ARBITRO" -> Color(0xFFEF6C00)
    "VISOR" -> Color(0xFF616161)
    else -> Color.Gray
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(viewModel: UsersViewModel, userRole: String?) {
    val state by viewModel.uiState.collectAsState()

    val effectiveRole: String = when {
        userRole == "ADMIN_L1" || userRole == "SUPER_ADMIN" -> "ADMIN_L1"
        userRole == "ADMIN_L2" -> "ADMIN_L2"
        else -> "OTHER"
    }

    if (effectiveRole == "OTHER") {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Solo administradores pueden gestionar usuarios.")
        }
        return
    }

    val allowedRolesForCreate: List<String> = if (effectiveRole == "ADMIN_L1") {
        listOf("ADMIN_L2", "DT", "ARBITRO", "VISOR")
    } else {
        listOf("DT", "ARBITRO", "VISOR")
    }

    val visibleFilters: List<Pair<String?, String>> = buildList {
        add(null to "Todos")
        if (effectiveRole == "ADMIN_L1") add("ADMIN_L2" to "L2")
        add("DT" to "DT")
        add("ARBITRO" to "Arbitro")
        add("VISOR" to "Visor")
    }

    var showCreate by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<ManagedUserDto?>(null) }
    var deleteTarget by remember { mutableStateOf<ManagedUserDto?>(null) }
    var visorTarget by remember { mutableStateOf<ManagedUserDto?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Default.Add, contentDescription = "Nuevo Usuario")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            Text(
                "Usuarios",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Gestiona L2, DTs, arbitros y visores.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleFilters.forEach { (key, label) ->
                    FilterChip(
                        selected = state.roleFilter == key,
                        onClick = { viewModel.setRoleFilter(key) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            when {
                state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.error != null -> {
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(32.dp))
                        Text(state.error ?: "", color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { viewModel.clearError(); viewModel.loadAll() }) {
                            Text("Reintentar")
                        }
                    }
                }
                state.filteredUsers.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No hay usuarios.",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.filteredUsers, key = { it.id }) { user ->
                            UserCard(
                                user = user,
                                effectiveRole = effectiveRole,
                                onEdit = { editTarget = user },
                                onToggleActive = { viewModel.toggleActive(user.id) },
                                onDelete = { deleteTarget = user },
                                onVisor = { visorTarget = user }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateUserDialog(
            allowedRoles = allowedRolesForCreate,
            tournaments = state.tournaments.map { it.id to it.name },
            onDismiss = { showCreate = false },
            onSubmit = { name, email, pwd, role, license, tournamentIds ->
                viewModel.create(name, email, pwd, role, license, tournamentIds)
                showCreate = false
            }
        )
    }

    editTarget?.let { target ->
        EditUserDialog(
            user = target,
            onDismiss = { editTarget = null },
            onSubmit = { name, email, pwd, license ->
                viewModel.update(target.id, name, email, pwd, license)
                editTarget = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar usuario?") },
            text = { Text("Vas a eliminar a ${target.name} (${target.email}).") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(target.id)
                    deleteTarget = null
                }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancelar") }
            }
        )
    }

    visorTarget?.let { target ->
        VisorTournamentsDialog(
            user = target,
            tournaments = state.tournaments.map { it.id to it.name },
            onDismiss = { visorTarget = null },
            onSubmit = { ids ->
                viewModel.setVisorTournaments(target.id, ids)
                visorTarget = null
            }
        )
    }
}

@Composable
private fun UserCard(
    user: ManagedUserDto,
    effectiveRole: String,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDelete: () -> Unit,
    onVisor: () -> Unit
) {
    val mutable = when (effectiveRole) {
        "ADMIN_L1" -> true
        "ADMIN_L2" -> user.role != "ADMIN_L2"
        else -> false
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(user.name, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyLarge)
                    Text(user.email, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
                AssistChip(
                    onClick = {},
                    label = { Text(roleLabel(user.role)) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = roleColor(user.role).copy(alpha = 0.15f),
                        labelColor = roleColor(user.role)
                    )
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = {},
                    label = { Text(if (user.isActive) "Activo" else "Inhabilitado") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (user.isActive)
                            Color(0xFF4CAF50).copy(alpha = 0.15f)
                        else Color.Gray.copy(alpha = 0.2f),
                        labelColor = if (user.isActive) Color(0xFF2E7D32) else Color.DarkGray
                    )
                )
                if (user.role == "ARBITRO" && !user.licenseNumber.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text("Lic: ${user.licenseNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
                Spacer(Modifier.weight(1f))
                if (mutable) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Editar",
                            tint = MaterialTheme.colorScheme.primary)
                    }
                    if (user.role == "VISOR") {
                        IconButton(onClick = onVisor) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = "Torneos",
                                tint = Color(0xFF1976D2))
                        }
                    }
                    IconButton(onClick = onToggleActive) {
                        Icon(
                            Icons.Default.PowerSettingsNew,
                            contentDescription = if (user.isActive) "Inhabilitar" else "Habilitar",
                            tint = if (user.isActive) Color(0xFFF57C00) else Color(0xFF2E7D32)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar",
                            tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateUserDialog(
    allowedRoles: List<String>,
    tournaments: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSubmit: (name: String, email: String, password: String, role: String, license: String?, tournamentIds: List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(allowedRoles.first()) }
    var license by remember { mutableStateOf("") }
    var selectedTournaments by remember { mutableStateOf(setOf<String>()) }
    var roleDropdown by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        title = { Text("Nuevo Usuario") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                ExposedDropdownMenuBox(
                    expanded = roleDropdown,
                    onExpandedChange = { roleDropdown = !roleDropdown }
                ) {
                    OutlinedTextField(
                        value = roleLabel(role),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Rol") },
                        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = roleDropdown, onDismissRequest = { roleDropdown = false }) {
                        allowedRoles.forEach { r ->
                            DropdownMenuItem(
                                text = { Text(roleLabel(r)) },
                                onClick = { role = r; roleDropdown = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("Email") }, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Contrasena (min 8)") }, modifier = Modifier.fillMaxWidth()
                )
                if (role == "ARBITRO") {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = license, onValueChange = { license = it },
                        label = { Text("Numero de licencia") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (role == "VISOR") {
                    Spacer(Modifier.height(8.dp))
                    Text("Torneos asignados", style = MaterialTheme.typography.labelMedium)
                    if (tournaments.isEmpty()) {
                        Text("No hay torneos.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        TournamentChipList(
                            tournaments = tournaments,
                            selected = selectedTournaments,
                            onToggle = { id ->
                                selectedTournaments = if (id in selectedTournaments)
                                    selectedTournaments - id else selectedTournaments + id
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && email.isNotBlank() && password.length >= 8,
                onClick = {
                    onSubmit(
                        name, email, password, role,
                        license.takeIf { role == "ARBITRO" && it.isNotBlank() },
                        if (role == "VISOR") selectedTournaments.toList() else emptyList()
                    )
                }
            ) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun EditUserDialog(
    user: ManagedUserDto,
    onDismiss: () -> Unit,
    onSubmit: (name: String, email: String, password: String?, license: String?) -> Unit
) {
    var name by remember { mutableStateOf(user.name) }
    var email by remember { mutableStateOf(user.email) }
    var password by remember { mutableStateOf("") }
    var license by remember { mutableStateOf(user.licenseNumber ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        title = { Text("Editar Usuario") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it },
                    label = { Text("Nombre") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = email, onValueChange = { email = it },
                    label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = password, onValueChange = { password = it },
                    label = { Text("Nueva contrasena (opcional)") }, modifier = Modifier.fillMaxWidth())
                if (user.role == "ARBITRO") {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = license, onValueChange = { license = it },
                        label = { Text("Numero de licencia") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && email.isNotBlank(),
                onClick = {
                    onSubmit(
                        name, email,
                        password.takeIf { it.isNotBlank() },
                        license.takeIf { user.role == "ARBITRO" }
                    )
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun VisorTournamentsDialog(
    user: ManagedUserDto,
    tournaments: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSubmit: (List<String>) -> Unit
) {
    var selected by remember { mutableStateOf(user.tournamentIds.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        title = { Text("Torneos para ${user.name}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (tournaments.isEmpty()) {
                    Text("No hay torneos disponibles.")
                } else {
                    tournaments.forEach { (id, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Checkbox(
                                checked = id in selected,
                                onCheckedChange = {
                                    selected = if (id in selected) selected - id else selected + id
                                }
                            )
                            Text(name)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(selected.toList()) }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun TournamentChipList(
    tournaments: List<Pair<String, String>>,
    selected: Set<String>,
    onToggle: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        tournaments.forEach { (id, name) ->
            FilterChip(
                selected = id in selected,
                onClick = { onToggle(id) },
                label = { Text(name) }
            )
        }
    }
}

