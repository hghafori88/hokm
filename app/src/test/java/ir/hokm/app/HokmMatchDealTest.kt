package ir.hokm.app

import ir.hokm.engine.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HokmMatchDealTest {
    @Test
    fun onlyHakimReceivesFiveCardsBeforeTrumpSelection() {
        val match = HokmMatch()

        assertEquals("SELECT_TRUMP", match.snapshotFor(0).getString("phase"))
        assertEquals(5, match.snapshotFor(0).getJSONArray("hand").length())
        for (seat in 1..3) {
            assertEquals(0, match.snapshotFor(seat).getJSONArray("hand").length())
        }
    }

    @Test
    fun allPlayersReceiveThirteenCardsAfterTrumpSelection() {
        val match = HokmMatch()

        assertTrue(match.chooseTrump(0, Suit.HEARTS))
        for (seat in 0..3) {
            assertEquals(13, match.snapshotFor(seat).getJSONArray("hand").length())
        }
        assertEquals(13, match.snapshotFor(0).getJSONArray("legalCards").length())
    }
}
