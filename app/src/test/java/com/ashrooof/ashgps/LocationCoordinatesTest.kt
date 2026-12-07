package com.ashrooof.ashgps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationCoordinatesTest {
    @Test fun acceptsValidRangeBoundaries() {
        assertTrue(LocationCoordinates.isValid(-90.0, -180.0))
        assertTrue(LocationCoordinates.isValid(90.0, 180.0))
        assertTrue(LocationCoordinates.isValid(0.0, 0.0))
    }

    @Test fun rejectsOutOfRangeAndNonFiniteValues() {
        assertFalse(LocationCoordinates.isValid(90.000001, 0.0))
        assertFalse(LocationCoordinates.isValid(0.0, -180.000001))
        assertFalse(LocationCoordinates.isValid(Double.NaN, 0.0))
        assertFalse(LocationCoordinates.isValid(0.0, Double.POSITIVE_INFINITY))
    }

    @Test fun parsesSupportedSeparatorsAndWhitespace() {
        assertEquals(30.0444 to 31.2357, LocationCoordinates.parse("30.0444, 31.2357"))
        assertEquals(30.0444 to 31.2357, LocationCoordinates.parse("30.0444;31.2357"))
        assertEquals(30.0444 to 31.2357, LocationCoordinates.parse(" 30.0444   31.2357 "))
    }

    @Test fun rejectsMalformedOrAmbiguousInput() {
        assertNull(LocationCoordinates.parse(""))
        assertNull(LocationCoordinates.parse("30.0"))
        assertNull(LocationCoordinates.parse("30.0,31.0,32.0"))
        assertNull(LocationCoordinates.parse("north,31.0"))
        assertNull(LocationCoordinates.parse("91,31"))
        assertNull(LocationCoordinates.parse("30,181"))
    }

    @Test fun acceptsNegativeCoordinates() {
        val parsed = LocationCoordinates.parse("-33.8688, 151.2093")
        assertNotNull(parsed)
        assertEquals(-33.8688, parsed!!.first, 0.0000001)
        assertEquals(151.2093, parsed.second, 0.0000001)
    }
}
