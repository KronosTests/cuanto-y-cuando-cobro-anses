package com.cuantocobro.anses.domain

import com.cuantocobro.anses.model.AnsesData
import com.cuantocobro.anses.model.CalendarioMes
import com.cuantocobro.anses.model.FuentesOficiales
import com.cuantocobro.anses.model.MesData
import com.cuantocobro.anses.model.TipoPrestacion
import com.cuantocobro.anses.model.UserConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CobroCalculatorTest {
    private fun crearDatosBase(): AnsesData {
        val dic2026 = MesData(
            porcentajeAumento = 2.17,
            minima = 453796.70,
            puam = 363037.36,
            pncFactorSobreMinima = 0.70,
            maxima = 3053622.04,
            bonoMonto = 70000.00,
            bonoTopeHaber = 523796.70,
            incluyeAguinaldo = true,
            estado = "confirmado",
            norma = "Resolución ANSES - Diciembre 2026"
        )
        val ene2027 = MesData(
            porcentajeAumento = 2.50,
            minima = 465141.62,
            puam = 372113.30,
            pncFactorSobreMinima = 0.70,
            maxima = 3129962.59,
            bonoMonto = 70000.00,
            bonoTopeHaber = 535141.62,
            incluyeAguinaldo = false,
            estado = "estimado_ipc",
            norma = "Estimado por IPC"
        )
        val feb2027 = MesData(
            porcentajeAumento = 2.00,
            minima = 474444.45,
            puam = 379555.56,
            pncFactorSobreMinima = 0.70,
            maxima = 3192561.84,
            bonoMonto = 70000.00,
            bonoTopeHaber = 544444.45,
            incluyeAguinaldo = false,
            estado = "estimado_ipc",
            norma = "Estimado por IPC"
        )

        val calDic = CalendarioMes(
            fechasVerificadas = false,
            minima = (0..9).associate { it.toString() to "2026-12-${10 + it}" },
            mayores = (0..9).associate { it.toString() to "2026-12-${18 + (it / 2)}" },
            pnc = (0..9).associate { it.toString() to "2026-12-0${1 + (it / 2)}" }
        )
        val calEne = CalendarioMes(
            fechasVerificadas = true,
            minima = (0..9).associate { it.toString() to "2027-01-${11 + it}" },
            mayores = (0..9).associate { it.toString() to "2027-01-${21 + (it / 2)}" },
            pnc = (0..9).associate { it.toString() to "2027-01-0${2 + (it / 2)}" }
        )

        return AnsesData(
            schemaVersion = 1,
            ultimaActualizacion = "2026-12-04",
            fuentesOficiales = FuentesOficiales(
                calendarioAnses = "https://www.anses.gob.ar/consultas/calendario-de-pagos",
                boletinOficial = "https://www.boletinoficial.gob.ar/"
            ),
            meses = mapOf("2026-12" to dic2026, "2027-01" to ene2027, "2027-02" to feb2027),
            calendario = mapOf("2026-12" to calDic, "2027-01" to calEne)
        )
    }

    @Test
    fun jubilacionMinimaDiciembre2026ConYSinPami() {
        val datos = crearDatosBase()
        val configSinPami = UserConfig(estaConfigurado = true, tipoPrestacion = TipoPrestacion.MINIMA, descontarPami = false)
        val resSinPami = CobroCalculator.calcularParaMes(configSinPami, datos, "2026-12")!!

        val haber = 453796.70
        val aguinaldo = haber * 0.5
        val bono = 70000.00
        assertEquals(haber, resSinPami.haberBruto, 0.01)
        assertEquals(bono, resSinPami.bono, 0.01)
        assertEquals(aguinaldo, resSinPami.aguinaldo, 0.01)
        assertEquals(0.0, resSinPami.descuentoPami, 0.01)
        assertEquals(haber + bono + aguinaldo, resSinPami.totalEstimado, 0.01)

        val configConPami = configSinPami.copy(descontarPami = true)
        val resConPami = CobroCalculator.calcularParaMes(configConPami, datos, "2026-12")!!
        val pamiEsperado = haber * 0.03 + aguinaldo * 0.03
        assertEquals(pamiEsperado, resConPami.descuentoPami, 0.01)
        assertEquals(haber + bono + aguinaldo - pamiEsperado, resConPami.totalEstimado, 0.01)
    }

    @Test
    fun haberIntermedioConBonoProporcionalExacto() {
        val datos = crearDatosBase()
        val haberIntermedio = 490000.00
        val config = UserConfig(
            estaConfigurado = true,
            tipoPrestacion = TipoPrestacion.MAYOR_MINIMA,
            haberBaseManual = haberIntermedio,
            mesBaseManual = "2026-12",
            descontarPami = true
        )
        val res = CobroCalculator.calcularParaMes(config, datos, "2026-12")!!

        val bonoEsperado = 523796.70 - 490000.00
        assertEquals(bonoEsperado, res.bono, 0.01)

        val minima = 453796.70
        val pamiHaber = minima * 0.03 + (haberIntermedio - minima) * 0.06
        val pamiAguinaldo = (minima * 0.5) * 0.03 + (haberIntermedio * 0.5 - minima * 0.5) * 0.06
        assertEquals(pamiHaber + pamiAguinaldo, res.descuentoPami, 0.01)
    }

    @Test
    fun haberMayorSinBonoConAumentoCompuestoMultiplesMeses() {
        val datos = crearDatosBase()
        val haberDic = 1000000.00
        val config = UserConfig(
            estaConfigurado = true,
            tipoPrestacion = TipoPrestacion.MAYOR_MINIMA,
            haberBaseManual = haberDic,
            mesBaseManual = "2026-12",
            descontarPami = false
        )
        val resFeb = CobroCalculator.calcularParaMes(config, datos, "2027-02")!!

        val haberEsperado = haberDic * 1.025 * 1.02
        assertEquals(haberEsperado, resFeb.haberBruto, 0.01)
        assertEquals(0.0, resFeb.bono, 0.01)
        assertEquals(0.0, resFeb.aguinaldo, 0.01)
        assertEquals(haberEsperado, resFeb.totalEstimado, 0.01)
    }

    @Test
    fun puamYPncCalculanCorrectamente() {
        val datos = crearDatosBase()
        val configPuam = UserConfig(estaConfigurado = true, tipoPrestacion = TipoPrestacion.PUAM, descontarPami = false)
        val resPuam = CobroCalculator.calcularParaMes(configPuam, datos, "2027-01")!!
        assertEquals(372113.30, resPuam.haberBruto, 0.01)
        assertEquals(70000.00, resPuam.bono, 0.01)

        val configPnc = UserConfig(estaConfigurado = true, tipoPrestacion = TipoPrestacion.PNC, descontarPami = false)
        val resPnc = CobroCalculator.calcularParaMes(configPnc, datos, "2027-01")!!
        assertEquals(465141.62 * 0.70, resPnc.haberBruto, 0.01)
        assertEquals(70000.00, resPnc.bono, 0.01)
    }

    @Test
    fun seleccionFechaYSaltoAutomaticoAlMesSiguiente() {
        val datos = crearDatosBase()
        val config = UserConfig(estaConfigurado = true, ultimoDigitoDni = 2, tipoPrestacion = TipoPrestacion.MINIMA)

        val enFecha = CobroCalculator.seleccionarCobroActual(config, datos, LocalDate.of(2026, 12, 10))
        assertEquals("2026-12", enFecha.calculo?.mesClave)
        assertEquals(LocalDate.of(2026, 12, 12), enFecha.fechaCobro)
        assertEquals(2L, enFecha.diasRestantes)
        assertFalse(enFecha.proximoMesPendiente)

        val unDiaDespues = CobroCalculator.seleccionarCobroActual(config, datos, LocalDate.of(2026, 12, 13))
        assertEquals("2026-12", unDiaDespues.calculo?.mesClave)
        assertEquals(-1L, unDiaDespues.diasRestantes)

        val dosDiasDespuesSalta = CobroCalculator.seleccionarCobroActual(config, datos, LocalDate.of(2026, 12, 14))
        assertEquals("2027-01", dosDiasDespuesSalta.calculo?.mesClave)
        assertEquals(LocalDate.of(2027, 1, 13), dosDiasDespuesSalta.fechaCobro)
        assertFalse(dosDiasDespuesSalta.proximoMesPendiente)

        val datosSinEnero = datos.copy(meses = mapOf("2026-12" to datos.meses["2026-12"]!!))
        val sinSiguiente = CobroCalculator.seleccionarCobroActual(config, datosSinEnero, LocalDate.of(2026, 12, 14))
        assertEquals("2026-12", sinSiguiente.calculo?.mesClave)
        assertTrue(sinSiguiente.proximoMesPendiente)
    }

    @Test
    fun estadoNoConfiguradoNoDevuelveCalculo() {
        val datos = crearDatosBase()
        val config = UserConfig(estaConfigurado = false)
        val estado = CobroCalculator.seleccionarCobroActual(config, datos, LocalDate.of(2026, 12, 4))

        assertFalse(estado.estaConfigurado)
        assertNull(estado.calculo)
        assertNull(estado.fechaCobro)
    }
}
