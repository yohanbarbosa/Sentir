package com.sudo.sentir.ui.mapa

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sudo.sentir.ui.solicitudes.BarraNavegacion
import com.sudo.sentir.ui.solicitudes.Fondo
import com.sudo.sentir.ui.solicitudes.HeaderColor
import com.sudo.sentir.ui.solicitudes.Prioridad
import com.sudo.sentir.ui.solicitudes.Solicitud
import com.sudo.sentir.ui.solicitudes.Texto
import com.sudo.sentir.ui.solicitudes.TextoSuave
import com.sudo.sentir.ui.solicitudes.solicitudes

// ---------- Colores propios del mapa ----------
private val MapBg = Color(0xFFE3E8F0)
private val Street = Color(0xFFD0D7E2)
private val ZoneFill = Color(0x33E53935)
private val ZoneLine = Color(0xFFD32F2F)
private val PuestoColor = Color(0xFF2E9E4F)
private val UnidadColor = Color(0xFF2962FF)

// ---------- Coordenadas ----------
private data class PuntoMapa(val lat: Double, val lng: Double)

/** Convierte "4.6097, -74.0817" en un punto. Devuelve null si el texto no es válido. */
private fun Solicitud.punto(): PuntoMapa? {
    val partes = coordenadas.split(",").map { it.trim().toDoubleOrNull() }
    val lat = partes.getOrNull(0)
    val lng = partes.getOrNull(1)
    return if (partes.size == 2 && lat != null && lng != null) PuntoMapa(lat, lng) else null
}

// TODO: reemplazar por la ubicación GPS real y los puestos reales
private val MiUnidad = PuntoMapa(4.6020, -74.0830)
private val PuestoAtencion = PuntoMapa(4.6110, -74.0840)

/** Devuelve una función que traduce lat/lng a píxeles dentro del Canvas. */
private fun proyectar(
    puntos: List<PuntoMapa>,
    ancho: Float,
    alto: Float,
    margen: Float
): (PuntoMapa) -> Offset {
    val minLat = puntos.minOf { it.lat }
    val maxLat = puntos.maxOf { it.lat }
    val minLng = puntos.minOf { it.lng }
    val maxLng = puntos.maxOf { it.lng }
    val rangoLat = (maxLat - minLat).takeIf { it > 1e-9 } ?: 1.0
    val rangoLng = (maxLng - minLng).takeIf { it > 1e-9 } ?: 1.0

    return { p ->
        val fx = ((p.lng - minLng) / rangoLng).toFloat()
        val fy = 1f - ((p.lat - minLat) / rangoLat).toFloat()   // el norte va arriba
        Offset(margen + fx * (ancho - 2 * margen), margen + fy * (alto - 2 * margen))
    }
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
            MapaCanvas(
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

// ---------- Mapa ----------
@Composable
private fun MapaCanvas(
    lista: List<Solicitud>,
    onSolicitudClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()

    // Solo las solicitudes con coordenadas válidas
    val conPunto = remember(lista) { lista.mapNotNull { s -> s.punto()?.let { s to it } } }
    val todos = remember(conPunto) { conPunto.map { it.second } + MiUnidad + PuestoAtencion }

    Canvas(
        modifier
            .background(MapBg)
            .pointerInput(conPunto) {
                // Tocar un marcador abre el detalle de esa solicitud
                detectTapGestures { toque ->
                    val aPixel = proyectar(todos, size.width.toFloat(), size.height.toFloat(), 56.dp.toPx())
                    val cercano = conPunto.minByOrNull { (_, p) -> (aPixel(p) - toque).getDistance() }
                    if (cercano != null && (aPixel(cercano.second) - toque).getDistance() < 32.dp.toPx()) {
                        onSolicitudClick(cercano.first.codigo)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val aPixel = proyectar(todos, w, h, 56.dp.toPx())

        // Calles de fondo
        listOf(0.18f, 0.60f, 0.88f).forEach { x ->
            drawLine(Street, Offset(w * x, 0f), Offset(w * x, h), strokeWidth = 8.dp.toPx())
        }
        listOf(0.18f, 0.40f, 0.78f).forEach { y ->
            drawLine(Street, Offset(0f, h * y), Offset(w, h * y), strokeWidth = 8.dp.toPx())
        }

        // Zona afectada: rectángulo alrededor de las solicitudes críticas
        val criticas = conPunto.filter { it.first.prioridad == Prioridad.CRITICA }.map { aPixel(it.second) }
        if (criticas.isNotEmpty()) {
            val pad = 48.dp.toPx()
            val izq = criticas.minOf { it.x } - pad
            val der = criticas.maxOf { it.x } + pad
            val arr = criticas.minOf { it.y } - pad
            val aba = criticas.maxOf { it.y } + pad
            val zona = Path().apply {
                moveTo(izq, arr); lineTo(der, arr); lineTo(der, aba); lineTo(izq, aba); close()
            }
            drawPath(zona, ZoneFill)
            drawPath(
                zona, ZoneLine,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            )
            etiqueta(measurer, "ZONA AFECTADA", Offset(izq + 8.dp.toPx(), arr + 8.dp.toPx()), ZoneLine)
        }

        // Puesto de atención (cuadrado verde)
        val puesto = aPixel(PuestoAtencion)
        drawRoundRect(
            PuestoColor,
            topLeft = puesto - Offset(7.dp.toPx(), 7.dp.toPx()),
            size = Size(14.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        etiqueta(measurer, "Pt. Atención 1", puesto + Offset(12.dp.toPx(), -6.dp.toPx()), PuestoColor)

        // Una marca por solicitud, según su prioridad
        conPunto.forEach { (s, p) ->
            val centro = aPixel(p)
            val radio = when (s.prioridad) {
                Prioridad.CRITICA -> 11.dp
                Prioridad.ALTA -> 8.dp
                Prioridad.MEDIA -> 6.dp
            }.toPx()
            drawCircle(s.prioridad.fg, radius = radio, center = centro)
            etiqueta(measurer, "#${s.codigo}", centro + Offset(radio + 4.dp.toPx(), -6.dp.toPx()), s.prioridad.fg)
        }

        // Mi unidad (triángulo azul)
        val u = aPixel(MiUnidad)
        val triangulo = Path().apply {
            moveTo(u.x, u.y - 10.dp.toPx())
            lineTo(u.x + 10.dp.toPx(), u.y + 8.dp.toPx())
            lineTo(u.x - 10.dp.toPx(), u.y + 8.dp.toPx())
            close()
        }
        drawPath(triangulo, UnidadColor)
        etiqueta(measurer, "Mi Unidad (Alfa-1)", u + Offset(16.dp.toPx(), -4.dp.toPx()), UnidadColor)
    }
}

private fun DrawScope.etiqueta(measurer: TextMeasurer, texto: String, posicion: Offset, color: Color) {
    drawText(
        measurer, texto, posicion,
        style = TextStyle(color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    )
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