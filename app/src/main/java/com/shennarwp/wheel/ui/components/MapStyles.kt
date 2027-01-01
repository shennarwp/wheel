package com.shennarwp.wheel.ui.components

import com.shennarwp.wheel.core.model.ClusterDesign
import com.shennarwp.wheel.ui.theme.ClusterStyle

private const val DARK_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#17191b"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#a9adac"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#0c0d0e"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#34383a"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2c3032"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#3a3e40"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#1d2e38"}]}
]"""

private const val BLUE_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#06112a"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#aab8cc"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#06112a"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#2a3b57"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2b4468"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#47699b"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#0d2e62"}]}
]"""

/** After the navigation screen of the W220. */
private const val SCREEN_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#2c3030"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#ffffff"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#1c2020"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#24502d"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#59636a"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#d3dfeb"}]},
{"featureType":"road","elementType":"labels.text.stroke","stylers":[{"color":"#1c2020"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#dda84a"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#7cc0ee"}]}
]"""

private const val LIGHT_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#f2efe7"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#55607a"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#fffbf5"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#cfefc2"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#c9c4b6"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#ffffff"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#fde7b0"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#a9dbfa"}]}
]"""

/** By day in the W212, after a screen that has switched to its bright colours. */
private const val SILVER_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#ccd3cf"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#2f3638"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#e6ebe8"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#b7c7b4"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#98a19d"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#f4f6f4"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#ffffff"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#9dbccb"}]}
]"""

private const val GREEN_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#23292a"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#aeb4b1"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#16191a"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#24392a"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#4a5355"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#3a4244"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#55605f"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#22394b"}]}
]"""

private const val BLACK_MAP_STYLE = """[
{"elementType":"geometry","stylers":[{"color":"#15191d"}]},
{"elementType":"labels.icon","stylers":[{"visibility":"off"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#a5abb3"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#0b0d0f"}]},
{"featureType":"poi","stylers":[{"visibility":"off"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"visibility":"on"},{"color":"#16241c"}]},
{"featureType":"transit","stylers":[{"visibility":"off"}]},
{"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#3a4149"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2a3138"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#3d4650"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#17324a"}]}
]"""

/** Only the W212 has two styles, of which the dark one is for the [isNight]. */
internal fun mapStyle(isNight: Boolean = false): String = when (ClusterStyle.design) {
    ClusterDesign.W201, ClusterDesign.W204, ClusterDesign.R50 -> DARK_MAP_STYLE
    ClusterDesign.W206 -> BLUE_MAP_STYLE
    ClusterDesign.W212 -> if (isNight) DARK_MAP_STYLE else SILVER_MAP_STYLE
    ClusterDesign.W220 -> SCREEN_MAP_STYLE
    ClusterDesign.LIGHT_BLUE -> LIGHT_MAP_STYLE
    ClusterDesign.DARK_GREEN -> GREEN_MAP_STYLE
    ClusterDesign.ONE_UI_DARK -> BLACK_MAP_STYLE
}

/** The same with brighter roads, since the recording page is dimmed at night. Light maps stay clear enough. */
internal fun nightMapStyle(): String = if (ClusterStyle.isLight) mapStyle() else mapStyle(isNight = true).removeSuffix("\n]") + """,
{"featureType":"road","elementType":"geometry","stylers":[{"lightness":25}]},
{"elementType":"labels.text.fill","stylers":[{"lightness":25}]}
]"""

/** The map for a picture, which cannot be zoomed: with the names of towns and clearer roads. */
internal fun detailedMapStyle(): String {
    val lightness = if (ClusterStyle.isLight || ClusterStyle.isW212) -15 else 15
    val details = """,
{"featureType":"administrative.locality","elementType":"labels","stylers":[{"visibility":"on"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"lightness":$lightness}]}
]"""
    return mapStyle().removeSuffix("\n]") + details
}
