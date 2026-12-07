package com.sudo.sentir.ui.comun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sudo.sentir.ui.solicitudes.BarraNavegacion
import com.sudo.sentir.ui.solicitudes.Fondo
import com.sudo.sentir.ui.solicitudes.HeaderColor
import com.sudo.sentir.ui.solicitudes.Link
import com.sudo.sentir.ui.solicitudes.Texto

/** Aviso para Navegación y Personas cuando no hay una solicitud en atención. */
@Composable
fun SinSolicitudScreen(
    titulo: String,
    tab: Int,
    onVerSolicitudes: () -> Unit,
    onTabSelected: (Int) -> Unit
) {
    Scaffold(
        containerColor = Fondo,
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(HeaderColor)
                    .statusBarsPadding()
                    .padding(14.dp)
            ) {
                Text(titulo, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        bottomBar = { BarraNavegacion(seleccionado = tab, onSelect = onTabSelected) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "No se está atendiendo ninguna solicitud",
                color = Texto,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onVerSolicitudes,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Link)
            ) {
                Text("Ver solicitudes", fontWeight = FontWeight.Bold)
            }
        }
    }
}
