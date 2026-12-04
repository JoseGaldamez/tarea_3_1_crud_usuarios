package dev.josegaldamez.tarea_3_1_crud_usuarios

import com.google.firebase.database.DataSnapshot
import java.text.Normalizer
import java.util.Locale

internal data class Employee(
    val id: String = "",
    val nombre: String = "",
    val apellido: String = "",
    val puesto: String = "",
    val departamento: String = "",
    val correo: String = "",
    val telefono: String = "",
    val salario: Double? = null,
    val fechaIngreso: String = "",
    val uid: String = ""
) {
    val fullName: String
        get() = "$nombre $apellido".trim()

    fun databaseValues(): Map<String, Any?> = mapOf(
        "id" to id,
        "nombre" to nombre,
        "apellido" to apellido,
        "puesto" to puesto,
        "departamento" to departamento,
        "correo" to correo,
        "telefono" to telefono,
        "salario" to salario,
        "fechaIngreso" to fechaIngreso,
        "uid" to uid
    )

    companion object {
        fun fromSnapshot(snapshot: DataSnapshot): Employee? {
            val id = snapshot.key ?: return null
            val fields = snapshot.value as? Map<*, *> ?: return null
            return Employee(
                id = id,
                nombre = fields["nombre"] as? String ?: "",
                apellido = fields["apellido"] as? String ?: "",
                puesto = fields["puesto"] as? String ?: "",
                departamento = fields["departamento"] as? String ?: "",
                correo = fields["correo"] as? String ?: "",
                telefono = fields["telefono"]?.toString().orEmpty(),
                salario = when (val value = fields["salario"]) {
                    is Number -> value.toDouble()
                    is String -> value.replace(',', '.').toDoubleOrNull()
                    else -> null
                },
                fechaIngreso = fields["fechaIngreso"] as? String ?: "",
                uid = fields["uid"] as? String ?: ""
            )
        }
    }
}

private val accentMarks = Regex("\\p{M}+")

internal fun String.searchText(): String =
    Normalizer.normalize(trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accentMarks, "")
