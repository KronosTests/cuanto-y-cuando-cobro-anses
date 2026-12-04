package com.cuantocobro.anses.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cuantocobro.anses.model.TipoPrestacion
import com.cuantocobro.anses.model.UserConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.userConfigDataStore by preferencesDataStore(name = "user_config")

class UserConfigStore(private val context: Context) {
    private object Keys {
        val ESTA_CONFIGURADO = booleanPreferencesKey("esta_configurado")
        val ULTIMO_DIGITO_DNI = intPreferencesKey("ultimo_digito_dni")
        val TIPO_PRESTACION = stringPreferencesKey("tipo_prestacion")
        val HABER_BASE_MANUAL = doublePreferencesKey("haber_base_manual")
        val MES_BASE_MANUAL = stringPreferencesKey("mes_base_manual")
        val DESCONTAR_PAMI = booleanPreferencesKey("descontar_pami")
        val OTROS_DESCUENTOS_FIJOS = doublePreferencesKey("otros_descuentos_fijos")
        val NOTIFICAR_DIA_ANTES = booleanPreferencesKey("notificar_dia_antes")
    }

    val configFlow: Flow<UserConfig> = context.userConfigDataStore.data.map { prefs ->
        val tipoStr = prefs[Keys.TIPO_PRESTACION] ?: TipoPrestacion.MINIMA.name
        val tipo = runCatching { TipoPrestacion.valueOf(tipoStr) }.getOrDefault(TipoPrestacion.MINIMA)
        UserConfig(
            estaConfigurado = prefs[Keys.ESTA_CONFIGURADO] ?: false,
            ultimoDigitoDni = (prefs[Keys.ULTIMO_DIGITO_DNI] ?: 0).coerceIn(0, 9),
            tipoPrestacion = tipo,
            haberBaseManual = prefs[Keys.HABER_BASE_MANUAL],
            mesBaseManual = prefs[Keys.MES_BASE_MANUAL],
            descontarPami = prefs[Keys.DESCONTAR_PAMI] ?: true,
            otrosDescuentosFijos = prefs[Keys.OTROS_DESCUENTOS_FIJOS] ?: 0.0,
            notificarDiaAntes = prefs[Keys.NOTIFICAR_DIA_ANTES] ?: false
        )
    }

    suspend fun leerActual(): UserConfig = configFlow.first()

    suspend fun guardar(config: UserConfig) {
        context.userConfigDataStore.edit { prefs ->
            prefs[Keys.ESTA_CONFIGURADO] = config.estaConfigurado
            prefs[Keys.ULTIMO_DIGITO_DNI] = config.ultimoDigitoDni.coerceIn(0, 9)
            prefs[Keys.TIPO_PRESTACION] = config.tipoPrestacion.name
            if (config.haberBaseManual != null)
                prefs[Keys.HABER_BASE_MANUAL] = config.haberBaseManual
            else
                prefs.remove(Keys.HABER_BASE_MANUAL)
            if (config.mesBaseManual != null)
                prefs[Keys.MES_BASE_MANUAL] = config.mesBaseManual
            else
                prefs.remove(Keys.MES_BASE_MANUAL)
            prefs[Keys.DESCONTAR_PAMI] = config.descontarPami
            prefs[Keys.OTROS_DESCUENTOS_FIJOS] = config.otrosDescuentosFijos
            prefs[Keys.NOTIFICAR_DIA_ANTES] = config.notificarDiaAntes
        }
    }
}
