package dev.josegaldamez.tarea_3_1_crud_usuarios

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dev.josegaldamez.tarea_3_1_crud_usuarios.ui.theme.Tarea_3_1_crud_usuariosTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<EmployeesViewModel>()
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ensureEmployeeNotificationChannel(this)
        setContent {
            Tarea_3_1_crud_usuariosTheme {
                val uid = viewModel.sessionUid
                if (uid == null) {
                    AuthenticationScreen(viewModel)
                } else {
                    key(uid) { EmployeeDirectory(viewModel, ::manageNotifications) }
                }
            }
        }
    }

    private fun manageNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            val preferences = getPreferences(MODE_PRIVATE)
            if (!preferences.getBoolean("notificacionesSolicitadas", false) ||
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                preferences.edit().putBoolean("notificacionesSolicitadas", true).apply()
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        val settings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        }
        startActivity(settings)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmployeeDirectory(model: EmployeesViewModel, onManageNotifications: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmCrash by remember { mutableStateOf(false) }
    val editor = model.editor
    val snackbar = remember { SnackbarHostState() }
    val noticesScope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    LaunchedEffect(model) {
        model.notices.collect { snackbar.showSnackbar(it) }
    }

    BackHandler(editor != null, onBack = model::closeEditor)
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when {
                            editor == null -> "Empleados"
                            editor.id.isEmpty() -> "Nuevo empleado"
                            model.canEdit(editor) -> "Editar empleado"
                            else -> "Ficha del empleado"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    if (editor != null) {
                        IconButton(onClick = model::closeEditor) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }, enabled = !model.authBusy) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "Opciones de cuenta")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Notificaciones") },
                                onClick = {
                                    menuOpen = false
                                    onManageNotifications()
                                }
                            )
                            if (BuildConfig.DEBUG) {
                                DropdownMenuItem(
                                    text = { Text("Registrar error no fatal") },
                                    onClick = {
                                        menuOpen = false
                                        val crashlytics = FirebaseCrashlytics.getInstance()
                                        crashlytics.log("Prueba manual de Crashlytics: error no fatal")
                                        crashlytics.recordException(IllegalStateException("Prueba no fatal del directorio"))
                                        noticesScope.launch { snackbar.showSnackbar("Error de prueba registrado.") }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Provocar fallo de prueba") },
                                    onClick = {
                                        menuOpen = false
                                        confirmCrash = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Cerrar sesión") },
                                onClick = {
                                    menuOpen = false
                                    focus.clearFocus()
                                    model.signOut()
                                }
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                val offline = model.connection == DatabaseConnection.DISCONNECTED
                if (offline && (editor != null || model.employees != null || model.readError != null)) {
                    ConnectionBanner(model.pending)
                }

                if (editor != null) {
                    EmployeeEditor(
                        employee = editor,
                        canEdit = model.canEdit(editor),
                        pending = model.pending || model.authBusy,
                        onSave = model::save,
                        onDelete = model::delete
                    )
                } else {
                    DirectoryContent(
                        employees = model.employees,
                        query = query,
                        onQueryChange = { query = it },
                        connection = model.connection,
                        readError = model.readError,
                        pending = model.pending || model.authBusy,
                        onRetry = model::retryLoading,
                        onCreate = {
                            focus.clearFocus()
                            model.openEditor()
                        },
                        onEdit = {
                            focus.clearFocus()
                            model.openEditor(it)
                        }
                    )
                }
            }
        }
    }
    if (BuildConfig.DEBUG && confirmCrash) {
        AlertDialog(
            onDismissRequest = { confirmCrash = false },
            title = { Text("¿Provocar un fallo de prueba?") },
            text = { Text("La app se cerrará. Vuelve a abrirla para enviar el reporte a Crashlytics.") },
            dismissButton = { TextButton(onClick = { confirmCrash = false }) { Text("Cancelar") } },
            confirmButton = {
                TextButton(onClick = {
                    FirebaseCrashlytics.getInstance().log("Prueba manual de Crashlytics: fallo fatal")
                    throw IllegalStateException("Fallo fatal de prueba del directorio")
                }) { Text("Provocar fallo") }
            }
        )
    }
}

@Composable
private fun ConnectionBanner(pending: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            if (pending) "Sin conexión con Firebase. El cambio sigue pendiente."
            else "Sin conexión con Firebase. Los cambios requieren conexión.",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun DirectoryContent(
    employees: List<Employee>?,
    query: String,
    onQueryChange: (String) -> Unit,
    connection: DatabaseConnection,
    readError: String?,
    pending: Boolean,
    onRetry: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (Employee) -> Unit
) {
    val filter = query.searchText()
    val focus = LocalFocusManager.current
    val results = remember(employees, filter) {
        employees.orEmpty().filter { employee ->
            filter in employee.fullName.searchText() || filter in employee.departamento.searchText()
        }
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            label = { Text("Buscar empleados") },
            placeholder = { Text("Nombre o departamento") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            shape = MaterialTheme.shapes.large,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() })
        )
        Button(
            onClick = onCreate,
            enabled = !pending,
            modifier = Modifier.padding(start = 20.dp, top = 4.dp, bottom = 4.dp)
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text("Nuevo empleado")
        }
        if (employees != null) {
            val count = results.size
            val countLabel = if (filter.isEmpty()) {
                if (count == 1) "1 empleado" else "$count empleados"
            } else {
                "$count de ${employees.size} empleados"
            }
            Text(
                countLabel,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge
            )
        }
        when {
            readError != null -> DirectoryStatus(
                title = "No se pudo cargar el directorio",
                detail = readError,
                action = { TextButton(onClick = onRetry) { Text("Reintentar") } }
            )
            employees == null && connection == DatabaseConnection.DISCONNECTED -> DirectoryStatus(
                title = "Sin conexión con Firebase",
                detail = "Revisa tu conexión a internet. El directorio se cargará al reconectar."
            )
            employees == null -> DirectoryStatus(
                title = "Cargando empleados",
                action = { CircularProgressIndicator() }
            )
            employees.isEmpty() -> DirectoryStatus(
                title = "Aún no hay empleados",
                detail = "Pulsa Nuevo empleado para registrar a la primera persona."
            )
            results.isEmpty() -> DirectoryStatus(
                title = "Sin resultados",
                detail = "Prueba con otro nombre o departamento."
            )
            else -> EmployeeRecyclerView(
                employees = results,
                onEdit = onEdit,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        }
    }
}

@Composable
private fun DirectoryStatus(
    title: String,
    detail: String? = null,
    action: @Composable () -> Unit = {}
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            if (detail != null) {
                Text(
                    detail,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            action()
        }
    }
}
