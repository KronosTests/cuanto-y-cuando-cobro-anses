package com.cuantocobro.anses.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnsesData(
    @SerialName("schema_version") val schemaVersion: Int,
    @SerialName("ultima_actualizacion") val ultimaActualizacion: String,
    @SerialName("fuentes_oficiales") val fuentesOficiales: FuentesOficiales,
    val meses: Map<String, MesData>,
    val calendario: Map<String, CalendarioMes>
)

@Serializable
data class FuentesOficiales(
    @SerialName("calendario_anses") val calendarioAnses: String,
    @SerialName("boletin_oficial") val boletinOficial: String
)

@Serializable
data class MesData(
    @SerialName("porcentaje_aumento") val porcentajeAumento: Double,
    val minima: Double,
    val puam: Double,
    @SerialName("pnc_factor_sobre_minima") val pncFactorSobreMinima: Double,
    val maxima: Double,
    @SerialName("bono_monto") val bonoMonto: Double,
    @SerialName("bono_tope_haber") val bonoTopeHaber: Double,
    @SerialName("incluye_aguinaldo") val incluyeAguinaldo: Boolean,
    val estado: String,
    val norma: String
)

@Serializable
data class CalendarioMes(
    @SerialName("fechas_verificadas") val fechasVerificadas: Boolean = false,
    val minima: Map<String, String> = emptyMap(),
    val mayores: Map<String, String> = emptyMap(),
    val pnc: Map<String, String> = emptyMap()
)

enum class TipoPrestacion(val titulo: String) {
    MINIMA("Jubilación mínima"),
    MAYOR_MINIMA("Más de la mínima"),
    PUAM("PUAM"),
    PNC("Pensión No Contributiva (PNC)")
}

data class UserConfig(
    val estaConfigurado: Boolean = false,
    val ultimoDigitoDni: Int = 0,
    val tipoPrestacion: TipoPrestacion = TipoPrestacion.MINIMA,
    val haberBaseManual: Double? = null,
    val mesBaseManual: String? = null,
    val descontarPami: Boolean = true,
    val otrosDescuentosFijos: Double = 0.0,
    val notificarDiaAntes: Boolean = false
)
