package fi.kaunokki.v2.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object KaunokkiIcons {

    private val Ink = SolidColor(Color.Black)

    private fun icon(
        name: String,
        strokeWidth: Float = 1.9f,
        autoMirror: Boolean = false,
        block: PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror
    ).apply {
        path(
            stroke = Ink,
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, true, true, cx - r, cy)
        arcTo(r, r, 0f, true, true, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        moveTo(l + rad, t)
        lineTo(r - rad, t)
        quadTo(r, t, r, t + rad)
        lineTo(r, b - rad)
        quadTo(r, b, r - rad, b)
        lineTo(l + rad, b)
        quadTo(l, b, l, b - rad)
        lineTo(l, t + rad)
        quadTo(l, t, l + rad, t)
        close()
    }

    private fun PathBuilder.line(x1: Float, y1: Float, x2: Float, y2: Float) {
        moveTo(x1, y1)
        lineTo(x2, y2)
    }

    val Add: ImageVector by lazy {
        icon("Add") {
            line(12f, 5f, 12f, 19f)
            line(5f, 12f, 19f, 12f)
        }
    }

    val ArrowBack: ImageVector by lazy {
        icon("ArrowBack", autoMirror = true) {
            moveTo(15f, 5f)
            lineTo(8f, 12f)
            lineTo(15f, 19f)
        }
    }

    val AttachFile: ImageVector by lazy {
        icon("AttachFile") {
            moveTo(16.5f, 7.5f)
            lineTo(9.8f, 14.2f)
            arcTo(2.1f, 2.1f, 0f, true, false, 12.8f, 17.2f)
            lineTo(19.3f, 10.7f)
            arcTo(4.2f, 4.2f, 0f, true, false, 13.3f, 4.7f)
            lineTo(6.5f, 11.5f)
            arcTo(6f, 6f, 0f, false, false, 15f, 20f)
            lineTo(20f, 15f)
        }
    }

    val BeachAccess: ImageVector by lazy {
        icon("BeachAccess") {
            // Sun / umbrella canopy
            moveTo(4f, 12f)
            arcTo(8f, 8f, 0f, false, true, 20f, 12f)
            close()
            line(12f, 4f, 12f, 3f)
            moveTo(12f, 12f)
            lineTo(12f, 18.5f)
            arcTo(2f, 2f, 0f, false, false, 16f, 18.5f)
        }
    }

    val CalendarMonth: ImageVector by lazy {
        icon("CalendarMonth") {
            roundRect(3.5f, 5f, 20.5f, 20.5f, 2.5f)
            line(8f, 3f, 8f, 6.5f)
            line(16f, 3f, 16f, 6.5f)
            line(3.5f, 10f, 20.5f, 10f)
            line(8f, 14f, 8.1f, 14f)
            line(12f, 14f, 12.1f, 14f)
            line(16f, 14f, 16.1f, 14f)
            line(8f, 17.5f, 8.1f, 17.5f)
            line(12f, 17.5f, 12.1f, 17.5f)
        }
    }

    val Campaign: ImageVector by lazy {
        icon("Campaign") {
            moveTo(4f, 10f)
            lineTo(8f, 10f)
            lineTo(17f, 5.5f)
            lineTo(17f, 18.5f)
            lineTo(8f, 14f)
            lineTo(4f, 14f)
            close()
            moveTo(7.5f, 14f)
            lineTo(9f, 19.5f)
            moveTo(20f, 9.5f)
            arcTo(4f, 4f, 0f, false, true, 20f, 14.5f)
        }
    }

    val Check: ImageVector by lazy {
        icon("Check") {
            moveTo(5f, 12.5f)
            lineTo(9.8f, 17.3f)
            lineTo(19f, 7.5f)
        }
    }

    val CheckCircle: ImageVector by lazy {
        icon("CheckCircle") {
            circle(12f, 12f, 8.5f)
            moveTo(8.5f, 12.3f)
            lineTo(11f, 14.8f)
            lineTo(15.8f, 9.8f)
        }
    }

    val ChevronLeft: ImageVector by lazy {
        icon("ChevronLeft", autoMirror = true) {
            moveTo(14.5f, 6f)
            lineTo(8.5f, 12f)
            lineTo(14.5f, 18f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        icon("ChevronRight", autoMirror = true) {
            moveTo(9.5f, 6f)
            lineTo(15.5f, 12f)
            lineTo(9.5f, 18f)
        }
    }

    val Clock: ImageVector by lazy {
        icon("Clock") {
            circle(12f, 12f, 8.5f)
            moveTo(12f, 7.5f)
            lineTo(12f, 12f)
            lineTo(15.2f, 14f)
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            line(6f, 6f, 18f, 18f)
            line(18f, 6f, 6f, 18f)
        }
    }

    val CloudOff: ImageVector by lazy {
        icon("CloudOff") {
            line(3.5f, 3.5f, 20.5f, 20.5f)
            moveTo(9.5f, 6.2f)
            arcTo(5.5f, 5.5f, 0f, false, true, 17.5f, 10.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 19.8f, 15.8f)
            moveTo(15.5f, 17.5f)
            lineTo(7f, 17.5f)
            arcTo(4f, 4f, 0f, false, true, 6.5f, 9.6f)
        }
    }

    val ContentCopy: ImageVector by lazy {
        icon("ContentCopy") {
            roundRect(9f, 8f, 19.5f, 20f, 2f)
            moveTo(6f, 16f)
            lineTo(5.5f, 16f)
            quadTo(4f, 16f, 4f, 14.5f)
            lineTo(4f, 5.5f)
            quadTo(4f, 4f, 5.5f, 4f)
            lineTo(14.5f, 4f)
            quadTo(16f, 4f, 16f, 5.5f)
        }
    }

    val Delete: ImageVector by lazy {
        icon("Delete") {
            line(4f, 7f, 20f, 7f)
            moveTo(9.5f, 7f)
            lineTo(9.5f, 4.8f)
            quadTo(9.5f, 4f, 10.3f, 4f)
            lineTo(13.7f, 4f)
            quadTo(14.5f, 4f, 14.5f, 4.8f)
            lineTo(14.5f, 7f)
            moveTo(6.5f, 7f)
            lineTo(7.3f, 18.8f)
            quadTo(7.4f, 20f, 8.6f, 20f)
            lineTo(15.4f, 20f)
            quadTo(16.6f, 20f, 16.7f, 18.8f)
            lineTo(17.5f, 7f)
            line(10f, 11f, 10f, 16f)
            line(14f, 11f, 14f, 16f)
        }
    }

    val Description: ImageVector by lazy {
        icon("Description") {
            moveTo(6f, 3.5f)
            lineTo(14f, 3.5f)
            lineTo(18.5f, 8f)
            lineTo(18.5f, 19.5f)
            quadTo(18.5f, 20.5f, 17.5f, 20.5f)
            lineTo(6.5f, 20.5f)
            quadTo(5.5f, 20.5f, 5.5f, 19.5f)
            lineTo(5.5f, 4.5f)
            quadTo(5.5f, 3.5f, 6f, 3.5f)
            close()
            moveTo(14f, 3.5f)
            lineTo(14f, 8f)
            lineTo(18.5f, 8f)
            line(8.5f, 12.5f, 15.5f, 12.5f)
            line(8.5f, 16f, 13.5f, 16f)
        }
    }

    val Edit: ImageVector by lazy {
        icon("Edit") {
            moveTo(4f, 20f)
            lineTo(8.2f, 19f)
            lineTo(18.8f, 8.4f)
            lineTo(15.6f, 5.2f)
            lineTo(5f, 15.8f)
            close()
            moveTo(13.5f, 7.3f)
            lineTo(16.7f, 10.5f)
        }
    }

    val DoneAll: ImageVector by lazy {
        icon("DoneAll") {
            moveTo(2.5f, 12.5f)
            lineTo(6.5f, 16.5f)
            lineTo(14.5f, 7.5f)
            moveTo(9.5f, 16.5f)
            lineTo(11.5f, 16.5f)
            lineTo(20.5f, 7.5f)
        }
    }

    val EventAvailable: ImageVector by lazy {
        icon("EventAvailable") {
            roundRect(3.5f, 5f, 20.5f, 20.5f, 2.5f)
            line(8f, 3f, 8f, 6.5f)
            line(16f, 3f, 16f, 6.5f)
            line(3.5f, 9.8f, 20.5f, 9.8f)
            moveTo(8.8f, 15.2f)
            lineTo(11f, 17.4f)
            lineTo(15.5f, 12.8f)
        }
    }

    val EventNote: ImageVector by lazy {
        icon("EventNote") {
            roundRect(3.5f, 5f, 20.5f, 20.5f, 2.5f)
            line(8f, 3f, 8f, 6.5f)
            line(16f, 3f, 16f, 6.5f)
            line(3.5f, 9.8f, 20.5f, 9.8f)
            line(7.5f, 13.8f, 16.5f, 13.8f)
            line(7.5f, 17.2f, 13.5f, 17.2f)
        }
    }

    val ExpandLess: ImageVector by lazy {
        icon("ExpandLess") {
            moveTo(6f, 14.5f)
            lineTo(12f, 8.5f)
            lineTo(18f, 14.5f)
        }
    }

    val ExpandMore: ImageVector by lazy {
        icon("ExpandMore") {
            moveTo(6f, 9.5f)
            lineTo(12f, 15.5f)
            lineTo(18f, 9.5f)
        }
    }

    val Folder: ImageVector by lazy {
        icon("Folder") {
            moveTo(3.5f, 7f)
            quadTo(3.5f, 5.5f, 5f, 5.5f)
            lineTo(9.5f, 5.5f)
            lineTo(11.5f, 7.8f)
            lineTo(19f, 7.8f)
            quadTo(20.5f, 7.8f, 20.5f, 9.3f)
            lineTo(20.5f, 17.5f)
            quadTo(20.5f, 19f, 19f, 19f)
            lineTo(5f, 19f)
            quadTo(3.5f, 19f, 3.5f, 17.5f)
            close()
        }
    }

    val Forum: ImageVector by lazy {
        icon("Forum") {
            moveTo(4f, 6.5f)
            quadTo(4f, 4.5f, 6f, 4.5f)
            lineTo(18f, 4.5f)
            quadTo(20f, 4.5f, 20f, 6.5f)
            lineTo(20f, 14.5f)
            quadTo(20f, 16.5f, 18f, 16.5f)
            lineTo(9.5f, 16.5f)
            lineTo(5f, 20f)
            lineTo(5f, 16.5f)
            quadTo(4f, 16.5f, 4f, 14.5f)
            close()
            line(8f, 9.5f, 16f, 9.5f)
            line(8f, 12.8f, 13.5f, 12.8f)
        }
    }

    val Groups: ImageVector by lazy {
        icon("Groups") {
            circle(9.5f, 8.5f, 2.8f)
            moveTo(4f, 18.5f)
            arcTo(5.5f, 4.8f, 0f, false, true, 15f, 18.5f)
            circle(16.2f, 9.2f, 2.2f)
            moveTo(15.5f, 14.2f)
            arcTo(4.2f, 4f, 0f, false, true, 20.5f, 18.5f)
        }
    }

    val Home: ImageVector by lazy {
        icon("Home") {
            moveTo(3.5f, 11f)
            lineTo(12f, 4f)
            lineTo(20.5f, 11f)
            moveTo(6f, 9.5f)
            lineTo(6f, 19.5f)
            lineTo(18f, 19.5f)
            lineTo(18f, 9.5f)
            moveTo(10f, 19.5f)
            lineTo(10f, 14f)
            lineTo(14f, 14f)
            lineTo(14f, 19.5f)
        }
    }

    val LocationOn: ImageVector by lazy {
        icon("LocationOn") {
            moveTo(12f, 20.5f)
            curveTo(12f, 20.5f, 18f, 14.8f, 18f, 10f)
            arcTo(6f, 6f, 0f, true, false, 6f, 10f)
            curveTo(6f, 14.8f, 12f, 20.5f, 12f, 20.5f)
            close()
            circle(12f, 10f, 2.2f)
        }
    }

    val Lock: ImageVector by lazy {
        icon("Lock") {
            roundRect(5.5f, 10.5f, 18.5f, 20f, 2.2f)
            moveTo(8.5f, 10.5f)
            lineTo(8.5f, 7.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 7.5f)
            lineTo(15.5f, 10.5f)
            line(12f, 14.5f, 12f, 16.5f)
        }
    }

    val LockClock: ImageVector by lazy {
        icon("LockClock") {
            moveTo(12.5f, 20f)
            lineTo(7.2f, 20f)
            quadTo(5.2f, 20f, 5.2f, 18f)
            lineTo(5.2f, 12.2f)
            quadTo(5.2f, 10.5f, 7f, 10.5f)
            lineTo(15f, 10.5f)
            moveTo(8f, 10.5f)
            lineTo(8f, 7.2f)
            arcTo(3.2f, 3.2f, 0f, false, true, 14.4f, 7.2f)
            lineTo(14.4f, 10.5f)
            circle(16.8f, 16.8f, 3.8f)
            moveTo(16.8f, 15f)
            lineTo(16.8f, 16.8f)
            lineTo(18.2f, 17.8f)
        }
    }

    val LockOpen: ImageVector by lazy {
        icon("LockOpen") {
            roundRect(5.5f, 10.5f, 18.5f, 20f, 2.2f)
            moveTo(8.5f, 10.5f)
            lineTo(8.5f, 7.3f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.2f, 5.8f)
            line(12f, 14.5f, 12f, 16.5f)
        }
    }

    val MoreVert: ImageVector by lazy {
        icon("MoreVert", strokeWidth = 2.4f) {
            line(12f, 6f, 12.1f, 6f)
            line(12f, 12f, 12.1f, 12f)
            line(12f, 18f, 12.1f, 18f)
        }
    }

    val Notifications: ImageVector by lazy {
        icon("Notifications") {
            moveTo(6.5f, 16f)
            lineTo(17.5f, 16f)
            lineTo(16.5f, 14f)
            lineTo(16.5f, 10f)
            arcTo(4.5f, 4.5f, 0f, false, false, 7.5f, 10f)
            lineTo(7.5f, 14f)
            close()
            moveTo(10f, 19f)
            arcTo(2f, 2f, 0f, false, false, 14f, 19f)
            line(12f, 4f, 12f, 5.2f)
        }
    }

    val OpenInBrowser: ImageVector by lazy {
        icon("OpenInBrowser", autoMirror = true) {
            moveTo(18.5f, 13.5f)
            lineTo(18.5f, 18f)
            quadTo(18.5f, 19.5f, 17f, 19.5f)
            lineTo(6f, 19.5f)
            quadTo(4.5f, 19.5f, 4.5f, 18f)
            lineTo(4.5f, 7f)
            quadTo(4.5f, 5.5f, 6f, 5.5f)
            lineTo(10.5f, 5.5f)
            moveTo(14.5f, 4.5f)
            lineTo(19.5f, 4.5f)
            lineTo(19.5f, 9.5f)
            line(11.5f, 12.5f, 19.2f, 4.8f)
        }
    }

    val Phone: ImageVector by lazy {
        icon("Phone") {
            moveTo(6.5f, 4.5f)
            lineTo(9.2f, 4.5f)
            lineTo(10.4f, 8.2f)
            lineTo(8.5f, 9.8f)
            curveTo(9.6f, 12.2f, 11.8f, 14.4f, 14.2f, 15.5f)
            lineTo(15.8f, 13.6f)
            lineTo(19.5f, 14.8f)
            lineTo(19.5f, 17.5f)
            quadTo(19.5f, 19.5f, 17.4f, 19.5f)
            curveTo(10.5f, 19.2f, 4.8f, 13.5f, 4.5f, 6.6f)
            quadTo(4.5f, 4.5f, 6.5f, 4.5f)
            close()
        }
    }

    val PowerSettingsNew: ImageVector by lazy {
        icon("PowerSettingsNew") {
            line(12f, 4f, 12f, 11.5f)
            moveTo(16.6f, 6.8f)
            arcTo(7.2f, 7.2f, 0f, true, true, 7.4f, 6.8f)
        }
    }

    val Refresh: ImageVector by lazy {
        icon("Refresh") {
            moveTo(19f, 12f)
            arcTo(7f, 7f, 0f, true, true, 16.9f, 7f)
            moveTo(19f, 4.5f)
            lineTo(19f, 8.5f)
            lineTo(15f, 8.5f)
        }
    }

    val Search: ImageVector by lazy {
        icon("Search") {
            circle(10.8f, 10.8f, 6.3f)
            line(15.5f, 15.5f, 19.8f, 19.8f)
        }
    }

    val Send: ImageVector by lazy {
        icon("Send", autoMirror = true) {
            moveTo(21f, 3f)
            lineTo(14.5f, 21f)
            lineTo(11f, 13f)
            lineTo(3f, 9.5f)
            close()
            line(21f, 3f, 11f, 13f)
        }
    }

    val Settings: ImageVector by lazy {
        icon("Settings", strokeWidth = 1.8f) {
            moveTo(10.4f, 5.5f)
            lineTo(10.4f, 3.0f)
            lineTo(13.6f, 3.0f)
            lineTo(13.6f, 5.5f)
            lineTo(16.8f, 7.3f)
            lineTo(19.0f, 6.2f)
            lineTo(20.6f, 8.9f)
            lineTo(18.4f, 10.2f)
            lineTo(18.4f, 13.8f)
            lineTo(20.6f, 15.1f)
            lineTo(19.0f, 17.8f)
            lineTo(16.8f, 16.7f)
            lineTo(13.6f, 18.5f)
            lineTo(13.6f, 21.0f)
            lineTo(10.4f, 21.0f)
            lineTo(10.4f, 18.5f)
            lineTo(7.2f, 16.7f)
            lineTo(5.0f, 17.8f)
            lineTo(3.4f, 15.1f)
            lineTo(5.6f, 13.8f)
            lineTo(5.6f, 10.2f)
            lineTo(3.4f, 8.9f)
            lineTo(5.0f, 6.2f)
            lineTo(7.2f, 7.3f)
            close()
            circle(12f, 12f, 2.9f)
        }
    }

    val Timer: ImageVector by lazy {
        icon("Timer") {
            line(9.5f, 3.5f, 14.5f, 3.5f)
            circle(12f, 13.5f, 7f)
            line(12f, 13.5f, 15f, 10.5f)
        }
    }

    val Today: ImageVector by lazy {
        icon("Today") {
            roundRect(3.5f, 5f, 20.5f, 20.5f, 2.5f)
            line(8f, 3f, 8f, 6.5f)
            line(16f, 3f, 16f, 6.5f)
            line(3.5f, 9.8f, 20.5f, 9.8f)
            roundRect(8.5f, 13f, 12.5f, 17f, 0.8f)
        }
    }

    val VerifiedUser: ImageVector by lazy {
        icon("VerifiedUser") {
            moveTo(12f, 3.5f)
            lineTo(19f, 6.2f)
            lineTo(19f, 11.8f)
            curveTo(19f, 16.2f, 15.8f, 19.3f, 12f, 20.6f)
            curveTo(8.2f, 19.3f, 5f, 16.2f, 5f, 11.8f)
            lineTo(5f, 6.2f)
            close()
            moveTo(9f, 12.2f)
            lineTo(11f, 14.2f)
            lineTo(15.2f, 9.8f)
        }
    }

    val Visibility: ImageVector by lazy {
        icon("Visibility") {
            moveTo(2.8f, 12f)
            curveTo(5f, 7.8f, 8.2f, 6f, 12f, 6f)
            curveTo(15.8f, 6f, 19f, 7.8f, 21.2f, 12f)
            curveTo(19f, 16.2f, 15.8f, 18f, 12f, 18f)
            curveTo(8.2f, 18f, 5f, 16.2f, 2.8f, 12f)
            close()
            circle(12f, 12f, 2.7f)
        }
    }

    val VisibilityOff: ImageVector by lazy {
        icon("VisibilityOff") {
            line(3.5f, 3.5f, 20.5f, 20.5f)
            moveTo(9.8f, 6.3f)
            curveTo(10.5f, 6.1f, 11.2f, 6f, 12f, 6f)
            curveTo(15.8f, 6f, 19f, 7.8f, 21.2f, 12f)
            curveTo(20.3f, 13.7f, 19.2f, 15f, 17.8f, 16f)
            moveTo(14.5f, 17.6f)
            curveTo(13.7f, 17.9f, 12.9f, 18f, 12f, 18f)
            curveTo(8.2f, 18f, 5f, 16.2f, 2.8f, 12f)
            curveTo(3.8f, 10.1f, 5.1f, 8.7f, 6.7f, 7.7f)
        }
    }

    val CalendarGrid: ImageVector by lazy {
        icon("CalendarGrid") {
            roundRect(4f, 4f, 10.5f, 10.5f, 1.8f)
            roundRect(13.5f, 4f, 20f, 10.5f, 1.8f)
            roundRect(4f, 13.5f, 10.5f, 20f, 1.8f)
            roundRect(13.5f, 13.5f, 20f, 20f, 1.8f)
        }
    }

    val ViewList: ImageVector by lazy {
        icon("ViewList", autoMirror = true) {
            line(8.5f, 6.5f, 20f, 6.5f)
            line(8.5f, 12f, 20f, 12f)
            line(8.5f, 17.5f, 20f, 17.5f)
            line(4f, 6.5f, 4.6f, 6.5f)
            line(4f, 12f, 4.6f, 12f)
            line(4f, 17.5f, 4.6f, 17.5f)
        }
    }

    val Keyboard: ImageVector by lazy {
        icon("Keyboard") {
            roundRect(3f, 6f, 21f, 18f, 2.2f)
            line(6.5f, 10f, 7.2f, 10f)
            line(10f, 10f, 10.7f, 10f)
            line(13.5f, 10f, 14.2f, 10f)
            line(17f, 10f, 17.7f, 10f)
            line(7.5f, 13f, 8.2f, 13f)
            line(11.5f, 13f, 12.2f, 13f)
            line(15.5f, 13f, 16.2f, 13f)
            line(8f, 15.8f, 16f, 15.8f)
        }
    }

    val Warning: ImageVector by lazy {
        icon("Warning") {
            moveTo(12f, 4.2f)
            lineTo(20.2f, 19f)
            lineTo(3.8f, 19f)
            close()
            line(12f, 10f, 12f, 13.8f)
            line(12f, 16.4f, 12.1f, 16.4f)
        }
    }

    val Restaurant: ImageVector by lazy {
        icon("Restaurant") {
            line(6f, 4f, 6f, 10f)
            line(8.5f, 4f, 8.5f, 10f)
            line(11f, 4f, 11f, 10f)
            line(6f, 10f, 11f, 10f)
            line(8.5f, 10f, 8.5f, 20f)
            line(16.5f, 4f, 16.5f, 20f)
            moveTo(16.5f, 4f)
            quadTo(19.5f, 6f, 19.5f, 10.5f)
            lineTo(16.5f, 12f)
        }
    }

    val Share: ImageVector by lazy {
        icon("Share") {
            circle(18f, 5.5f, 2.5f)
            circle(6f, 12f, 2.5f)
            circle(18f, 18.5f, 2.5f)
            line(8.2f, 10.7f, 15.8f, 6.8f)
            line(8.2f, 13.3f, 15.8f, 17.2f)
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            line(12f, 4f, 12f, 15f)
            moveTo(7.5f, 10.5f)
            lineTo(12f, 15f)
            lineTo(16.5f, 10.5f)
            moveTo(4.5f, 17f)
            lineTo(4.5f, 19.5f)
            lineTo(19.5f, 19.5f)
            lineTo(19.5f, 17f)
        }
    }

    val Email: ImageVector by lazy {
        icon("Email") {
            roundRect(3f, 5.5f, 21f, 18.5f, 2f)
            moveTo(3.5f, 7f)
            lineTo(12f, 13.2f)
            lineTo(20.5f, 7f)
        }
    }
}
