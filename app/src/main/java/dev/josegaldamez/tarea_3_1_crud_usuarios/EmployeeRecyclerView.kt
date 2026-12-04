package dev.josegaldamez.tarea_3_1_crud_usuarios

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import dev.josegaldamez.tarea_3_1_crud_usuarios.ui.theme.Tarea_3_1_crud_usuariosTheme

@Composable
internal fun EmployeeRecyclerView(employees: List<Employee>, onEdit: (Employee) -> Unit, modifier: Modifier) {
    val currentOnEdit by rememberUpdatedState(onEdit)
    val adapter = remember { EmployeeAdapter { currentOnEdit(it) } }
    val density = LocalDensity.current
    AndroidView(
        modifier = modifier,
        factory = { context ->
            RecyclerView(context).apply {
                layoutManager = LinearLayoutManager(context)
                this.adapter = adapter
                clipToPadding = false
            }
        },
        update = { list ->
            with(density) {
                val gutter = 20.dp.roundToPx()
                list.setPadding(gutter, 0, gutter, 16.dp.roundToPx())
            }
            adapter.submitList(employees)
        }
    )
}

private class EmployeeAdapter(private val onEdit: (Employee) -> Unit) :
    ListAdapter<Employee, EmployeeAdapter.Holder>(EmployeeDiff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        return Holder(view, onEdit)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.employee = getItem(position)
    }

    class Holder(view: ComposeView, onEdit: (Employee) -> Unit) : RecyclerView.ViewHolder(view) {
        var employee by mutableStateOf<Employee?>(null)

        init {
            view.setContent {
                Tarea_3_1_crud_usuariosTheme {
                    employee?.let { EmployeeRow(it, onEdit) }
                }
            }
        }
    }

    private object EmployeeDiff : DiffUtil.ItemCallback<Employee>() {
        override fun areItemsTheSame(oldItem: Employee, newItem: Employee) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Employee, newItem: Employee) = oldItem == newItem
    }
}

@Composable
private fun EmployeeRow(employee: Employee, onEdit: (Employee) -> Unit) {
    val initials = listOf(employee.nombre, employee.apellido)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
    val description = listOf(employee.puesto, employee.departamento)
        .filter(String::isNotBlank).joinToString(" · ")

    Column {
        Row(
            modifier = Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Editar empleado") { onEdit(employee) }
                .heightIn(min = 76.dp)
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                    Text(initials, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    employee.fullName.ifEmpty { "Empleado sin nombre" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (description.isNotEmpty()) {
                    Text(
                        description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
