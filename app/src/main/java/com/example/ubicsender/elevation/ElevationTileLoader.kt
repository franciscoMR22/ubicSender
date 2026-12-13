package com.example.ubicsender.elevation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.ubicsender.dem.DemFiles
import com.example.ubicsender.dem.TerrariumTiles
import com.example.ubicsender.dem.TileId
import java.io.File

/** Carga teselas PNG de elevación como píxeles ARGB; devuelve `null` si no existe, no se decodifica o no mide `256 × 256`. */
class ElevationTileLoader(private val elevationDir: File) : (TileId) -> IntArray? {

    override fun invoke(tile: TileId): IntArray? {
        val file = DemFiles.tileFile(elevationDir, tile)
        if (!file.isFile) return null
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        try {
            val size = TerrariumTiles.TILE_SIZE
            if (bitmap.width != size || bitmap.height != size) return null
            val pixels = IntArray(size * size)
            bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
            return pixels
        } finally {
            bitmap.recycle()
        }
    }
}
