package com.carlosalarcongu.nextdrive.ui

import org.junit.Assert.*
import org.junit.Test

class RegistrationParserTest {
    private fun read(text: String) = RegistrationParser.parse(text.trimIndent().lines(), thisYear = 2026)

    @Test fun `permiso completo con los codigos en orden`() {
        val d = read("""
            PERMISO DE CIRCULACION
            A: 1234 BBC
            B: 12/03/2015
            I: 04/09/2019
            C.1.1: PEREZ GARCIA
            C.1.2: ANA MARIA
            C.1.3: CALLE MAYOR 5 28001 MADRID
            D.1: VOLKSWAGEN
            D.2: AUV / ACCXXB
            D.3: GOLF VII 1.6 TDI
            E: WVWZZZAUZFW123456
            P.1: 1598   P.2: 81,00   P.3: DIESEL
            S.1: 5
        """)
        assertEquals(RegistrationData("1234BBC", "Volkswagen", "Golf", "WVWZZZAUZFW123456", 2015, 2019, "Diésel", 110, 1598), d)
        assertEquals("1.6", d.engine); assertEquals(true, d.secondHand); assertEquals(8, d.found.size)
    }

    @Test fun `codigos mal leidos, entre parentesis y con el valor en la fila de debajo`() {
        val d = read("""
            (A) 0456-KLM  (B) 01-02-2018
            (I) 01-02-2018
            (0.1)
            TOYOTA
            (D,3) TOYOTA C-HR
            (E) NMTKZ3BX0OR012345
            (P 1) 1798 (P,2) 72 (P.3) GASOLINA/ELECTRICO
        """)
        assertEquals("0456KLM", d.plate); assertEquals("Toyota", d.brand); assertEquals("C-HR", d.model); assertEquals(2018, d.firstYear)
        assertEquals("la O del bastidor es un cero", "NMTKZ3BX00R012345", d.vin)
        assertEquals("Híbrido", d.fuel); assertEquals(98, d.horsepower); assertEquals(false, d.secondHand)
    }

    @Test fun `modelos de BMW y Mercedes por su cifra`() {
        assertEquals("Serie 3", read("D.1: BMW\nD.3: 320D").model); assertEquals("Clase C", read("D.1: MERCEDES-BENZ\nD.3: C 220 D").model)
        assertEquals("Mercedes-Benz", read("D.1 MERCEDES").brand); assertEquals("Citroën", read("D.1: CITROEN").brand)
        assertEquals("un modelo que no está en el catálogo se copia tal cual", "Zafiro", read("D.1: OPEL\nD.3: ZAFIRO").model)
    }

    @Test fun `sin codigos legibles aun salen matricula, bastidor, fecha y combustible`() {
        val d = read("PEUGEOT 208\n9876 JKL\nVF3CCHMZ0GT012345\n23.11.2016\nGASOLINA")
        assertEquals("9876JKL", d.plate); assertEquals("VF3CCHMZ0GT012345", d.vin); assertEquals(2016, d.firstYear); assertEquals("Gasolina", d.fuel); assertEquals("Peugeot", d.brand)
        assertNull(d.ownerYear); assertNull(d.secondHand)
    }

    @Test fun `matricula antigua y moto`() {
        val d = read("A: M-1234-XZ\nB: 05/06/1998\nD.1: HONDA\nP.1: 125\nP.2: 11")
        assertEquals("M1234XZ", d.plate); assertEquals("125 cc", d.engine); assertEquals(15, d.horsepower)
    }

    @Test fun `un papel cualquiera no se inventa datos`() {
        assertTrue(read("LISTA DE LA COMPRA\nPAN\nLECHE 2 L\nHUEVOS").isEmpty); assertTrue(RegistrationParser.parse(emptyList()).isEmpty)
        assertNull("fecha futura", read("B: 12/03/2031").firstYear)
    }
}
