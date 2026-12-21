package com.carlosalarcongu.nextdrive.ui.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlosalarcongu.nextdrive.ui.CarDesigns
import com.carlosalarcongu.nextdrive.ui.drawHoloCar
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Hoja de contactos con muchos modelos y años: sirve para revisar los dibujos a ojo. */
@RunWith(AndroidJUnit4::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HoloContactSheetTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val cars = listOf(
        // Compactos parecidos: cada uno debe verse distinto
        Triple("Volkswagen", "Golf", 2016), Triple("Volkswagen", "Polo", 2019), Triple("Audi", "A3", 2017),
        Triple("SEAT", "León", 2018), Triple("BMW", "Serie 1", 2017), Triple("Mercedes-Benz", "Clase A", 2019),
        Triple("Peugeot", "308", 2019), Triple("Toyota", "Corolla", 2020), Triple("Kia", "Ceed", 2019),
        Triple("Ford", "Focus", 2019), Triple("Renault", "Megane", 2018), Triple("Mazda", "3", 2020),
        // Otras épocas y carrocerías
        Triple("Volkswagen", "Golf", 1978), Triple("Fiat", "500", 2010), Triple("BMW", "Serie 3", 2020),
        Triple("Mercedes-Benz", "Clase S", 2021), Triple("Porsche", "911", 2021), Triple("Ferrari", "458 Italia", 2012),
        Triple("Tesla", "Model 3", 2024), Triple("Toyota", "RAV4", 2021), Triple("Land Rover", "Defender 110", 1995),
        Triple("Mercedes-Benz", "Clase G", 2019), Triple("Audi", "A6 Avant", 2016), Triple("Volkswagen", "Transporter", 2018),
        Triple("Toyota", "Hilux", 2018), Triple("Mini", "Cooper", 2016), Triple("Citroën", "C4", 2021),
        Triple("Peugeot", "3008", 2024), Triple("Volvo", "XC60", 2019), Triple("Cupra", "Formentor", 2021)
    )

    @Test @Config(qualifiers = "w720dp-h1700dp")
    fun `hoja de contactos de hologramas`() {
        compose.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF050B14)).padding(4.dp)) {
                cars.chunked(3).forEach { row ->
                    Row {
                        row.forEach { (brand, model, year) ->
                            val d = CarDesigns.designFor(brand, model, year)
                            Column(Modifier.weight(1f).padding(4.dp)) {
                                Text("$model $year · ${d.generation?.code ?: "-"}", color = Color.White, fontSize = 10.sp)
                                Canvas(Modifier.fillMaxWidth().height(100.dp)) { drawHoloCar(d, Color(0xFF00E5FF), 0f, true, Color(0xFF050B14)) }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") } ?: return
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "holo_sheet.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test @Config(qualifiers = "w720dp-h900dp")
    fun `comparativa de compactos en grande`() {
        val trio = listOf(Triple("Volkswagen", "Golf", 2016), Triple("Volkswagen", "Polo", 2019), Triple("Audi", "A3", 2017))
        compose.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF050B14)).padding(8.dp)) {
                trio.forEach { (brand, model, year) ->
                    val d = CarDesigns.designFor(brand, model, year)
                    Text("$brand $model $year · ${d.generationLabel}", color = Color.White, fontSize = 12.sp)
                    Canvas(Modifier.fillMaxWidth().height(260.dp)) { drawHoloCar(d, Color(0xFF00E5FF), 0f, true, Color(0xFF050B14)) }
                }
            }
        }
        compose.waitForIdle()
        val dir = System.getenv("CLAUDE_JOB_DIR")?.let { File(it, "tmp") } ?: return
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "holo_trio.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
