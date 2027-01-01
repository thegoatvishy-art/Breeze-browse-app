package app.breeze.browser.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight inline Material-style vector helpers for icons not included in
 * `material-icons-core`. Keeps APK size tiny with zero extra icon dependencies.
 */
object BreezeIcons {

    val Pin: ImageVector by lazy {
        simpleIcon("BreezePin") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 12f)
                verticalLineTo(4f)
                horizontalLineTo(17f)
                verticalLineTo(2f)
                horizontalLineTo(7f)
                verticalLineTo(4f)
                horizontalLineTo(8f)
                verticalLineTo(12f)
                lineTo(6f, 14f)
                verticalLineTo(16f)
                horizontalLineTo(11.2f)
                verticalLineTo(22f)
                horizontalLineTo(12.8f)
                verticalLineTo(16f)
                horizontalLineTo(18f)
                verticalLineTo(14f)
                lineTo(16f, 12f)
                close()
            }
        }
    }

    val Folder: ImageVector by lazy {
        simpleIcon("BreezeFolder") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10f, 4f)
                horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
                verticalLineTo(18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f)
                horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f)
                verticalLineTo(8f)
                curveTo(22f, 6.9f, 21.1f, 6f, 20f, 6f)
                horizontalLineTo(12f)
                lineTo(10f, 4f)
                close()
            }
        }
    }

    val Archive: ImageVector by lazy {
        simpleIcon("BreezeArchive") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20.54f, 5.23f)
                lineTo(19.15f, 3.55f)
                curveTo(18.88f, 3.21f, 18.47f, 3f, 18f, 3f)
                horizontalLineTo(6f)
                curveTo(5.53f, 3f, 5.12f, 3.21f, 4.84f, 3.55f)
                lineTo(3.46f, 5.23f)
                curveTo(3.17f, 5.57f, 3f, 6.02f, 3f, 6.5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(6.5f)
                curveTo(21f, 6.02f, 20.83f, 5.57f, 20.54f, 5.23f)
                close()
                moveTo(12f, 17.5f)
                lineTo(6.5f, 12f)
                horizontalLineTo(10f)
                verticalLineTo(10f)
                horizontalLineTo(14f)
                verticalLineTo(12f)
                horizontalLineTo(17.5f)
                lineTo(12f, 17.5f)
                close()
                moveTo(5.12f, 5f)
                lineTo(5.93f, 4f)
                horizontalLineTo(17.93f)
                lineTo(18.87f, 5f)
                horizontalLineTo(5.12f)
                close()
            }
        }
    }

    val Unarchive: ImageVector by lazy {
        simpleIcon("BreezeUnarchive") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20.55f, 5.22f)
                lineTo(19.15f, 3.55f)
                curveTo(18.88f, 3.21f, 18.47f, 3f, 18f, 3f)
                horizontalLineTo(6f)
                curveTo(5.53f, 3f, 5.12f, 3.21f, 4.85f, 3.55f)
                lineTo(3.46f, 5.22f)
                curveTo(3.17f, 5.57f, 3f, 6.01f, 3f, 6.5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(6.5f)
                curveTo(21f, 6.01f, 20.83f, 5.57f, 20.55f, 5.22f)
                close()
                moveTo(12f, 9.5f)
                lineTo(17.5f, 15f)
                horizontalLineTo(14f)
                verticalLineTo(17f)
                horizontalLineTo(10f)
                verticalLineTo(15f)
                horizontalLineTo(6.5f)
                lineTo(12f, 9.5f)
                close()
                moveTo(5.12f, 5f)
                lineTo(5.94f, 4f)
                horizontalLineTo(17.94f)
                lineTo(18.88f, 5f)
                horizontalLineTo(5.12f)
                close()
            }
        }
    }

    val GridView: ImageVector by lazy {
        simpleIcon("BreezeGridView") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 3f); horizontalLineTo(10f); verticalLineTo(10f); horizontalLineTo(3f); close()
                moveTo(14f, 3f); horizontalLineTo(21f); verticalLineTo(10f); horizontalLineTo(14f); close()
                moveTo(3f, 14f); horizontalLineTo(10f); verticalLineTo(21f); horizontalLineTo(3f); close()
                moveTo(14f, 14f); horizontalLineTo(21f); verticalLineTo(21f); horizontalLineTo(14f); close()
            }
        }
    }

    val ListView: ImageVector by lazy {
        simpleIcon("BreezeListView") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(3f, 5f); horizontalLineTo(21f); verticalLineTo(7f); horizontalLineTo(3f); close()
                moveTo(3f, 11f); horizontalLineTo(21f); verticalLineTo(13f); horizontalLineTo(3f); close()
                moveTo(3f, 17f); horizontalLineTo(21f); verticalLineTo(19f); horizontalLineTo(3f); close()
            }
        }
    }

    val Checklist: ImageVector by lazy {
        simpleIcon("BreezeChecklist") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                close()
                moveTo(10f, 17f)
                lineTo(5f, 12f)
                lineTo(6.41f, 10.59f)
                lineTo(10f, 14.17f)
                lineTo(17.59f, 6.58f)
                lineTo(19f, 8f)
                lineTo(10f, 17f)
                close()
            }
        }
    }

    val Schedule: ImageVector by lazy {
        simpleIcon("BreezeSchedule") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.99f, 2f)
                curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.47f, 22f, 11.99f, 22f)
                curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
                close()
                moveTo(12f, 20f)
                curveTo(7.58f, 20f, 4f, 16.42f, 4f, 12f)
                reflectiveCurveTo(7.58f, 4f, 12f, 4f)
                reflectiveCurveTo(20f, 7.58f, 20f, 12f)
                reflectiveCurveTo(16.42f, 20f, 12f, 20f)
                close()
                moveTo(12.5f, 7f)
                horizontalLineTo(11f)
                verticalLineTo(13f)
                lineTo(16.25f, 16.15f)
                lineTo(17f, 14.92f)
                lineTo(12.5f, 12.25f)
                verticalLineTo(7f)
                close()
            }
        }
    }

    val Pause: ImageVector by lazy {
        simpleIcon("BreezePause") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 19f); horizontalLineTo(10f); verticalLineTo(5f); horizontalLineTo(6f); close()
                moveTo(14f, 5f); verticalLineTo(19f); horizontalLineTo(18f); verticalLineTo(5f); close()
            }
        }
    }

    val Play: ImageVector by lazy {
        simpleIcon("BreezePlay") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8f, 5f)
                verticalLineTo(19f)
                lineTo(19f, 12f)
                close()
            }
        }
    }

    val Video: ImageVector by lazy {
        simpleIcon("BreezeVideo") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 4f)
                lineTo(20f, 12f)
                lineTo(6f, 20f)
                close()
            }
        }
    }

    val Audio: ImageVector by lazy {
        simpleIcon("BreezeAudio") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                verticalLineTo(13.55f)
                curveTo(11.41f, 13.21f, 10.73f, 13f, 10f, 13f)
                curveTo(7.79f, 13f, 6f, 14.79f, 6f, 17f)
                reflectiveCurveTo(7.79f, 21f, 10f, 21f)
                reflectiveCurveTo(14f, 19.21f, 14f, 17f)
                verticalLineTo(7f)
                horizontalLineTo(18f)
                verticalLineTo(3f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val AppFile: ImageVector by lazy {
        simpleIcon("BreezeAppFile") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 1.01f)
                lineTo(7f, 1f)
                curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f)
                verticalLineTo(21f)
                curveTo(5f, 22.1f, 5.9f, 23f, 7f, 23f)
                horizontalLineTo(17f)
                curveTo(18.1f, 23f, 19f, 22.1f, 19f, 21f)
                verticalLineTo(3f)
                curveTo(19f, 1.9f, 18.1f, 1.01f, 17f, 1.01f)
                close()
                moveTo(17f, 19f)
                horizontalLineTo(7f)
                verticalLineTo(5f)
                horizontalLineTo(17f)
                verticalLineTo(19f)
                close()
            }
        }
    }

    val ImageFile: ImageVector by lazy {
        simpleIcon("BreezeImageFile") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                close()
                moveTo(8.5f, 13.5f)
                lineTo(11f, 16.51f)
                lineTo(14.5f, 12f)
                lineTo(19f, 18f)
                horizontalLineTo(5f)
                lineTo(8.5f, 13.5f)
                close()
            }
        }
    }

    val DocFile: ImageVector by lazy {
        simpleIcon("BreezeDocFile") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(14f, 2f)
                horizontalLineTo(6f)
                curveTo(4.9f, 2f, 4.01f, 2.9f, 4.01f, 4f)
                lineTo(4f, 20f)
                curveTo(4f, 21.1f, 4.89f, 22f, 5.99f, 22f)
                horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                verticalLineTo(8f)
                lineTo(14f, 2f)
                close()
                moveTo(16f, 18f)
                horizontalLineTo(8f)
                verticalLineTo(16f)
                horizontalLineTo(16f)
                verticalLineTo(18f)
                close()
                moveTo(16f, 14f)
                horizontalLineTo(8f)
                verticalLineTo(12f)
                horizontalLineTo(16f)
                verticalLineTo(14f)
                close()
                moveTo(13f, 9f)
                verticalLineTo(3.5f)
                lineTo(18.5f, 9f)
                horizontalLineTo(13f)
                close()
            }
        }
    }

    val DragHandle: ImageVector by lazy {
        simpleIcon("BreezeDragHandle") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 9f); horizontalLineTo(4f); verticalLineTo(11f); horizontalLineTo(20f); close()
                moveTo(20f, 15f); horizontalLineTo(4f); verticalLineTo(17f); horizontalLineTo(20f); close()
            }
        }
    }

    val ReorderHandle: ImageVector by lazy {
        simpleIcon("BreezeReorderHandle") {
            path(fill = SolidColor(Color.Black)) {
                // Top bar
                moveTo(5f, 6.2f)
                horizontalLineTo(19f)
                curveTo(19.55f, 6.2f, 20f, 6.65f, 20f, 7.2f)
                curveTo(20f, 7.75f, 19.55f, 8.2f, 19f, 8.2f)
                horizontalLineTo(5f)
                curveTo(4.45f, 8.2f, 4f, 7.75f, 4f, 7.2f)
                curveTo(4f, 6.65f, 4.45f, 6.2f, 5f, 6.2f)
                close()
                // Middle bar
                moveTo(5f, 11.0f)
                horizontalLineTo(19f)
                curveTo(19.55f, 11.0f, 20f, 11.45f, 20f, 12.0f)
                curveTo(20f, 12.55f, 19.55f, 13.0f, 19f, 13.0f)
                horizontalLineTo(5f)
                curveTo(4.45f, 13.0f, 4f, 12.55f, 4f, 12.0f)
                curveTo(4f, 11.45f, 4.45f, 11.0f, 5f, 11.0f)
                close()
                // Bottom bar
                moveTo(5f, 15.8f)
                horizontalLineTo(19f)
                curveTo(19.55f, 15.8f, 20f, 16.25f, 20f, 16.8f)
                curveTo(20f, 17.35f, 19.55f, 17.8f, 19f, 17.8f)
                horizontalLineTo(5f)
                curveTo(4.45f, 17.8f, 4f, 17.35f, 4f, 16.8f)
                curveTo(4f, 16.25f, 4.45f, 15.8f, 5f, 15.8f)
                close()
            }
        }
    }

    val Incognito: ImageVector by lazy {
        simpleIcon("BreezeIncognito") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(2f, 11f); horizontalLineTo(22f); verticalLineTo(13f); horizontalLineTo(2f); close()
                moveTo(5.6f, 10f)
                lineTo(7f, 4.4f)
                curveTo(7.2f, 3.6f, 7.9f, 3f, 8.8f, 3f)
                horizontalLineTo(10.4f)
                curveTo(10.9f, 3f, 11.4f, 3.2f, 11.7f, 3.6f)
                lineTo(12f, 4f)
                lineTo(12.3f, 3.6f)
                curveTo(12.6f, 3.2f, 13.1f, 3f, 13.6f, 3f)
                horizontalLineTo(15.2f)
                curveTo(16.1f, 3f, 16.8f, 3.6f, 17f, 4.4f)
                lineTo(18.4f, 10f)
                close()
                moveTo(7.5f, 14.5f)
                curveTo(9.4f, 14.5f, 11f, 16.1f, 11f, 18f)
                reflectiveCurveTo(9.4f, 21.5f, 7.5f, 21.5f)
                reflectiveCurveTo(4f, 19.9f, 4f, 18f)
                reflectiveCurveTo(5.6f, 14.5f, 7.5f, 14.5f)
                close()
                moveTo(16.5f, 14.5f)
                curveTo(18.4f, 14.5f, 20f, 16.1f, 20f, 18f)
                reflectiveCurveTo(18.4f, 21.5f, 16.5f, 21.5f)
                reflectiveCurveTo(13f, 19.9f, 13f, 18f)
                reflectiveCurveTo(14.6f, 14.5f, 16.5f, 14.5f)
                close()
            }
        }
    }

    val Translate: ImageVector by lazy {
        simpleIcon("BreezeTranslate") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.87f, 15.07f)
                lineTo(10.33f, 12.56f)
                lineTo(10.36f, 12.53f)
                curveTo(12.1f, 10.59f, 13.34f, 8.36f, 14.07f, 6f)
                horizontalLineTo(17f)
                verticalLineTo(4f)
                horizontalLineTo(10f)
                verticalLineTo(2f)
                horizontalLineTo(8f)
                verticalLineTo(4f)
                horizontalLineTo(1f)
                verticalLineTo(6f)
                horizontalLineTo(12.17f)
                curveTo(11.5f, 7.92f, 10.44f, 9.75f, 9f, 11.35f)
                curveTo(8.07f, 10.32f, 7.3f, 9.19f, 6.69f, 8f)
                horizontalLineTo(4.69f)
                curveTo(5.42f, 9.63f, 6.42f, 11.17f, 7.67f, 12.56f)
                lineTo(2.58f, 17.58f)
                lineTo(4f, 19f)
                lineTo(9f, 14f)
                lineTo(12.11f, 17.11f)
                lineTo(12.87f, 15.07f)
                close()
                moveTo(18.5f, 10f)
                horizontalLineTo(16.5f)
                lineTo(12f, 22f)
                horizontalLineTo(14f)
                lineTo(15.12f, 19f)
                horizontalLineTo(19.87f)
                lineTo(21f, 22f)
                horizontalLineTo(23f)
                lineTo(18.5f, 10f)
                close()
                moveTo(15.88f, 17f)
                lineTo(17.5f, 12.67f)
                lineTo(19.12f, 17f)
                horizontalLineTo(15.88f)
                close()
            }
        }
    }

    val ReaderMode: ImageVector by lazy {
        simpleIcon("BreezeReaderMode") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(19f, 3f)
                horizontalLineTo(5f)
                curveTo(3.9f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.9f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f)
                close()
                moveTo(14f, 17f); horizontalLineTo(7f); verticalLineTo(15f); horizontalLineTo(14f); close()
                moveTo(17f, 13f); horizontalLineTo(7f); verticalLineTo(11f); horizontalLineTo(17f); close()
                moveTo(17f, 9f); horizontalLineTo(7f); verticalLineTo(7f); horizontalLineTo(17f); close()
            }
        }
    }

    val TextSize: ImageVector by lazy {
        simpleIcon("BreezeTextSize") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 4f); verticalLineTo(7f); horizontalLineTo(14f); verticalLineTo(19f); horizontalLineTo(17f); verticalLineTo(7f); horizontalLineTo(22f); verticalLineTo(4f); close()
                moveTo(3f, 12f); horizontalLineTo(6f); verticalLineTo(19f); horizontalLineTo(9f); verticalLineTo(12f); horizontalLineTo(12f); verticalLineTo(9f); horizontalLineTo(3f); close()
            }
        }
    }

    val SaveOffline: ImageVector by lazy {
        simpleIcon("BreezeSaveOffline") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(17f, 3f)
                horizontalLineTo(5f)
                curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f)
                verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f)
                horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f)
                verticalLineTo(7f)
                lineTo(17f, 3f)
                close()
                moveTo(12f, 19f)
                curveTo(10.34f, 19f, 9f, 17.66f, 9f, 16f)
                reflectiveCurveTo(10.34f, 13f, 12f, 13f)
                reflectiveCurveTo(15f, 14.34f, 15f, 16f)
                reflectiveCurveTo(13.66f, 19f, 12f, 19f)
                close()
                moveTo(15f, 9f)
                horizontalLineTo(5f)
                verticalLineTo(5f)
                horizontalLineTo(15f)
                verticalLineTo(9f)
                close()
            }
        }
    }

    val Shield: ImageVector by lazy {
        simpleIcon("BreezeShield") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 1f)
                lineTo(3f, 5f)
                verticalLineTo(11f)
                curveTo(3f, 16.55f, 6.84f, 21.74f, 12f, 23f)
                curveTo(17.16f, 21.74f, 21f, 16.55f, 21f, 11f)
                verticalLineTo(5f)
                lineTo(12f, 1f)
                close()
                moveTo(10f, 17f)
                lineTo(6f, 13f)
                lineTo(7.41f, 11.59f)
                lineTo(10f, 14.17f)
                lineTo(16.59f, 7.58f)
                lineTo(18f, 9f)
                lineTo(10f, 17f)
                close()
            }
        }
    }

    val ShieldOutline: ImageVector by lazy {
        simpleIcon("BreezeShieldOutline") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2.5f)
                lineTo(4.5f, 5.8f)
                verticalLineTo(11.2f)
                curveTo(4.5f, 16.05f, 7.7f, 20.55f, 12f, 21.8f)
                curveTo(16.3f, 20.55f, 19.5f, 16.05f, 19.5f, 11.2f)
                verticalLineTo(5.8f)
                close()
            }
        }
    }

    val ShieldSlashOutline: ImageVector by lazy {
        simpleIcon("BreezeShieldSlashOutline") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 2.5f)
                lineTo(4.5f, 5.8f)
                verticalLineTo(11.2f)
                curveTo(4.5f, 16.05f, 7.7f, 20.55f, 12f, 21.8f)
                curveTo(16.3f, 20.55f, 19.5f, 16.05f, 19.5f, 11.2f)
                verticalLineTo(5.8f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(7.4f, 8.6f)
                lineTo(16.6f, 17.0f)
            }
        }
    }

    val Block: ImageVector by lazy {
        simpleIcon("BreezeBlock") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.48f, 22f, 12f, 22f)
                reflectiveCurveTo(22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f)
                close()
                moveTo(4f, 12f)
                curveTo(4f, 7.58f, 7.58f, 4f, 12f, 4f)
                curveTo(13.85f, 4f, 15.55f, 4.63f, 16.9f, 5.69f)
                lineTo(5.69f, 16.9f)
                curveTo(4.63f, 15.55f, 4f, 13.85f, 4f, 12f)
                close()
                moveTo(12f, 20f)
                curveTo(10.15f, 20f, 8.45f, 19.37f, 7.1f, 18.31f)
                lineTo(18.31f, 7.1f)
                curveTo(19.37f, 8.45f, 20f, 10.15f, 20f, 12f)
                curveTo(20f, 16.42f, 16.42f, 20f, 12f, 20f)
                close()
            }
        }
    }

    val Palette: ImageVector by lazy {
        simpleIcon("BreezePalette") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                reflectiveCurveTo(7.03f, 21f, 12f, 21f)
                curveTo(12.83f, 21f, 13.5f, 20.33f, 13.5f, 19.5f)
                curveTo(13.5f, 19.11f, 13.35f, 18.76f, 13.11f, 18.49f)
                curveTo(12.88f, 18.23f, 12.73f, 17.88f, 12.73f, 17.5f)
                curveTo(12.73f, 16.67f, 13.4f, 16f, 14.23f, 16f)
                horizontalLineTo(16f)
                curveTo(18.76f, 16f, 21f, 13.76f, 21f, 11f)
                curveTo(21f, 6.58f, 16.97f, 3f, 12f, 3f)
                close()
                moveTo(6.5f, 12f)
                curveTo(5.67f, 12f, 5f, 11.33f, 5f, 10.5f)
                reflectiveCurveTo(5.67f, 9f, 6.5f, 9f)
                reflectiveCurveTo(8f, 9.67f, 8f, 10.5f)
                reflectiveCurveTo(7.33f, 12f, 6.5f, 12f)
                close()
                moveTo(9.5f, 8f)
                curveTo(8.67f, 8f, 8f, 7.33f, 8f, 6.5f)
                reflectiveCurveTo(8.67f, 5f, 9.5f, 5f)
                reflectiveCurveTo(11f, 5.67f, 11f, 6.5f)
                reflectiveCurveTo(10.33f, 8f, 9.5f, 8f)
                close()
                moveTo(14.5f, 8f)
                curveTo(13.67f, 8f, 13f, 7.33f, 13f, 6.5f)
                reflectiveCurveTo(13.67f, 5f, 14.5f, 5f)
                reflectiveCurveTo(16f, 5.67f, 16f, 6.5f)
                reflectiveCurveTo(15.33f, 8f, 14.5f, 8f)
                close()
                moveTo(17.5f, 12f)
                curveTo(16.67f, 12f, 16f, 11.33f, 16f, 10.5f)
                reflectiveCurveTo(16.67f, 9f, 17.5f, 9f)
                reflectiveCurveTo(19f, 9.67f, 19f, 10.5f)
                reflectiveCurveTo(18.33f, 12f, 17.5f, 12f)
                close()
            }
        }
    }

    val Person: ImageVector by lazy {
        simpleIcon("BreezePerson") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 12f)
                curveTo(14.21f, 12f, 16f, 10.21f, 16f, 8f)
                reflectiveCurveTo(14.21f, 4f, 12f, 4f)
                reflectiveCurveTo(8f, 5.79f, 8f, 8f)
                reflectiveCurveTo(9.79f, 12f, 12f, 12f)
                close()
                moveTo(12f, 14f)
                curveTo(9.33f, 14f, 4f, 15.34f, 4f, 18f)
                verticalLineTo(20f)
                horizontalLineTo(20f)
                verticalLineTo(18f)
                curveTo(20f, 15.34f, 14.67f, 14f, 12f, 14f)
                close()
            }
        }
    }

    val Code: ImageVector by lazy {
        simpleIcon("BreezeCode") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9.4f, 16.6f); lineTo(4.8f, 12f); lineTo(9.4f, 7.4f); lineTo(8f, 6f); lineTo(2f, 12f); lineTo(8f, 18f); close()
                moveTo(14.6f, 16.6f); lineTo(19.2f, 12f); lineTo(14.6f, 7.4f); lineTo(16f, 6f); lineTo(22f, 12f); lineTo(16f, 18f); close()
            }
        }
    }

    val Update: ImageVector by lazy {
        simpleIcon("BreezeUpdate") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11f, 7f); verticalLineTo(13f); lineTo(16.2f, 16.1f); lineTo(17f, 14.9f); lineTo(12.5f, 12.2f); verticalLineTo(7f); close()
                moveTo(21f, 10.12f)
                horizontalLineTo(14.22f)
                lineTo(16.96f, 7.3f)
                curveTo(14.23f, 4.6f, 9.81f, 4.5f, 7.08f, 7.2f)
                curveTo(4.35f, 9.91f, 4.35f, 14.28f, 7.08f, 16.99f)
                curveTo(9.81f, 19.7f, 14.23f, 19.7f, 16.96f, 16.99f)
                curveTo(18.32f, 15.65f, 19f, 14.08f, 19f, 12.1f)
                horizontalLineTo(21f)
                curveTo(21f, 14.08f, 20.12f, 16.65f, 18.36f, 18.39f)
                curveTo(14.85f, 21.87f, 9.15f, 21.87f, 5.64f, 18.39f)
                curveTo(2.14f, 14.92f, 2.14f, 9.28f, 5.64f, 5.81f)
                curveTo(9.15f, 2.34f, 14.76f, 2.34f, 18.27f, 5.81f)
                lineTo(21f, 3f)
                verticalLineTo(10.12f)
                close()
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        simpleIcon("BreezeVisibilityOff") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 7f)
                curveTo(14.76f, 7f, 17f, 9.24f, 17f, 12f)
                curveTo(17f, 12.65f, 16.87f, 13.26f, 16.64f, 13.83f)
                lineTo(19.56f, 16.75f)
                curveTo(21.07f, 15.49f, 22.26f, 13.86f, 22.99f, 12f)
                curveTo(21.26f, 7.61f, 16.99f, 4.5f, 11.99f, 4.5f)
                curveTo(10.59f, 4.5f, 9.25f, 4.75f, 8.01f, 5.2f)
                lineTo(10.17f, 7.36f)
                curveTo(10.74f, 7.13f, 11.35f, 7f, 12f, 7f)
                close()
                moveTo(2f, 4.27f)
                lineTo(4.28f, 6.55f)
                lineTo(4.74f, 7.01f)
                curveTo(3.08f, 8.3f, 1.78f, 10.02f, 1f, 12f)
                curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
                curveTo(13.55f, 19.5f, 15.03f, 19.2f, 16.38f, 18.66f)
                lineTo(16.8f, 19.08f)
                lineTo(19.73f, 22f)
                lineTo(21f, 20.73f)
                lineTo(3.27f, 3f)
                lineTo(2f, 4.27f)
                close()
            }
        }
    }

    val Mic: ImageVector by lazy {
        simpleIcon("BreezeMic") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 14f)
                curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
                verticalLineTo(5f)
                curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
                reflectiveCurveTo(9f, 3.34f, 9f, 5f)
                verticalLineTo(11f)
                curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
                close()
                moveTo(17f, 11f)
                curveTo(17f, 13.76f, 14.76f, 16f, 12f, 16f)
                reflectiveCurveTo(7f, 13.76f, 7f, 11f)
                horizontalLineTo(5f)
                curveTo(5f, 14.53f, 7.61f, 17.43f, 11f, 17.92f)
                verticalLineTo(21f)
                horizontalLineTo(13f)
                verticalLineTo(17.92f)
                curveTo(16.39f, 17.43f, 19f, 14.53f, 19f, 11f)
                horizontalLineTo(17f)
                close()
            }
        }
    }

    val LockOpen: ImageVector by lazy {
        simpleIcon("BreezeLockOpen") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18f, 8f)
                horizontalLineTo(17f)
                verticalLineTo(6f)
                curveTo(17f, 3.24f, 14.76f, 1f, 12f, 1f)
                reflectiveCurveTo(7f, 3.24f, 7f, 6f)
                horizontalLineTo(9f)
                curveTo(9f, 4.34f, 10.34f, 3f, 12f, 3f)
                reflectiveCurveTo(15f, 4.34f, 15f, 6f)
                verticalLineTo(8f)
                horizontalLineTo(6f)
                curveTo(4.9f, 8f, 4f, 8.9f, 4f, 10f)
                verticalLineTo(20f)
                curveTo(4f, 21.1f, 4.9f, 22f, 6f, 22f)
                horizontalLineTo(18f)
                curveTo(19.1f, 22f, 20f, 21.1f, 20f, 20f)
                verticalLineTo(10f)
                curveTo(20f, 8.9f, 19.1f, 8f, 18f, 8f)
                close()
                moveTo(18f, 20f)
                horizontalLineTo(6f)
                verticalLineTo(10f)
                horizontalLineTo(18f)
                verticalLineTo(20f)
                close()
                moveTo(12f, 17f)
                curveTo(13.1f, 17f, 14f, 16.1f, 14f, 15f)
                reflectiveCurveTo(13.1f, 13f, 12f, 13f)
                reflectiveCurveTo(10f, 13.9f, 10f, 15f)
                reflectiveCurveTo(10.9f, 17f, 12f, 17f)
                close()
            }
        }
    }

    val Lens: ImageVector by lazy {
        simpleIcon("BreezeLens") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(9f, 2f); lineTo(7.17f, 4f); horizontalLineTo(4f)
                curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f); verticalLineTo(18f)
                curveTo(2f, 19.1f, 2.9f, 20f, 4f, 20f); horizontalLineTo(20f)
                curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); verticalLineTo(6f)
                curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f); horizontalLineTo(16.83f); lineTo(15f, 2f); close()
                moveTo(12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                reflectiveCurveTo(9.24f, 7f, 12f, 7f)
                reflectiveCurveTo(17f, 9.24f, 17f, 12f)
                reflectiveCurveTo(14.76f, 17f, 12f, 17f); close()
                moveTo(12f, 9f)
                curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
                reflectiveCurveTo(10.34f, 15f, 12f, 15f)
                reflectiveCurveTo(15f, 13.66f, 15f, 12f)
                reflectiveCurveTo(13.66f, 9f, 12f, 9f); close()
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        simpleIcon("BreezeFullscreen") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(7f, 14f); horizontalLineTo(5f); verticalLineTo(19f); horizontalLineTo(10f); verticalLineTo(17f); horizontalLineTo(7f); close()
                moveTo(5f, 10f); horizontalLineTo(7f); verticalLineTo(7f); horizontalLineTo(10f); verticalLineTo(5f); horizontalLineTo(5f); close()
                moveTo(17f, 17f); horizontalLineTo(14f); verticalLineTo(19f); horizontalLineTo(19f); verticalLineTo(14f); horizontalLineTo(17f); close()
                moveTo(14f, 5f); verticalLineTo(7f); horizontalLineTo(17f); verticalLineTo(10f); horizontalLineTo(19f); verticalLineTo(5f); close()
            }
        }
    }

    val FullscreenExit: ImageVector by lazy {
        simpleIcon("BreezeFullscreenExit") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(5f, 16f); horizontalLineTo(8f); verticalLineTo(19f); horizontalLineTo(10f); verticalLineTo(14f); horizontalLineTo(5f); close()
                moveTo(8f, 8f); horizontalLineTo(5f); verticalLineTo(10f); horizontalLineTo(10f); verticalLineTo(5f); horizontalLineTo(8f); close()
                moveTo(14f, 19f); horizontalLineTo(16f); verticalLineTo(16f); horizontalLineTo(19f); verticalLineTo(14f); horizontalLineTo(14f); close()
                moveTo(16f, 8f); verticalLineTo(5f); horizontalLineTo(14f); verticalLineTo(10f); horizontalLineTo(19f); verticalLineTo(8f); close()
            }
        }
    }

    val Rotate: ImageVector by lazy {
        simpleIcon("BreezeRotate") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16.48f, 2.52f); lineTo(15.07f, 3.93f)
                curveTo(17.92f, 5.29f, 19.9f, 8.15f, 19.99f, 11.5f); horizontalLineTo(22f)
                curveTo(21.8f, 6.72f, 19.56f, 3.89f, 16.48f, 2.52f); close()
                moveTo(10.23f, 1.75f); lineTo(1.75f, 10.23f)
                curveTo(1.17f, 10.81f, 1.17f, 11.76f, 1.75f, 12.35f)
                lineTo(11.65f, 22.25f); curveTo(12.24f, 22.83f, 13.19f, 22.83f, 13.77f, 22.25f)
                lineTo(22.25f, 13.77f); curveTo(22.83f, 13.19f, 22.83f, 12.24f, 22.25f, 11.65f)
                lineTo(12.35f, 1.75f); curveTo(11.76f, 1.17f, 10.81f, 1.17f, 10.23f, 1.75f); close()
                moveTo(12.71f, 20.12f); lineTo(3.88f, 11.29f); lineTo(11.29f, 3.88f); lineTo(20.12f, 12.71f); close()
            }
        }
    }

    val ExitApp: ImageVector by lazy {
        simpleIcon("BreezeExitApp") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(10.09f, 15.59f); lineTo(11.5f, 17f); lineTo(16.5f, 12f); lineTo(11.5f, 7f); lineTo(10.09f, 8.41f); lineTo(12.67f, 11f); horizontalLineTo(3f); verticalLineTo(13f); horizontalLineTo(12.67f); close()
                moveTo(19f, 3f); horizontalLineTo(5f)
                curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f); verticalLineTo(9f); horizontalLineTo(5f); verticalLineTo(5f); horizontalLineTo(19f); verticalLineTo(19f); horizontalLineTo(5f); verticalLineTo(15f); horizontalLineTo(3f); verticalLineTo(19f)
                curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f); horizontalLineTo(19f)
                curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); verticalLineTo(5f)
                curveTo(21f, 3.9f, 20.1f, 3f, 19f, 3f); close()
            }
        }
    }

    val DarkMode: ImageVector by lazy {
        simpleIcon("BreezeDarkMode") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 3f)
                curveTo(7.03f, 3f, 3f, 7.03f, 3f, 12f)
                reflectiveCurveTo(7.03f, 21f, 12f, 21f)
                reflectiveCurveTo(21f, 16.97f, 21f, 12f)
                curveTo(21f, 11.54f, 20.96f, 11.08f, 20.9f, 10.64f)
                curveTo(19.92f, 12.01f, 18.32f, 12.9f, 16.5f, 12.9f)
                curveTo(13.46f, 12.9f, 11f, 10.44f, 11f, 7.4f)
                curveTo(11f, 5.58f, 11.89f, 3.98f, 13.26f, 3f)
                curveTo(12.85f, 3f, 12.43f, 3f, 12f, 3f); close()
            }
        }
    }

    val LightMode: ImageVector by lazy {
        simpleIcon("BreezeLightMode") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 7f)
                curveTo(9.24f, 7f, 7f, 9.24f, 7f, 12f)
                reflectiveCurveTo(9.24f, 17f, 12f, 17f)
                reflectiveCurveTo(17f, 14.76f, 17f, 12f)
                reflectiveCurveTo(14.76f, 7f, 12f, 7f); close()
                moveTo(11f, 1f); horizontalLineTo(13f); verticalLineTo(4f); horizontalLineTo(11f); close()
                moveTo(11f, 20f); horizontalLineTo(13f); verticalLineTo(23f); horizontalLineTo(11f); close()
                moveTo(1f, 11f); horizontalLineTo(4f); verticalLineTo(13f); horizontalLineTo(1f); close()
                moveTo(20f, 11f); horizontalLineTo(23f); verticalLineTo(13f); horizontalLineTo(20f); close()
                moveTo(4.22f, 5.64f); lineTo(5.64f, 4.22f); lineTo(7.76f, 6.34f); lineTo(6.34f, 7.76f); close()
                moveTo(16.24f, 17.66f); lineTo(17.66f, 16.24f); lineTo(19.78f, 18.36f); lineTo(18.36f, 19.78f); close()
                moveTo(18.36f, 4.22f); lineTo(19.78f, 5.64f); lineTo(17.66f, 7.76f); lineTo(16.24f, 6.34f); close()
                moveTo(6.34f, 16.24f); lineTo(7.76f, 17.66f); lineTo(5.64f, 19.78f); lineTo(4.22f, 18.36f); close()
            }
        }
    }

    val Contrast: ImageVector by lazy {
        simpleIcon("BreezeContrast") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2f)
                curveTo(6.48f, 2f, 2f, 6.48f, 2f, 12f)
                reflectiveCurveTo(6.48f, 22f, 12f, 22f)
                reflectiveCurveTo(22f, 17.52f, 22f, 12f)
                reflectiveCurveTo(17.52f, 2f, 12f, 2f)
                close()
                moveTo(12f, 20f)
                verticalLineTo(4f)
                curveTo(16.41f, 4f, 20f, 7.59f, 20f, 12f)
                reflectiveCurveTo(16.41f, 20f, 12f, 20f)
                close()
            }
        }
    }

    val ThemeBadge: ImageVector by lazy {
        simpleIcon("BreezeThemeBadge") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(20f, 8.69f)
                verticalLineTo(4f)
                horizontalLineTo(15.31f)
                lineTo(12f, 0.69f)
                lineTo(8.69f, 4f)
                horizontalLineTo(4f)
                verticalLineTo(8.69f)
                lineTo(0.69f, 12f)
                lineTo(4f, 15.31f)
                verticalLineTo(20f)
                horizontalLineTo(8.69f)
                lineTo(12f, 23.31f)
                lineTo(15.31f, 20f)
                horizontalLineTo(20f)
                verticalLineTo(15.31f)
                lineTo(23.31f, 12f)
                lineTo(20f, 8.69f)
                close()
                moveTo(12f, 18f)
                verticalLineTo(6f)
                curveTo(15.31f, 6f, 18f, 8.69f, 18f, 12f)
                reflectiveCurveTo(15.31f, 18f, 12f, 18f)
                close()
            }
        }
    }

    val DarkModeStars: ImageVector by lazy {
        simpleIcon("BreezeDarkModeStars") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.1f, 3.05f)
                curveTo(6.5f, 3.5f, 3f, 7.35f, 3f, 12f)
                curveTo(3f, 16.97f, 7.03f, 21f, 12f, 21f)
                curveTo(15.65f, 21f, 18.8f, 18.82f, 20.22f, 15.7f)
                curveTo(19.2f, 16.1f, 18.08f, 16.3f, 16.9f, 16.3f)
                curveTo(12.2f, 16.3f, 8.4f, 12.5f, 8.4f, 7.8f)
                curveTo(8.4f, 5.95f, 9.0f, 4.25f, 10.0f, 2.86f)
                curveTo(10.36f, 2.88f, 10.74f, 2.95f, 11.1f, 3.05f)
                close()
                moveTo(18f, 4f)
                lineTo(18.9f, 6.1f)
                lineTo(21f, 7f)
                lineTo(18.9f, 7.9f)
                lineTo(18f, 10f)
                lineTo(17.1f, 7.9f)
                lineTo(15f, 7f)
                lineTo(17.1f, 6.1f)
                close()
                moveTo(14f, 2f)
                lineTo(14.55f, 3.45f)
                lineTo(16f, 4f)
                lineTo(14.55f, 4.55f)
                lineTo(14f, 6f)
                lineTo(13.45f, 4.55f)
                lineTo(12f, 4f)
                lineTo(13.45f, 3.45f)
                close()
            }
        }
    }

    val TabGroup: ImageVector by lazy {
        simpleIcon("BreezeTabGroup") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 6f); horizontalLineTo(2f); verticalLineTo(20f)
                curveTo(2f, 21.1f, 2.9f, 22f, 4f, 22f); horizontalLineTo(18f); verticalLineTo(20f); horizontalLineTo(4f); verticalLineTo(6f); close()
                moveTo(20f, 2f); horizontalLineTo(8f)
                curveTo(6.9f, 2f, 6f, 2.9f, 6f, 4f); verticalLineTo(16f)
                curveTo(6f, 17.1f, 6.9f, 18f, 8f, 18f); horizontalLineTo(20f)
                curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f); verticalLineTo(4f)
                curveTo(22f, 2.9f, 21.1f, 2f, 20f, 2f); close()
                moveTo(20f, 16f); horizontalLineTo(8f); verticalLineTo(4f); horizontalLineTo(20f); verticalLineTo(16f); close()
            }
        }
    }

    val Undo: ImageVector by lazy {
        simpleIcon("BreezeUndo") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.5f, 8f)
                curveTo(9.85f, 8f, 7.45f, 8.99f, 5.6f, 10.6f)
                lineTo(2f, 7f)
                verticalLineTo(16f)
                horizontalLineTo(11f)
                lineTo(7.38f, 12.38f)
                curveTo(8.77f, 11.22f, 10.54f, 10.5f, 12.5f, 10.5f)
                curveTo(16.04f, 10.5f, 19.05f, 12.81f, 20.1f, 16f)
                lineTo(22.47f, 15.22f)
                curveTo(21.08f, 11.03f, 17.15f, 8f, 12.5f, 8f)
                close()
            }
        }
    }

    val Redo: ImageVector by lazy {
        simpleIcon("BreezeRedo") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(18.4f, 10.6f)
                curveTo(16.55f, 8.99f, 14.15f, 8f, 11.5f, 8f)
                curveTo(6.85f, 8f, 2.92f, 11.03f, 1.54f, 15.22f)
                lineTo(3.9f, 16f)
                curveTo(4.95f, 12.81f, 7.95f, 10.5f, 11.5f, 10.5f)
                curveTo(13.45f, 10.5f, 15.23f, 11.22f, 16.62f, 12.38f)
                lineTo(13f, 16f)
                horizontalLineTo(22f)
                verticalLineTo(7f)
                lineTo(18.4f, 10.6f)
                close()
            }
        }
    }

    val Shrink: ImageVector by lazy {
        simpleIcon("BreezeShrink") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(22f, 3.41f)
                lineTo(16.71f, 8.7f)
                lineTo(20f, 12f)
                horizontalLineTo(12f)
                verticalLineTo(4f)
                lineTo(15.29f, 7.29f)
                lineTo(20.59f, 2f)
                lineTo(22f, 3.41f)
                close()
                moveTo(3.41f, 22f)
                lineTo(8.7f, 16.71f)
                lineTo(12f, 20f)
                verticalLineTo(12f)
                horizontalLineTo(4f)
                lineTo(7.29f, 15.29f)
                lineTo(2f, 20.59f)
                lineTo(3.41f, 22f)
                close()
            }
        }
    }

    val Expand: ImageVector by lazy {
        simpleIcon("BreezeExpand") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 11f)
                verticalLineTo(3f)
                horizontalLineTo(13f)
                lineTo(16.29f, 6.29f)
                lineTo(6.29f, 16.29f)
                lineTo(3f, 13f)
                verticalLineTo(21f)
                horizontalLineTo(11f)
                lineTo(7.71f, 17.71f)
                lineTo(17.71f, 7.71f)
                lineTo(21f, 11f)
                close()
            }
        }
    }

    val Visibility: ImageVector by lazy {
        simpleIcon("BreezeVisibility") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 4.5f)
                curveTo(7f, 4.5f, 2.73f, 7.61f, 1f, 12f)
                curveTo(2.73f, 16.39f, 7f, 19.5f, 12f, 19.5f)
                reflectiveCurveTo(21.27f, 16.39f, 23f, 12f)
                curveTo(21.27f, 7.61f, 17f, 4.5f, 12f, 4.5f)
                close()
                moveTo(12f, 17f)
                curveTo(9.24f, 17f, 7f, 14.76f, 7f, 12f)
                reflectiveCurveTo(9.24f, 7f, 12f, 7f)
                reflectiveCurveTo(17f, 9.24f, 17f, 12f)
                reflectiveCurveTo(14.76f, 17f, 12f, 17f)
                close()
                moveTo(12f, 9f)
                curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
                reflectiveCurveTo(10.34f, 15f, 12f, 15f)
                reflectiveCurveTo(15f, 13.66f, 15f, 12f)
                reflectiveCurveTo(13.66f, 9f, 12f, 9f)
                close()
            }
        }
    }

    val SplitScreen: ImageVector by lazy {
        simpleIcon("BreezeSplitScreen") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 3.5f)
                horizontalLineTo(19f)
                curveTo(19.83f, 3.5f, 20.5f, 4.17f, 20.5f, 5f)
                verticalLineTo(9.2f)
                curveTo(20.5f, 10.03f, 19.83f, 10.7f, 19f, 10.7f)
                horizontalLineTo(5f)
                curveTo(4.17f, 10.7f, 3.5f, 10.03f, 3.5f, 9.2f)
                verticalLineTo(5f)
                curveTo(3.5f, 4.17f, 4.17f, 3.5f, 5f, 3.5f)
                close()
                moveTo(5f, 13.3f)
                horizontalLineTo(19f)
                curveTo(19.83f, 13.3f, 20.5f, 13.97f, 20.5f, 14.8f)
                verticalLineTo(19f)
                curveTo(20.5f, 19.83f, 19.83f, 20.5f, 19f, 20.5f)
                horizontalLineTo(5f)
                curveTo(4.17f, 20.5f, 3.5f, 19.83f, 3.5f, 19f)
                verticalLineTo(14.8f)
                curveTo(3.5f, 13.97f, 4.17f, 13.3f, 5f, 13.3f)
                close()
            }
        }
    }

    val LongScreenshot: ImageVector by lazy {
        simpleIcon("BreezeLongScreenshot") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 2.5f)
                horizontalLineTo(17.5f)
                curveTo(18.33f, 2.5f, 19f, 3.17f, 19f, 4f)
                verticalLineTo(20f)
                curveTo(19f, 20.83f, 18.33f, 21.5f, 17.5f, 21.5f)
                horizontalLineTo(6.5f)
                curveTo(5.67f, 21.5f, 5f, 20.83f, 5f, 20f)
                verticalLineTo(4f)
                curveTo(5f, 3.17f, 5.67f, 2.5f, 6.5f, 2.5f)
                close()
                moveTo(9f, 7f)
                horizontalLineTo(15f)
                moveTo(9f, 10.5f)
                horizontalLineTo(15f)
                moveTo(12f, 13.5f)
                verticalLineTo(18f)
                moveTo(9.8f, 15.8f)
                lineTo(12f, 18f)
                lineTo(14.2f, 15.8f)
            }
        }
    }

    val SwapVert: ImageVector by lazy {
        simpleIcon("BreezeSwapVert") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(16f, 17.01f)
                verticalLineTo(10f)
                horizontalLineTo(14f)
                verticalLineTo(17.01f)
                horizontalLineTo(11f)
                lineTo(15f, 21f)
                lineTo(19f, 17.01f)
                horizontalLineTo(16f)
                close()
                moveTo(9f, 3f)
                lineTo(5f, 6.99f)
                horizontalLineTo(8f)
                verticalLineTo(14f)
                horizontalLineTo(10f)
                verticalLineTo(6.99f)
                horizontalLineTo(13f)
                lineTo(9f, 3f)
                close()
            }
        }
    }

    private fun simpleIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }
}
