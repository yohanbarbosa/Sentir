package com.sudo.sentir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.sudo.sentir.ui.solicitudes.SolicitudesScreen
import androidx.compose.runtime.getValue


import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sudo.sentir.ui.Personas.PersonasScreen
import com.sudo.sentir.ui.cierre.CierreScreen
import com.sudo.sentir.ui.detalleSolicitud.DetalleSolicitudScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sudo.sentir.ui.mapa.MapaEmergenciasScreen

import com.sudo.sentir.ui.navegacion.NavegacionScreen
import com.sudo.sentir.ui.solicitudes.SolicitudesViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                val nav = rememberNavController()
                val vm: SolicitudesViewModel = viewModel()
                val ui by vm.ui.collectAsState()

                val irA: (Int) -> Unit = { index ->
                    val ruta = when (index) {
                        0 -> "lista"
                        1 -> "mapa"
                        else -> null   // Navegación y Personas aún no tienen ruta propia
                    }
                    ruta?.let {
                        nav.navigate(it) {
                            popUpTo("lista")
                            launchSingleTop = true
                        }
                    }
                }

                NavHost(navController = nav, startDestination = "lista") {

                    composable("lista") {
                        SolicitudesScreen(
                            ui = ui,
                            onVerDetalle = { nav.navigate("detalle/$it") },
                            onReintentar = vm::cargar,
                            onTabSelected = irA
                        )
                    }

                    composable("mapa") {
                        MapaEmergenciasScreen(
                            lista = ui.lista,
                            onSolicitudClick = { nav.navigate("detalle/$it") },
                            onTabSelected = irA
                        )
                    }

                    composable("detalle/{codigo}") { entry ->
                        val codigo = entry.arguments?.getString("codigo")
                        val s = ui.lista.firstOrNull { it.codigo == codigo } ?: return@composable
                        DetalleSolicitudScreen(
                            s = s,
                            onBack = { nav.popBackStack() },
                            onTrazarRuta = {
                                vm.marcarEnProceso(s.codigo)
                                nav.navigate("navegacion/${s.codigo}")
                            }
                        )
                    }

                    composable("navegacion/{codigo}") { entry ->
                        val codigo = entry.arguments?.getString("codigo") ?: return@composable
                        val s = ui.lista.firstOrNull { it.codigo == codigo } ?: return@composable
                        NavegacionScreen(
                            s = s,
                            onArribo = {
                                vm.marcarEnProceso(codigo)        // PATCH estado → EN_PROCESO
                                nav.navigate("personas/$codigo")
                            },
                            onTabSelected = irA
                        )
                    }

                    composable("personas/{codigo}") { entry ->
                        val codigo = entry.arguments?.getString("codigo") ?: return@composable
                        val s = ui.lista.firstOrNull { it.codigo == codigo } ?: return@composable

                        LaunchedEffect(codigo) { vm.cargarPersonas(codigo) }

                        PersonasScreen(
                            codigoSolicitud = codigo,
                            personas = vm.personasDe(s),
                            cargando = vm.cargandoPersonas,
                            error = vm.errorPersonas,
                            ocupado = vm.ocupado,
                            onReintentar = { vm.cargarPersonas(codigo) },
                            onGuardar = { persona -> vm.guardar(codigo, persona) },
                            onFinalizar = {
                                vm.finalizar(codigo) {
                                    nav.navigate("cierre/$codigo") { popUpTo("lista") }
                                }
                            }
                        )
                    }

                    composable("cierre/{codigo}") { entry ->
                        val codigo = entry.arguments?.getString("codigo") ?: return@composable
                        val s = ui.lista.firstOrNull { it.codigo == codigo } ?: return@composable
                        CierreScreen(
                            codigoSolicitud = codigo,
                            personas = vm.personasDe(s),
                            minutos = vm.minutosRespuesta(codigo),
                            onVolver = {
                                nav.navigate("lista") { popUpTo("lista") { inclusive = true } }
                            }
                        )
                    }
                }
            }
        }
    }
}



