package ir.hokm.app

import ir.hokm.engine.Suit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HokmMatchDealTest {
    @Test
    fun onlyHakimReceivesFiveCardsBeforeTrumpSelection() {
        val match = HokmMatch()

        assertEquals("SELECT_TRUMP", match.phaseName())
        assertEquals(5, match.handSize(0))
        for (seat in 1..3) {
            assertEquals(0, match.handSize(seat))
        }
    }

    @Test
    fun allPlayersReceiveThirteenCardsAfterTrumpSelection() {
        val match = HokmMatch()

        assertTrue(match.chooseTrump(0, Suit.HEARTS))
        for (seat in 0..3) {
            assertEquals(13, match.handSize(seat))
        }
        assertEquals(13, match.legalCards(0).size)
    }
}
