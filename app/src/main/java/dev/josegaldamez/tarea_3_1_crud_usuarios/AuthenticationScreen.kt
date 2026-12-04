package dev.josegaldamez.tarea_3_1_crud_usuarios

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
internal fun AuthenticationScreen(model: EmployeesViewModel) {
    var registering by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val busy = model.authBusy
    val title = if (registering) "Crear cuenta" else "Iniciar sesión"
    val cleanEmail = email.trim()
    val emailError = when {
        cleanEmail.isEmpty() -> "Escribe tu correo."
        !Patterns.EMAIL_ADDRESS.matcher(cleanEmail).matches() -> "Escribe un correo válido."
        else -> null
    }
    val passwordError = when {
        password.isEmpty() -> "Escribe tu contraseña."
        registering && password.length < 6 -> "Usa al menos 6 caracteres."
        else -> null
    }
    val confirmationError = if (registering && confirmation != password) "Las contraseñas deben coincidir." else null
    val switchMode = {
        registering = !registering
        password = ""
        confirmation = ""
        submitted = false
        model.clearAuthError()
    }
    val submit = {
        submitted = true
        if (emailError == null && passwordError == null && confirmationError == null) {
            focus.clearFocus()
            model.authenticate(cleanEmail, password, registering)
        }
    }

    BackHandler(registering && !busy, onBack = switchMode)
    Scaffold(Modifier.fillMaxSize().imePadding()) { insets ->
        Box(
            Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    "Directorio de empleados",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        model.clearAuthError()
                    },
                    label = { Text("Correo electrónico") },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    isError = submitted && emailError != null,
                    supportingText = if (submitted && emailError != null) ({ Text(emailError) }) else null
                )
                PasswordField(
                    label = "Contraseña",
                    value = password,
                    onValueChange = {
                        password = it
                        model.clearAuthError()
                    },
                    error = if (submitted) passwordError else null,
                    enabled = !busy,
                    lastField = !registering,
                    onSubmit = submit
                )
                if (registering) {
                    PasswordField(
                        label = "Confirmar contraseña",
                        value = confirmation,
                        onValueChange = {
                            confirmation = it
                            model.clearAuthError()
                        },
                        error = if (submitted) confirmationError else null,
                        enabled = !busy,
                        lastField = true,
                        onSubmit = submit
                    )
                }
                model.authError?.let { error ->
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                Button(
                    onClick = submit,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(if (!busy) title else if (registering) "Creando cuenta…" else "Iniciando sesión…")
                    }
                }
                TextButton(onClick = switchMode, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(if (registering) "Ya tengo cuenta" else "Crear una cuenta")
                }
            }
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: String?,
    enabled: Boolean,
    lastField: Boolean,
    onSubmit: () -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = if (lastField) ImeAction.Done else ImeAction.Next
        ),
        keyboardActions = if (lastField) KeyboardActions(onDone = { onSubmit() }) else KeyboardActions.Default,
        isError = error != null,
        supportingText = error?.let { message -> { Text(message) } }
    )
}
