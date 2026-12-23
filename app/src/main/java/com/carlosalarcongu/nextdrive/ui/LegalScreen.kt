package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class LegalSection(val title: String, val body: String)

/** Textos legales. Describen lo que hace el código: si cambia una conexión o un permiso, hay que cambiarlos. */
internal object LegalTexts {
    const val UPDATED = "22/12/2026"

    val PRIVACY = listOf(
        LegalSection("En resumen", "NextDrive no tiene cuentas, publicidad ni analítica. Tus vehículos, gastos, documentos y fotos se guardan en tu móvil y no se envían al desarrollador."),
        LegalSection("Qué datos guarda la app", "Los que tú escribes o adjuntas: tu nombre (si lo pones), vehículos, matrícula, bastidor, kilómetros, gastos, recordatorios, documentos, tickets, fotos, el lugar donde has aparcado y tus ajustes."),
        LegalSection("Archivos que adjuntas", "La app guarda su propia copia de cada documento o tique que añades, así que mover o borrar el original no le afecta. Si borras el documento o el gasto, esa copia se elimina al abrir la app a partir del día siguiente."),
        LegalSection("Ubicación", "Se usa solo si das permiso: para ver gasolineras y puntos de recarga cercanos y para guardar dónde aparcas. No se usa en segundo plano ni se guarda un historial de posiciones."),
        LegalSection("Precios y puntos de recarga", "Para mostrarlos, la app consulta los servicios públicos del Ministerio para la Transición Ecológica (precios de carburantes y Geoportal) y de REVE (Red Eléctrica). Les envía la provincia o la zona del mapa que miras, que puede estar centrada en tu posición, y reciben tu dirección IP."),
        LegalSection("Mapa", "Las imágenes del mapa se descargan de OpenStreetMap, que recibe tu dirección IP y la zona que estás viendo."),
        LegalSection("Navegación", "Al pulsar «Poner rumbo» o «Ir al coche» se abre tu app de mapas con el destino. Desde ese momento se aplica la política de esa app."),
        LegalSection("Tickets, permiso y fotos", "El texto de los tickets y del permiso de circulación y el recorte de las fotos se procesan en el propio móvil con ML Kit de Google; las imágenes no se envían y la foto del permiso no se guarda. Google puede recoger datos técnicos y de uso de ese componente y descargar sus modelos mediante los servicios de Google Play."),
        LegalSection("Copias de seguridad", "Si tienes activada la copia de Android, el sistema puede guardar los datos de la app en tu cuenta de Google. Los documentos y tickets no entran en ella. La copia que exportas desde Ajustes lleva también esos archivos y tus ajustes: solo va cifrada si le pones contraseña, así que guárdala en un lugar seguro."),
        LegalSection("Permisos", "Ubicación, notificaciones, alarmas exactas, vibración e internet. Puedes retirar los permisos en los ajustes de Android; el resto de la app seguirá funcionando."),
        LegalSection("Widgets", "Los widgets muestran datos de tus vehículos en la pantalla de inicio: cualquiera que vea tu móvil desbloqueado puede leerlos."),
        LegalSection("Conservación y borrado", "Los datos se conservan hasta que los borres. Puedes hacerlo en Ajustes > Borrar todos los datos o desinstalando la app. Las copias que hayas exportado o las de tu cuenta de Google se borran aparte."),
        LegalSection("Tus derechos y contacto", "Como los datos están en tu móvil, puedes verlos, corregirlos, exportarlos y borrarlos tú directamente. Para cualquier duda, abre una consulta en el repositorio público de NextDrive en GitHub, sin incluir datos personales. También puedes reclamar ante la Agencia Española de Protección de Datos."),
        LegalSection("Cambios", "Si la app empieza a tratar datos de otra forma, este texto se actualizará y cambiará la fecha.")
    )

    val TERMS = listOf(
        LegalSection("Aceptación", "Al usar NextDrive aceptas estos términos. Si no estás de acuerdo, no uses la app."),
        LegalSection("Para qué sirve", "NextDrive te ayuda a llevar las cuentas, los papeles y el mantenimiento de tus vehículos. Es una herramienta personal y gratuita, sin garantía de disponibilidad."),
        LegalSection("Datos orientativos", "Presiones, aceites, intervalos, próximas fechas y consumos son valores de referencia o estimaciones. Confírmalos siempre en el manual del vehículo, en su etiqueta o con un taller."),
        LegalSection("Precios y recarga", "Los precios, horarios y la disponibilidad los publican terceros y pueden estar desfasados o no coincidir con lo que pagues. Vale el que indique la estación."),
        LegalSection("Recordatorios", "Los avisos pueden retrasarse o no llegar por el ahorro de batería, los permisos o el sistema. Eres responsable de cumplir los plazos de la ITV, el seguro, los impuestos y el aparcamiento."),
        LegalSection("Lectura de tickets y permisos", "La lectura automática puede equivocarse. Revisa los datos antes de guardarlos y conserva los originales que necesites para garantías o impuestos."),
        LegalSection("Al volante", "No manejes la app mientras conduces. Respeta siempre las normas de tráfico y la señalización, aunque la ruta indique otra cosa."),
        LegalSection("Tus copias", "Los datos solo están en tu móvil: si lo pierdes o desinstalas la app sin una copia, no se pueden recuperar. Exporta una copia de vez en cuando; incluye los registros y también las fotos, los documentos y los tickets. Si la proteges con contraseña y la olvidas, nadie puede recuperarla."),
        LegalSection("Marcas y fotos", "Las marcas y los modelos pertenecen a sus dueños y se citan solo para identificar tu vehículo; NextDrive no tiene relación con ellos. Las fotos de los hologramas tienen licencia libre y sus autores figuran en Créditos de las fotos. Mapa © colaboradores de OpenStreetMap."),
        LegalSection("Responsabilidad", "En la medida en que lo permita la ley, el desarrollador no responde de los daños derivados de datos incorrectos, avisos perdidos o pérdida de información. Esto no limita los derechos que la ley te reconoce como consumidor."),
        LegalSection("Ley aplicable", "Estos términos se rigen por la ley española, sin perjuicio de los derechos que te dé la ley del país donde vives.")
    )
}

/** Política de privacidad y términos de uso, en dos pestañas. */
@Composable
fun LegalScreen(startWithTerms: Boolean, onNavigateBack: () -> Unit) {
    var terms by remember { mutableStateOf(startWithTerms) }
    Scaffold(topBar = { NdTopBar(if (terms) "Términos de uso" else "Política de privacidad", onBack = onNavigateBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = if (terms) 1 else 0) {
                Tab(selected = !terms, onClick = { terms = false }, text = { Text("Privacidad") })
                Tab(selected = terms, onClick = { terms = true }, text = { Text("Términos") })
            }
            key(terms) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    item { Text("Última actualización: ${LegalTexts.UPDATED}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(if (terms) LegalTexts.TERMS else LegalTexts.PRIVACY) { s ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(s.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
                            Text(s.body, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
