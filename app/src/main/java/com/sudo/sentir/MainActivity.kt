package com.sudo.sentir

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import com.sudo.sentir.ui.solicitudes.SolicitudesScreen
import androidx.compose.runtime.getValue


import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sudo.sentir.ui.Personas.PersonasScreen
import com.sudo.sentir.ui.cierre.CierreScreen
import com.sudo.sentir.ui.comun.SinSolicitudScreen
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

                // Menú inferior: 0 Solicitudes, 1 Mapa, 2 Navegación, 3 Personas
                val irA: (Int) -> Unit = { index ->
                    val ruta = listOf("lista", "mapa", "navegacion", "personas")[index]
                    nav.navigate(ruta) {
                        popUpTo("lista")
                        launchSingleTop = true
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
                                irA(2)
                            }
                        )
                    }

                    composable("navegacion") {
                        val s = ui.lista.firstOrNull { it.codigo == vm.solicitudActiva }
                        if (s == null) {
                            SinSolicitudScreen(
                                titulo = "🧭 Navegación",
                                tab = 2,
                                onVerSolicitudes = { irA(0) },
                                onTabSelected = irA
                            )
                        } else {
                            NavegacionScreen(
                                s = s,
                                onArribo = { irA(3) },
                                onTabSelected = irA
                            )
                        }
                    }

                    composable("personas") {
                        val s = ui.lista.firstOrNull { it.codigo == vm.solicitudActiva }
                        if (s == null) {
                            SinSolicitudScreen(
                                titulo = "👤 Registro de Afectados",
                                tab = 3,
                                onVerSolicitudes = { irA(0) },
                                onTabSelected = irA
                            )
                        } else {
                            val codigo = s.codigo
                            LaunchedEffect(codigo) { vm.cargarPersonas(codigo) }

                            // key: al cambiar de solicitud se reinicia la persona seleccionada
                            key(codigo) {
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
                                    },
                                    onTabSelected = irA
                                )
                            }
                        }
                    }

                    composable("cierre/{codigo}") { entry ->
                        val codigo = entry.arguments?.getString("codigo") ?: return@composable
                        CierreScreen(
                            codigoSolicitud = codigo,
                            personas = vm.personasDe(codigo),
                            minutos = vm.minutosRespuesta(codigo),
                            onVolver = {
                                vm.terminarSolicitudActiva()
                                vm.cargar()   // al salir ya se puede refrescar: la atendida deja de listarse
                                nav.navigate("lista") { popUpTo("lista") { inclusive = true } }
                            },
                            onTabSelected = irA
                        )
                    }
                }
            }
        }
    }
}



