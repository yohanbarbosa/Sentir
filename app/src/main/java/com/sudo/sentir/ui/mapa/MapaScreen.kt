package com.sudo.sentir.ui.mapa


import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.*

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------- Colores ----------
private val Navy = Color(0xFF1B2538)
private val MapBg = Color(0xFFE3E8F0)
private val Street = Color(0xFFD0D7E2)
private val ZoneFill = Color(0x33E53935)
private val ZoneLine = Color(0xFFD32F2F)
private val Red = Color(0xFFD32F2F)
private val Orange = Color(0xFFF4511E)
private val Green = Color(0xFF2E9E4F)
private val Blue = Color(0xFF2962FF)

// ---------- Pantalla ----------
@Composable
fun MapaEmergenciasScreen(
    onTabSelected: (Int) -> Unit = {}
) {
    Scaffold(
        topBar = { MapaTopBar() },
        bottomBar = { MapaBottomBar(selected = 1, onSelect = onTabSelected) }
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            MapaCanvas(Modifier.fillMaxSize())

            ZonaInfoCard(
                titulo = "Zona Delimitada: Riesgo Inundación",
                detalle = "3 Puntos críticos detectados • Puesto médico a 500m",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            )
        }
    }
}

// ---------- Barra superior ----------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapaTopBar() {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Map, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text("Mapa de Emergencias", fontWeight = FontWeight.Bold)
            }
        },
        actions = {
            Text(
                "Sector Norte",
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier.padding(end = 16.dp)
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Navy,
            titleContentColor = Color.White
        )
    )
}

// ---------- Mapa dibujado (reemplazable por un mapa real) ----------
@Composable
private fun MapaCanvas(modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()

    Canvas(modifier.background(MapBg)) {
        val w = size.width
        val h = size.height

        // Calles (posiciones relativas al tamaño)
        listOf(0.18f, 0.60f, 0.88f).forEach { x ->
            drawLine(Street, Offset(w * x, 0f), Offset(w * x, h), strokeWidth = 8.dp.toPx())
        }
        listOf(0.18f, 0.40f, 0.78f).forEach { y ->
            drawLine(Street, Offset(0f, h * y), Offset(w, h * y), strokeWidth = 8.dp.toPx())
        }

        // Zona afectada (polígono con borde punteado)
        val zona = Path().apply {
            moveTo(w * 0.10f, h * 0.27f)
            lineTo(w * 0.85f, h * 0.35f)
            lineTo(w * 0.93f, h * 0.73f)
            lineTo(w * 0.27f, h * 0.65f)
            close()
        }
        drawPath(zona, ZoneFill)
        drawPath(
            zona, ZoneLine,
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            )
        )
        etiqueta(measurer, "ZONA AFECTADA A", Offset(w * 0.33f, h * 0.38f), ZoneLine)

        // Marcadores
        // Punto de atención (cuadrado verde)
        drawRoundRect(
            Green,
            topLeft = Offset(w * 0.07f, h * 0.20f),
            size = Size(14.dp.toPx(), 14.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
        )
        etiqueta(measurer, "Pt. Atención 1", Offset(w * 0.07f + 20.dp.toPx(), h * 0.20f), Green)

        // Solicitudes (círculos)
        val sol104 = Offset(w * 0.45f, h * 0.51f)
        drawCircle(Red, radius = 11.dp.toPx(), center = sol104)
        etiqueta(measurer, "#SOL-104", sol104 + Offset(16.dp.toPx(), -6.dp.toPx()), Red)

        val sol102 = Offset(w * 0.78f, h * 0.60f)
        drawCircle(Orange, radius = 7.dp.toPx(), center = sol102)
        etiqueta(measurer, "#SOL-102", sol102 + Offset(12.dp.toPx(), -6.dp.toPx()), Orange)

        // Mi unidad (triángulo azul)
        val unidad = Offset(w * 0.26f, h * 0.80f)
        val triangulo = Path().apply {
            moveTo(unidad.x, unidad.y - 10.dp.toPx())
            lineTo(unidad.x + 10.dp.toPx(), unidad.y + 8.dp.toPx())
            lineTo(unidad.x - 10.dp.toPx(), unidad.y + 8.dp.toPx())
            close()
        }
        drawPath(triangulo, Blue)
        etiqueta(measurer, "Mi Unidad (Alfa-1)", unidad + Offset(16.dp.toPx(), -4.dp.toPx()), Blue)
    }
}

private fun DrawScope.etiqueta(
    measurer: androidx.compose.ui.text.TextMeasurer,
    texto: String,
    posicion: Offset,
    color: Color
) {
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
            Text(titulo, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Navy)
            Text(detalle, fontSize = 12.sp, color = Color(0xFF6B7280))
        }
    }
}

// ---------- Navegación inferior ----------
private data class Destino(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun MapaBottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val destinos = listOf(
        Destino("Solicitudes", Icons.Filled.Assignment),
        Destino("Mapa", Icons.Filled.Map),
        Destino("Navegación", Icons.Filled.Explore),
        Destino("Personas", Icons.Filled.Person)
    )

    NavigationBar(containerColor = Color.White) {
        destinos.forEachIndexed { i, d ->
            NavigationBarItem(
                selected = selected == i,
                onClick = { onSelect(i) },
                icon = { Icon(d.icon, contentDescription = d.label) },
                label = { Text(d.label, fontSize = 11.sp) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Blue,
                    selectedTextColor = Blue,
                    indicatorColor = Color.Transparent
                )
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 740)
@Composable
private fun PreviewMapa() {
    MaterialTheme { MapaEmergenciasScreen() }
}