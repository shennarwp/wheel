package com.shennarwp.wheel.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object WheelIcons {
    val Back = line("M20 12H4M11 5l-7 7 7 7")
    val Battery = line("M4 8h16v11H4zM7 8V5h3v3M14 8V5h3v3M7 13h3M14 13h3M15.5 11.5v3")
    val Bell = line("M6 17V11a6 6 0 0 1 12 0v6zM4 17h16M10.5 20h3")
    val Bluetooth = line("M7 8l10 8-5 4V4l5 4-10 8")
    val Automatic = line("M12 4a8 8 0 1 0 8 8M12 8v4l3 2M15 4h5v5M20 4l-4 4")
    val Calendar = line("M4 6h16v14H4zM4 10.5h16M8 3.5v5M16 3.5v5")
    val Camera = line("M4 8h4l2-3h4l2 3h4v11H4zM12 10a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z")
    val Car = line("M4 17v-5l2.5-5h11L20 12v5zM4 12h16M7 17v2M17 17v2")
    val Check = line("M5 12.5l5 5L19 7")
    val ChevronBack = line("M15 5l-7 7 7 7")
    val Chevron = line("M9 5l7 7-7 7")
    val Close = line("M6 6l12 12M18 6L6 18")
    val Cut = line("M8 7a2.500 2.500 0 1 0-5 0 2.500 2.500 0 0 0 5 0zM8 17a2.500 2.500 0 1 0-5 0 2.500 2.500 0 0 0 5 0zM7.6 8.5L20 18M7.6 15.5L20 6")
    val Dial = line("M4.5 17a9 9 0 1 1 15 0M12 14l4-5")
    val Download = line("M12 4v11M7 11l5 5 5-5M5 20h14")
    val Edit = line("M4 20l1-4L16 5l3 3L8 19z")
    val Expand = line("M6 9.5l6 6 6-6")
    val Faster = line("M4 6l7 6-7 6zM13 6l7 6-7 6z")
    val Gps = line("M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM12 3v4M12 17v4M3 12h4M17 12h4")
    val Home = line("M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val List = line("M9 6h11M9 12h11M9 18h11M4 6h1M4 12h1M4 18h1")
    val Map = line("M3 6l6-2 6 2 6-2v14l-6 2-6-2-6 2zM9 4v14M15 6v14")
    val Minus = line("M5 12h14")
    val Moon = line("M19.5 14.500a8 8 0 1 1-10-10 6.500 6.500 0 0 0 10 10z")
    val Navigation = line("M12 4l7 16-7-4-7 4z")
    val Picture = line("M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15.5 8.5v.01")
    val Pin = line("M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11zM12 7.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5z")
    val Place = line("M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11zM12 8v3l2 1")
    val Plus = line("M12 5v14M5 12h14")
    val Record = line("M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 9.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5zM12 11.5v1M11.5 12h1")
    val Settings = line("M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4")
    val Share = line("M12 15V4M8 8l4-4 4 4M5 13v7h14v-7")
    val Slower = line("M11 6l-7 6 7 6zM20 6l-7 6 7 6z")
    val Trash = line("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13")
    val Undo = line("M9 5L4 10l5 5M4 10h10a5 5 0 0 1 0 10h-3")
    val Upload = line("M12 16V5M7 9l5-5 5 5M5 20h14")

    val NextTrack = solid("M3 6v12l8-6zM11 6v12l8-6zM19 6h2v12h-2z")
    val Pause = solid("M6 4h4v16H6zM14 4h4v16h-4z")
    val Play = solid("M7 4l13 8-13 8z")
    val PreviousTrack = solid("M21 6v12l-8-6zM13 6v12l-8-6zM5 6H3v12h2z")
    val Stop = solid("M5 5h14v14H5z")

    /** Play and stop as outlines around a small solid sign. */
    val PlayOutlined = outlined("M5 3L21.500 12L5 21z", "M9 9L14.500 12L9 15z")
    val StopOutlined = outlined("M5.500 2.500h13a3 3 0 0 1 3 3v13a3 3 0 0 1-3 3h-13a3 3 0 0 1-3-3v-13a3 3 0 0 1 3-3z", "M8 8h8v8H8z")

    private fun line(data: String): ImageVector = builder().addPath(
        pathData = addPathNodes(data),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

    private fun outlined(outline: String, sign: String): ImageVector = builder().addPath(
        pathData = addPathNodes(outline),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.3f,
        strokeLineJoin = StrokeJoin.Round,
    ).addPath(pathData = addPathNodes(sign), fill = SolidColor(Color.Black)).build()

    private fun solid(data: String): ImageVector = builder().addPath(
        pathData = addPathNodes(data),
        fill = SolidColor(Color.Black),
    ).build()

    private fun builder() = ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
}
