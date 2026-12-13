package com.example.ubicsender.routing

import android.content.Context
import com.valhalla.valhalla.Valhalla
import com.valhalla.valhalla.ValhallaException
import com.valhalla.valhalla.config.ValhallaConfigFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Motor de rutas a pie: Valhalla ejecutado en el teléfono con las teselas y la elevación de
 * `getExternalFilesDir/mapas/valhalla`, sin conexión.
 *
 * Mantiene una única instancia durante la vida del proceso porque crearla es costoso; las peticiones
 * se serializan con un [Mutex].
 */
object RouteEngine {

    /** Códigos de error de Valhalla que indican que no existe ruta entre los puntos. */
    private val NO_ROUTE_CODES = setOf(171)

    private val CODE_PATTERN = Regex("""code=(\d+)""")

    private val lock = Mutex()
    private var valhalla: Valhalla? = null

    /**
     * Calcula la ruta a pie del [origin] al [destination] en `Dispatchers.Default`. Requiere que
     * [RouteFiles.missing] no reporte archivos faltantes.
     */
    suspend fun calculate(
        context: Context,
        mapasDir: File,
        origin: RoutePoint,
        destination: RoutePoint,
    ): RouteOutcome = withContext(Dispatchers.Default) {
        lock.withLock {
            try {
                val engine = valhalla ?: create(context.applicationContext, mapasDir).also { valhalla = it }
                val response = engine.routeRaw(RouteRequestBuilder.build(origin, destination))
                RouteOutcome.Success(RouteParser.parse(response))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ValhallaException.Internal) {
                RouteOutcome.Failure(errorFor(e))
            } catch (e: Exception) {
                RouteOutcome.Failure(RouteError.ENGINE)
            } catch (e: LinkageError) {
                RouteOutcome.Failure(RouteError.ENGINE)
            }
        }
    }

    /**
     * Extrae el código numérico (`code=N`) del mensaje de la excepción. Cualquier código que no esté en
     * [NO_ROUTE_CODES], o un mensaje sin código, se clasifica como [RouteError.ENGINE].
     */
    internal fun errorFor(exception: ValhallaException.Internal): RouteError {
        val code = CODE_PATTERN.find(exception.message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        return if (code in NO_ROUTE_CODES) RouteError.NO_ROUTE else RouteError.ENGINE
    }

    private fun create(context: Context, mapasDir: File): Valhalla {
        val config = ValhallaConfigFactory.usingTileExtract(
            tileExtractTar = RouteFiles.tarFile(mapasDir).absolutePath,
            elevationDir = RouteFiles.skadiDir(mapasDir).absolutePath,
        )
        return Valhalla(context, config)
    }
}
