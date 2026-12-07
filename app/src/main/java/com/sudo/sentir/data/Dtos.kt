package com.sudo.sentir.data

import com.sudo.sentir.ui.solicitudes.Prioridad
import com.sudo.sentir.ui.solicitudes.Solicitud
import com.sudo.sentir.ui.Personas.EstadoPersona
import com.sudo.sentir.ui.Personas.Persona
import kotlinx.serialization.Serializable

@Serializable
data class CoordenadasDto(val latitud: Double, val longitud: Double)

@Serializable
data class SolicitudDto(
    val id: String,
    val tipo: String? = null,
    val tipoEmergencia: String? = null,
    val subtipo: String? = null,
    val descripcion: String = "",
    val direccion: String = "",
    val sector: String? = null,
    val coordenadas: CoordenadasDto? = null,
    val personas: Int? = null,
    val cantidadPersonas: Int? = null,
    val estado: String = "PENDIENTE",
    val prioridad: String = "MEDIA"
)

@Serializable
data class ResumenPrioridadesDto(
    val critica: Int = 0,
    val alta: Int = 0,
    val media: Int = 0
)

@Serializable
data class ListaSolicitudesResponse(
    val ok: Boolean = true,
    val total: Int = 0,
    val resumenPrioridades: ResumenPrioridadesDto = ResumenPrioridadesDto(),
    val data: List<SolicitudDto> = emptyList()
)

// Cuerpos de las peticiones
@Serializable data class CambioEstadoDto(val estado: String)          // PENDIENTE | EN_PROCESO | ATENDIDA
@Serializable data class CambioPrioridadDto(val prioridad: String)    // CRITICA | ALTA | MEDIA
@Serializable data class EstadoAfectadoDto(
    val estado: String,                                               // Herida | Estable | Evacuada | Atendida
    val observacionTecnica: String? = null
)

@Serializable
data class AfectadoDto(
    val id: String,
    val nombre: String? = null,
    val alias: String? = null,
    val genero: String? = null,
    val edadAprox: Int? = null,
    val estado: String = "Herida",
    val observacion: String? = null,
    val observacionTecnica: String? = null
)

@Serializable
data class ListaAfectadosResponse(
    val ok: Boolean = true,
    val total: Int = 0,
    val data: List<AfectadoDto> = emptyList()
)

fun AfectadoDto.toModel() = Persona(
    id = id,
    nombre = nombre ?: alias ?: "Persona",
    detalle = genero ?: "",
    edad = edadAprox?.let { "$it años" } ?: "Edad no registrada",
    estado = EstadoPersona.entries
        .firstOrNull { it.label.equals(estado, ignoreCase = true) }
        ?: EstadoPersona.HERIDA,
    observacion = observacionTecnica ?: observacion ?: ""
)


// De la API a tu modelo
fun SolicitudDto.toModel() = Solicitud(
    codigo = id,
    tipo = tipoEmergencia ?: tipo ?: "Emergencia",
    direccion = direccion,
    personas = cantidadPersonas ?: personas ?: 0,
    prioridad = when (prioridad.uppercase()) {
        "CRITICA" -> Prioridad.CRITICA
        "ALTA" -> Prioridad.ALTA
        else -> Prioridad.MEDIA
    },
    estado = when (estado.uppercase()) {
        "PENDIENTE" -> "Pendiente"
        "EN_PROCESO" -> "En Proceso"
        "ATENDIDA" -> "Atendida"
        else -> estado
    },
    descripcion = descripcion,
    coordenadas = coordenadas?.let { "${it.latitud}, ${it.longitud}" } ?: "",
    subtipo = subtipo ?: "",
    sector = sector ?: ""
)