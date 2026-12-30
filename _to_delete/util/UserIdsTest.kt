package com.adam.ecolens.util

import org.junit.Assert.assertEquals
import org.junit.Test

class UserIdsTest {

    @Test
    fun ordinaryNamesAreUnchanged() {
        for (name in listOf("Budi", "Siti Aminah", "José", "محمد", "王小明")) {
            assertEquals(name, UserIds.fromName(UserIds.cleanName(name)))
        }
    }

    @Test
    fun idsRejectedByFirestoreAreMadeSafe() {
        assertEquals("a_b", UserIds.fromName("a/b"))
        assertEquals("u_.", UserIds.fromName("."))
        assertEquals("u_..", UserIds.fromName(".."))
        assertEquals("u___x__", UserIds.fromName("__x__"))
    }

    @Test
    fun composedAndDecomposedAccentsAreTheSameName() {
        assertEquals(UserIds.cleanName("Jos\u00e9"), UserIds.cleanName(" Jose\u0301 "))
    }
}
