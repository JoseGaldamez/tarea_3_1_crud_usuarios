package dev.josegaldamez.tarea_3_1_crud_usuarios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal enum class DatabaseConnection { CONNECTING, CONNECTED, DISCONNECTED }

internal class EmployeesViewModel : ViewModel() {
    private val database = FirebaseDatabase.getInstance()
    private val employeesRef = database.getReference("empleados")
    private val connectionRef = database.getReference(".info/connected")
    private val messages = Channel<String>(Channel.BUFFERED)
    val notices = messages.receiveAsFlow()

    var employees by mutableStateOf<List<Employee>?>(null)
        private set
    var connection by mutableStateOf(DatabaseConnection.CONNECTING)
        private set
    var readError by mutableStateOf<String?>(null)
        private set
    var editor by mutableStateOf<Employee?>(null)
        private set
    var pending by mutableStateOf(false)
        private set

    private val employeesListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            employees = snapshot.children.mapNotNull(Employee::fromSnapshot)
                .sortedBy { it.fullName.searchText() }
            readError = null
        }

        override fun onCancelled(error: DatabaseError) {
            employees = null
            readError = if (error.code == DatabaseError.PERMISSION_DENIED) {
                "Firebase denegó el acceso. Revisa los permisos del directorio."
            } else {
                "Ocurrió un error al cargar el directorio. Intenta de nuevo."
            }
        }
    }

    private val connectionListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            if (snapshot.value == true) {
                connection = DatabaseConnection.CONNECTED
            } else if (connection != DatabaseConnection.CONNECTING) {
                connection = DatabaseConnection.DISCONNECTED
            }
        }

        override fun onCancelled(error: DatabaseError) {
            connection = DatabaseConnection.DISCONNECTED
        }
    }

    init {
        connectionRef.addValueEventListener(connectionListener)
        employeesRef.addValueEventListener(employeesListener)
        viewModelScope.launch {
            delay(5_000)
            if (connection == DatabaseConnection.CONNECTING) {
                connection = DatabaseConnection.DISCONNECTED
            }
        }
    }

    fun retryLoading() {
        readError = null
        employeesRef.removeEventListener(employeesListener)
        employeesRef.addValueEventListener(employeesListener)
    }

    fun openEditor(employee: Employee = Employee()) {
        if (pending) {
            notify("Hay un cambio pendiente de sincronizar con Firebase.")
        } else {
            editor = employee
        }
    }

    fun closeEditor() {
        editor = null
    }

    fun save(employee: Employee) {
        if (!canWrite(employee.id)) return
        val creating = employee.id.isEmpty()
        val ref = if (creating) employeesRef.push() else employeesRef.child(employee.id)
        val data = employee.copy(id = requireNotNull(ref.key)).databaseValues()
        pending = true
        val completion = completeWrite(if (creating) "Empleado registrado." else "Cambios guardados.")
        if (creating) {
            ref.setValue(data, completion)
        } else {
            ref.updateChildren(data, completion)
        }
    }

    fun delete(employee: Employee) {
        if (!canWrite(employee.id)) return
        pending = true
        employeesRef.child(employee.id).removeValue(completeWrite("Empleado eliminado."))
    }

    private fun canWrite(id: String): Boolean {
        if (pending) return false
        if (connection != DatabaseConnection.CONNECTED) {
            notify(
                if (connection == DatabaseConnection.CONNECTING) "Conectando con Firebase. Intenta en unos segundos."
                else "Sin conexión con Firebase. Vuelve a intentarlo cuando se restablezca."
            )
            return false
        }
        if (id.isNotEmpty() && employees?.none { it.id == id } == true) {
            notify("Este empleado ya no está en el directorio.")
            closeEditor()
            return false
        }
        return true
    }

    private fun completeWrite(success: String) = DatabaseReference.CompletionListener { error, _ ->
        pending = false
        if (error == null) {
            closeEditor()
            notify(success)
        } else {
            notify(
                if (error.code == DatabaseError.PERMISSION_DENIED) {
                    "Firebase denegó el cambio. Revisa los permisos del directorio."
                } else {
                    "Ocurrió un error al sincronizar el cambio. Intenta de nuevo."
                }
            )
        }
    }

    private fun notify(message: String) {
        messages.trySend(message)
    }

    override fun onCleared() {
        employeesRef.removeEventListener(employeesListener)
        connectionRef.removeEventListener(connectionListener)
        messages.close()
    }
}
