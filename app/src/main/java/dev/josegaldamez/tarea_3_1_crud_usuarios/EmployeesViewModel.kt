package dev.josegaldamez.tarea_3_1_crud_usuarios

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.crashlytics.FirebaseCrashlytics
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
    private val auth = FirebaseAuth.getInstance()
    private val crashlytics = FirebaseCrashlytics.getInstance()
    private val database = FirebaseDatabase.getInstance()
    private val employeesRef = database.getReference("empleados")
    private val connectionRef = database.getReference(".info/connected")
    private val messages = Channel<String>(Channel.BUFFERED)
    private val authListener = FirebaseAuth.AuthStateListener { applySession(it.currentUser?.uid) }
    private var employeesListener: ValueEventListener? = null
    private var sessionVersion = 0
    private var closingSession = false
    val notices = messages.receiveAsFlow()

    var sessionUid by mutableStateOf<String?>(null)
        private set
    var authBusy by mutableStateOf(false)
        private set
    var authError by mutableStateOf<String?>(null)
        private set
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

    private val connectionListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            if (sessionUid == null) return
            if (snapshot.value == true) {
                connection = DatabaseConnection.CONNECTED
                PushRegistration.register()
            } else if (connection != DatabaseConnection.CONNECTING) {
                connection = DatabaseConnection.DISCONNECTED
            }
        }

        override fun onCancelled(error: DatabaseError) {
            if (sessionUid != null) connection = DatabaseConnection.DISCONNECTED
        }
    }

    init {
        auth.addAuthStateListener(authListener)
    }

    fun authenticate(email: String, password: String, registering: Boolean) {
        if (authBusy || sessionUid != null) return
        authBusy = true
        authError = null
        val attempt = if (registering) auth.createUserWithEmailAndPassword(email, password)
            else auth.signInWithEmailAndPassword(email, password)
        attempt.addOnCompleteListener { task ->
            authBusy = false
            if (!task.isSuccessful) authError = authenticationMessage(task.exception, registering)
        }
    }

    fun clearAuthError() {
        authError = null
    }

    fun signOut() {
        val uid = sessionUid ?: return
        if (authBusy) return
        val version = sessionVersion
        authBusy = true
        closingSession = true
        PushRegistration.unregister(uid) { finishSignOut(version) }
        viewModelScope.launch {
            delay(2_000)
            finishSignOut(version)
        }
    }

    private fun finishSignOut(version: Int) {
        if (!closingSession || version != sessionVersion) return
        closingSession = false
        auth.signOut()
        applySession(null)
        database.purgeOutstandingWrites()
        authBusy = false
    }

    private fun applySession(uid: String?) {
        if (uid == sessionUid) return
        val version = ++sessionVersion
        employeesListener?.let(employeesRef::removeEventListener)
        employeesListener = null
        connectionRef.removeEventListener(connectionListener)
        sessionUid = uid
        employees = null
        editor = null
        pending = false
        readError = null
        connection = DatabaseConnection.CONNECTING
        while (messages.tryReceive().isSuccess) Unit
        crashlytics.setUserId(uid.orEmpty())

        if (uid == null) {
            closingSession = false
            authBusy = false
            crashlytics.log("Sesión cerrada")
            PushRegistration.onSignedOut()
            return
        }

        crashlytics.log("Sesión iniciada")
        PushRegistration.register()
        retryLoading()
        connectionRef.addValueEventListener(connectionListener)
        viewModelScope.launch {
            delay(5_000)
            if (isCurrentSession(version) && connection == DatabaseConnection.CONNECTING) {
                connection = DatabaseConnection.DISCONNECTED
            }
        }
    }

    fun retryLoading() {
        if (sessionUid == null || closingSession) return
        readError = null
        employeesListener?.let(employeesRef::removeEventListener)
        val version = sessionVersion
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isCurrentSession(version) || employeesListener !== this) return
                employees = snapshot.children.mapNotNull(Employee::fromSnapshot)
                    .sortedBy { it.fullName.searchText() }
                readError = null
            }

            override fun onCancelled(error: DatabaseError) {
                if (!isCurrentSession(version) || employeesListener !== this) return
                employees = null
                readError = if (error.code == DatabaseError.PERMISSION_DENIED) {
                    "Firebase denegó el acceso al directorio."
                } else {
                    reportDatabaseError("lectura", error.code)
                    "Ocurrió un error al cargar el directorio. Intenta de nuevo."
                }
            }
        }
        employeesListener = listener
        employeesRef.addValueEventListener(listener)
    }

    fun openEditor(employee: Employee = Employee()) {
        if (sessionUid == null || closingSession) return
        if (pending) {
            notify("Hay un cambio pendiente de sincronizar con Firebase.")
        } else {
            editor = employee
        }
    }

    fun closeEditor() {
        editor = null
    }

    fun canEdit(employee: Employee): Boolean =
        sessionUid != null && (employee.id.isEmpty() || employee.uid == sessionUid)

    fun save(employee: Employee) {
        val uid = sessionUid ?: return
        if (!canWrite(employee)) return
        val creating = employee.id.isEmpty()
        val ref = if (creating) employeesRef.push() else employeesRef.child(employee.id)
        val data = employee.copy(id = requireNotNull(ref.key), uid = uid).databaseValues()
        pending = true
        val completion = completeWrite(if (creating) "Empleado registrado." else "Cambios guardados.")
        if (creating) {
            ref.setValue(data, completion)
        } else {
            ref.updateChildren(data, completion)
        }
    }

    fun delete(employee: Employee) {
        if (employee.id.isEmpty() || !canWrite(employee)) return
        pending = true
        employeesRef.child(employee.id).removeValue(completeWrite("Empleado eliminado."))
    }

    private fun canWrite(employee: Employee): Boolean {
        if (sessionUid == null || auth.currentUser?.uid != sessionUid || pending || closingSession) return false
        if (!canEdit(employee)) {
            notify("Solo el propietario puede modificar esta ficha.")
            return false
        }
        if (connection != DatabaseConnection.CONNECTED) {
            notify(
                if (connection == DatabaseConnection.CONNECTING) "Conectando con Firebase. Intenta en unos segundos."
                else "Sin conexión con Firebase. Vuelve a intentarlo cuando se restablezca."
            )
            return false
        }
        if (employee.id.isNotEmpty() && employees?.none { it.id == employee.id } == true) {
            notify("Este empleado ya no está en el directorio.")
            closeEditor()
            return false
        }
        return true
    }

    private fun completeWrite(success: String): DatabaseReference.CompletionListener {
        val version = sessionVersion
        return DatabaseReference.CompletionListener { error, _ ->
            if (!isCurrentSession(version)) return@CompletionListener
            pending = false
            if (error == null) {
                closeEditor()
                notify(success)
            } else if (error.code == DatabaseError.PERMISSION_DENIED) {
                notify("Firebase denegó el cambio. Solo el propietario puede modificar la ficha.")
            } else {
                reportDatabaseError("escritura", error.code)
                notify("Ocurrió un error al sincronizar el cambio. Intenta de nuevo.")
            }
        }
    }

    private fun isCurrentSession(version: Int) =
        version == sessionVersion && sessionUid != null && auth.currentUser?.uid == sessionUid

    private fun reportDatabaseError(operation: String, code: Int) {
        crashlytics.log("Directorio: error de $operation ($code)")
        crashlytics.recordException(IllegalStateException("Directorio: error de $operation ($code)"))
    }

    private fun notify(message: String) {
        messages.trySend(message)
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authListener)
        employeesListener?.let(employeesRef::removeEventListener)
        connectionRef.removeEventListener(connectionListener)
        messages.close()
    }
}

private fun authenticationMessage(error: Exception?, registering: Boolean): String = when {
    error is FirebaseNetworkException -> "Sin conexión. Revisa internet e intenta de nuevo."
    error is FirebaseTooManyRequestsException -> "Hay demasiados intentos. Vuelve a intentarlo más tarde."
    (error as? FirebaseAuthException)?.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
        "El acceso por correo y contraseña debe estar habilitado en Firebase."
    error is FirebaseAuthException && error.errorCode == "ERROR_WEAK_PASSWORD" ->
        "La contraseña no cumple los requisitos de seguridad del proyecto."
    registering -> "No se pudo crear la cuenta. Si ya tienes una, inicia sesión."
    else -> "No se pudo iniciar sesión. Revisa el correo y la contraseña."
}
