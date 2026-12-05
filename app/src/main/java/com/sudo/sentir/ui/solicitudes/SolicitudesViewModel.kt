package com.sudo.sentir.ui.solicitudes

import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
                _ui.update {
                    it.copy(
                        lista = r.data.map { d -> d.toModel() },
                        resumen = r.resumenPrioridades,
                        cargando = false
                    )
                }
            } catch (e: Exception) {
                Log.e("API", "Error cargando solicitudes", e)
                _ui.update { it.copy(cargando = false, error = "No se pudieron cargar las solicitudes") }
            }
        }
    }

    fun marcarArribo(id: String) {
        viewModelScope.launch {
            try {
                val resp = ApiClient.api.cambiarEstado(id, CambioEstadoDto("EN_PROCESO"))
                if (resp.isSuccessful) cargar()
                else Log.e("API", "cambiarEstado falló: HTTP ${resp.code()}")
            } catch (e: Exception) {
                Log.e("API", "Error cambiando estado", e)
            }
        }
    }

    // ---------- Personas (por ahora locales) ----------
    private val personasPorSolicitud = mutableStateMapOf<String, SnapshotStateList<Persona>>()
    private val inicios = mutableMapOf<String, Long>()

    /** Crea la lista la primera vez (según s.personas) y la reutiliza después. */
    fun personasDe(s: Solicitud): SnapshotStateList<Persona> =
        personasPorSolicitud.getOrPut(s.codigo) {
            inicios[s.codigo] = System.currentTimeMillis()   // inicia el cronómetro
            List(s.personas) { i ->
                Persona(i + 1, "Persona #${i + 1}", "Edad no registrada", EstadoPersona.HERIDA)
            }.toMutableStateList()
        }

    fun guardar(codigo: String, persona: Persona) {
        val lista = personasPorSolicitud[codigo] ?: return
        val idx = lista.indexOfFirst { it.id == persona.id }
        if (idx >= 0) lista[idx] = persona
    }

    /** true cuando ya nadie está en estado Herida. */
    fun asistenciaCompleta(codigo: String): Boolean =
        personasPorSolicitud[codigo]?.none { it.estado == EstadoPersona.HERIDA } ?: false

    fun minutosRespuesta(codigo: String): Int {
        val inicio = inicios[codigo] ?: return 0
        return ((System.currentTimeMillis() - inicio) / 60_000).toInt().coerceAtLeast(1)
    }
}