package com.cuantocobro.anses.data

import android.content.Context
import com.cuantocobro.anses.AppConfig
import com.cuantocobro.anses.model.AnsesData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class AnsesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun cargarDatosOfflineFirst(): AnsesData {
        val archivoCache = File(context.filesDir, AppConfig.CACHE_FILE_NAME)
        if (archivoCache.exists()) {
            val desdeCache = runCatching {
                val contenido = archivoCache.readText(Charsets.UTF_8)
                parsearYValidar(contenido)
            }.getOrNull()
            if (desdeCache != null)
                return desdeCache
        }
        val desdeAssets = context.assets.open(AppConfig.ASSETS_FILE_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parsearYValidar(desdeAssets) ?: error("El archivo assets/${AppConfig.ASSETS_FILE_NAME} es inválido.")
    }

    suspend fun sincronizarDesdeRemoto(): Boolean = withContext(Dispatchers.IO) {
        if (AppConfig.REMOTE_JSON_URL.contains("TU_USUARIO") || AppConfig.REMOTE_JSON_URL.contains("TU_REPO"))
            return@withContext false

        val request = Request.Builder().url(AppConfig.REMOTE_JSON_URL).build()
        val cuerpo = runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful)
                    return@use null
                response.body?.string()
            }
        }.getOrNull() ?: return@withContext false

        val datosValidos = parsearYValidar(cuerpo) ?: return@withContext false
        if (datosValidos.meses.isEmpty())
            return@withContext false

        val archivoCache = File(context.filesDir, AppConfig.CACHE_FILE_NAME)
        archivoCache.writeText(cuerpo, Charsets.UTF_8)
        true
    }

    private fun parsearYValidar(contenido: String): AnsesData? {
        val datos = runCatching { json.decodeFromString<AnsesData>(contenido) }.getOrNull() ?: return null
        if (datos.meses.isEmpty())
            return null
        return datos
    }
}
