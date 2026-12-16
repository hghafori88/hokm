package ir.hokm.app
import ir.hokm.engine.*
import org.json.JSONArray
import org.json.JSONObject

/** Host-authoritative Hokm match engine. */
class HokmMatch {
 private val hands=Array(4){mutableListOf<Card>()}; private val scores=intArrayOf(0,0); private val tricks=intArrayOf(0,0)
 private var deck:List<Card> = emptyList(); private var nextCard=0; private val table=mutableListOf<Pair<Int,Card>>()
 private var trump:Suit?=null; private var phase="SELECT_TRUMP"; private var hakimSeat=0; private var currentSeat=0; private var handNumber=1
 init { dealFirstFive() }
 private fun dealFirstFive(){ deck=Deck.standard52().shuffled(); hands.forEach{it.clear()}; table.clear(); nextCard=0
  repeat(5){for(s in 0..3) hands[s].add(deck[nextCard++])}; trump=null; tricks[0]=0; tricks[1]=0; phase="SELECT_TRUMP"; currentSeat=hakimSeat }
 fun chooseTrump(seat:Int,suit:Suit):Boolean { if(phase!="SELECT_TRUMP"||seat!=hakimSeat)return false; trump=suit
  repeat(8){for(s in 0..3)hands[s].add(deck[nextCard++])}; phase="PLAYING"; currentSeat=hakimSeat; return true }
 fun playCard(seat:Int,card:Card):Boolean { if(phase!="PLAYING"||seat!=currentSeat||table.any{it.first==seat})return false
  val hand=hands[seat]; if(card !in hand)return false; val lead=table.firstOrNull()?.second?.suit
  if(lead!=null&&card.suit!=lead&&hand.any{it.suit==lead})return false
  hand.remove(card); table.add(seat to card)
  if(table.size==4){val leadSuit=table.first().second.suit; val trumpSuit=trump?:return false
   val winner=table.maxWithOrNull(compareBy<Pair<Int,Card>>{when(it.second.suit){trumpSuit->2;leadSuit->1;else->0}}.thenBy{it.second.rank.strength})!!.first
   tricks[winner%2]++; currentSeat=winner; table.clear()
   if(tricks.sum()==13)finishHand(winner)
  }else currentSeat=(seat+1)%4
  return true
 }
 private fun finishHand(lastWinner:Int){val team=if(tricks[0]>=7)0 else 1; val pts=if(team==hakimSeat%2&&tricks[team]==13)3 else 1
  scores[team]+=pts
  if(scores.any{it>=7})phase="FINISHED" else {hakimSeat=lastWinner; handNumber++; dealFirstFive()}
 }
 fun snapshotFor(seat:Int):JSONObject {val o=JSONObject().put("type","STATE").put("phase",phase).put("seat",seat).put("hakimSeat",hakimSeat)
  .put("currentSeat",currentSeat).put("trump",trump?.name?:"").put("handNumber",handNumber).put("score0",scores[0]).put("score1",scores[1])
  .put("tricks0",tricks[0]).put("tricks1",tricks[1])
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
