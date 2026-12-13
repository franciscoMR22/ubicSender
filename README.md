# ubicSender

Aplicación para Android pensada para senderismo y montañismo. Graba la ruta que se camina y la guarda como archivo GPX, y sirve de apoyo en el camino con un mapa que funciona sin internet, curvas de nivel, altitud y clima. Es un proyecto personal, sin fin comercial, para uso de una o dos personas. Se distribuye como APK directo, no está en Play Store.

La cobertura es México y la primera zona de uso es el Iztaccíhuatl, con salida desde el Parque Ecoturístico Dos Aguas, en San Rafael, Tlalmanalco.

## Qué hace

- **Mapa sin conexión.** Muestra el mapa base de Protomaps (datos de OpenStreetMap) desde un archivo PMTiles guardado en el teléfono. Cubre todo México, con zoom de 4 a 25; el archivo tiene teselas hasta el zoom 15 y por encima de ese nivel se amplían.
- **Ubicación en tiempo real.** Usa el GPS del teléfono. Al abrir, la app muestra el país completo y, cuando recibe la primera posición dentro de México, se acerca a ella. El botón «Mi ubicación» vuelve a centrar el mapa con zoom 17.
- **Grabación del recorrido.** Permite iniciar, pausar, reanudar y detener, y escribe cada punto en un GPX punto a punto (latitud, longitud, altitud, hora y precisión). Sigue grabando con la pantalla apagada mediante un servicio en primer plano, con notificación y botones de control. Los recorridos guardados se listan y, al seleccionar uno, se dibuja en el mapa con su inicio, su fin y las pausas.
- **Curvas de nivel y elevación.** A partir del Continuo de Elevaciones Mexicano 4.0 de INEGI, que se importa en el teléfono por estado, la app genera curvas cada 200 m (de zoom 7 a 12) y cada 20 m (desde zoom 13). También da la altitud de la posición actual o de un punto tocado, el perfil de elevación y el desnivel acumulado de un recorrido.
- **Clima.** Consulta a Open-Meteo, solo cuando el usuario lo pide: condiciones actuales, precipitación, pronóstico de 24 horas y de 7 días, para la posición actual o para un punto del mapa. Es la única función que necesita internet.
- **Cálculo de rutas a pie.** Calcula sin conexión una ruta entre dos puntos sobre senderos de OpenStreetMap con Valhalla, y muestra distancia, tiempo estimado, ascenso y descenso. Los datos de rutas preparados hasta ahora cubren Dos Aguas y el macizo del Iztaccíhuatl (bbox -98.76,19.14,-98.60,19.23).

## Tecnologías

- Kotlin 2.2.10 y Jetpack Compose (BOM 2026.02.01), un solo módulo `:app`.
- Android Gradle Plugin 9.5.3. `minSdk` 24, `compileSdk` y `targetSdk` 37.
- MapLibre Native Android 13.8.0 para el mapa.
- valhalla-mobile 0.6.6 (Valhalla 3.9.2) para las rutas.
- El APK incluye únicamente la arquitectura `arm64-v8a`.

## Archivos que necesita en el teléfono

La app no descarga nada, salvo el clima. Todo lo demás se copia a mano a la carpeta que devuelve `getExternalFilesDir` (en el teléfono, `Android/data/com.example.ubicsender/files`):

| Ruta | Contenido |
|---|---|
| `mapas/mexico.pmtiles` | Mapa base de México |
| `mapas/glyphs/` | Tipografías del mapa |
| `mapas/sprites/` | Iconos del mapa |
| `mapas/dem/` | TIFF del CEM 4.0 de los estados que se quieran importar |
| `mapas/valhalla/valhalla_tiles.tar` | Teselas de Valhalla |
| `mapas/valhalla/skadi/` | Datos de elevación SRTM para Valhalla |
| `recorridos/` | Archivos GPX, los grabados y los que se copien |

Dentro de `mapas/` la app genera por sí misma `curvas/` (una carpeta por estado) y `elevacion/` (teselas de elevación) cuando se importa un TIFF. Una vez importado un estado, su TIFF se puede borrar sin perder las curvas ni la elevación.

Si falta el mapa, los glyphs, los sprites o los datos de rutas, la app indica qué archivo falta y en qué carpeta debe ir.

### Cómo se obtienen

- **Mapa base.** Se extrae del build de Protomaps con la herramienta `pmtiles`:
  `pmtiles extract https://build.protomaps.com/20261207.pmtiles mexico.pmtiles --bbox=-118.5,14.5,-86.7,32.8 --maxzoom=15`
- **Glyphs y sprites.** Del repositorio `basemaps-assets` de Protomaps, el conjunto que corresponde al tema light.
- **Estilo del mapa.** `app/src/main/assets/style.json`, estilo Protomaps tema light con marcadores en lugar de rutas; la app los sustituye por las rutas reales del teléfono al cargarlo.
- **DEM.** Los ZIP del CEM 4.0 (resolución de 15 m, uno por estado) se descargan de INEGI; el TIFF está en la carpeta `conjunto_de_datos` de cada ZIP. Se copia a `mapas/dem` y se importa desde el botón «Importar DEM» de la app, que lo procesa por franjas sin cargarlo completo en memoria.
- **Datos de rutas.** Se preparan en la PC con las herramientas de Valhalla 3.9.2 (misma versión que la biblioteca) ejecutadas en Docker: se descarga el extracto de México de Geofabrik, se recorta al bbox con `osmium extract`, se obtienen las alturas SRTM con `valhalla_build_elevation`, se generan las teselas con `valhalla_build_tiles` y se empaquetan en un `.tar` con `valhalla_build_extract`. Este repositorio no incluye scripts para esos pasos.

## Compilar

Con Android Studio, o desde la línea de comandos:

```
./gradlew assembleDebug
./gradlew installDebug
./gradlew testDebugUnitTest
```

`installDebug` instala en el dispositivo conectado. Algunas pruebas leen un TIFF real del CEM 4.0 del Estado de México y se omiten si la variable de entorno `UBIC_DEM_TIF` no apunta a un archivo existente.

## Créditos y licencias de los datos

- Datos del mapa: © colaboradores de OpenStreetMap (ODbL), en el mapa base de Protomaps.
- Elevación: Fuente: INEGI, Continuo de Elevaciones Mexicano 4.0 (CEM 4.0). Las curvas de nivel y las teselas de elevación que genera la app son productos derivados.
- Clima: datos de [Open-Meteo](https://open-meteo.com/) (CC BY 4.0).

## Licencia

El código se distribuye bajo la licencia MIT. Consulta el archivo `LICENSE`.
