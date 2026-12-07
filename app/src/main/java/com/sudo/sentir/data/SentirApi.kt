package com.sudo.sentir.data

import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.*

interface SentirApi {

    @GET("api/v1/solicitudes")
    suspend fun solicitudes(
        @Query("estado") estado: String? = null,
        @Query("prioridad") prioridad: String? = null
    ): ListaSolicitudesResponse

    @PATCH("api/v1/solicitudes/{id}/estado")
    suspend fun cambiarEstado(
        @Path("id") id: String,
        @Body body: CambioEstadoDto
    ): Response<Unit>

    @PATCH("api/v1/solicitudes/{id}/prioridad")
    suspend fun cambiarPrioridad(
        @Path("id") id: String,
        @Body body: CambioPrioridadDto
    ): Response<Unit>

    @PUT("api/v1/afectados/{id}/estado")
    suspend fun guardarEstadoAfectado(
        @Path("id") id: String,
        @Body body: EstadoAfectadoDto
    ): Response<Unit>

    // --- Respuesta sin documentar: JsonElement hasta conocer su forma ---
    @GET("api/v1/solicitudes/{id}")
    suspend fun detalle(@Path("id") id: String): JsonElement

    @GET("api/v1/solicitudes/{id}/afectados")
    suspend fun afectados(@Path("id") id: String): ListaAfectadosResponse

    @POST("api/v1/solicitudes/{id}/cierre")
    suspend fun cerrar(@Path("id") id: String): JsonElement

    @GET("api/v1/geo/zonas-riesgo")
    suspend fun zonasRiesgo(): JsonElement

    @GET("api/v1/geo/puntos-atencion")
    suspend fun puntosAtencion(): JsonElement

    @GET("api/v1/geo/ruta-google-maps/{id}")
    suspend fun ruta(
        @Path("id") id: String,
        @Query("origenLat") lat: Double,
        @Query("origenLng") lng: Double
    ): JsonElement
}