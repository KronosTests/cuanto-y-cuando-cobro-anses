package com.cuantocobro.anses.domain

import com.cuantocobro.anses.model.AnsesData
import com.cuantocobro.anses.model.CalendarioMes
import com.cuantocobro.anses.model.MesData
import com.cuantocobro.anses.model.TipoPrestacion
import com.cuantocobro.anses.model.UserConfig
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

data class ResultadoCalculo(val mesClave: String, val mesData: MesData, val haberBruto: Double, val bono: Double, val aguinaldo: Double, val descuentoPami: Double, val otrosDescuentos: Double, val totalEstimado: Double)

data class EstadoCobroWidget(val estaConfigurado: Boolean, val calculo: ResultadoCalculo? = null, val fechaCobro: LocalDate? = null, val grupoCalendario: String? = null, val proximoMesPendiente: Boolean = false, val diasRestantes: Long? = null)

object CobroCalculator {
    private val diasCortos = mapOf(DayOfWeek.MONDAY to "Lun", DayOfWeek.TUESDAY to "Mar", DayOfWeek.WEDNESDAY to "Mié", DayOfWeek.THURSDAY to "Jue", DayOfWeek.FRIDAY to "Vie", DayOfWeek.SATURDAY to "Sáb", DayOfWeek.SUNDAY to "Dom")
    private val mesesCortos = mapOf(1 to "Ene", 2 to "Feb", 3 to "Mar", 4 to "Abr", 5 to "May", 6 to "Jun", 7 to "Jul", 8 to "Ago", 9 to "Sep", 10 to "Oct", 11 to "Nov", 12 to "Dic")

    fun calcularParaMes(config: UserConfig, datos: AnsesData, mesClave: String): ResultadoCalculo? {
        val mes = datos.meses[mesClave] ?: return null
        val haberBruto = calcularHaberBruto(config, datos, mesClave, mes)
        val bono = calcularBono(haberBruto, mes)
        val aguinaldo = if (mes.incluyeAguinaldo) haberBruto * 0.5 else 0.0
        val descuentoPami = if (config.descontarPami) calcularDescuentoPami(haberBruto, aguinaldo, mes.minima) else 0.0
        val otrosDescuentos = max(0.0, config.otrosDescuentosFijos)
        val total = max(0.0, haberBruto + bono + aguinaldo - descuentoPami - otrosDescuentos)
        return ResultadoCalculo(mesClave = mesClave, mesData = mes, haberBruto = haberBruto, bono = bono, aguinaldo = aguinaldo, descuentoPami = descuentoPami, otrosDescuentos = otrosDescuentos, totalEstimado = total)
    }

    fun seleccionarCobroActual(config: UserConfig, datos: AnsesData, hoy: LocalDate = LocalDate.now()): EstadoCobroWidget {
        if (!config.estaConfigurado)
            return EstadoCobroWidget(estaConfigurado = false)

        val mesesOrdenados = datos.meses.keys.sorted()
        if (mesesOrdenados.isEmpty())
            return EstadoCobroWidget(estaConfigurado = true, proximoMesPendiente = true)

        val mesActual = "%04d-%02d".format(hoy.year, hoy.monthValue)
        val indiceInicial = mesesOrdenados.indexOfFirst { it >= mesActual }.let { if (it >= 0) it else mesesOrdenados.lastIndex }
        var mesSeleccionado = mesesOrdenados[indiceInicial]
        var calculo = calcularParaMes(config, datos, mesSeleccionado) ?: return EstadoCobroWidget(estaConfigurado = true, proximoMesPendiente = true)
        var grupo = resolverGrupoCalendario(config.tipoPrestacion, calculo.haberBruto, calculo.mesData.minima)
        var fechaCobro = buscarFechaCalendario(datos.calendario[mesSeleccionado], grupo, config.ultimoDigitoDni)
        var proximoMesPendiente = false

        if (fechaCobro != null && hoy.isAfter(fechaCobro.plusDays(1))) {
            val siguienteIndice = indiceInicial + 1
            if (siguienteIndice < mesesOrdenados.size) {
                mesSeleccionado = mesesOrdenados[siguienteIndice]
                calculo = calcularParaMes(config, datos, mesSeleccionado) ?: calculo
                grupo = resolverGrupoCalendario(config.tipoPrestacion, calculo.haberBruto, calculo.mesData.minima)
                fechaCobro = buscarFechaCalendario(datos.calendario[mesSeleccionado], grupo, config.ultimoDigitoDni)
            } else {
                proximoMesPendiente = true
            }
        }

        val dias = fechaCobro?.let { ChronoUnit.DAYS.between(hoy, it) }
        return EstadoCobroWidget(estaConfigurado = true, calculo = calculo, fechaCobro = fechaCobro, grupoCalendario = grupo, proximoMesPendiente = proximoMesPendiente, diasRestantes = dias)
    }

    private fun calcularHaberBruto(config: UserConfig, datos: AnsesData, mesClave: String, mes: MesData): Double {
        return when (config.tipoPrestacion) {
            TipoPrestacion.MINIMA -> mes.minima
            TipoPrestacion.PUAM -> mes.puam
            TipoPrestacion.PNC -> mes.minima * mes.pncFactorSobreMinima
            TipoPrestacion.MAYOR_MINIMA -> calcularHaberMayorMinima(config, datos, mesClave, mes)
        }
    }

    private fun calcularHaberMayorMinima(config: UserConfig, datos: AnsesData, mesObjetivo: String, mes: MesData): Double {
        var haber = config.haberBaseManual ?: mes.minima
        val mesBase = config.mesBaseManual
        if (mesBase != null && mesBase < mesObjetivo) {
            val mesesIntermedios = datos.meses.keys.sorted().filter { it > mesBase && it <= mesObjetivo }
            for (clave in mesesIntermedios) {
                val porcentaje = datos.meses[clave]?.porcentajeAumento ?: 0.0
                haber *= (1.0 + porcentaje / 100.0)
            }
        }
        return min(haber, mes.maxima)
    }

    private fun calcularBono(haberBruto: Double, mes: MesData): Double {
        if (mes.bonoMonto <= 0.0)
            return 0.0
        if (haberBruto <= mes.minima)
            return mes.bonoMonto
        if (haberBruto < mes.bonoTopeHaber)
            return mes.bonoTopeHaber - haberBruto
        return 0.0
    }

    private fun calcularDescuentoPami(haberBruto: Double, aguinaldo: Double, minima: Double): Double {
        val pamiHaber = calcularPamiTramo(haberBruto, minima)
        val pamiAguinaldo = if (aguinaldo > 0.0) calcularPamiTramo(aguinaldo, minima * 0.5) else 0.0
        return pamiHaber + pamiAguinaldo
    }

    private fun calcularPamiTramo(monto: Double, topeBasico: Double): Double {
        if (monto <= topeBasico)
            return monto * 0.03
        return topeBasico * 0.03 + (monto - topeBasico) * 0.06
    }

    fun resolverGrupoCalendario(tipo: TipoPrestacion, haberBruto: Double, minima: Double): String {
        return when (tipo) {
            TipoPrestacion.PNC -> "pnc"
            TipoPrestacion.MINIMA, TipoPrestacion.PUAM -> "minima"
            TipoPrestacion.MAYOR_MINIMA -> if (haberBruto > minima) "mayores" else "minima"
        }
    }

    private fun buscarFechaCalendario(calendarioMes: CalendarioMes?, grupo: String, digitoDni: Int): LocalDate? {
        if (calendarioMes == null)
            return null
        val mapa = when (grupo) {
            "pnc" -> calendarioMes.pnc
            "mayores" -> calendarioMes.mayores
            else -> calendarioMes.minima
        }
        val fechaStr = mapa[digitoDni.toString()] ?: return null
        return runCatching { LocalDate.parse(fechaStr) }.getOrNull()
    }

    fun formatearPesosSinCentavos(monto: Double): String {
        val formato = NumberFormat.getIntegerInstance(Locale("es", "AR"))
        formato.isGroupingUsed = true
        val redondeado = monto.roundToLong()
        return "$ ${formato.format(redondeado)}"
    }

    fun formatearFechaCortaArgentina(fecha: LocalDate): String {
        val dia = diasCortos[fecha.dayOfWeek] ?: ""
        val mes = mesesCortos[fecha.monthValue] ?: ""
        return "$dia ${fecha.dayOfMonth} $mes"
    }

    fun etiquetaDiasRestantes(dias: Long): String {
        return when {
            dias == 0L -> "¡Cobrás HOY!"
            dias == 1L -> "Cobrás mañana"
            dias > 1L -> "Faltan $dias días"
            dias == -1L -> "Cobraste ayer"
            else -> "Cobraste hace ${-dias} días"
        }
    }
}
