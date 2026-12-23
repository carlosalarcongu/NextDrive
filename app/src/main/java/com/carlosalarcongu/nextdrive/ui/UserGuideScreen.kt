package com.carlosalarcongu.nextdrive.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserGuideScreen(onNavigateBack: () -> Unit) {
    Scaffold(
        topBar = { NdTopBar("GUÍA DE USUARIO", onBack = onNavigateBack) }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {

            item {
                Text("Bienvenido a NextDrive", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text("Descubre cómo sacar el máximo provecho a la gestión de tus vehículos con estos ejemplos prácticos.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))
            }

            item { GuideSection(Icons.Default.Build, "1. Gestión de Mantenimientos", "Registra cualquier intervención mecánica, pieza o repostaje.", "Ejemplo: Creas un gasto llamado 'Cambio de Aceite', seleccionas la categoría 'Consumible' e indicas el precio. La app calculará este dato en tus estadísticas globales.") }

            item { GuideSection(Icons.Default.AddRoad, "2. Control de Kilometraje", "Mantén el cuentakilómetros siempre actualizado sin entrar a editar el vehículo completo.", "Ejemplo: Llegas a casa tras un viaje. Entras al panel de tu coche, pulsas el botón '+' junto a los kilómetros y sumas '450'. Fácil y rápido.") }

            item { GuideSection(Icons.Default.Event, "3. Recordatorios Inteligentes", "Que no se te pase la ITV ni el cambio de distribución.", "Ejemplo: Añades 'Renovación de Seguro'. Activas el recordatorio por tiempo (1 Año) y seleccionas 'Calendario'. La app generará un archivo .ics para que lo añadas directamente a Google Calendar o Apple Calendar.") }

            item { GuideSection(Icons.Default.InsertDriveFile, "4. Documentación Segura", "Tus papeles importantes siempre en el bolsillo.", "Ejemplo: Acabas de pasar la ITV. Le haces una foto al informe favorable (o descargas el PDF) y lo subes al apartado 'Documentación' de tu vehículo para tenerlo a mano ante cualquier control.") }

            item { GuideSection(Icons.Default.BarChart, "5. Estadísticas Visuales", "Analiza en qué se va el dinero de tu coche.", "Ejemplo: Entras a estadísticas y seleccionas el gráfico 'Circular'. De un vistazo verás que el 60% de tu gasto es en 'Repostaje' y un 40% en 'Mantenimientos'.") }

            item { GuideSection(Icons.Default.ImportExport, "6. Copias de Seguridad", "Tus datos son tuyos. Evita perderlos al cambiar de móvil.", "Ejemplo: En Ajustes > Datos y privacidad pulsas 'Hacer copia completa' y eliges dónde guardarla. El archivo lleva tus coches, gastos, fotos, documentos y tickets, y puedes ponerle contraseña. En el móvil nuevo, pulsa 'Restaurar una copia'.") }

            item { GuideSection(Icons.Default.History, "7. Últimos Registros", "Lo último que apuntaste en cualquier coche, por días y con búsqueda.", "Ejemplo: Pagas el mismo aparcamiento cada lunes. Abres 'Últimos registros', mantienes pulsado el del lunes pasado y eliges 'Repetir hoy'. Y si borras algo por error, pulsa 'DESHACER'.") }

            item { GuideSection(Icons.Default.Calculate, "8. Calculadora de Viaje", "Pon una distancia, un importe, unos litros o kWh, o un porcentaje de depósito o batería y verás todo lo demás.", "Ejemplo: Sois 4 y vais a un sitio a 300 km. Eliges 'Distancia', marcas 'Ida y vuelta', añades los peajes y ves cuánto toca a cada uno. Usa tu consumo real si anotas los kilómetros al repostar. Y en Gráficas, '¿Y si…?' te dice cómo cambiaría tu año con un viaje, otro precio o una avería.") }

            item { GuideSection(Icons.Default.Palette, "9. Tu Garaje, a tu Gusto", "Cambia el ambiente, las luces, el suelo, el orden de los coches y el acabado de los hologramas.", "Ejemplo: En Ajustes > Personalizar garaje eliges 'Neón' y suelo 'Pulido'. Después mantienes pulsado tu coche preferido y tocas la estrella: ocupará la plaza principal. Abre su holograma y arrastra el dedo: lo verás en 3D por todos los lados.") }

            item { GuideSection(Icons.Default.ViewCarousel, "10. Vistas, Tema Racing y Fotos", "Elige cómo empieza la app, dale aire de carreras y guarda fotos de tu coche.", "Ejemplo: En Ajustes > Vistas de inicio activa la 'Vista inteligente': si has aparcado te ofrece volver al coche y, si toca la ITV, registrarla. Puede convivir con el garaje. 'Racing' está con las demás paletas de colores, y las fotos, en la cámara que hay sobre la imagen de cada coche.") }

            item { GuideSection(Icons.Default.Accessibility, "11. Un Garaje más Fácil", "Una lista con botones grandes en lugar del 3D, y un garaje que se entiende con lector de pantalla.", "Ejemplo: En Ajustes > Vistas de inicio activa 'Garaje sencillo': cada coche tiene su ficha con sus kilómetros y un botón para repostar. Si usas TalkBack, en el garaje 3D abre las acciones de cada coche para repostar, editarlo o hacerlo principal.") }

            item { GuideSection(Icons.Default.ViewInAr, "12. Alta Rápida y Holograma Real", "Añade un coche leyendo su permiso de circulación y proyéctalo con cuatro fotos.", "Ejemplo: Al añadir el coche pulsas 'Escanear permiso de circulación' y se rellenan marca, matrícula, bastidor y motor. Después eliges 'Holograma con 4 fotos': el monigote te dice en qué esquina ponerte y, si una foto es de otro coche, te avisa de cuál. En el holograma tienes botones para ver la delantera, el lateral y la trasera.") }
        }
    }
}

@Composable
fun GuideSection(icon: ImageVector, title: String, desc: String, example: String) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(desc, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)) {
                Text(example, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}