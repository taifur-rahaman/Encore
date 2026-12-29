@file:Suppress("ktlint:standard:max-line-length")

package com.metrolist.shared.ui.icons

import androidx.compose.ui.graphics.vector.ImageVector

/** Material Symbols used throughout the Android, shared, and desktop UI. */
object MetrolistIcons {
    val Filled: MetrolistIconsFilled = MetrolistIconsFilled
    val Default: MetrolistIconsFilled = MetrolistIconsFilled
    val Outlined: MetrolistIconsOutlined = MetrolistIconsOutlined
    val Rounded: MetrolistIconsRounded = MetrolistIconsRounded

    object AutoMirrored {
        object Filled {
            val ArrowBack: ImageVector get() = EncoreGlyphs.ArrowBack

            val ArrowForward: ImageVector get() = EncoreGlyphs.ArrowForward

            val KeyboardArrowLeft: ImageVector by lazy {
                materialSymbol(
                    name = "AutoMirrored.Filled.KeyboardArrowLeft",
                    pathData = "M560-240 320-480l240-240 56 56-184 184 184 184-56 56Z",
                    autoMirror = true,
                )
            }

            val KeyboardArrowRight: ImageVector by lazy {
                materialSymbol(
                    name = "AutoMirrored.Filled.KeyboardArrowRight",
                    pathData = "M504-480 320-664l56-56 240 240-240 240-56-56 184-184Z",
                    autoMirror = true,
                )
            }

            val List: ImageVector by lazy {
                materialSymbol(
                    name = "AutoMirrored.Filled.List",
                    pathData = "M280-600v-80h560v80H280Zm0 160v-80h560v80H280Zm0 160v-80h560v80H280ZM160-600q-17 0-28.5-11.5T120-640q0-17 11.5-28.5T160-680q17 0 28.5 11.5T200-640q0 17-11.5 28.5T160-600Zm0 160q-17 0-28.5-11.5T120-480q0-17 11.5-28.5T160-520q17 0 28.5 11.5T200-480q0 17-11.5 28.5T160-440Zm0 160q-17 0-28.5-11.5T120-320q0-17 11.5-28.5T160-360q17 0 28.5 11.5T200-320q0 17-11.5 28.5T160-280Z",
                    autoMirror = true,
                )
            }

            val Login: ImageVector get() = EncoreGlyphs.Login

            val Logout: ImageVector get() = EncoreGlyphs.Logout

            val OpenInNew: ImageVector get() = EncoreGlyphs.OpenInNew

            val PlaylistAdd: ImageVector get() = EncoreGlyphs.PlaylistAdd

            val PlaylistPlay: ImageVector get() = EncoreGlyphs.PlaylistPlay

            val QueueMusic: ImageVector get() = EncoreGlyphs.Queue

            val VolumeDown: ImageVector get() = EncoreGlyphs.VolumeDown

            val VolumeOff: ImageVector get() = EncoreGlyphs.VolumeOff

            val VolumeUp: ImageVector get() = EncoreGlyphs.VolumeUp
        }

        object Outlined {
            val List: ImageVector by lazy {
                materialSymbol(
                    name = "AutoMirrored.Outlined.List",
                    pathData = "M280-600v-80h560v80H280Zm0 160v-80h560v80H280Zm0 160v-80h560v80H280ZM160-600q-17 0-28.5-11.5T120-640q0-17 11.5-28.5T160-680q17 0 28.5 11.5T200-640q0 17-11.5 28.5T160-600Zm0 160q-17 0-28.5-11.5T120-480q0-17 11.5-28.5T160-520q17 0 28.5 11.5T200-480q0 17-11.5 28.5T160-440Zm0 160q-17 0-28.5-11.5T120-320q0-17 11.5-28.5T160-360q17 0 28.5 11.5T200-320q0 17-11.5 28.5T160-280Z",
                    autoMirror = true,
                )
            }

            val Login: ImageVector get() = EncoreGlyphs.Login

            val Logout: ImageVector get() = EncoreGlyphs.Logout

            val PlaylistAdd: ImageVector get() = EncoreGlyphs.PlaylistAdd

            val QueueMusic: ImageVector get() = EncoreGlyphs.Queue

            val TrendingUp: ImageVector get() = EncoreGlyphs.TrendingUp

            val VolumeDown: ImageVector get() = EncoreGlyphs.VolumeDown

            val VolumeOff: ImageVector get() = EncoreGlyphs.VolumeOff

            val VolumeUp: ImageVector get() = EncoreGlyphs.VolumeUp
        }

        object Rounded {
            val QueueMusic: ImageVector get() = EncoreGlyphs.Queue
        }
    }
}
