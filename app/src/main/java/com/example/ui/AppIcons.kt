package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.Home as FHome
import androidx.compose.material.icons.filled.Checklist as FChecklist
import androidx.compose.material.icons.filled.AccountTree as FAccountTree
import androidx.compose.material.icons.filled.Add as FAdd
import androidx.compose.material.icons.filled.KeyboardArrowUp as FKeyboardArrowUp
import androidx.compose.material.icons.filled.GridView as FGridView
import androidx.compose.material.icons.filled.Alarm as FAlarm
import androidx.compose.material.icons.filled.Hub as FHub
import androidx.compose.material.icons.filled.DateRange as FDateRange
import androidx.compose.material.icons.filled.Archive as FArchive
import androidx.compose.material.icons.filled.Delete as FDelete
import androidx.compose.material.icons.outlined.Home as OHome
import androidx.compose.material.icons.outlined.Checklist as OChecklist
import androidx.compose.material.icons.outlined.AccountTree as OAccountTree
import androidx.compose.material.icons.outlined.Add as OAdd
import androidx.compose.material.icons.outlined.KeyboardArrowUp as OKeyboardArrowUp
import androidx.compose.material.icons.outlined.GridView as OGridView
import androidx.compose.material.icons.outlined.Alarm as OAlarm
import androidx.compose.material.icons.outlined.Hub as OHub
import androidx.compose.material.icons.outlined.DateRange as ODateRange
import androidx.compose.material.icons.outlined.Archive as OArchive
import androidx.compose.material.icons.outlined.Delete as ODelete
import androidx.compose.material.icons.rounded.Home as RHome
import androidx.compose.material.icons.rounded.Checklist as RChecklist
import androidx.compose.material.icons.rounded.AccountTree as RAccountTree
import androidx.compose.material.icons.rounded.Add as RAdd
import androidx.compose.material.icons.rounded.KeyboardArrowUp as RKeyboardArrowUp
import androidx.compose.material.icons.rounded.GridView as RGridView
import androidx.compose.material.icons.rounded.Alarm as RAlarm
import androidx.compose.material.icons.rounded.Hub as RHub
import androidx.compose.material.icons.rounded.DateRange as RDateRange
import androidx.compose.material.icons.rounded.Archive as RArchive
import androidx.compose.material.icons.rounded.Delete as RDelete

/** Icons for the menus and the bottom bar. The style comes from Settings > Icon style. */
object AppIcons {
    private fun pick(outlined: ImageVector, filled: ImageVector, rounded: ImageVector): ImageVector =
        when (AppearancePrefs.iconStyle) {
            AppearancePrefs.ICON_OUTLINED -> outlined
            AppearancePrefs.ICON_ROUNDED -> rounded
            else -> filled
        }
    fun home(): ImageVector = pick(OHome, FHome, RHome)
    fun tasks(): ImageVector = pick(OChecklist, FChecklist, RChecklist)
    fun graph(): ImageVector = pick(OAccountTree, FAccountTree, RAccountTree)
    fun add(): ImageVector = pick(OAdd, FAdd, RAdd)
    fun create(): ImageVector = pick(OKeyboardArrowUp, FKeyboardArrowUp, RKeyboardArrowUp)
    fun notes(): ImageVector = pick(OGridView, FGridView, RGridView)
    fun alarm(): ImageVector = pick(OAlarm, FAlarm, RAlarm)
    fun hub(): ImageVector = pick(OHub, FHub, RHub)
    fun daily(): ImageVector = pick(ODateRange, FDateRange, RDateRange)
    fun archive(): ImageVector = pick(OArchive, FArchive, RArchive)
    fun trash(): ImageVector = pick(ODelete, FDelete, RDelete)
}
