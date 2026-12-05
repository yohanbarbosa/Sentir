package com.sudo.sentir.ui.mapa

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
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import com.sudo.sentir.ui.solicitudes.BarraNavegacion
import com.sudo.sentir.ui.solicitudes.Fondo
import com.sudo.sentir.ui.solicitudes.HeaderColor
import com.sudo.sentir.ui.solicitudes.Prioridad
import com.sudo.sentir.ui.solicitudes.Solicitud
import com.sudo.sentir.ui.solicitudes.Texto
import com.sudo.sentir.ui.solicitudes.TextoSuave
import com.sudo.sentir.ui.solicitudes.solicitudes

// ---------- Colores de la zona afectada ----------
private val ZoneFill = Color(0x33E53935)
private val ZoneLine = Color(0xFFD32F2F)

// ---------- Coordenadas ----------

/** Convierte "8.2385, -73.3570" en LatLng. Devuelve null si el texto no es válido. */
private fun Solicitud.latLng(): LatLng? {
    val partes = coordenadas.split(",").map { it.trim().toDoubleOrNull() }
    val lat = partes.getOrNull(0)
    val lng = partes.getOrNull(1)
    return if (partes.size == 2 && lat != null && lng != null) LatLng(lat, lng) else null
}

// Ocaña, Norte de Santander
private val CentroOcana = LatLng(8.2370, -73.3560)

// TODO: reemplazar por la ubicación GPS real y los puestos reales
private val MiUnidad = LatLng(8.2340, -73.3565)
private val PuestoAtencion = LatLng(8.2405, -73.3585)

private fun Prioridad.hue(): Float = when (this) {
    Prioridad.CRITICA -> BitmapDescriptorFactory.HUE_RED
    Prioridad.ALTA -> BitmapDescriptorFactory.HUE_ORANGE
    Prioridad.MEDIA -> BitmapDescriptorFactory.HUE_YELLOW
}

// ---------- Pantalla ----------
@Composable
fun MapaEmergenciasScreen(
    lista: List<Solicitud> = solicitudes,
    onSolicitudClick: (String) -> Unit = {},
    onTabSelected: (Int) -> Unit = {}
) {
    Scaffold(
        topBar = { MapaHeader() },
        bottomBar = { BarraNavegacion(seleccionado = 1) { onTabSelected(it) } },
        containerColor = Fondo
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            MapaGoogle(
                lista = lista,
                onSolicitudClick = onSolicitudClick,
                modifier = Modifier.fillMaxSize()
            )

            val criticas = lista.count { it.prioridad == Prioridad.CRITICA }
            ZonaInfoCard(
                titulo = "Zona Delimitada: Riesgo Inundación",
                detalle = "$criticas críticas • ${lista.size} solicitudes activas • Puesto médico a 500m",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun MapaHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(HeaderColor)
            .statusBarsPadding()
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "🗺️ Mapa de Emergencias",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text("Sector Norte", color = Color.White, fontSize = 13.sp)
    }
}

// ---------- Mapa real (Google Maps) ----------
@Composable
private fun MapaGoogle(
    lista: List<Solicitud>,
    onSolicitudClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clienteUbicacion = remember { LocationServices.getFusedLocationProviderClient(context) }

    fun permisoConcedido() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

    var tienePermiso by remember { mutableStateOf(permisoConcedido()) }
    var miUbicacion by remember { mutableStateOf<LatLng?>(null) }
    var yaCentrado by remember { mutableStateOf(false) }

    // Pide el permiso de ubicación al abrir el mapa (si aún no lo tiene)
    val lanzador = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { resultado -> tienePermiso = resultado.values.any { it } }

    LaunchedEffect(Unit) {
        if (!tienePermiso) {
            lanzador.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    // Con permiso, obtiene la ubicación actual del dispositivo
    LaunchedEffect(tienePermiso) {
        if (tienePermiso) {
            try {
                clienteUbicacion.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { loc ->
                        if (loc != null) miUbicacion = LatLng(loc.latitude, loc.longitude)
                    }
            } catch (e: SecurityException) {
                // El permiso se revocó justo ahora; no hacemos nada
            }
        }
    }

    // Solo las solicitudes con coordenadas válidas
    val conPunto = remember(lista) { lista.mapNotNull { s -> s.latLng()?.let { s to it } } }

    val camara = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(CentroOcana, 15f)
    }
    var mapaListo by remember { mutableStateOf(false) }

    // Vista inicial: encuadra todos los puntos (si aún no se centró en el usuario)
    LaunchedEffect(conPunto, mapaListo) {
        if (mapaListo && conPunto.isNotEmpty() && !yaCentrado) {
            val limites = LatLngBounds.builder().apply {
                conPunto.forEach { include(it.second) }
                if (miUbicacion == null) {
                    include(MiUnidad)
                    include(PuestoAtencion)
                }
            }.build()
            camara.animate(CameraUpdateFactory.newLatLngBounds(limites, 120))
        }
    }

    // Cuando llega la ubicación real, hace zoom hacia ella (una sola vez)
    LaunchedEffect(miUbicacion, mapaListo) {
        val u = miUbicacion
        if (u != null && mapaListo && !yaCentrado) {
            yaCentrado = true
            camara.animate(CameraUpdateFactory.newLatLngZoom(u, 16f))
        }
    }

    // Sin mapId a propósito: así se usa el SKU gratuito (Mobile Native)
    GoogleMap(
        modifier = modifier,
        cameraPositionState = camara,
        onMapLoaded = { mapaListo = true },
        // El punto azul se actualiza solo y el botón nativo vuelve a centrar en ti
        properties = MapProperties(isMyLocationEnabled = tienePermiso),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            myLocationButtonEnabled = tienePermiso
        ),
        // Deja libre el logo de Google para que no lo tape la tarjeta inferior
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        // Zona afectada: rectángulo alrededor de las solicitudes críticas
        val criticas = conPunto.filter { it.first.prioridad == Prioridad.CRITICA }.map { it.second }
        if (criticas.isNotEmpty()) {
            val margen = 0.0015   // ~160 m
            val sur = criticas.minOf { it.latitude } - margen
            val norte = criticas.maxOf { it.latitude } + margen
            val oeste = criticas.minOf { it.longitude } - margen
            val este = criticas.maxOf { it.longitude } + margen
            Polygon(
                points = listOf(
                    LatLng(norte, oeste), LatLng(norte, este),
                    LatLng(sur, este), LatLng(sur, oeste)
                ),
                fillColor = ZoneFill,
                strokeColor = ZoneLine,
                strokeWidth = 4f,
                strokePattern = listOf(Dash(20f), Gap(12f))
            )
        }

        // Una marca por solicitud; tocar su globo abre el detalle
        conPunto.forEach { (s, pos) ->
            Marker(
                state = rememberMarkerState(key = s.codigo, position = pos),
                title = "#${s.codigo} ${s.tipo}",
                snippet = "${s.direccion} • Toca para ver detalle",
                icon = BitmapDescriptorFactory.defaultMarker(s.prioridad.hue()),
                onInfoWindowClick = { onSolicitudClick(s.codigo) }
            )
        }

        // Mi unidad de ejemplo: solo se muestra si no hay ubicación real
        // (con ubicación, tu posición es el punto azul)
        if (miUbicacion == null) {
            Marker(
                state = rememberMarkerState(key = "unidad", position = MiUnidad),
                title = "Mi Unidad (Alfa-1)",
                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
            )
        }

        // Puesto de atención
        Marker(
            state = rememberMarkerState(key = "puesto", position = PuestoAtencion),
            title = "Pt. Atención 1",
            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)
        )
    }
}

// ---------- Tarjeta inferior ----------
@Composable
private fun ZonaInfoCard(titulo: String, detalle: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(titulo, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Texto)
            Text(detalle, fontSize = 12.sp, color = TextoSuave)
        }
    }
}