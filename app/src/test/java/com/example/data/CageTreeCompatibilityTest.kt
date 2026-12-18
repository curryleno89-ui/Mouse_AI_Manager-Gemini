package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class CageTreeCompatibilityTest {
    @Test
    fun buildsZoneRackCageHierarchyAndCountsAliveMice() {
        val cages = listOf(
            Cage(id = "A1", zone = "Room A", rackCode = "R1"),
            Cage(id = "A2", zone = "Room A", rackCode = "R1"),
            Cage(id = "B1", zone = "Room A", rackCode = "R2")
        )
        val mice = listOf(
            Mouse(id = "m1", toeId = "101", cageId = "A1", status = MouseStatus.ALIVE),
            Mouse(id = "m2", toeId = "102", cageId = "A1", status = MouseStatus.DEAD),
            Mouse(id = "m3", toeId = "103", cageId = "A2", status = MouseStatus.ALIVE)
        )

        val tree = DataCenterExporter.buildCageTree(
            cages = cages,
            mice = mice,
            zones = listOf(FacilityZone(id = "z1", name = "Room A")),
            racks = listOf(FacilityRack(id = "r1", code = "R1", name = "Rack One", zone = "Room A"))
        )

        assertEquals(1, tree.size)
        val zone = tree.single()
        assertEquals("Room A", zone.label)
        assertEquals(2, zone.children.size)
        val rackOne = zone.children.first { it.id.endsWith("R1") }
        assertEquals("Rack One", rackOne.label)
        assertEquals(2, rackOne.children.size)
        assertEquals("2 只小鼠", rackOne.children.first { it.cageId == "A1" }.meta)
        assertNotNull(rackOne.children.first().cageId)
        assertNull(rackOne.cageId)
    }

    @Test
    fun includesUnassignedRackAndZonesWithoutCages() {
        val tree = DataCenterExporter.buildCageTree(
            cages = listOf(Cage(id = "C1", zone = "Room A", rackCode = "")),
            mice = emptyList(),
            zones = listOf(FacilityZone(id = "z1", name = "Room A"), FacilityZone(id = "z2", name = "Empty")),
            racks = emptyList()
        )

        assertEquals(2, tree.size)
        assertEquals("未分配笼架", tree.first { it.label == "Room A" }.children.single().label)
        assertEquals(0, tree.first { it.label == "Empty" }.children.size)
    }

    @Test
    fun resolvesExplicitAndLegacyRackPlacementWithoutGuessingUnknownIds() {
        val explicit = DataCenterExporter.resolveCagePlacement(
            Cage(id = "A2", zone = "Room A", rackCode = "R3")
        )
        assertEquals("R3", explicit.rackNo)

        val prefixed = DataCenterExporter.resolveCagePlacement(
            Cage(id = "1A2", zone = "Room A")
        )
        assertEquals("1", prefixed.rackNo)
        assertEquals("A", prefixed.column)
        assertEquals(2, prefixed.row)

        val plain = DataCenterExporter.resolveCagePlacement(
            Cage(id = "B4", zone = "Room A")
        )
        assertEquals("", plain.rackNo)
        assertEquals("B", plain.column)
        assertEquals(4, plain.row)

        val unknown = DataCenterExporter.resolveCagePlacement(
            Cage(id = "special-cage", zone = "Room A")
        )
        assertEquals("", unknown.rackNo)
        assertEquals("", unknown.column)
        assertNull(unknown.row)
    }

    @Test
    fun exposesStableCageTypeOptions() {
        assertEquals(CageType.NORMAL, CageType.ALL.first())
        assertEquals(true, CageType.BREEDING in CageType.ALL)
    }

}
