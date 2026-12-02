package io.github.nanodaovo.shioridcim.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * ============================================================================
 * 跨平台高清矢量图标库（Google 官方 Material Symbols Rounded，Apache-2.0 协议）
 *
 * 所有路径均 1:1 取自 Google Material Symbols 官方 24x24 网格（与 yesicon.app 完全一致），
 * 双端（Windows Desktop + Android）共享且与 Material Design 3 界面风格浑然一体：
 *   1. ResetImage    -> `material-symbols:reset-image-rounded`           （去iOS化 / iConvert 页）
 *   2. EditSquare    -> `material-symbols:edit-square-outline-rounded`   （批量修复页）
 *   3. InstantMix    -> `material-symbols:instant-mix-rounded`           （EXIF 编辑页）
 *   4. History       -> `material-symbols:history-rounded`               （时光机页，位于所有编辑模块下方）
 *   5. Settings      -> `material-symbols:settings-outline-rounded`      （设置页）
 * ============================================================================
 */
object AppIcons {

    /** 将 Google Material Symbols 24x24 原版 SVG Path 精确构造成 Compose ImageVector */
    private fun materialSymbol24(name: String, svgPath: String): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(svgPath).toNodes(),
                pathFillType = PathFillType.NonZero,
                fill = SolidColor(Color.Black),
            )
        }.build()
    }

    /** 1. 去iOS化 (iConvert)：material-symbols:reset-image-rounded */
    val ResetImage: ImageVector by lazy {
        materialSymbol24(
            name = "ResetImage",
            svgPath = "M8 9H4q-.425 0-.712-.288T3 8V4q0-.425.288-.712T4 3t.713.288T5 4v2.35Q6.25 4.8 8.063 3.9T12 3q2.475 0 4.488 1.2T19.7 7.35q.2.35.113.75t-.438.6t-.763.113T18 8.375q-.925-1.525-2.5-2.45T12 5q-1.425 0-2.687.525T7.1 7H8q.425 0 .713.288T9 8t-.288.713T8 9m-1 9h10q.3 0 .45-.275t-.05-.525l-2.75-3.675q-.15-.2-.4-.2t-.4.2L11.25 17L9.4 14.525q-.15-.2-.4-.2t-.4.2l-2 2.675q-.2.25-.05.525T7 18m-2 4q-.825 0-1.412-.588T3 20v-7q0-.425.288-.712T4 12t.713.288T5 13v7h14v-7q0-.425.288-.712T20 12t.713.288T21 13v7q0 .825-.587 1.413T19 22z",
        )
    }

    /** 2. 批量修复：material-symbols:edit-square-outline-rounded */
    val EditSquare: ImageVector by lazy {
        materialSymbol24(
            name = "EditSquare",
            svgPath = "M5 21q-.825 0-1.412-.587T3 19V5q0-.825.588-1.412T5 3h6.525q.5 0 .75.313t.25.687t-.262.688T11.5 5H5v14h14v-6.525q0-.5.313-.75t.687-.25t.688.25t.312.75V19q0 .825-.587 1.413T19 21zm4-7v-2.425q0-.4.15-.763t.425-.637l8.6-8.6q.3-.3.675-.45t.75-.15q.4 0 .763.15t.662.45L22.425 3q.275.3.425.663T23 4.4t-.137.738t-.438.662l-8.6 8.6q-.275.275-.637.438t-.763.162H10q-.425 0-.712-.288T9 14m12.025-9.6l-1.4-1.4zM11 13h1.4l5.8-5.8l-.7-.7l-.725-.7L11 11.575zm6.5-6.5l-.725-.7zl.7.7z",
        )
    }

    /** 3. EXIF 编辑：material-symbols:instant-mix-rounded */
    val InstantMix: ImageVector by lazy {
        materialSymbol24(
            name = "InstantMix",
            svgPath = "M5.288 19.713Q5 19.425 5 19v-6H4q-.425 0-.712-.288T3 12t.288-.712T4 11h4q.425 0 .713.288T9 12t-.288.713T8 13H7v6q0 .425-.288.713T6 20t-.712-.288m0-11Q5 8.425 5 8V5q0-.425.288-.712T6 4t.713.288T7 5v3q0 .425-.288.713T6 9t-.712-.288M10 9q-.425 0-.712-.288T9 8t.288-.712T10 7h1V5q0-.425.288-.712T12 4t.713.288T13 5v2h1q.425 0 .713.288T15 8t-.288.713T14 9zm1.288 10.713Q11 19.425 11 19v-7q0-.425.288-.712T12 11t.713.288T13 12v7q0 .425-.288.713T12 20t-.712-.288m6 0Q17 19.426 17 19v-2h-1q-.425 0-.712-.288T15 16t.288-.712T16 15h4q.425 0 .713.288T21 16t-.288.713T20 17h-1v2q0 .425-.288.713T18 20t-.712-.288m0-7Q17 12.425 17 12V5q0-.425.288-.712T18 4t.713.288T19 5v7q0 .425-.288.713T18 13t-.712-.288",
        )
    }

    /** 4. 时光机：material-symbols:history-rounded */
    val History: ImageVector by lazy {
        materialSymbol24(
            name = "History",
            svgPath = "M12 21q-3.15 0-5.575-1.912T3.275 14.2q-.1-.375.15-.687t.675-.363q.4-.05.725.15t.45.6q.6 2.25 2.475 3.675T12 19q2.925 0 4.963-2.037T19 12t-2.037-4.962T12 5q-1.725 0-3.225.8T6.25 8H8q.425 0 .713.288T9 9t-.288.713T8 10H4q-.425 0-.712-.288T3 9V5q0-.425.288-.712T4 4t.713.288T5 5v1.35q1.275-1.6 3.113-2.475T12 3q1.875 0 3.513.713t2.85 1.924t1.925 2.85T21 12t-.712 3.513t-1.925 2.85t-2.85 1.925T12 21m1-9.4l2.5 2.5q.275.275.275.7t-.275.7t-.7.275t-.7-.275l-2.8-2.8q-.15-.15-.225-.337T11 11.975V8q0-.425.288-.712T12 7t.713.288T13 8z",
        )
    }

    /** 5. 设置：material-symbols:settings-outline-rounded */
    val Settings: ImageVector by lazy {
        materialSymbol24(
            name = "Settings",
            svgPath = "M10.825 22q-.675 0-1.162-.45t-.588-1.1L8.85 18.8q-.325-.125-.612-.3t-.563-.375l-1.55.65q-.625.275-1.25.05t-.975-.8l-1.175-2.05q-.35-.575-.2-1.225t.675-1.075l1.325-1Q4.5 12.5 4.5 12.337v-.675q0-.162.025-.337l-1.325-1Q2.675 9.9 2.525 9.25t.2-1.225L3.9 5.975q.35-.575.975-.8t1.25.05l1.55.65q.275-.2.575-.375t.6-.3l.225-1.65q.1-.65.588-1.1T10.825 2h2.35q.675 0 1.163.45t.587 1.1l.225 1.65q.325.125.613.3t.562.375l1.55-.65q.625-.275 1.25-.05t.975.8l1.175 2.05q.35.575.2 1.225t-.675 1.075l-1.325 1q.025.175.025.338v.674q0 .163-.05.338l1.325 1q.525.425.675 1.075t-.2 1.225l-1.2 2.05q-.35.575-.975.8t-1.25-.05l-1.5-.65q-.275.2-.575.375t-.6.3l-.225 1.65q-.1.65-.587 1.1t-1.163.45zM11 20h1.975l.35-2.65q.775-.2 1.438-.587t1.212-.938l2.475 1.025l.975-1.7l-2.15-1.625q.125-.35.175-.737T17.5 12t-.05-.787t-.175-.738l2.15-1.625l-.975-1.7l-2.475 1.05q-.55-.575-1.212-.962t-1.438-.588L13 4h-1.975l-.35 2.65q-.775.2-1.437.588t-1.213.937L5.55 7.15l-.975 1.7l2.15 1.6q-.125.375-.175.75t-.05.8q0 .4.05.775t.175.75l-2.15 1.625l.975 1.7l2.475-1.05q.55.575 1.213.963t1.437.587zm1.05-4.5q1.45 0 2.475-1.025T15.55 12t-1.025-2.475T12.05 8.5q-1.475 0-2.487 1.025T8.55 12t1.013 2.475T12.05 15.5M12 12",
        )
    }

    /** 6. 移动端图库：material-symbols:filter-outline-rounded */
    val Gallery: ImageVector by lazy {
        materialSymbol24(
            name = "Gallery",
            svgPath = "M13.25 12.5L12.1 11q-.15-.2-.4-.2t-.4.2l-1.675 2.2q-.2.25-.063.525t.463.275h7.95q.325 0 .462-.275t-.062-.525l-2.425-3.175q-.15-.2-.4-.2t-.4.2zM8 18q-.825 0-1.412-.587T6 16V4q0-.825.588-1.412T8 2h12q.825 0 1.413.588T22 4v12q0 .825-.587 1.413T20 18zm0-2h12V4H8zm-4 6q-.825 0-1.412-.587T2 20V7q0-.425.288-.712T3 6t.713.288T4 7v13h13q.425 0 .713.288T18 21t-.288.713T17 22zM8 4v12z",
        )
    }

    /** 7. PC <-> 手机联机协同：material-symbols:devices-rounded */
    val Devices: ImageVector by lazy {
        materialSymbol24(
            name = "Devices",
            svgPath = "M3 18q-.425 0-.712-.288T2 17t.288-.712T3 16h1V6q0-.825.588-1.412T6 4h14q.425 0 .713.288T21 5t-.288.713T20 6H6v10h5q.425 0 .713.288T12 17t-.288.713T11 18zm12 2q-.425 0-.712-.288T14 19V9q0-.425.288-.712T15 8h6q.425 0 .713.288T22 9v10q0 .425-.288.713T21 20zm1-3h4v-7h-4z",
        )
    }
}
