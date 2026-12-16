package ir.hokm.engine

enum class Suit { HEARTS, DIAMONDS, CLUBS, SPADES }
enum class Rank(val strength: Int) {
    TWO(2), THREE(3), FOUR(4), FIVE(5), SIX(6), SEVEN(7), EIGHT(8),
    NINE(9), TEN(10), JACK(11), QUEEN(12), KING(13), ACE(14)
}
data class Card(val suit: Suit, val rank: Rank)

object Deck {
    fun standard52(): List<Card> = Suit.entries.flatMap { suit ->
        Rank.entries.map { rank -> Card(suit, rank) }
    }
}
