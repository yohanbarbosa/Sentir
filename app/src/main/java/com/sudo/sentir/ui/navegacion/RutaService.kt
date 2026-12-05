package com.sudo.sentir.ui.navegacion



import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Ruta(
    val puntos: List<LatLng>,
    val distanciaM: Double,
    val duracionS: Double,
    val indicacion: String
)

suspend fun obtenerRuta(origen: LatLng, destino: LatLng): Ruta? = withContext(Dispatchers.IO) {
    try {
        // OJO: OSRM usa el orden longitud,latitud
        val url = URL(
            "https://router.project-osrm.org/route/v1/driving/" +
                    "${origen.longitude},${origen.latitude};${destino.longitude},${destino.latitude}" +
                    "?overview=full&geometries=polyline&steps=true"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
        }
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val r = json.getJSONArray("routes").getJSONObject(0)
        val pasos = r.getJSONArray("legs").getJSONObject(0).getJSONArray("steps")

        // La distancia del paso 0 es hasta la siguiente maniobra (la del paso 1)
        val indicacion = if (pasos.length() > 1) {
            val m = pasos.getJSONObject(1).getJSONObject("maneuver")
            textoGiro(
                tipo = m.getString("type"),
                modificador = m.optString("modifier"),
                via = pasos.getJSONObject(1).optString("name"),
                distancia = pasos.getJSONObject(0).getDouble("distance")
            )
        } else "Has llegado a tu destino"

        Ruta(
            puntos = decodificar(r.getString("geometry")),
            distanciaM = r.getDouble("distance"),
            duracionS = r.getDouble("duration"),
            indicacion = indicacion
        )
    } catch (e: Exception) {
        null
    }
}

private fun textoGiro(tipo: String, modificador: String, via: String, distancia: Double): String {
    if (tipo == "arrive") return "En ${distancia.toInt()} m llegas a tu destino"
    val dir = when (modificador) {
        "left" -> "a la izquierda"
        "right" -> "a la derecha"
        "slight left" -> "levemente a la izquierda"
        "slight right" -> "levemente a la derecha"
        "sharp left" -> "cerrado a la izquierda"
        "sharp right" -> "cerrado a la derecha"
        "uturn" -> "para hacer retorno"
        else -> "de frente"
    }
    val calle = if (via.isNotBlank()) " por $via" else ""
    return "En ${distancia.toInt()} m gira $dir$calle"
}

/** Decodifica el polyline de Google/OSRM (precisión 5). */
private fun decodificar(codigo: String): List<LatLng> {
    val out = ArrayList<LatLng>()
    var i = 0; var lat = 0; var lng = 0
    while (i < codigo.length) {
        var b: Int; var shift = 0; var res = 0
        do { b = codigo[i++].code - 63; res = res or ((b and 0x1f) shl shift); shift += 5 } while (b >= 0x20)
        lat += if ((res and 1) != 0) (res shr 1).inv() else res shr 1
        shift = 0; res = 0
        do { b = codigo[i++].code - 63; res = res or ((b and 0x1f) shl shift); shift += 5 } while (b >= 0x20)
        lng += if ((res and 1) != 0) (res shr 1).inv() else res shr 1
        out.add(LatLng(lat / 1e5, lng / 1e5))
    }
    return out
}