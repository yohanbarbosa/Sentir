package com.sudo.sentir.ui.navegacion


import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.*
import com.sudo.sentir.ui.mapaScreen.latLng
import com.sudo.sentir.ui.solicitudes.BarraNavegacion
import com.sudo.sentir.ui.solicitudes.Solicitud
import com.sudo.sentir.ui.solicitudes.Texto
import com.sudo.sentir.ui.solicitudes.TextoSuave
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val Azul = Color(0xFF2563EB)
private val Verde = Color(0xFF16A34A)
// Mientras pruebas fuera de Ocaña, se usa este punto como origen
private val OrigenRespaldo = LatLng(8.2340, -73.3565)

@Composable
fun NavegacionScreen(
    s: Solicitud,
    onArribo: () -> Unit,
    onTabSelected: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val cliente = remember { LocationServices.getFusedLocationProviderClient(context) }
    val destino = remember(s) { s.latLng() }

    var tienePermiso by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    val lanzador = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        tienePermiso = it
    }
    var origen by remember { mutableStateOf<LatLng?>(null) }
    var ruta by remember { mutableStateOf<Ruta?>(null) }
    var fallo by remember { mutableStateOf(false) }
    var mapaListo by remember { mutableStateOf(false) }
    val camara = rememberCameraPositionState()

    LaunchedEffect(Unit) {
        if (!tienePermiso) lanzador.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    // 1) Origen: ubicación real o respaldo
    LaunchedEffect(tienePermiso) {
        if (!tienePermiso) { origen = OrigenRespaldo; return@LaunchedEffect }
        try {
            cliente.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { loc ->
                    origen = loc?.let { LatLng(it.latitude, it.longitude) } ?: OrigenRespaldo
                }
                .addOnFailureListener { origen = OrigenRespaldo }
        } catch (e: SecurityException) {
            origen = OrigenRespaldo
        }
    }

    // 2) Ruta: se pide cuando ya hay origen y destino
    LaunchedEffect(origen, destino) {
        val o = origen
        val d = destino
        if (o != null && d != null) {
            ruta = obtenerRuta(o, d)
            fallo = ruta == null
        }
    }

    // 3) Encuadrar toda la ruta
    LaunchedEffect(ruta, mapaListo) {
        val r = ruta
        if (r != null && mapaListo && r.puntos.isNotEmpty()) {
            val limites = LatLngBounds.builder().apply { r.puntos.forEach { include(it) } }.build()
            camara.animate(CameraUpdateFactory.newLatLngBounds(limites, 150))
        }
    }

    Scaffold(
        topBar = {
            Row(
                Modifier.fillMaxWidth().background(Azul).statusBarsPadding().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🧭 En Ruta hacia #${s.codigo}", color = Color.White,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        bottomBar = { BarraNavegacion(seleccionado = 2) { onTabSelected(it) } }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {

            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = camara,
                onMapLoaded = { mapaListo = true },
                properties = MapProperties(isMyLocationEnabled = tienePermiso),
                uiSettings = MapUiSettings(zoomControlsEnabled = false),
                contentPadding = PaddingValues(bottom = 150.dp)
            ) {
                ruta?.let {
                    Polyline(points = it.puntos, color = Azul, width = 14f)
                }
                destino?.let {
                    Marker(
                        state = rememberMarkerState(key = "destino", position = it),
                        title = "#${s.codigo} ${s.tipo}",
                        icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)
                    )
                }
            }

            // Indicación superior
            Card(
                modifier = Modifier.align(Alignment.TopCenter).padding(12.dp).fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("INDICACIÓN", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    Text(
                        when {
                            fallo -> "No se pudo calcular la ruta. Revisa la conexión."
                            ruta == null -> "Calculando ruta…"
                            else -> ruta!!.indicacion
                        },
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                    )
                }
            }

            // Tarjeta inferior
            Card(
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(4.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    val r = ruta
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Dato("TIEMPO EST.", r?.let { "${(it.duracionS / 60).roundToInt().coerceAtLeast(1)} min" } ?: "--", Azul)
                        Dato("DISTANCIA", r?.let { String.format(Locale.US, "%.1f km", it.distanciaM / 1000) } ?: "--", Texto)
                        Dato("LLEGADA", r?.let {
                            SimpleDateFormat("HH:mm", Locale.getDefault())
                                .format(Date(System.currentTimeMillis() + (it.duracionS * 1000).toLong()))
                        } ?: "--", Verde)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onArribo,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Verde)
                    ) {
                        Text("✓ Arribo al Lugar de Emergencia", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Dato(etiqueta: String, valor: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(etiqueta, fontSize = 10.sp, color = TextoSuave)
        Text(valor, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color)
    }
}