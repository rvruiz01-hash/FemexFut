package com.femexfut.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.femexfut.android.ui.viewmodel.AuthViewModel
import com.femexfut.android.ui.viewmodel.OrganizationsViewModel
import com.femexfut.network.OrganizationDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationsScreen(
    viewModel: OrganizationsViewModel,
    authViewModel: AuthViewModel,
    onImpersonationStarted: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    var showCreate by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<OrganizationDto?>(null) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nueva") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Text(
                text = "Organizaciones",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Gestiona los administradores L1 (dueños de cada liga).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            state.error?.let { err ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(err, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = { viewModel.clearError() }) { Text("OK") }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            when {
                state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.organizations.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Business, null, modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Text("No hay organizaciones. Creá la primera con el botón.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.organizations, key = { it.id }) { org ->
                            OrgCard(
                                org = org,
                                onView = {
                                    authViewModel.startImpersonation(org.id, org.organizationName)
                                    onImpersonationStarted()
                                },
                                onToggle = { viewModel.toggleActive(org.id) },
                                onDelete = { deleteTarget = org }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateOrgDialog(
            isSubmitting = state.isSubmitting,
            slugSuggestion = state.slugSuggestion,
            error = state.error,
            onDismiss = {
                showCreate = false
                viewModel.clearSlugSuggestion()
                viewModel.clearError()
            },
            onSubmit = { adminName, email, password, orgName, slug, logoUrl, acceptAuto ->
                viewModel.create(
                    adminName = adminName,
                    email = email,
                    password = password,
                    organizationName = orgName,
                    organizationSlug = slug,
                    organizationLogoUrl = logoUrl,
                    acceptAutoSlug = acceptAuto,
                    onSuccess = { showCreate = false }
                )
            },
            onClearSuggestion = { viewModel.clearSlugSuggestion() }
        )
    }

    deleteTarget?.let { target ->
        DeleteOrgDialog(
            org = target,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                viewModel.delete(target.id)
                deleteTarget = null
            }
        )
    }
}

@Composable
private fun OrgCard(
    org: OrganizationDto,
    onView: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (org.isActive)
                MaterialTheme.colorScheme.surface
            else
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = org.organizationName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {},
                    label = { Text(if (org.isActive) "Activa" else "Inhabilitada") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (org.isActive)
                            Color(0xFFD1FAE5) else Color(0xFFE5E7EB),
                        labelColor = if (org.isActive)
                            Color(0xFF065F46) else Color(0xFF374151)
                    )
                )
            }
            Spacer(Modifier.height(4.dp))
            Text("${org.adminName} · ${org.email}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = org.organizationSlug,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                if (org.isActive) {
                    IconButton(onClick = onView) {
                        Icon(Icons.Default.Visibility, contentDescription = "Ver como",
                            tint = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = onToggle) {
                    Icon(Icons.Default.PowerSettingsNew,
                        contentDescription = if (org.isActive) "Inhabilitar" else "Habilitar",
                        tint = if (org.isActive) Color(0xFFB45309) else Color(0xFF16A34A))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar",
                        tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateOrgDialog(
    isSubmitting: Boolean,
    slugSuggestion: String?,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (adminName: String, email: String, password: String,
               orgName: String, slug: String, logoUrl: String, acceptAuto: Boolean) -> Unit,
    onClearSuggestion: () -> Unit
) {
    var adminName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var orgName by remember { mutableStateOf("") }
    var slug by remember { mutableStateOf("") }
    var logoUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Organización") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(adminName, { adminName = it },
                    label = { Text("Nombre del admin") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it },
                    label = { Text("Email") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it },
                    label = { Text("Contraseña inicial (mín. 8)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Divider()
                OutlinedTextField(orgName, { orgName = it },
                    label = { Text("Nombre de la organización") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = slug,
                    onValueChange = { slug = it; if (slugSuggestion != null) onClearSuggestion() },
                    label = { Text("Slug") }, singleLine = true,
                    supportingText = { Text("Solo minúsculas, números y guiones") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(logoUrl, { logoUrl = it },
                    label = { Text("Logo URL (opcional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())

                slugSuggestion?.let { sug ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB))) {
                        Column(Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, null, tint = Color(0xFFB45309))
                                Spacer(Modifier.width(8.dp))
                                Text("El slug ya está en uso. Sugerido: $sug",
                                    color = Color(0xFF78350F),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row {
                                TextButton(onClick = {
                                    onSubmit(adminName, email, password, orgName, slug, logoUrl, true)
                                }) { Text("Aceptar y crear con \"$sug\"") }
                                TextButton(onClick = onClearSuggestion) { Text("Editar el slug") }
                            }
                        }
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting && slugSuggestion == null &&
                    adminName.isNotBlank() && email.isNotBlank() &&
                    password.length >= 8 && orgName.isNotBlank() && slug.isNotBlank(),
                onClick = {
                    onSubmit(adminName, email, password, orgName, slug, logoUrl, false)
                }
            ) { Text(if (isSubmitting) "Creando..." else "Crear") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun DeleteOrgDialog(
    org: OrganizationDto,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    var typed by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Eliminar organización") },
        text = {
            Column {
                Text("Esta acción NO se puede deshacer. Se eliminarán de forma permanente:",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text("• Admin L1 y todos sus L2\n• DTs, árbitros y visores\n• Torneos, equipos, jugadores y partidos\n• Cédulas y eventos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text("Para confirmar, escribí: ${org.organizationName}",
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(typed, { typed = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = typed == org.organizationName,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = onConfirm
            ) { Text("Eliminar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
