package dev.josegaldamez.tarea_3_1_crud_usuarios

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class Field(
    val label: String,
    val keyboard: KeyboardType = KeyboardType.Text,
    val initial: (Employee) -> String
) {
    FIRST_NAME("Nombre", initial = Employee::nombre),
    LAST_NAME("Apellido", initial = Employee::apellido),
    POSITION("Puesto", initial = Employee::puesto),
    DEPARTMENT("Departamento", initial = Employee::departamento),
    SALARY("Salario", KeyboardType.Decimal, { employee ->
        employee.salario?.takeIf(Double::isFinite)?.let {
            BigDecimal.valueOf(it).stripTrailingZeros().toPlainString().replace('.', ',')
        }.orEmpty()
    }),
    HIRE_DATE("Fecha de ingreso", initial = Employee::fechaIngreso),
    EMAIL("Correo electrónico", KeyboardType.Email, Employee::correo),
    PHONE("Teléfono", KeyboardType.Phone, Employee::telefono)
}

private val sections = listOf(
    "Datos personales" to listOf(Field.FIRST_NAME, Field.LAST_NAME),
    "Información laboral" to listOf(Field.POSITION, Field.DEPARTMENT, Field.SALARY, Field.HIRE_DATE),
    "Contacto" to listOf(Field.EMAIL, Field.PHONE)
)

private val phonePattern = Regex("""\+?[0-9() .-]+""")
private val salaryPattern = Regex("""[0-9]+(?:[.,][0-9]{1,2})?""")
private val employeeEmailPattern = Regex(
    """^[a-z0-9_+%'-]+(\.[a-z0-9_+%'-]+)*@[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*\.[a-z]{2,63}$""",
    RegexOption.IGNORE_CASE
)
private val isoDatePattern = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""")

private fun parseSalary(value: String): Double? =
    value.replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)

private fun validate(field: Field, input: String): String? {
    val value = input.trim()
    return when {
        value.isBlank() -> "Completa este campo."
        field == Field.FIRST_NAME && value.length > 60 -> "Usa hasta 60 caracteres."
        field == Field.EMAIL && (value.length > 254 || !employeeEmailPattern.matches(value)) ->
            "Escribe un correo válido."
        field == Field.PHONE && (!phonePattern.matches(value) || value.count(Char::isDigit) !in 7..15) ->
            "Escribe un teléfono de 7 a 15 dígitos."
        field == Field.SALARY && (!salaryPattern.matches(value) || (parseSalary(value) ?: 0.0) <= 0) ->
            "Escribe un monto mayor que cero, con hasta dos decimales."
        field == Field.HIRE_DATE && dateInMillis(value) == null ->
            "Selecciona una fecha válida."
        else -> null
    }
}

@Composable
internal fun EmployeeEditor(
    employee: Employee,
    canEdit: Boolean,
    pending: Boolean,
    onSave: (Employee) -> Unit,
    onDelete: (Employee) -> Unit
) {
    var values by rememberSaveable(employee.id) {
        mutableStateOf(ArrayList(Field.entries.map { it.initial(employee) }))
    }
    var submitCount by rememberSaveable(employee.id) { mutableIntStateOf(0) }
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val creating = employee.id.isEmpty()
    val fieldPositions = remember { Field.entries.associateWith { BringIntoViewRequester() } }
    val errors = if (submitCount == 0) emptyMap() else Field.entries.associateWith {
        validate(it, values[it.ordinal])
    }

    LaunchedEffect(submitCount) {
        errors.entries.firstOrNull { it.value != null }?.key?.let {
            fieldPositions.getValue(it).bringIntoView()
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            if (!creating) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(employee.fullName.ifEmpty { "Empleado" }, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "ID ${employee.id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!canEdit) {
                        Text(
                            if (employee.uid.isEmpty()) "Ficha de solo lectura. Este registro aún no tiene propietario."
                            else "Ficha de solo lectura. Solo su propietario puede modificarla.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            sections.forEach { (title, fields) ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        title,
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    fields.forEach { field ->
                        val modifier = Modifier.fillMaxWidth()
                            .bringIntoViewRequester(fieldPositions.getValue(field))
                        val value = values[field.ordinal]
                        val error = errors[field]
                        if (field == Field.HIRE_DATE) {
                            HireDateField(value, error, canEdit, !pending, modifier) {
                                focus.clearFocus()
                                showCalendar = true
                            }
                        } else {
                            OutlinedTextField(
                                value = value,
                                onValueChange = { input ->
                                    values = ArrayList(values).apply { set(field.ordinal, input) }
                                },
                                modifier = modifier,
                                label = { Text(field.label) },
                                enabled = !pending,
                                readOnly = !canEdit,
                                singleLine = true,
                                isError = error != null,
                                supportingText = error?.let { message -> { Text(message) } },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = field.keyboard,
                                    imeAction = if (field == Field.PHONE) ImeAction.Done else ImeAction.Next,
                                    capitalization = if (field.keyboard == KeyboardType.Text) {
                                        KeyboardCapitalization.Words
                                    } else KeyboardCapitalization.None
                                )
                            )
                        }
                    }
                }
            }
            if (!creating && canEdit) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(
                    onClick = {
                        focus.clearFocus()
                        confirmDelete = true
                    },
                    enabled = !pending
                ) {
                    Text("Eliminar empleado", color = if (pending) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else MaterialTheme.colorScheme.error)
                }
            }
        }
        if (canEdit) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SaveEmployeeButton(creating, pending) {
                focus.clearFocus()
                submitCount++
                if (Field.entries.none { validate(it, values[it.ordinal]) != null }) {
                    val clean = values.map(String::trim)
                    onSave(
                        employee.copy(
                            nombre = clean[Field.FIRST_NAME.ordinal],
                            apellido = clean[Field.LAST_NAME.ordinal],
                            puesto = clean[Field.POSITION.ordinal],
                            departamento = clean[Field.DEPARTMENT.ordinal],
                            salario = parseSalary(clean[Field.SALARY.ordinal]),
                            fechaIngreso = clean[Field.HIRE_DATE.ordinal],
                            correo = clean[Field.EMAIL.ordinal],
                            telefono = clean[Field.PHONE.ordinal]
                        )
                    )
                }
            }
        }
    }

    if (canEdit && showCalendar) {
        HireDatePicker(
            value = values[Field.HIRE_DATE.ordinal],
            onDismiss = { showCalendar = false },
            onSelect = { date ->
                values = ArrayList(values).apply { set(Field.HIRE_DATE.ordinal, date) }
                showCalendar = false
            }
        )
    }
    if (canEdit && confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("¿Eliminar empleado?") },
            text = {
                val description = employee.fullName.ifEmpty { "este empleado" }
                Text("Se eliminará el registro de $description. Esta acción es irreversible.")
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete(employee)
                }) {
                    Text("Eliminar", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

@Composable
private fun SaveEmployeeButton(creating: Boolean, pending: Boolean, onClick: () -> Unit) {
    Button(
        enabled = !pending,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            .heightIn(min = 52.dp),
        onClick = onClick
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pending) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                when {
                    pending -> "Sincronizando cambio…"
                    creating -> "Registrar empleado"
                    else -> "Guardar cambios"
                }
            )
        }
    }
}

@Composable
private fun HireDateField(
    value: String,
    error: String?,
    canEdit: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val date = dateInMillis(value)?.let { dateFormat("dd/MM/yyyy").format(Date(it)) }
    if (!canEdit) {
        OutlinedTextField(
            value = date.orEmpty(),
            onValueChange = {},
            label = { Text("Fecha de ingreso") },
            modifier = modifier,
            readOnly = true,
            singleLine = true
        )
        return
    }
    Column(modifier) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.extraSmall,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Fecha de ingreso", style = MaterialTheme.typography.labelLarge)
                    Text(
                        date ?: "Seleccionar fecha",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Icon(Icons.Outlined.DateRange, contentDescription = null)
            }
        }
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HireDatePicker(value: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = dateInMillis(value))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = picker.selectedDateMillis != null,
                onClick = {
                    picker.selectedDateMillis?.let { onSelect(dateFormat("yyyy-MM-dd").format(Date(it))) }
                }
            ) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    ) {
        DatePicker(state = picker, title = null)
    }
}

private fun dateFormat(pattern: String) = SimpleDateFormat(pattern, Locale.ROOT).apply {
    isLenient = false
    timeZone = TimeZone.getTimeZone("UTC")
}

private fun dateInMillis(value: String): Long? {
    if (!isoDatePattern.matches(value)) return null
    return runCatching { dateFormat("yyyy-MM-dd").parse(value)?.time }.getOrNull()
}
