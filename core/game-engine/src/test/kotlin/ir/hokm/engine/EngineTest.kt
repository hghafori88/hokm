package ir.hokm.engine

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    @Test fun standardDeckHas52UniqueCards() {
        val deck = Deck.standard52()
        assertEquals(52, deck.size)
        assertEquals(52, deck.distinct().size)
    }

    @Test fun fiveThenEightDeals13CardsToEverySeat() {
        val deal = Dealer.dealFiveThenEight(Deck.standard52())
        assertEquals(setOf(0, 1, 2, 3), deal.hands.keys)
        assertTrue(deal.hands.values.all { it.size == 13 })
        assertEquals(52, deal.hands.values.flatten().distinct().size)
    }

    @Test fun trumpBeatsHigherOffSuitNonTrump() {
        val players = (0..3).map { Player("p$it", it % 2, it) }
        val plays = listOf(
            PlayedCard(players[0], Card(Suit.HEARTS, Rank.ACE)),
            PlayedCard(players[1], Card(Suit.CLUBS, Rank.ACE)),
            PlayedCard(players[2], Card(Suit.SPADES, Rank.KING)),
            PlayedCard(players[3], Card(Suit.CLUBS, Rank.TWO))
        )
        assertEquals(players[1], TrickEvaluator.evaluate(plays, Suit.CLUBS).winner)
    }

    @Test fun hakimTeamSevenZeroKotGetsThreePoints() {
        val score = Scoring.scoreHand(tricksWonByTeam0 = 7, hakimTeam = 0, tricksWonByTeam1 = 0)
        assertEquals(3, score.team0Points)
        assertEquals(0, score.team1Points)
        assertTrue(score.isHakimKot)
    }

    @Test fun opponentSevenZeroDoesNotCountAsHakimKot() {
        val score = Scoring.scoreHand(tricksWonByTeam0 = 0, hakimTeam = 0, tricksWonByTeam1 = 7)
        assertEquals(0, score.team0Points)
        assertEquals(1, score.team1Points)
        assertFalse(score.isHakimKot)
    }

    @Test fun ordinarySevenTrickWinGetsOnePoint() {
        val score = Scoring.scoreHand(tricksWonByTeam0 = 7, hakimTeam = 1)
        assertEquals(1, score.team0Points)
        assertFalse(score.isHakimKot)
    }
}
