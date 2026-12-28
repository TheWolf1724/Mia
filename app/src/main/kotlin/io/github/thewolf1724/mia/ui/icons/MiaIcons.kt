package io.github.thewolf1724.mia.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Iconos propios de MIA como ImageVector (rejilla 24, trazo 1,75, esquinas redondeadas). Se dibujan en negro y
 * `Icon` los tiñe con el color del tema, así que valen en claro y oscuro. Fuente: design/iconos/svg/.
 */
object MiaIcons {
    private val cache = HashMap<String, ImageVector>()

    /** Siempre devuelve un icono: si el id no existe, el genérico. */
    fun vector(id: String): ImageVector = cache.getOrPut(id) {
        val parts = MiaIconData.parts[id] ?: MiaIconData.parts.getValue("x_dot")
        val builder = ImageVector.Builder("mia_$id", 24.dp, 24.dp, 24f, 24f)
        parts.forEach { p ->
            builder.addPath(
                pathData = addPathNodes(p.d),
                fill = if (p.fill) SolidColor(Color.Black) else null,
                fillAlpha = p.alpha,
                stroke = if (p.stroke) SolidColor(Color.Black) else null,
                strokeAlpha = p.alpha,
                strokeLineWidth = p.width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        builder.build()
    }

    fun label(id: String): String = MiaIconData.labels[id] ?: id
}
