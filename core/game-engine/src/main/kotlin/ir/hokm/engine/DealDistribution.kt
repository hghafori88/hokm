package ir.hokm.engine

/** Number of additional cards each seat receives after the hakim chooses trump. */
object DealDistribution {
    fun cardsAfterTrump(hakimSeat: Int): IntArray {
        require(hakimSeat in 0..3) { "Hakim seat must be between 0 and 3" }
        return IntArray(4) { seat -> if (seat == hakimSeat) 8 else 13 }
    }
}
