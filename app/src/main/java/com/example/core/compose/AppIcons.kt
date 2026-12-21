package com.example.core.compose

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.unit.dp

/**
 * Small local vector set for the handful of Compose controls used by Vian World.
 *
 * Keep this deliberately narrow: depending on material-icons-extended packages thousands
 * of unused icon classes into the APK even though this app uses only a few common glyphs.
 */
object AppIcons {
    private fun build(
        name: String,
        pathFillType: PathFillType = PathFillType.NonZero,
        pathBlock: PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = pathFillType,
            pathBuilder = pathBlock
        )
    }.build()

    val Search: ImageVector by lazy {
        build("Search", PathFillType.EvenOdd) {
            moveTo(10f, 3f)
            curveTo(6.134f, 3f, 3f, 6.134f, 3f, 10f)
            curveTo(3f, 13.866f, 6.134f, 17f, 10f, 17f)
            curveTo(13.866f, 17f, 17f, 13.866f, 17f, 10f)
            curveTo(17f, 6.134f, 13.866f, 3f, 10f, 3f)
            close()
            moveTo(10f, 5f)
            curveTo(12.761f, 5f, 15f, 7.239f, 15f, 10f)
            curveTo(15f, 12.761f, 12.761f, 15f, 10f, 15f)
            curveTo(7.239f, 15f, 5f, 12.761f, 5f, 10f)
            curveTo(5f, 7.239f, 7.239f, 5f, 10f, 5f)
            close()
            moveTo(16.707f, 15.293f)
            lineTo(21f, 19.586f)
            lineTo(19.586f, 21f)
            lineTo(15.293f, 16.707f)
            close()
        }
    }

    val Add: ImageVector by lazy {
        build("Add") {
            moveTo(19f, 13f)
            horizontalLineTo(13f)
            verticalLineTo(19f)
            horizontalLineTo(11f)
            verticalLineTo(13f)
            horizontalLineTo(5f)
            verticalLineTo(11f)
            horizontalLineTo(11f)
            verticalLineTo(5f)
            horizontalLineTo(13f)
            verticalLineTo(11f)
            horizontalLineTo(19f)
            close()
        }
    }

    val Delete: ImageVector by lazy {
        build("Delete", PathFillType.EvenOdd) {
            moveTo(6f, 7f)
            horizontalLineTo(18f)
            verticalLineTo(19f)
            curveTo(18f, 20.105f, 17.105f, 21f, 16f, 21f)
            horizontalLineTo(8f)
            curveTo(6.895f, 21f, 6f, 20.105f, 6f, 19f)
            close()
            moveTo(8f, 9f)
            verticalLineTo(18f)
            horizontalLineTo(10f)
            verticalLineTo(9f)
            close()
            moveTo(11f, 9f)
            verticalLineTo(18f)
            horizontalLineTo(13f)
            verticalLineTo(9f)
            close()
            moveTo(14f, 9f)
            verticalLineTo(18f)
            horizontalLineTo(16f)
            verticalLineTo(9f)
            close()
            moveTo(19f, 4f)
            horizontalLineTo(15.5f)
            lineTo(14.5f, 3f)
            horizontalLineTo(9.5f)
            lineTo(8.5f, 4f)
            horizontalLineTo(5f)
            verticalLineTo(6f)
            horizontalLineTo(19f)
            close()
        }
    }

    val KeyboardArrowDown: ImageVector by lazy {
        build("KeyboardArrowDown") {
            moveTo(7.41f, 8.59f)
            lineTo(12f, 13.17f)
            lineTo(16.59f, 8.59f)
            lineTo(18f, 10f)
            lineTo(12f, 16f)
            lineTo(6f, 10f)
            close()
        }
    }

    val KeyboardArrowUp: ImageVector by lazy {
        build("KeyboardArrowUp") {
            moveTo(7.41f, 15.41f)
            lineTo(12f, 10.83f)
            lineTo(16.59f, 15.41f)
            lineTo(18f, 14f)
            lineTo(12f, 8f)
            lineTo(6f, 14f)
            close()
        }
    }

    val Check: ImageVector by lazy {
        build("Check") {
            moveTo(9f, 16.17f)
            lineTo(4.83f, 12f)
            lineTo(3.41f, 13.41f)
            lineTo(9f, 19f)
            lineTo(21f, 7f)
            lineTo(19.59f, 5.59f)
            close()
        }
    }

    val Close: ImageVector by lazy {
        build("Close") {
            moveTo(19f, 6.41f)
            lineTo(17.59f, 5f)
            lineTo(12f, 10.59f)
            lineTo(6.41f, 5f)
            lineTo(5f, 6.41f)
            lineTo(10.59f, 12f)
            lineTo(5f, 17.59f)
            lineTo(6.41f, 19f)
            lineTo(12f, 13.41f)
            lineTo(17.59f, 19f)
            lineTo(19f, 17.59f)
            lineTo(13.41f, 12f)
            close()
        }
    }

    val MoreVert: ImageVector by lazy {
        build("MoreVert") {
            moveTo(12f, 8f)
            curveTo(13.105f, 8f, 14f, 7.105f, 14f, 6f)
            curveTo(14f, 4.895f, 13.105f, 4f, 12f, 4f)
            curveTo(10.895f, 4f, 10f, 4.895f, 10f, 6f)
            curveTo(10f, 7.105f, 10.895f, 8f, 12f, 8f)
            close()
            moveTo(12f, 10f)
            curveTo(10.895f, 10f, 10f, 10.895f, 10f, 12f)
            curveTo(10f, 13.105f, 10.895f, 14f, 12f, 14f)
            curveTo(13.105f, 14f, 14f, 13.105f, 14f, 12f)
            curveTo(14f, 10.895f, 13.105f, 10f, 12f, 10f)
            close()
            moveTo(12f, 16f)
            curveTo(10.895f, 16f, 10f, 16.895f, 10f, 18f)
            curveTo(10f, 19.105f, 10.895f, 20f, 12f, 20f)
            curveTo(13.105f, 20f, 14f, 19.105f, 14f, 18f)
            curveTo(14f, 16.895f, 13.105f, 16f, 12f, 16f)
            close()
        }
    }

    val Refresh: ImageVector by lazy {
        build("Refresh") {
            moveTo(17.65f, 6.35f)
            curveTo(16.2f, 4.9f, 14.21f, 4f, 12f, 4f)
            curveTo(7.58f, 4f, 4f, 7.58f, 4f, 12f)
            horizontalLineTo(6f)
            curveTo(6f, 8.69f, 8.69f, 6f, 12f, 6f)
            curveTo(13.66f, 6f, 15.14f, 6.69f, 16.22f, 7.78f)
            lineTo(13f, 11f)
            horizontalLineTo(20f)
            verticalLineTo(4f)
            close()
            moveTo(18f, 12f)
            curveTo(18f, 15.31f, 15.31f, 18f, 12f, 18f)
            curveTo(10.34f, 18f, 8.86f, 17.31f, 7.78f, 16.22f)
            lineTo(11f, 13f)
            horizontalLineTo(4f)
            verticalLineTo(20f)
            lineTo(6.35f, 17.65f)
            curveTo(7.8f, 19.1f, 9.79f, 20f, 12f, 20f)
            curveTo(16.42f, 20f, 20f, 16.42f, 20f, 12f)
            close()
        }
    }

    val Edit: ImageVector by lazy {
        build("Edit") {
            moveTo(3f, 17.25f)
            verticalLineTo(21f)
            horizontalLineTo(6.75f)
            lineTo(17.81f, 9.94f)
            lineTo(14.06f, 6.19f)
            close()
            moveTo(20.71f, 7.04f)
            curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f)
            lineTo(18.37f, 3.29f)
            curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f)
            lineTo(15.13f, 5.12f)
            lineTo(18.88f, 8.87f)
            close()
        }
    }

    val Share: ImageVector by lazy {
        build("Share") {
            moveTo(7.5f, 11.5f)
            lineTo(16.5f, 6.5f)
            lineTo(17.5f, 8f)
            lineTo(8.5f, 13f)
            close()
            moveTo(7.5f, 12.5f)
            lineTo(8.5f, 11f)
            lineTo(17.5f, 16f)
            lineTo(16.5f, 17.5f)
            close()
            moveTo(18f, 8f)
            curveTo(19.657f, 8f, 21f, 6.657f, 21f, 5f)
            curveTo(21f, 3.343f, 19.657f, 2f, 18f, 2f)
            curveTo(16.343f, 2f, 15f, 3.343f, 15f, 5f)
            curveTo(15f, 6.657f, 16.343f, 8f, 18f, 8f)
            close()
            moveTo(6f, 15f)
            curveTo(7.657f, 15f, 9f, 13.657f, 9f, 12f)
            curveTo(9f, 10.343f, 7.657f, 9f, 6f, 9f)
            curveTo(4.343f, 9f, 3f, 10.343f, 3f, 12f)
            curveTo(3f, 13.657f, 4.343f, 15f, 6f, 15f)
            close()
            moveTo(18f, 22f)
            curveTo(19.657f, 22f, 21f, 20.657f, 21f, 19f)
            curveTo(21f, 17.343f, 19.657f, 16f, 18f, 16f)
            curveTo(16.343f, 16f, 15f, 17.343f, 15f, 19f)
            curveTo(15f, 20.657f, 16.343f, 22f, 18f, 22f)
            close()
        }
    }


    val DragHandle: ImageVector by lazy {
        build("DragHandle") {
            moveTo(11f, 6f)
            curveTo(11f, 7.105f, 10.105f, 8f, 9f, 8f)
            curveTo(7.895f, 8f, 7f, 7.105f, 7f, 6f)
            curveTo(7f, 4.895f, 7.895f, 4f, 9f, 4f)
            curveTo(10.105f, 4f, 11f, 4.895f, 11f, 6f)
            close()
            moveTo(17f, 6f)
            curveTo(17f, 7.105f, 16.105f, 8f, 15f, 8f)
            curveTo(13.895f, 8f, 13f, 7.105f, 13f, 6f)
            curveTo(13f, 4.895f, 13.895f, 4f, 15f, 4f)
            curveTo(16.105f, 4f, 17f, 4.895f, 17f, 6f)
            close()
            moveTo(11f, 12f)
            curveTo(11f, 13.105f, 10.105f, 14f, 9f, 14f)
            curveTo(7.895f, 14f, 7f, 13.105f, 7f, 12f)
            curveTo(7f, 10.895f, 7.895f, 10f, 9f, 10f)
            curveTo(10.105f, 10f, 11f, 10.895f, 11f, 12f)
            close()
            moveTo(17f, 12f)
            curveTo(17f, 13.105f, 16.105f, 14f, 15f, 14f)
            curveTo(13.895f, 14f, 13f, 13.105f, 13f, 12f)
            curveTo(13f, 10.895f, 13.895f, 10f, 15f, 10f)
            curveTo(16.105f, 10f, 17f, 10.895f, 17f, 12f)
            close()
            moveTo(11f, 18f)
            curveTo(11f, 19.105f, 10.105f, 20f, 9f, 20f)
            curveTo(7.895f, 20f, 7f, 19.105f, 7f, 18f)
            curveTo(7f, 16.895f, 7.895f, 16f, 9f, 16f)
            curveTo(10.105f, 16f, 11f, 16.895f, 11f, 18f)
            close()
            moveTo(17f, 18f)
            curveTo(17f, 19.105f, 16.105f, 20f, 15f, 20f)
            curveTo(13.895f, 20f, 13f, 19.105f, 13f, 18f)
            curveTo(13f, 16.895f, 13.895f, 16f, 15f, 16f)
            curveTo(16.105f, 16f, 17f, 16.895f, 17f, 18f)
            close()
        }
    }

}
