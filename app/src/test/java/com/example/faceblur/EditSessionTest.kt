package com.example.faceblur

import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.EditSession
import com.example.faceblur.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditSessionTest {
    @Test fun roundTripPreservesSelectionAndExportMetadata() {
        val face = EditRegion(id = "face", left = .1f, top = .2f, right = .4f, bottom = .5f, timeUs = 1234)
        val manual = EditRegion(id = "manual", left = .5f, top = .5f, right = .7f, bottom = .8f)
        val session = EditSession(
            uri = "content://media/1", type = MediaType.VIDEO, width = 1920, height = 1080,
            faces = listOf(face), selected = setOf("face"), manual = listOf(manual), effect = "MOSAIC",
            intensity = 62, analysisPath = "/analysis", selectiveSafe = false, status = "DONE", resultUri = "content://media/2"
        )
        assertEquals(session, EditSession.fromJson(session.toJson()))
        assertEquals(listOf(face, manual), session.regions())
    }

    @Test fun deselectionExcludesDetectedRegionButKeepsManual() {
        val face = EditRegion(id = "face", left = 0f, top = 0f, right = .5f, bottom = .5f)
        val manual = EditRegion(id = "manual", left = .5f, top = .5f, right = 1f, bottom = 1f)
        val session = EditSession(faces = listOf(face), manual = listOf(manual))
        assertEquals(listOf(manual), session.regions())
        assertFalse(session.regions().contains(face))
        assertTrue(session.copy(selected = setOf("face")).regions().contains(face))
    }

    @Test fun selectAllAndDeselectAll_behavesCorrectly() {
        val face1 = EditRegion(id = "face1", left = 0f, top = 0f, right = .2f, bottom = .2f)
        val face2 = EditRegion(id = "face2", left = .3f, top = .3f, right = .5f, bottom = .5f)
        val session = EditSession(faces = listOf(face1, face2))

        val allSelected = session.copy(selected = session.faces.map { it.id }.toSet())
        assertEquals(2, allSelected.regions().size)
        assertTrue(allSelected.regions().contains(face1))
        assertTrue(allSelected.regions().contains(face2))

        val cleared = allSelected.copy(selected = emptySet())
        assertEquals(0, cleared.regions().size)
    }

    @Test fun manualRegionAdditionAndRemoval_updatesRegionsList() {
        val manual1 = EditRegion(id = "m1", left = .1f, top = .1f, right = .2f, bottom = .2f)
        val manual2 = EditRegion(id = "m2", left = .3f, top = .3f, right = .4f, bottom = .4f)

        var session = EditSession(manual = listOf(manual1, manual2))
        assertEquals(2, session.regions().size)

        session = session.copy(manual = session.manual - manual1)
        assertEquals(1, session.regions().size)
        assertEquals("m2", session.regions().single().id)

        session = session.copy(manual = emptyList())
        assertTrue(session.regions().isEmpty())
    }
}
