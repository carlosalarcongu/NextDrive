package com.carlosalarcongu.nextdrive.ui

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.*
import org.junit.Test

class BackupImportTest {
    private fun parse(json: String): DatabaseBackup? =
        Gson().fromJson(json, object : TypeToken<DatabaseBackup>() {}.type)

    @Test
    fun `un JSON vacio o ajeno no se acepta como copia`() {
        assertNull(sanitizeBackup(parse("{}")!!))
        assertNull(sanitizeBackup(parse("""{"foo": 1}""")!!))
    }

    @Test
    fun `campos ausentes se rellenan y los huerfanos se descartan`() {
        val json = """
            {"vehicles":[{"id":1,"brand":"Seat"}],
             "expenses":[{"id":10,"vehicleId":1,"dateMillis":5,"totalCost":20.5},
                         {"id":11,"vehicleId":99,"title":"Huérfano","category":"Avería","dateMillis":5,"totalCost":1.0}],
             "documents":[{"id":3,"vehicleId":1,"folderId":77}]}
        """.trimIndent()
        val clean = sanitizeBackup(parse(json)!!)!!
        assertEquals(1, clean.vehicles.size)
        assertEquals("Vehículo", clean.vehicles[0].model)
        assertEquals("Turismo", clean.vehicles[0].type)
        assertEquals(listOf(10L), clean.expenses.map { it.id })
        assertEquals("Gasto", clean.expenses[0].title)
        assertEquals("Mantenimiento", clean.expenses[0].category)
        assertNull("La carpeta 77 no existe en la copia", clean.documents[0].folderId)
        assertEquals("Documento", clean.documents[0].name)
    }

    @Test
    fun `una copia antigua sin carpetas ni intervalos se importa`() {
        val json = """{"vehicles":[{"id":2,"model":"Ibiza","type":"Turismo"}],"expenses":[],"documents":[]}"""
        val clean = sanitizeBackup(parse(json)!!)!!
        assertEquals("Ibiza", clean.vehicles[0].model)
        assertTrue(clean.folders!!.isEmpty())
        assertTrue(clean.serviceIntervals!!.isEmpty())
    }

    @Test
    fun `la exportacion se puede volver a importar`() {
        val original = parse("""{"vehicles":[{"id":5,"model":"León","type":"Turismo"}],"expenses":[{"id":1,"vehicleId":5,"title":"Aceite","category":"Mantenimiento","dateMillis":1,"totalCost":60.0,"iconName":"Herramientas"}],"documents":[]}""")!!
        val roundTrip = sanitizeBackup(parse(Gson().toJson(sanitizeBackup(original)))!!)!!
        assertEquals("León", roundTrip.vehicles[0].model)
        assertEquals(60.0, roundTrip.expenses[0].totalCost, 0.0)
    }
}
