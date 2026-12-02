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
    fun home(): ImageVector = pick(Icons.Outlined.OHome, Icons.Filled.FHome, Icons.Rounded.RHome)
    fun tasks(): ImageVector = pick(Icons.Outlined.OChecklist, Icons.Filled.FChecklist, Icons.Rounded.RChecklist)
    fun graph(): ImageVector = pick(Icons.Outlined.OAccountTree, Icons.Filled.FAccountTree, Icons.Rounded.RAccountTree)
    fun add(): ImageVector = pick(Icons.Outlined.OAdd, Icons.Filled.FAdd, Icons.Rounded.RAdd)
    fun create(): ImageVector = pick(Icons.Outlined.OKeyboardArrowUp, Icons.Filled.FKeyboardArrowUp, Icons.Rounded.RKeyboardArrowUp)
    fun notes(): ImageVector = pick(Icons.Outlined.OGridView, Icons.Filled.FGridView, Icons.Rounded.RGridView)
    fun alarm(): ImageVector = pick(Icons.Outlined.OAlarm, Icons.Filled.FAlarm, Icons.Rounded.RAlarm)
    fun hub(): ImageVector = pick(Icons.Outlined.OHub, Icons.Filled.FHub, Icons.Rounded.RHub)
    fun daily(): ImageVector = pick(Icons.Outlined.ODateRange, Icons.Filled.FDateRange, Icons.Rounded.RDateRange)
    fun archive(): ImageVector = pick(Icons.Outlined.OArchive, Icons.Filled.FArchive, Icons.Rounded.RArchive)
    fun trash(): ImageVector = pick(Icons.Outlined.ODelete, Icons.Filled.FDelete, Icons.Rounded.RDelete)
}

// build 2
// build 3

// build 4: settings overlay, drawing pens and pan/zoom
