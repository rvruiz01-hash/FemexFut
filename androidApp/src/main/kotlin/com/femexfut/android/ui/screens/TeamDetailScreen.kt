package com.femexfut.android.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.TeamStaffViewModel
import com.femexfut.domain.entities.TeamStaff
import com.femexfut.domain.entities.TeamStaffRole

private val TEAM_STAFF_ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamDetailScreen(
    teamId: String,
    teamName: String,
    isCurrentUserDt: Boolean,
    userRole: String?,
    teamStaffViewModel: TeamStaffViewModel,
    onBack: () -> Unit
) {
    val canMutate = isCurrentUserDt || userRole in TEAM_STAFF_ADMIN_ROLES
    val staffState by teamStaffViewModel.uiState.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(teamName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 1 && canMutate) {
                FloatingActionButton(
                    onClick = { teamStaffViewModel.toggleCreateDialog() },
                    containerColor = MaterialTheme.colorScheme.primary
                ) { Icon(Icons.Default.Add, contentDescription = "Agregar staff") }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Plantilla") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Cuerpo Técnico") }
                )
            }
            when (selectedTab) {
                0 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Para gestionar jugadores, usá la pantalla 'Jugadores'.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(24.dp)
                    )
                }
                1 -> StaffTabContent(
                    state = staffState,
                    canMutate = canMutate,
                    onEdit = { teamStaffViewModel.showEditDialog(it) },
                    onDelete = { teamStaffViewModel.showDeleteConfirm(it.id) }
                )
            }
        }

        if (staffState.showCreateDialog && canMutate) {
            StaffFormDialog(
                title = "Nuevo miembro",
                initialName = "",
                initialRole = TeamStaffRole.DIRECTOR_TECNICO,
                onDismiss = { teamStaffViewModel.toggleCreateDialog() },
                onSave = { n, r -> teamStaffViewModel.createStaff(n, r) }
            )
        }
        staffState.staffToEdit?.takeIf { canMutate }?.let { staff ->
            StaffFormDialog(
                title = "Editar miembro",
                initialName = staff.name,
                initialRole = staff.role,
                onDismiss = { teamStaffViewModel.closeEditDialog() },
                onSave = { n, r -> teamStaffViewModel.updateStaff(n, r) }
            )
        }
        if (staffState.deleteTargetId != null && canMutate) {
            AlertDialog(
                onDismissRequest = { teamStaffViewModel.closeDeleteConfirm() },
                title = { Text("¿Eliminar miembro?") },
                text = { Text("Esta acción no se puede deshacer.") },
                confirmButton = {
                    Button(
                        onClick = { teamStaffViewModel.confirmDelete() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Eliminar") }
                },
                dismissButton = {
                    TextButton(onClick = { teamStaffViewModel.closeDeleteConfirm() }) { Text("Cancelar") }
                }
            )
        }
    }
}

@Composable
private fun StaffTabContent(
    state: com.femexfut.android.ui.viewmodel.TeamStaffUiState,
    canMutate: Boolean,
    onEdit: (TeamStaff) -> Unit,
    onDelete: (TeamStaff) -> Unit
) {
    if (state.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (state.staff.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Default.Person, contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "No hay miembros del cuerpo técnico",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
                if (canMutate) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tocá + para agregar uno.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                }
            }
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(state.staff) { staff ->
            StaffCard(staff, canMutate, onEdit = { onEdit(staff) }, onDelete = { onDelete(staff) })
        }
    }
}

@Composable
private fun StaffCard(staff: TeamStaff, canMutate: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    val color = teamStaffRoleColor(staff.role)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(staff.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Surface(shape = MaterialTheme.shapes.small, color = color.copy(alpha = 0.15f)) {
                    Text(
                        teamStaffRoleLabel(staff.role),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = color,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (canMutate) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StaffFormDialog(
    title: String,
    initialName: String,
    initialRole: TeamStaffRole,
    onDismiss: () -> Unit,
    onSave: (String, TeamStaffRole) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var role by remember { mutableStateOf(initialRole) }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                    OutlinedTextField(
                        value = teamStaffRoleLabel(role),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Rol") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        TeamStaffRole.entries.forEach { r ->
                            DropdownMenuItem(
                                text = { Text(teamStaffRoleLabel(r)) },
                                onClick = { role = r; expanded = false }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim(), role) },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
