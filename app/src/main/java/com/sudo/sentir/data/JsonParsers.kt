package com.sudo.sentir.data


import com.sudo.sentir.ui.Personas.EstadoPersona
import com.sudo.sentir.ui.Personas.Persona
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Acepta un arreglo directo o envuelto en data / afectados / personas. */
private fun JsonElement.filas(): List<JsonObject> {
    val claves = listOf("data", "afectados", "personas")
    val arr: JsonArray? = when (this) {
        is JsonArray -> this
        is JsonObject -> claves.firstNotNullOfOrNull { this[it] as? JsonArray }
            ?: (this["data"] as? JsonObject)?.let { d ->
                claves.firstNotNullOfOrNull { d[it] as? JsonArray }
            }
        else -> null
    }
    return arr?.filterIsInstance<JsonObject>() ?: emptyList()
}

private fun JsonObject.texto(vararg claves: String): String? =
    claves.firstNotNullOfOrNull { k ->
        (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }

fun JsonElement.toPersonas(codigo: String): List<Persona> =
    filas().mapIndexed { i, o ->
        val estadoTxt = o.texto("estado", "estadoTriaje")
        val edadTxt = o.texto("edad")

        Persona(
            id = o.texto("id", "idAfectado") ?: "PER-${codigo.removePrefix("SOL-")}-${i + 1}",
            nombre = o.texto("nombre", "nombreCompleto") ?: "Persona #${i + 1}",
            edad = edadTxt
                ?.let { if (it.all(Char::isDigit)) "$it años" else it }
                ?: "Edad no registrada",
            detalle = o.texto("detalle", "descripcion") ?: "",
            estado = EstadoPersona.entries
                .firstOrNull { it.label.equals(estadoTxt, ignoreCase = true) }
                ?: EstadoPersona.HERIDA,
            observacion = o.texto("observacionTecnica", "observacion") ?: ""
        )
    }

/** Busca un número por nombre de campo, también dentro de objetos anidados. */
fun JsonElement.buscarNumero(vararg claves: String): Double? = when (this) {
    is JsonObject -> claves.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.doubleOrNull }
        ?: values.firstNotNullOfOrNull { it.buscarNumero(*claves) }
    is JsonArray -> firstNotNullOfOrNull { it.buscarNumero(*claves) }
    else -> null
}