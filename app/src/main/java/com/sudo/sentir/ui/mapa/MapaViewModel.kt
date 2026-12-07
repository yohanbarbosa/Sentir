package com.sudo.sentir.ui.mapa

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.maps.model.LatLng
import com.sudo.sentir.data.ApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ZonaRiesgo(val nombre: String, val tipoRiesgo: String, val poligono: List<LatLng>)

data class PuntoAtencion(
    val id: String,
    val nombre: String,
    val distancia: String,
    val posicion: LatLng
)

data class MapaUi(
    val zonas: List<ZonaRiesgo> = emptyList(),
    val puntos: List<PuntoAtencion> = emptyList(),
    val error: String? = null
)

class MapaViewModel : ViewModel() {

    private val _ui = MutableStateFlow(MapaUi())
    val ui: StateFlow<MapaUi> = _ui

    init { cargar() }

    fun cargar() {
        viewModelScope.launch {
            _ui.update { it.copy(error = null) }
            try {
                val zonas = ApiClient.api.zonasRiesgo().aZonas()
                _ui.update { it.copy(zonas = zonas) }
                val puntos = ApiClient.api.puntosAtencion().aPuntos()
                _ui.update { it.copy(puntos = puntos) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("API", "Error cargando datos del mapa", e)
                _ui.update { it.copy(error = "No se pudo cargar la información del mapa") }
            }
        }
    }
}

// ---------- Lectura del JSON ----------
private fun JsonElement.filas() = jsonObject["data"]!!.jsonArray.map { it.jsonObject }

private fun JsonObject.texto(clave: String) = this[clave]?.jsonPrimitive?.content.orEmpty()

private fun JsonObject.aLatLng() = LatLng(
    this["lat"]!!.jsonPrimitive.doubleOrNull!!,
    this["lng"]!!.jsonPrimitive.doubleOrNull!!
)

private fun JsonElement.aZonas() = filas().map { o ->
    ZonaRiesgo(
        nombre = o.texto("nombre"),
        tipoRiesgo = o.texto("tipoRiesgo"),
        poligono = o["poligonoGoogleMaps"]!!.jsonArray.map { it.jsonObject.aLatLng() }
    )
}.filter { it.poligono.size >= 3 }

private fun JsonElement.aPuntos() = filas().map { o ->
    PuntoAtencion(
        id = o.texto("id"),
        nombre = o.texto("nombre"),
        distancia = o.texto("distanciaAprox"),
        posicion = o["coordenadas"]!!.jsonObject.aLatLng()
    )
}