package com.shennarwp.wheel.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

object WheelIcons {
    private const val RAISED_CLOUD = "M7 14.500a4 4 0 0 1-.5-7.950 5.500 5.500 0 0 1 10.700-.550A4.300 4.300 0 0 1 17 14.500z"
    private const val LOW_CLOUD = "M9.500 19.500a3.500 3.500 0 0 1-.4-7 4.800 4.800 0 0 1 9.300-.4A3.800 3.800 0 0 1 18 19.500z"
    private const val STAR = "M12 3.200l2.700 5.500 6 .9-4.350 4.250 1 6L12 17l-5.350 2.850 1-6L3.300 9.600l6-.9z"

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
    val Chart = line("M4 4v16h16M7.5 15l4-5 3 3 5-7")
    val Cloud = line("M7 18.500a4 4 0 0 1-.5-7.950 5.500 5.500 0 0 1 10.700-.550A4.300 4.300 0 0 1 17 18.500z")
    val Clock = line("M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM8.500 9.500L12 12l5-1.500")
    val Close = line("M6 6l12 12M18 6L6 18")
    val Cut = line("M8 7a2.500 2.500 0 1 0-5 0 2.500 2.500 0 0 0 5 0zM8 17a2.500 2.500 0 1 0-5 0 2.500 2.500 0 0 0 5 0zM7.6 8.5L20 18M7.6 15.5L20 6")
    val Dial = line("M4.5 17a9 9 0 1 1 15 0M12 14l4-5")
    val Download = line("M12 4v11M7 11l5 5 5-5M5 20h14")
    val Edit = line("M4 20l1-4L16 5l3 3L8 19z")
    val Expand = line("M6 9.5l6 6 6-6")
    val Faster = line("M4 6l7 6-7 6zM13 6l7 6-7 6z")
    val Fuel = line("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M3.500 20h12M7.500 7.500h4v4h-4zM14 12h1.500a1.500 1.500 0 0 1 1.500 1.500V16a1.500 1.500 0 0 0 3 0V8.500L17 5.500")
    val Gps = line("M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM12 3v4M12 17v4M3 12h4M17 12h4")
    val Home = line("M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val Key = line("M6.500 6.800a5.200 5.200 0 1 0 0 10.400 5.200 5.200 0 0 0 0-10.400zM11.700 12H23v4.600M18.300 12v3.600")
    val List = line("M9 6h11M9 12h11M9 18h11M4 6h1M4 12h1M4 18h1")
    val Map = line("M3 6l6-2 6 2 6-2v14l-6 2-6-2-6 2zM9 4v14M15 6v14")
    val Minus = line("M5 12h14")
    val Moon = line("M19.5 14.500a8 8 0 1 1-10-10 6.500 6.500 0 0 0 10 10z")
    val Navigation = line("M12 4l7 16-7-4-7 4z")
    val Picture = line("M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15.5 8.5v.01")
    val Pin = line("M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11zM12 7.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5z")
    val Place = line("M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11zM12 8v3l2 1")
    val Plus = line("M12 5v14M5 12h14")
    val Receipt = line("M6 3.500h12v17l-2-1.500-2 1.500-2-1.500-2 1.500-2-1.500-2 1.500zM9 8h6M9 12h6")
    val Refresh = line("M20 4v6h-6M19.500 14.500A8 8 0 1 1 17.800 6.500L20 10")
    val Search = line("M10.5 4a6.500 6.500 0 1 0 0 13 6.500 6.500 0 0 0 0-13zM15.300 15.300L20.500 20.500")
    val Settings = line("M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4")
    val Share = line("M12 15V4M8 8l4-4 4 4M5 13v7h14v-7")
    val Signal = line("M5 19v-3M10 19v-6M15 19v-9M20 19V6")
    val Slower = line("M11 6l-7 6 7 6zM20 6l-7 6 7 6z")
    val Star = line(STAR)
    val Tag = line("M4 4h8l8.500 8.500-8 8L4 12zM8 7.900v.2")
    val Trash = line("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13")
    val Undo = line("M9 5L4 10l5 5M4 10h10a5 5 0 0 1 0 10h-3")
    val Upload = line("M12 16V5M7 9l5-5 5 5M5 20h14")

    // The weather, together with Cloud and Moon.
    val Sun = line("M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M5.300 18.700l1.400-1.400M17.300 6.700l1.400-1.400")
    val SunCloud = line(LOW_CLOUD + "M4.900 11.100A4 4 0 1 1 11.900 7.700M8 1.500v.8M1 8.600h.8M2.900 3.500l.6.6M13.100 3.500l-.6.6")
    val MoonCloud = line(LOW_CLOUD + "M5.200 12.400A5 5 0 0 1 7.500 3.200a4 4 0 0 0 4.900 4.700")
    val Fog = line(RAISED_CLOUD + "M4.500 18h15M7.500 21.500h9")
    val Drizzle = line(RAISED_CLOUD + "M8 18v.6M12 20.500v.6M16 18v.6")
    val Rain = line(RAISED_CLOUD + "M8.600 17.800l-1.200 3.500M12.600 17.800l-1.200 3.500M16.600 17.800l-1.200 3.500")
    val FreezingRain = line(RAISED_CLOUD + "M7.600 17.800l-1.200 3.500M17.600 17.800l-1.200 3.500M12 17.700v3.800M10.350 18.650l3.300 1.900M13.650 18.650l-3.300 1.900")
    val Snow = line(RAISED_CLOUD + "M8 17.700v3.800M6.350 18.650l3.300 1.900M9.650 18.650l-3.300 1.900M16 17.700v3.800M14.350 18.650l3.300 1.900M17.650 18.650l-3.300 1.900")
    val Thunder = line(RAISED_CLOUD + "M12.700 16.800l-2.700 2.900h4l-2.700 2.900")

    val NextTrack = solid("M3 6v12l8-6zM11 6v12l8-6zM19 6h2v12h-2z")
    val Pause = solid("M6 4h4v16H6zM14 4h4v16h-4z")
    val Play = solid("M7 4l13 8-13 8z")
    val PreviousTrack = solid("M21 6v12l-8-6zM13 6v12l-8-6zM5 6H3v12h2z")
    val StarFilled = solid(STAR)
    val Stop = solid("M5 5h14v14H5z")

    /** Play and stop as outlines around a small solid sign. */
    val PlayOutlined = outlined("M5 3L21.500 12L5 21z", "M9 9L14.500 12L9 15z")
    val StopOutlined = outlined("M5.500 2.500h13a3 3 0 0 1 3 3v13a3 3 0 0 1-3 3h-13a3 3 0 0 1-3-3v-13a3 3 0 0 1 3-3z", "M8 8h8v8H8z")

    /** A ring around a full dot. */
    val RecordLamp = builder().addPath(
        pathData = addPathNodes("M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 0 0 0-17z"),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
    ).addPath(
        pathData = addPathNodes("M12 7.800a4.200 4.200 0 1 0 0 8.400 4.200 4.200 0 0 0 0-8.400z"),
        fill = SolidColor(Color.Black),
    ).build()

    val LowBeam = ImageVector.Builder(
        defaultWidth = 34.dp,
        defaultHeight = 25.4.dp,
        viewportWidth = 362f,
        viewportHeight = 270f,
    ).addGroup(translationX = -44f, translationY = -82f).addPath(
        pathData = addPathNodes(
            "M247 117C325 120 382 160 382 203C382 243 310 285 218 292C188 235 188 165 247 117Z" +
                "M65 171L182 135M65 211L172 178M65 251L167 219M65 291L170 258M65 330L182 294",
        ),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 22f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).clearGroup().build()

    /** With straight beams of equal length, for lamps that are lit symbols. */
    val LowBeamLamp = line(
        "M13 5.500C18.500 5.500 22.500 8.300 22.500 12S18.500 18.500 13 18.500C11.700 14.500 11.700 9.500 13 5.500z" +
            "M1.800 7.300L9.300 6M1.800 10.100L8.900 8.900M1.800 12.900L8.700 11.800M1.800 15.700L8.900 14.700M1.800 18.500L9.300 17.600",
        width = 1.5f,
    )

    /** The low beam lamp of the W220 design, with four broader rays. */
    val LowBeamWide = line(
        "M13 5.500C18.500 5.500 22.500 8.300 22.500 12S18.500 18.500 13 18.500C11.700 14.500 11.700 9.500 13 5.500z" +
            "M2 7.600L9.300 6.300M2 10.700L8.900 9.600M2 13.800L8.800 12.800M2 16.900L8.900 16",
        width = 1.7f,
    )

    private fun line(data: String, width: Float = 1.9f): ImageVector = builder().addPath(
        pathData = addPathNodes(data),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = width,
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
