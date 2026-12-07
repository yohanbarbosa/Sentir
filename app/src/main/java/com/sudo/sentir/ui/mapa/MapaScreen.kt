package com.sudo.sentir.ui.mapaScreen

import android.Manifest
import android.content.Context
import android.graphics.Paint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polygon
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import com.sudo.sentir.ui.solicitudes.BarraNavegacion
import com.sudo.sentir.ui.solicitudes.Fondo
import com.sudo.sentir.ui.solicitudes.HeaderColor
import com.sudo.sentir.ui.solicitudes.Prioridad
import com.sudo.sentir.ui.solicitudes.Solicitud
import com.sudo.sentir.ui.solicitudes.Texto
import com.sudo.sentir.ui.solicitudes.TextoSuave
import com.sudo.sentir.ui.solicitudes.solicitudes



// ---------- Coordenadas ----------

/** Convierte "8.2385, -73.3570" en LatLng. Devuelve null si el texto no es válido. */
fun Solicitud.latLng(): LatLng? {
    val partes = coordenadas.split(",").map { it.trim().toDoubleOrNull() }
    val lat = partes.getOrNull(0)
    val lng = partes.getOrNull(1)
    return if (partes.size == 2 && lat != null && lng != null) LatLng(lat, lng) else null
}

// Centro inicial mientras llegan los datos de la API
private val CentroInicial = LatLng(4.6097, -74.0817)

private val RojoZona = Color(0xFFC62828)
private val VerdeAtencion = Color(0xFF16A34A)
private val AzulUnidad = Color(0xFF1D4ED8)

// ---------- Pantalla ----------
@Composable
fun MapaEmergenciasScreen(
    lista: List<Solicitud> = solicitudes,
    onSolicitudClick: (String) -> Unit = {},
    onTabSelected: (Int) -> Unit = {},
    vm: MapaViewModel = viewModel()
) {
    val geo by vm.ui.collectAsState()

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
                geo = geo,
                onSolicitudClick = onSolicitudClick,
                modifier = Modifier.fillMaxSize()
            )

            val zona = geo.zonas.firstOrNull()
            val criticas = lista.count { it.prioridad == Prioridad.CRITICA }
            val puesto = geo.puntos.firstOrNull()?.distancia.orEmpty()

            ZonaInfoCard(
                titulo = zona?.let { "Zona Delimitada: Riesgo ${it.tipoRiesgo}" } ?: "Mapa operativo",
                detalle = geo.error
                    ?: ("$criticas puntos críticos detectados" +
                            if (puesto.isNotBlank()) " • Puesto médico a $puesto" else ""),
                onReintentar = if (geo.error != null) vm::cargar else null,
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
    geo: MapaUi,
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
            } catch (_: SecurityException) {
                // El permiso se revocó justo ahora; no hacemos nada
            }
        }
    }

    // Solo las solicitudes con coordenadas válidas
    val conPunto = remember(lista) { lista.mapNotNull { s -> s.latLng()?.let { s to it } } }

    val camara = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(CentroInicial, 14f)
    }
    var mapaListo by remember { mutableStateOf(false) }

    // Encuadra la zona de riesgo, los puestos y las emergencias.
    // No se centra en el usuario para que la zona no quede fuera de la pantalla.
    LaunchedEffect(conPunto, geo.zonas, geo.puntos, mapaListo) {
        val todos = conPunto.map { it.second } +
                geo.zonas.flatMap { it.poligono } +
                geo.puntos.map { it.posicion }
        if (mapaListo && todos.isNotEmpty()) {
            val limites = LatLngBounds.builder().apply { todos.forEach { include(it) } }.build()
            camara.animate(CameraUpdateFactory.newLatLngBounds(limites, 120))
        }
    }

    // Reloj de la animación: va de 0 a 1 en bucle. Se pasa como State (sin leerlo aquí)
    // para que solo se redibujen las ondas y no toda la pantalla.
    val transicion = rememberInfiniteTransition(label = "pulso")
    val fase = transicion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3000, easing = LinearEasing), RepeatMode.Restart),
        label = "fase"
    )

    // Sin mapId a propósito: así se usa el SKU gratuito (Mobile Native)
    GoogleMap(
        modifier = modifier,
        cameraPositionState = camara,
        onMapLoaded = { mapaListo = true },
        properties = MapProperties(),
        uiSettings = MapUiSettings(zoomControlsEnabled = false),
        // Deja libre el logo de Google para que no lo tape la tarjeta inferior
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {

        // Ondas animadas en cada lugar de emergencia
        conPunto.forEach { (s, pos) ->
            PulsoEmergencia(
                centro = pos,
                color = s.prioridad.fg,
                radioMaxM = s.prioridad.radioPulso(),
                fase = fase
            )
        }

        // Zonas de riesgo: polígono rojo con borde punteado y su nombre
        geo.zonas.forEach { zona ->
            Polygon(
                points = zona.poligono,
                fillColor = RojoZona.copy(alpha = 0.18f),
                strokeColor = RojoZona,
                strokeWidth = 5f,
                strokePattern = listOf(Dash(24f), Gap(14f))
            )
            val nombre = remember(zona.nombre) {
                iconoTexto(context, zona.nombre.uppercase(), RojoZona)
            }
            // El nombre va entre el centro y el borde norte, para no tapar emergencias
            val lat = zona.poligono.map { it.latitude }
            val etiqueta = LatLng(
                (lat.average() + lat.max()) / 2,
                zona.poligono.map { it.longitude }.average()
            )
            key("zona-${zona.nombre}") {
                Marker(
                    state = rememberUpdatedMarkerState(position = etiqueta),
                    icon = nombre,
                    anchor = Offset(0.5f, 0.5f),
                    onClick = { true }
                )
            }
        }

        // Puestos de atención: cuadro verde
        geo.puntos.forEach { punto ->
            val icono = remember(punto.nombre) {
                iconoFigura(context, Figura.CUADRO, VerdeAtencion, punto.nombre.substringBefore(" ("))
            }
            key(punto.id) {
                Marker(
                    state = rememberUpdatedMarkerState(position = punto.posicion),
                    icon = icono,
                    title = punto.nombre,
                    snippet = punto.distancia
                )
            }
        }

        // Mi unidad: triángulo azul en la ubicación GPS
        miUbicacion?.let { yo ->
            val icono = remember { iconoFigura(context, Figura.TRIANGULO, AzulUnidad, "Mi Unidad") }
            key("unidad-$yo") {
                Marker(
                    state = rememberUpdatedMarkerState(position = yo),
                    icon = icono,
                    title = "Mi Unidad",
                    zIndex = 2f
                )
            }
        }

        // Punto central de cada emergencia con su código; al tocarlo abre el detalle
        conPunto.forEach { (s, pos) ->
            val icono = remember(s.codigo, s.prioridad) {
                iconoFigura(context, Figura.CIRCULO, s.prioridad.fg, s.codigo)
            }
            key(s.codigo) {
                Marker(
                    state = rememberUpdatedMarkerState(position = pos),
                    icon = icono,
                    anchor = Offset(0.5f, 0.35f),
                    zIndex = 1f,
                    onClick = {
                        onSolicitudClick(s.codigo)
                        true   // true = toque manejado, no muestra globo
                    }
                )
            }
        }
    }
}

// ---------- Ondas de emergencia ----------
private const val ONDAS = 3          // cuántas ondas hay a la vez
private const val PASOS = 12         // fotogramas por ciclo (menos = más liviano)

/** Tamaño máximo de la onda en metros, según la prioridad. */
private fun Prioridad.radioPulso(): Double = when (this) {
    Prioridad.CRITICA -> 180.0
    Prioridad.ALTA -> 130.0
    Prioridad.MEDIA -> 90.0
}

private enum class Figura { CIRCULO, CUADRO, TRIANGULO }

private fun pincelTexto(context: Context, color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color.toArgb()
    textSize = 11 * context.resources.displayMetrics.density
    isFakeBoldText = true
    textAlign = Paint.Align.CENTER
}

/** Icono dibujado por código: figura de color con su nombre debajo. */
private fun iconoFigura(context: Context, figura: Figura, color: Color, texto: String): BitmapDescriptor {
    val dp = context.resources.displayMetrics.density
    val letra = pincelTexto(context, color)
    val lado = 18 * dp
    val ancho = maxOf(lado, letra.measureText(texto) + 4 * dp).toInt()
    val alto = (lado + 16 * dp).toInt()
    val bitmap = createBitmap(ancho, alto)
    val lienzo = android.graphics.Canvas(bitmap)
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
    val cx = ancho / 2f
    val r = lado / 2f
    when (figura) {
        Figura.CIRCULO -> lienzo.drawCircle(cx, r, r - dp, pincel)
        Figura.CUADRO -> lienzo.drawRect(cx - r + dp, dp, cx + r - dp, lado - dp, pincel)
        Figura.TRIANGULO -> lienzo.drawPath(
            android.graphics.Path().apply {
                moveTo(cx, 0f)
                lineTo(cx + r, lado)
                lineTo(cx - r, lado)
                close()
            },
            pincel
        )
    }
    lienzo.drawText(texto, cx, lado + 12 * dp, letra)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

private fun iconoTexto(context: Context, texto: String, color: Color): BitmapDescriptor {
    val dp = context.resources.displayMetrics.density
    val letra = pincelTexto(context, color)
    val bitmap = createBitmap(
        (letra.measureText(texto) + 4 * dp).toInt(), (16 * dp).toInt()
    )
    android.graphics.Canvas(bitmap).drawText(texto, bitmap.width / 2f, 12 * dp, letra)
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

/**
 * Ondas que nacen en el centro, crecen y se desvanecen.
 * Cada onda va desfasada de las otras para dar efecto continuo.
 */
@Composable
@GoogleMapComposable
private fun PulsoEmergencia(
    centro: LatLng,
    color: Color,
    radioMaxM: Double,
    fase: State<Float>
) {
    // Solo se redibuja cuando cambia el fotograma, no en cada instante
    val paso by remember(fase) { derivedStateOf { (fase.value * PASOS).toInt() } }
    val f = paso / PASOS.toFloat()

    repeat(ONDAS) { k ->
        val p = (f + k / ONDAS.toFloat()) % 1f   // progreso de esta onda: 0 → 1
        Circle(
            center = centro,
            radius = radioMaxM * (0.1 + 0.9 * p),
            fillColor = color.copy(alpha = 0.35f * (1f - p)),
            strokeColor = color.copy(alpha = 0.8f * (1f - p)),
            strokeWidth = 3f,
            zIndex = 0f
        )
    }
}

// ---------- Tarjeta inferior ----------
@Composable
private fun ZonaInfoCard(
    titulo: String,
    detalle: String,
    onReintentar: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(titulo, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Texto)
            Text(detalle, fontSize = 12.sp, color = TextoSuave)
            if (onReintentar != null) {
                TextButton(onClick = onReintentar) { Text("Reintentar") }
            }
        }
    }
}