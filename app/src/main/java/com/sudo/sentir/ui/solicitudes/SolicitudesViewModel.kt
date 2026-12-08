package com.sudo.sentir.ui.solicitudes

import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sudo.sentir.data.EstadoAfectadoDto
import com.sudo.sentir.data.buscarNumero
import com.sudo.sentir.data.toPersonas


import com.sudo.sentir.data.ApiClient
import com.sudo.sentir.data.CambioEstadoDto
import com.sudo.sentir.data.ResumenPrioridadesDto
import com.sudo.sentir.data.toModel
import com.sudo.sentir.ui.Personas.EstadoPersona
import com.sudo.sentir.ui.Personas.Persona
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


data class SolicitudesUi(
    val lista: List<Solicitud> = emptyList(),
    val resumen: ResumenPrioridadesDto = ResumenPrioridadesDto(),
    val cargando: Boolean = false,
    val error: String? = null
)

class SolicitudesViewModel : ViewModel() {

    // ---------- Solicitudes desde la API ----------
    private val _ui = MutableStateFlow(SolicitudesUi())
    val ui: StateFlow<SolicitudesUi> = _ui

    init { cargar() }   // debe ir después de declarar _ui

    fun cargar() {
        viewModelScope.launch {
            _ui.update { it.copy(cargando = true, error = null) }
            try {
                val r = ApiClient.api.solicitudes()
                val activas = r.data
                    .map { d -> d.toModel() }
                    .filterNot { it.esAtendida() }

                _ui.update {
                    it.copy(
                        lista = activas,
                        resumen = activas.toResumen(r.resumenPrioridades),
                        cargando = false
                    )
                }
            } catch (e: Exception) {
                Log.e("API", "Error cargando solicitudes", e)
                _ui.update { it.copy(cargando = false, error = "No se pudieron cargar las solicitudes") }
            }
        }
    }

    /** Código de la solicitud que se está atendiendo; null si no hay ninguna. */
    var solicitudActiva by mutableStateOf<String?>(null); private set

    fun marcarEnProceso(id: String) {
        val actual = _ui.value.lista.firstOrNull { it.codigo == id } ?: return
        if (actual.estado == "Atendida") return    // una atendida no se vuelve a abrir
        solicitudActiva = id
        inicios.getOrPut(id) { System.currentTimeMillis() }
        if (actual.estado != "Pendiente") return   // ya está en proceso o atendida

        // Cambio inmediato en la UI
        _ui.update { st ->
            st.copy(lista = st.lista.map {
                if (it.codigo == id) it.copy(estado = "En Proceso") else it
            })
        }

        viewModelScope.launch {
            try {
                val resp = ApiClient.api.cambiarEstado(id, CambioEstadoDto("EN_PROCESO"))
                if (!resp.isSuccessful) {
                    Log.e("API", "cambiarEstado falló: HTTP ${resp.code()}")
                    cargar()   // si el servidor lo rechazó, se vuelve a los datos reales
                }
            } catch (e: Exception) {
                Log.e("API", "Error cambiando estado", e)
                cargar()
            }
        }
    }

    // ---------- Personas ----------
    private val personasPorSolicitud = mutableMapOf<String, SnapshotStateList<Persona>>()
    private val inicios = mutableMapOf<String, Long>()
    private val minutosCierre = mutableMapOf<String, Int>()

    var cargandoPersonas by mutableStateOf(false); private set
    var ocupado by mutableStateOf(false); private set
    var errorPersonas by mutableStateOf<String?>(null); private set

    /** Devuelve la lista (vacía hasta que llegue de la API). */
    fun personasDe(codigo: String): SnapshotStateList<Persona> =
        personasPorSolicitud.getOrPut(codigo) { mutableStateListOf() }

    fun personasDe(s: Solicitud) = personasDe(s.codigo)

    fun cargarPersonas(codigo: String) {
        val lista = personasPorSolicitud.getOrPut(codigo) { mutableStateListOf() }
        if (lista.isNotEmpty() || cargandoPersonas) return   // ya cargadas: conserva lo editado
        inicios.getOrPut(codigo) { System.currentTimeMillis() }

        viewModelScope.launch {
            cargandoPersonas = true
            errorPersonas = null
            try {
                val r = ApiClient.api.afectados(codigo)
                Log.d("API", "afectados($codigo): ${r.total} personas")
                val nuevas = r.data
                    .map { it.toModel() }
                    .sortedBy { it.nombre.filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE }
                if (nuevas.isEmpty()) errorPersonas = "La solicitud no tiene personas registradas"
                lista.addAll(nuevas)
            } catch (e: Exception) {
                Log.e("API", "Error cargando afectados", e)
                errorPersonas = "No se pudieron cargar las personas"
            } finally {
                cargandoPersonas = false
            }
        }
    }

    fun guardar(codigo: String, persona: Persona) {
        val lista = personasPorSolicitud[codigo] ?: return
        val idx = lista.indexOfFirst { it.id == persona.id }
        if (idx < 0) return
        val anterior = lista[idx]
        lista[idx] = persona                      // se ve al instante

        viewModelScope.launch {
            ocupado = true
            errorPersonas = null
            try {
                val resp = ApiClient.api.guardarEstadoAfectado(
                    persona.id,
                    EstadoAfectadoDto(persona.estado.label, persona.observacion.ifBlank { null })
                )
                if (!resp.isSuccessful) error("HTTP ${resp.code()}")
            } catch (e: Exception) {
                Log.e("API", "Error guardando afectado", e)
                val i = lista.indexOfFirst { it.id == persona.id }
                if (i >= 0) lista[i] = anterior   // se revierte: el servidor no lo confirmó
                errorPersonas = "No se pudo guardar el estado de ${persona.nombre}"
            } finally {
                ocupado = false
            }
        }
    }

    /** Cierra la solicitud en el backend (queda ATENDIDA) y navega solo si salió bien. */
    fun finalizar(codigo: String, onListo: () -> Unit) {
        viewModelScope.launch {
            ocupado = true
            errorPersonas = null
            try {
                val json = ApiClient.api.cerrar(codigo)
                Log.d("API", "cierre($codigo): $json")
                json.buscarNumero("tiempoRespuestaMinutos", "tiempoTotalMinutos", "tiempoTotal", "minutos")
                    ?.let { minutosCierre[codigo] = it.toInt() }

                // Se refleja el cambio sin recargar: el servidor puede dejar de listar las atendidas
                _ui.update { st ->
                    st.copy(lista = st.lista.map {
                        if (it.codigo == codigo) it.copy(estado = "Atendida") else it
                    })
                }
                onListo()
            } catch (e: Exception) {
                Log.e("API", "Error cerrando solicitud", e)
                errorPersonas = "No se pudo finalizar la solicitud"
            } finally {
                ocupado = false
            }
        }
    }
    fun minutosRespuesta(codigo: String): Int {
        minutosCierre[codigo]?.let { return it }        // el calculado por el servidor
        val inicio = inicios[codigo] ?: return 0        // respaldo local
        return ((System.currentTimeMillis() - inicio) / 60_000).toInt().coerceAtLeast(1)
    }

    private fun Solicitud.esAtendida() =
        estado.equals("Atendida", ignoreCase = true)

    private fun List<Solicitud>.toResumen(base: ResumenPrioridadesDto) = base.copy(
        critica = count { it.prioridad == Prioridad.CRITICA },
        alta = count { it.prioridad == Prioridad.ALTA },
        media = count { it.prioridad == Prioridad.MEDIA }
    )

    fun terminarSolicitudActiva() { solicitudActiva = null }
}