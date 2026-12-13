package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals

class DropSorterTest {
    private fun drop(
        name: String,
        rarity: Rarity = Rarity.RARE,
        price: Double? = null,
        count: Int = 0,
        at: Long? = null,
        index: Int = 0,
    ) = DropSortFields(name, rarity, price, count, at, index)

    private fun sorted(items: List<DropSortFields>, spec: SortSpec) =
        DropSorter.sort(items, spec) { it }.map { it.name }

    @Test
    fun `name sort is case-insensitive and natural`() {
        val items = listOf(drop("rune 10"), drop("Rune 2"), drop("apple"), drop("Banana"))
        assertEquals(listOf("apple", "Banana", "Rune 2", "rune 10"), sorted(items, SortSpec(SortKey.NAME)))
        assertEquals(
            listOf("rune 10", "Rune 2", "Banana", "apple"),
            sorted(items, SortSpec(SortKey.NAME, SortDirection.DESCENDING)),
        )
    }

    @Test
    fun `unknown prices go last in both directions`() {
        val items = listOf(drop("Free", price = null), drop("Cheap", price = 10.0), drop("Zero", price = 0.0), drop("Dear", price = 1e9))
        assertEquals(listOf("Dear", "Cheap", "Free", "Zero"), sorted(items, SortSpec(SortKey.PRICE)))
        assertEquals(listOf("Cheap", "Dear", "Free", "Zero"), sorted(items, SortSpec(SortKey.PRICE, SortDirection.ASCENDING)))
    }

    @Test
    fun `NaN and infinite prices count as unknown`() {
        val items = listOf(drop("Nan", price = Double.NaN), drop("Inf", price = Double.POSITIVE_INFINITY), drop("Real", price = 5.0))
        assertEquals(listOf("Real", "Inf", "Nan"), sorted(items, SortSpec(SortKey.PRICE)))
    }

    @Test
    fun `date sort puts never-obtained items last`() {
        val items = listOf(drop("Never"), drop("Old", at = 100, count = 1), drop("New", at = 900, count = 1))
        assertEquals(listOf("New", "Old", "Never"), sorted(items, SortSpec(SortKey.DATE)))
        assertEquals(listOf("Old", "New", "Never"), sorted(items, SortSpec(SortKey.DATE, SortDirection.ASCENDING)))
    }

    @Test
    fun `rarity sort ranks unknown lowest and ties by name`() {
        val items = listOf(
            drop("B Epic", Rarity.EPIC),
            drop("Mystery", Rarity.UNKNOWN),
            drop("A Epic", Rarity.EPIC),
            drop("Legend", Rarity.LEGENDARY),
        )
        assertEquals(listOf("Legend", "A Epic", "B Epic", "Mystery"), sorted(items, SortSpec(SortKey.RARITY)))
    }

    @Test
    fun `status sort shows missing first by default`() {
        val items = listOf(drop("Got B", count = 2, at = 1), drop("Need", count = 0), drop("Got A", count = 1, at = 5))
        assertEquals(listOf("Need", "Got A", "Got B"), sorted(items, SortSpec(SortKey.STATUS)))
        assertEquals(listOf("Got A", "Got B", "Need"), sorted(items, SortSpec(SortKey.STATUS).reversed()))
    }

    @Test
    fun `count sort descends by default with name tie-break`() {
        val items = listOf(drop("Zed", count = 3), drop("Amy", count = 3), drop("One", count = 1), drop("None"))
        assertEquals(listOf("Amy", "Zed", "One", "None"), sorted(items, SortSpec(SortKey.COUNT)))
    }

    @Test
    fun `catalog sort keeps shipped order`() {
        val items = listOf(drop("c", index = 2), drop("a", index = 0), drop("b", index = 1))
        assertEquals(listOf("a", "b", "c"), sorted(items, SortSpec(SortKey.CATALOG)))
    }

    @Test
    fun `result does not depend on input order`() {
        val items = (0 until 50).map { drop("Item ${it % 7}", price = if (it % 3 == 0) null else (it % 5).toDouble(), index = it) }
        val spec = SortSpec(SortKey.PRICE)
        val expected = sorted(items, spec)
        repeat(5) { seed ->
            assertEquals(expected, sorted(items.shuffled(kotlin.random.Random(seed)), spec))
        }
    }

    @Test
    fun `fields are extracted once per item`() {
        var calls = 0
        val items = (0 until 100).map { "Drop $it" }
        DropSorter.sort(items, SortSpec(SortKey.NAME)) { calls++; drop(it) }
        assertEquals(100, calls)
    }

    @Test
    fun `empty and single lists are returned unchanged`() {
        assertEquals(emptyList(), sorted(emptyList(), SortSpec()))
        assertEquals(listOf("Solo"), sorted(listOf(drop("Solo")), SortSpec(SortKey.PRICE)))
    }

    @Test
    fun `changing key resets direction and keys cycle`() {
        val spec = SortSpec(SortKey.NAME).reversed()
        assertEquals(SortDirection.DESCENDING, spec.direction)
        assertEquals(SortSpec(SortKey.RARITY, SortDirection.DESCENDING), spec.nextKey())
        assertEquals(SortKey.CATALOG, SortSpec(SortKey.NAME).previousKey().key)
        assertEquals(SortKey.NAME, SortKey.CATALOG.next())
        assertEquals(SortKey.PRICE, SortKey.parse("price"))
        assertEquals(SortKey.NAME, SortKey.parse("garbage"))
    }

    @Test
    fun `rarity parse is lenient`() {
        assertEquals(Rarity.LEGENDARY, Rarity.parse(" legendary "))
        assertEquals(Rarity.VERY_SPECIAL, Rarity.parse("Very Special"))
        assertEquals(Rarity.UNKNOWN, Rarity.parse(null))
        assertEquals(Rarity.UNKNOWN, Rarity.parse("shiny"))
    }
}
