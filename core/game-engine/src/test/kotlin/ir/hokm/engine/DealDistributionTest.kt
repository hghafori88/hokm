package ir.hokm.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class DealDistributionTest {
    @Test
    fun hakimGetsEightMoreAndOtherSeatsGetThirteen() {
        for (hakim in 0..3) {
            val distribution = DealDistribution.cardsAfterTrump(hakim)
            assertEquals(47, distribution.sum())
            for (seat in 0..3) {
                assertEquals(if (seat == hakim) 8 else 13, distribution[seat])
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidHakimSeat() {
        DealDistribution.cardsAfterTrump(4)
    }
}
