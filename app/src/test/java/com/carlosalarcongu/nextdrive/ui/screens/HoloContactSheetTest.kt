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
        Triple("Volkswagen", "Golf", 1978), Triple("Volkswagen", "Golf", 2014), Triple("Volkswagen", "Golf", 2022),
        Triple("Fiat", "500", 1965), Triple("Fiat", "500", 2010), Triple("SEAT", "Ibiza", 2019),
        Triple("BMW", "Serie 3", 1988), Triple("BMW", "Serie 3", 2020), Triple("Mercedes-Benz", "Clase S", 2021),
        Triple("Porsche", "911", 1985), Triple("Porsche", "911", 2021), Triple("Ferrari", "F40", 1990),
        Triple("Ferrari", "458 Italia", 2012), Triple("Mazda", "MX-5", 1991), Triple("Tesla", "Model 3", 2024),
        Triple("Toyota", "RAV4", 1996), Triple("Toyota", "RAV4", 2021), Triple("Land Rover", "Defender 110", 1995),
        Triple("Mercedes-Benz", "Clase G", 2019), Triple("Dacia", "Duster", 2020), Triple("Audi", "A6 Avant", 2016),
        Triple("Renault", "Scénic", 2005), Triple("Volkswagen", "Transporter", 2018), Triple("Toyota", "Hilux", 2018),
        Triple("Smart", "Fortwo", 2016), Triple("Ford", "Mustang", 1966), Triple("Renault", "Megane", 2010),
        Triple("Peugeot", "3008", 2024), Triple("Porsche", "Boxster", 2018), Triple("Volvo", "240", 1985)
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
}
