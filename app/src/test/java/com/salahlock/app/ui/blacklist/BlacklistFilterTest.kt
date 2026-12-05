package com.salahlock.app.ui.blacklist

import com.salahlock.app.data.db.entity.AppBlacklistItem
import com.salahlock.app.data.model.AppCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class BlacklistFilterTest {
    private val apps = listOf(
        app("Beta", blocked = false),
        app("Alpha", blocked = true),
        app("Gamma", blocked = true),
    )

    @Test
    fun `status filters keep only matching apps`() {
        val locked = computeFilteredItems(
            items = apps,
            query = "",
            statusFilter = AppStatusFilter.LOCKED,
            category = null,
            sortOrder = AppSortOrder.ALPHABETICAL,
        )
        val allowed = computeFilteredItems(
            items = apps,
            query = "",
            statusFilter = AppStatusFilter.ALLOWED,
            category = null,
            sortOrder = AppSortOrder.ALPHABETICAL,
        )

        assertEquals(listOf("Alpha", "Gamma"), locked.map { it.entity.appLabel })
        assertEquals(listOf("Beta"), allowed.map { it.entity.appLabel })
    }

    @Test
    fun `all keeps blocked apps first then sorts each group`() {
        val result = computeFilteredItems(
            items = apps,
            query = "",
            statusFilter = AppStatusFilter.ALL,
            category = null,
            sortOrder = AppSortOrder.ALPHABETICAL,
        )

        assertEquals(listOf("Alpha", "Gamma", "Beta"), result.map { it.entity.appLabel })
    }

    private fun app(label: String, blocked: Boolean) = UiAppItem(
        entity = AppBlacklistItem(packageName = "test.${label.lowercase()}", appLabel = label, isBlocked = blocked),
        icon = null,
        category = AppCategory.OTHER,
        firstInstallTime = 0L,
    )
}
