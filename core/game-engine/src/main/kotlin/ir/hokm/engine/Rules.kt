package ir.hokm.engine

data class HokmRules(
    val cardsBeforeTrumpSelection: Int = 5,
    val tricksPerHand: Int = 13,
    val pointsToWin: Int = 7,
    val hakimKotPoints: Int = 3
) {
    init {
        require(cardsBeforeTrumpSelection == 5) { "V1 uses five cards before trump selection." }
        require(tricksPerHand == 13)
        require(pointsToWin > 0)
        require(hakimKotPoints == 3)
    }
}

data class Player(val id: String, val team: Int, val seat: Int) {
    init { require(team in 0..1); require(seat in 0..3) }
}

data class PlayedCard(val player: Player, val card: Card)
data class TrickResult(val winner: Player, val winningCard: Card)

object TrickEvaluator {
    /** Evaluates one complete trick. The first card establishes the lead suit. */
    fun evaluate(plays: List<PlayedCard>, trump: Suit): TrickResult {
        require(plays.size == 4) { "A trick must contain exactly four cards." }
        require(plays.map { it.player.seat }.distinct().size == 4) { "Each seat must play once." }
        require(plays.map { it.card }.distinct().size == 4) { "Duplicate cards are not allowed." }

        val leadSuit = plays.first().card.suit
        val winner = plays.maxWithOrNull(
            compareBy<PlayedCard> { category(it.card, leadSuit, trump) }
                .thenBy { it.card.rank.strength }
        )!!
        return TrickResult(winner.player, winner.card)
    }

    private fun category(card: Card, lead: Suit, trump: Suit): Int = when {
        card.suit == trump -> 2
        card.suit == lead -> 1
        else -> 0
    }
}

data class HandScore(val team0Points: Int, val team1Points: Int, val winningTeam: Int, val isHakimKot: Boolean)

object Scoring {
    /** A sweep by the hakim's team earns 3 points; every other hand winner earns 1. */
    fun scoreHand(
        tricksWonByTeam0: Int,
        hakimTeam: Int,
        rules: HokmRules = HokmRules(),
        tricksWonByTeam1: Int = 13 - tricksWonByTeam0
    ): HandScore {
        require(tricksWonByTeam0 in 0..13)
        require(tricksWonByTeam1 in 0..13)
        require(maxOf(tricksWonByTeam0, tricksWonByTeam1) >= 7) { "A hand is decided when a team reaches seven tricks." }
        require(hakimTeam in 0..1)
        val tricks = intArrayOf(tricksWonByTeam0, tricksWonByTeam1)
        val winningTeam = if (tricks[0] >= 7) 0 else 1
        val hakimKot = winningTeam == hakimTeam && tricks[winningTeam] == 7 && tricks[1 - winningTeam] == 0
        val points = if (hakimKot) rules.hakimKotPoints else 1
        return HandScore(if (winningTeam == 0) points else 0, if (winningTeam == 1) points else 0, winningTeam, hakimKot)
    }
}

data class Deal(val hands: Map<Int, List<Card>>, val undealt: List<Card>)

object Dealer {
    /** Deterministic deal from a supplied shuffled deck: five cards each, then eight each. */
    fun dealFiveThenEight(shuffledDeck: List<Card>): Deal {
        require(shuffledDeck.size == 52)
        require(shuffledDeck.distinct().size == 52)
        val hands = (0..3).associateWith { mutableListOf<Card>() }
        var index = 0
        repeat(5) {
            for (seat in 0..3) hands.getValue(seat).add(shuffledDeck[index++])
        }
        repeat(8) {
            for (seat in 0..3) hands.getValue(seat).add(shuffledDeck[index++])
        }
        return Deal(hands.mapValues { it.value.toList() }, emptyList())
    }
}
