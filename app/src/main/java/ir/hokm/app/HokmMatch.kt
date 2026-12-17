package ir.hokm.app
import ir.hokm.engine.*
import org.json.JSONArray
import org.json.JSONObject

/** Host-authoritative Hokm match engine, also used by the local solo-vs-bots mode. */
class HokmMatch {
 private val hands=Array(4){mutableListOf<Card>()}; private val scores=intArrayOf(0,0); private val tricks=intArrayOf(0,0)
 private var deck:List<Card> = emptyList(); private var nextCard=0; private val table=mutableListOf<Pair<Int,Card>>()
 private var trump:Suit?=null; private var phase="SELECT_TRUMP"; private var hakimSeat=0; private var currentSeat=0; private var handNumber=1; private var trickComplete=false
 init { dealFirstFive() }
 private fun dealFirstFive(){ deck=Deck.standard52().shuffled(); hands.forEach{it.clear()}; table.clear(); trickComplete=false; nextCard=0
  repeat(5){for(s in 0..3) hands[s].add(deck[nextCard++])}; trump=null; tricks[0]=0; tricks[1]=0; phase="SELECT_TRUMP"; currentSeat=hakimSeat }
 fun chooseTrump(seat:Int,suit:Suit):Boolean { if(phase!="SELECT_TRUMP"||seat!=hakimSeat)return false; trump=suit
  repeat(8){for(s in 0..3)hands[s].add(deck[nextCard++])}; phase="PLAYING"; currentSeat=hakimSeat; return true }
 fun playCard(seat:Int,card:Card):Boolean { if(phase!="PLAYING"||seat!=currentSeat||trickComplete)return false
  if(table.any{it.first==seat})return false
  val hand=hands[seat]; if(card !in hand)return false; val lead=table.firstOrNull()?.second?.suit
  if(lead!=null&&card.suit!=lead&&hand.any{it.suit==lead})return false
  hand.remove(card); table.add(seat to card)
  if(table.size==4){val winner=trickWinner(table); tricks[winner%2]++; currentSeat=winner; trickComplete=true
   if(tricks[winner%2]>=7)finishHand(winner)
  }else currentSeat=(seat+1)%4
  return true
 }
 /** Plays one rule-legal move for a bot seat. */
 fun playBotTurn(seat:Int):Boolean {
  if(phase!="PLAYING"||seat!=currentSeat||seat==0||trickComplete)return false
  val hand=hands[seat]; if(hand.isEmpty())return false
  val lead=table.firstOrNull()?.second?.suit
  val legal=if(lead==null)hand.toList() else hand.filter{it.suit==lead}.ifEmpty{hand.toList()}
  val chosen=if(table.isEmpty()){
   val longest=hand.groupingBy{it.suit}.eachCount().maxByOrNull{it.value}?.key
   legal.filter{it.suit==longest}.maxByOrNull{it.rank.strength} ?: legal.minByOrNull{it.rank.strength}!!
  }else{
   val winner=trickWinner(table)
   val winningCard=table.first{it.first==winner}.second
   val partnerWinning=winner%2==seat%2
   val beating=if(partnerWinning)emptyList() else legal.filter{beats(it,winningCard,table.first().second.suit,trump!!)}
   if(beating.isNotEmpty())beating.minByOrNull{it.rank.strength}!!
   else legal.minByOrNull{it.rank.strength}!!
  }
  return playCard(seat,chosen)
 }
 /** A bot chooses the suit with the strongest five-card holding. */
 fun chooseBotTrump(seat:Int):Boolean {
  if(phase!="SELECT_TRUMP"||seat!=hakimSeat||seat==0)return false
  val suit=Suit.entries.maxByOrNull{s->hands[seat].filter{it.suit==s}.sumOf{it.rank.strength}+
   hands[seat].count{it.suit==s}*3} ?: Suit.SPADES
  return chooseTrump(seat,suit)
 }
 private fun beats(candidate:Card,current:Card,lead:Suit,trumpSuit:Suit):Boolean {
  val candidateTier=when(candidate.suit){trumpSuit->2;lead->1;else->0}
  val currentTier=when(current.suit){trumpSuit->2;lead->1;else->0}
  return candidateTier>currentTier||(candidateTier==currentTier&&candidate.rank.strength>current.rank.strength)
 }
 private fun trickWinner(plays:List<Pair<Int,Card>>):Int {
  val lead=plays.first().second.suit;val trumpSuit=trump?:lead
  return plays.maxWithOrNull(compareBy<Pair<Int,Card>>{when(it.second.suit){trumpSuit->2;lead->1;else->0}}
   .thenBy{it.second.rank.strength})!!.first
 }
 private fun finishHand(winnerSeat:Int){val team=if(tricks[0]>=7)0 else 1; val hakimTeam=hakimSeat%2
  val pts=if(team==hakimTeam&&tricks[team]==7&&tricks[1-team]==0)3 else 1
  scores[team]+=pts
  // Seat order is clockwise: +1 is the left-hand seat, so +3 is the right-hand seat.
  if(team!=hakimTeam)hakimSeat=(hakimSeat+3)%4
  phase=if(scores.any{it>=7})"FINISHED" else "HAND_FINISHED"
 }
 /** Keeps the completed trick visible until the host advances it after the reveal delay. */
 fun advanceAfterTrick():Boolean {
  if(phase!="PLAYING"||!trickComplete)return false
  table.clear();trickComplete=false
  return true
 }
 /** Starts the next hand with the same hakim, who selects trump again. */
 fun startNextHand():Boolean {
  if(phase!="HAND_FINISHED")return false
  handNumber++
  dealFirstFive()
  return true
 }
 fun snapshotFor(seat:Int):JSONObject {val o=JSONObject().put("type","STATE").put("phase",phase).put("seat",seat).put("hakimSeat",hakimSeat)
  .put("currentSeat",currentSeat).put("trump",trump?.name?:"").put("handNumber",handNumber).put("score0",scores[0]).put("score1",scores[1])
  .put("tricks0",tricks[0]).put("tricks1",tricks[1]).put("trickComplete",trickComplete)
  val h=JSONArray(); hands[seat].forEach{h.put(cardCode(it))}; o.put("hand",h)
  val t=JSONArray(); table.forEach{(s,c)->t.put(JSONObject().put("seat",s).put("card",cardCode(c)))}; return o.put("table",t)
 }
 companion object {
  fun cardCode(c:Card)=c.suit.name+":"+c.rank.name
  fun parseCard(code:String):Card?=runCatching{val p=code.split(":"); Card(Suit.valueOf(p[0]),Rank.valueOf(p[1]))}.getOrNull()
  fun parseSuit(code:String):Suit?=runCatching{Suit.valueOf(code)}.getOrNull()
  fun cardFa(code:String):String {val p=code.split(":");if(p.size!=2)return code
   val r=when(p[1]){"TWO"->"۲";"THREE"->"۳";"FOUR"->"۴";"FIVE"->"۵";"SIX"->"۶";"SEVEN"->"۷";"EIGHT"->"۸";"NINE"->"۹";"TEN"->"۱۰";"JACK"->"سرباز";"QUEEN"->"بی‌بی";"KING"->"شاه";"ACE"->"آس";else->p[1]}
   val s=when(p[0]){"HEARTS"->"♥";"DIAMONDS"->"♦";"CLUBS"->"♣";"SPADES"->"♠";else->""}; return r+" "+s
  }
  fun suitFa(s:String)=when(s){"HEARTS"->"دل";"DIAMONDS"->"خشت";"CLUBS"->"گشنیز";"SPADES"->"پیک";else->"—"}
 }
}
