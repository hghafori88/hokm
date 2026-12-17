package ir.hokm.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.ImageView
import android.graphics.drawable.PictureDrawable
import com.caverock.androidsvg.SVG
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Felt = Color(0xFF0A382C)
private val FeltLight = Color(0xFF15513D)
private val Gold = Color(0xFFE0BE78)
private val Cream = Color(0xFFFFFEF7)
private val Ink = Color(0xFF20231F)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
  window.statusBarColor=android.graphics.Color.rgb(8,43,34);window.navigationBarColor=android.graphics.Color.rgb(8,43,34)
  setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl){ HokmApp() } }
 }
}

@Composable
private fun HokmApp(){
 val context= LocalContext.current
 val manager= remember { NearbyGameManager(context) }
 var refresh by remember { mutableIntStateOf(0) }
 var gameState by remember { mutableStateOf<JSONObject?>(null) }
 var match by remember { mutableStateOf<HokmMatch?>(null) }
 val seats= remember { mutableStateMapOf<String,Int>() }
 var info by remember { mutableStateOf("برای شروع، میز بسازید یا به میز نزدیک بپیوندید.") }
 var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
 var soloMode by remember { mutableStateOf(false) }
 var transitionScheduled by remember { mutableStateOf(false) }
 val scope = rememberCoroutineScope()
 var resumeBots: (() -> Unit)? = null
 val permissionLauncher= rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){ result ->
  if(result.values.all{it}) pendingAction?.invoke() else info="برای اتصال محلی باید مجوزهای دستگاه تأیید شوند."
  pendingAction=null
 }
 fun requestNearby(action:()->Unit){
  val p=mutableListOf<String>()
  if(Build.VERSION.SDK_INT>=33)p.add(Manifest.permission.NEARBY_WIFI_DEVICES)
  if(Build.VERSION.SDK_INT>=31){p.add(Manifest.permission.BLUETOOTH_SCAN);p.add(Manifest.permission.BLUETOOTH_CONNECT);p.add(Manifest.permission.BLUETOOTH_ADVERTISE)}
  if(Build.VERSION.SDK_INT<=32)p.add(Manifest.permission.ACCESS_FINE_LOCATION)
  val missing=p.filter{ContextCompat.checkSelfPermission(context,it)!=android.content.pm.PackageManager.PERMISSION_GRANTED}
  if(missing.isEmpty())action() else {pendingAction=action;permissionLauncher.launch(missing.toTypedArray())}
 }
 // Host owns timed reveal/clear transitions for completed tricks and completed hands.
 fun publish(){
  val m=match?:return
  val snapshot=m.snapshotFor(0)
  gameState=snapshot
  seats.forEach{(endpoint,seat)->manager.send(endpoint,m.snapshotFor(seat))}
  val completedHand=snapshot.optString("phase")=="HAND_FINISHED"
  val completedTrick=snapshot.optBoolean("trickComplete")&&snapshot.optString("phase")=="PLAYING"
  if((completedTrick||completedHand)&&!transitionScheduled){
   transitionScheduled=true
   scope.launch {
    // All four cards are already in the table snapshot; allow the drop animation,
    // then keep the complete trick visible for one full second before collecting.
    delay(1400)
    val active=match
    if(active!=null){
     val latest=active.snapshotFor(0)
     val latestPhase=latest.optString("phase")
     if(latestPhase=="PLAYING"&&latest.optBoolean("trickComplete"))active.advanceAfterTrick()
     else if(latestPhase=="HAND_FINISHED")active.startNextHand()
    }
    transitionScheduled=false
    publish()
    resumeBots?.invoke()
   }
  }
 }
 fun advanceBots(){
  if(!soloMode)return
  scope.launch {
   val m=match?:return@launch
   var safety=0
   while(safety++<60){
    val snapshot=m.snapshotFor(0)
    when(snapshot.optString("phase")){
     "SELECT_TRUMP"->{val hakim=snapshot.optInt("hakimSeat");if(hakim==0)break else {if(!m.chooseBotTrump(hakim))break;publish();delay(500)}}
     "PLAYING"->{val seat=snapshot.optInt("currentSeat");if(seat==0)break else {if(!m.playBotTurn(seat))break;publish();delay(1000)}}
     else->break
    }
   }
   publish()
  }
 }
 resumeBots = { advanceBots() }
 SideEffect {
  manager.onChanged={refresh++}
  manager.onMessage={endpoint,msg->
   if(manager.isHost){
    when(msg.optString("type")){
     "JOIN"->{
      if(!seats.containsKey(endpoint)&&seats.size<3)seats[endpoint]=seats.size+1
      if(seats.size==3&&match==null){match=HokmMatch();info="هر چهار بازیکن متصل شدند؛ بازی آغاز شد."}
      if(match!=null)publish() else manager.send(endpoint,JSONObject().put("type","WAIT").put("seat",seats[endpoint]?:-1).put("players",seats.size+1))
      refresh++
     }
     "TRUMP"->{val seat=seats[endpoint]?:-1;val suit=HokmMatch.parseSuit(msg.optString("suit"));if(seat>=0&&suit!=null&&match?.chooseTrump(seat,suit)==true)publish()}
     "PLAY"->{val seat=seats[endpoint]?:-1;val card=HokmMatch.parseCard(msg.optString("card"));if(seat>=0&&card!=null&&match?.playCard(seat,card)==true)publish()}
    }
   }else{
    if(msg.optString("type")=="STATE")gameState=msg
    if(msg.optString("type")=="WAIT")info="جایگاه شما: "+(msg.optInt("seat")+1)+"؛ منتظر تکمیل چهار نفر..."
    refresh++
   }
  }
 }
 val state=gameState
 val mySeat=state?.optInt("seat",if(manager.isHost)0 else -1)?:if(manager.isHost)0 else -1
 MaterialTheme(colorScheme=darkColorScheme(primary=Gold,secondary=Color(0xFFB8D5C5),background=Felt,surface=FeltLight,onSurface=Color(0xFFF4F0E6))){
  Surface(Modifier.fillMaxSize(),color=Felt){
   if(state==null){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
     Text("حُکم",fontSize=34.sp,fontWeight=FontWeight.Black,color=Gold)
     Text("میز چهار نفره • بازی تیمی",color=Color(0xFFCAD9D0),fontSize=14.sp)
     Spacer(Modifier.height(24.dp))
     Text("بازی چندنفره محلی",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Gold)
     Text(manager.status,color=Color.White,textAlign=TextAlign.Center)
     Text(info,color=Color(0xFFB8D5C5),textAlign=TextAlign.Center)
     Spacer(Modifier.height(16.dp))
     MenuAction("بازی آزمایشی با ۳ بات"){manager.stop();soloMode=true;seats.clear();match=HokmMatch();info="شما بازیکن اول هستید؛ سه بات بازی را کامل می‌کنند.";advanceBots()}
     MenuAction("ایجاد میز (میزبان)"){soloMode=false;requestNearby{manager.startHosting("میز حکم")}}
     MenuAction("جست‌وجوی میزهای نزدیک"){requestNearby{manager.startDiscovery()}}
     Text("بازیکنان و میزهای پیدا شده",color=Gold,fontWeight=FontWeight.Bold)
     manager.peers.forEach{peer->MenuAction("پیوستن به "+peer.name){manager.connect(peer)}}
     if(manager.isHost)Text("بازیکنان متصل: "+(manager.connected.size+1)+" از ۴",color=Color.White)
     if(manager.connected.isNotEmpty())MenuAction("قطع اتصال"){manager.stop();match=null;gameState=null;seats.clear()}
    }
   }else{
    GameTable(state=state,mySeat=mySeat,onTrump={suit->
     if(soloMode){if(match?.chooseTrump(0,suit)==true){publish();advanceBots()}}else if(manager.isHost){if(match?.chooseTrump(0,suit)==true)publish()}else manager.sendToHost(JSONObject().put("type","TRUMP").put("suit",suit.name))
    },onPlay={code->
     val card=HokmMatch.parseCard(code)
     if(card!=null){if(soloMode){if(match?.playCard(0,card)==true){publish();advanceBots()}}else if(manager.isHost){if(match?.playCard(0,card)==true)publish()}else manager.sendToHost(JSONObject().put("type","PLAY").put("card",code))}
    },onExit={manager.stop();match=null;gameState=null;seats.clear();soloMode=false;info="از میز خارج شدید."})
   }
  }
 }
}

@Composable
private fun GameTable(state:JSONObject,mySeat:Int,onTrump:(ir.hokm.engine.Suit)->Unit,onPlay:(String)->Unit,onExit:()->Unit){
 val phase=state.optString("phase");val hakim=state.optInt("hakimSeat");val current=state.optInt("currentSeat")
 val hand=state.optJSONArray("hand")?:JSONArray();val table=state.optJSONArray("table")?:JSONArray()
 val score0=state.optInt("score0");val score1=state.optInt("score1")
 val tricks0=state.optInt("tricks0");val tricks1=state.optInt("tricks1")
 val mine=if(mySeat%2==0)tricks0 else tricks1
 val theirs=if(mySeat%2==0)tricks1 else tricks0
 val sortedHand=remember(hand.toCardCodes()){hand.toCardCodes().sortedWith(compareBy<String>{suitOrder(it)}.thenBy{rankOrder(it)})}
 var selectedCard by remember(mySeat) { mutableStateOf<String?>(null) }
 val tableCards = remember(table.toCardCodesWithSeats()) { table.toCardCodesWithSeats() }
 // Render every card in the authoritative table snapshot immediately.
 // The host clears the trick only after the fourth card has been visible for one second.
 LaunchedEffect(hand.toCardCodes(), phase, current) {
  if (selectedCard != null && selectedCard !in hand.toCardCodes()) selectedCard = null
  if (phase != "PLAYING" || current != mySeat) selectedCard = null
 }
 BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).background(Brush.verticalGradient(listOf(Color(0xFF174B38),Felt,Color(0xFF06271F))))){
  val w=maxWidth;val h=maxHeight
  // Table frame and match information
  Box(Modifier.fillMaxSize().padding(top=48.dp,start=5.dp,end=5.dp,bottom=5.dp).border(2.dp,Gold.copy(alpha=.7f),RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))){
   Column(Modifier.align(Alignment.TopCenter).padding(top=3.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Text("حُکم • دست ${state.optInt("handNumber")}",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   }
   PlayerBadge("یار شما",2,mySeat,hakim,current,scoreForTeamNumber(mySeat,score0,score1),Modifier.align(Alignment.TopCenter).offset(y=28.dp),true)
   PlayerBadge("حریف سمت چپ",1,mySeat,hakim,current,scoreForTeamNumber((mySeat+1)%4,score0,score1),Modifier.align(androidx.compose.ui.AbsoluteAlignment.CenterLeft).offset(x=4.dp).width(62.dp).height(170.dp),false)
   PlayerBadge("حریف سمت راست",3,mySeat,hakim,current,scoreForTeamNumber((mySeat+1)%4,score0,score1),Modifier.align(androidx.compose.ui.AbsoluteAlignment.CenterRight).offset(x=(-4).dp).width(62.dp).height(170.dp),false)
   // Trick piles: each small back represents one won trick.
   // Separate, labeled trick piles: our team at the player's lower-right,
   // opponents at the physical left beside the left opponent.
   TrickPile(mine,Modifier.align(Alignment.BottomCenter).offset(y=(-h*.28f)),"برد تیم شما",false,4)
   TrickPile(theirs,Modifier.align(Alignment.Center).offset(y=(-h*.30f)),"برد حریف",true,4)
   // All four played cards stay visible in their fixed seats until the host collects the trick.
   for(i in 0 until table.length()){
    val p=table.optJSONObject(i)?:continue
    val seat=p.optInt("seat")
    val relative=(seat-mySeat+4)%4
    val card=p.optString("card")
    when(relative){
     0->DroppingCardFace(card,Modifier.align(Alignment.Center).offset(y=h*.115f).size(58.dp,84.dp))
     2->DroppingCardFace(card,Modifier.align(Alignment.Center).offset(y=(-h*.16f)).size(58.dp,84.dp))
     1->DroppingCardFace(card,Modifier.align(Alignment.Center).offset(x=(-w*.25f)).size(58.dp,84.dp))
     3->DroppingCardFace(card,Modifier.align(Alignment.Center).offset(x=w*.25f).size(58.dp,84.dp))
    }
   }
   // Turn and trump indicators
   Column(Modifier.align(Alignment.Center).padding(top=4.dp),horizontalAlignment=Alignment.CenterHorizontally){
    if(phase=="PLAYING")Text("حکم: ${HokmMatch.suitFa(state.optString("trump"))}",color=Gold,fontWeight=FontWeight.Bold,fontSize=17.sp)
    if(phase=="PLAYING")Text(if(current==mySeat)"نوبت شماست" else "نوبت بازیکن ${relativeSeatName(current,mySeat)}",color=Color.White,fontSize=12.sp)
   }
   // Bottom player information and hand
   PlayerBadge("شما",0,mySeat,hakim,current,scoreForTeamNumber(mySeat,score0,score1),Modifier.align(Alignment.BottomCenter).offset(y=(-h*.14f)),true)
   if(phase=="SELECT_TRUMP"){
    Box(Modifier.align(Alignment.Center).padding(horizontal=65.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xEE102D25)).padding(14.dp)){
     Column(horizontalAlignment=Alignment.CenterHorizontally){
      Text(if(mySeat==hakim)"۵ کارت اول شما؛ خال حکم را انتخاب کنید" else "منتظر انتخاب حکم توسط حاکم...",color=Gold,textAlign=TextAlign.Center,fontWeight=FontWeight.Bold)
      if(mySeat==hakim)Column(verticalArrangement=Arrangement.spacedBy(10.dp),horizontalAlignment=Alignment.CenterHorizontally){
       listOf(ir.hokm.engine.Suit.HEARTS,ir.hokm.engine.Suit.DIAMONDS,ir.hokm.engine.Suit.CLUBS,ir.hokm.engine.Suit.SPADES).chunked(2).forEach{rowSuits->
        Row(horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically){
         rowSuits.forEach{s->
          val red=s==ir.hokm.engine.Suit.HEARTS||s==ir.hokm.engine.Suit.DIAMONDS
          Surface(onClick={onTrump(s)},shape=RoundedCornerShape(14.dp),color=Color(0xFF315B47),border=androidx.compose.foundation.BorderStroke(1.5.dp,Gold),modifier=Modifier.size(76.dp)){
           Box(contentAlignment=Alignment.Center){Text(suitSymbol(s.name),fontSize=56.sp,lineHeight=60.sp,fontWeight=FontWeight.Black,color=if(red)Color(0xFFFF6464) else Color.White)}
          }
         }
        }
       }
      }
     }
    }
   }else if(phase=="HAND_FINISHED"){
    Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(18.dp)).background(Color(0xEE102D25)).padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
     Text("این دست تمام شد",color=Gold,fontSize=18.sp,fontWeight=FontWeight.Black)
     Text("حاکم دست بعد: در صورت باخت تیم حاکم، نفر سمت راست حاکم قبلی",color=Color.White,fontSize=11.sp)
    }
   }else if(phase=="FINISHED"){
    Column(Modifier.align(Alignment.Center).clip(RoundedCornerShape(18.dp)).background(Color(0xEE102D25)).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
     Text("مسابقه تمام شد",color=Gold,fontSize=22.sp,fontWeight=FontWeight.Black)
     Text(if(score0>=7)"تیم اول برنده شد" else "تیم دوم برنده شد",color=Color.White)
     Button(onClick=onExit){Text("بازگشت به منو")}
    }
   }
   if(hand.length()>0){
    // The local seat's hand is rendered in every phase (five cards for trump selection,
    // then the remaining cards until the hand ends); turn state only controls clickability.
    // Fan the complete hand around the horizontal center: every card remains visible,
    // with the middle cards slightly higher and the outer cards gently rotated.
    Box(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal=5.dp).height(160.dp),contentAlignment=Alignment.BottomCenter){
     val cardWidth=60.dp
     val availableWidth=(w-70.dp).coerceAtLeast(0.dp)
     val step=if(sortedHand.size>1) availableWidth/(sortedHand.size-1) else 0.dp
     val centerIndex=(sortedHand.size-1)/2f
     val leadSuit=table.optJSONObject(0)?.optString("card")?.substringBefore(":")
     val hasLeadSuit=leadSuit!=null&&sortedHand.any{it.substringBefore(":")==leadSuit}
     val canAct=phase=="PLAYING"&&current==mySeat&&!state.optBoolean("trickComplete")
     sortedHand.forEachIndexed{index,code->
      val distance=index-centerIndex
      val isSelected=selectedCard==code
      val followsSuit=leadSuit==null||!hasLeadSuit||code.substringBefore(":")==leadSuit
      val playable=canAct&&followsSuit
      // Upward fan: the center cards rise; the outer cards stay lower.
      val normalizedDistance=if(centerIndex==0f)0f else (kotlin.math.abs(distance)/centerIndex).coerceIn(0f,1f)
      val fanRise=(-(1f-normalizedDistance)*24f).dp
      val rotation=distance*1.35f
      CardFace(code,Modifier
       .align(Alignment.BottomCenter)
       .offset(x=step*(index-centerIndex),y=fanRise+if(isSelected)(-20).dp else 0.dp)
       .zIndex(index.toFloat())
       .graphicsLayer{rotationZ=rotation}
       .width(cardWidth).height(134.dp)
       .clickable(enabled=playable){
        if(selectedCard==code){onPlay(code);selectedCard=null}else selectedCard=code
       },disabled=canAct&&!followsSuit)
     }
    }
   }
   TextButton(onClick=onExit,modifier=Modifier.align(Alignment.TopEnd).padding(top=2.dp,end=4.dp)){Text("خروج",color=Color(0xFFFFD99A),fontSize=11.sp)}
   if(phase=="PLAYING")Text(if(selectedCard!=null)"برای بازی، کارت انتخاب‌شده را دوباره لمس کنید" else "برای انتخاب کارت یک‌بار لمس کنید",Modifier.align(Alignment.BottomStart).padding(start=12.dp,bottom=160.dp),color=Color.White.copy(alpha=.75f),fontSize=9.sp)
  }
 }
}

@Composable
private fun PlayerBadge(label:String,relative:Int,mySeat:Int,hakim:Int,current:Int,teamScore:Int,modifier:Modifier,wide:Boolean){
 val active=current==(mySeat+relative)%4
 Row(modifier.clip(RoundedCornerShape(14.dp)).background(if(active)Color(0xE82A6347) else Color(0xD9162822)).border(if(active)2.dp else 1.dp,if(active)Gold else Color.White.copy(alpha=.25f),RoundedCornerShape(14.dp)).padding(horizontal=if(label=="شما")8.dp else if(wide)12.dp else 6.dp,vertical=if(label=="شما")3.dp else 6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
  if(wide)Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(1.dp)){
   Text("$teamScore",color=Gold,fontSize=14.sp,fontWeight=FontWeight.Black,lineHeight=15.sp)
   if(hakim==(mySeat+relative)%4)Text("👑",fontSize=12.sp,lineHeight=13.sp)
   Text(label,color=Color.White,fontSize=if(label=="شما")9.sp else 12.sp,fontWeight=FontWeight.Bold)
   if(active)Text("● نوبت",color=Color(0xFF8CFF9B),fontSize=10.sp)
  }else Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(1.dp)){
   Text("$teamScore",color=Gold,fontSize=12.sp,fontWeight=FontWeight.Black,lineHeight=13.sp)
   if(hakim==(mySeat+relative)%4)Text("👑",fontSize=11.sp,lineHeight=12.sp)
   Text(label,color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Bold)
   if(active)Text("●",color=Color(0xFF8CFF9B),fontSize=10.sp)
  }
 }
}

private fun suitSymbol(code:String):String=when(code.substringBefore(":").uppercase()){
 "SPADES"->"♠";"HEARTS"->"♥";"DIAMONDS"->"♦";"CLUBS"->"♣";else->"♠"
}

@Composable
private fun CardFace(code:String,modifier:Modifier=Modifier,disabled:Boolean=false){
 val suit=code.substringBefore(":").lowercase()
 val rank=code.substringAfter(":").lowercase().let{when(it){"ace"->"ace";"jack"->"jack";"queen"->"queen";"king"->"king";"ten"->"10";else->it}}
 val asset="cards/${suit}_${rank}_of_${suit}.svg"
 Box(modifier.clip(RoundedCornerShape(6.dp)).alpha(if(disabled)0.52f else 1f)){
  RealCardArtwork(asset,Modifier.fillMaxSize())
 }
}

@Composable
private fun RealCardArtwork(asset:String,modifier:Modifier=Modifier){
 val context=LocalContext.current
 val drawable=remember(asset){
  runCatching { PictureDrawable(SVG.getFromAsset(context.assets,asset).renderToPicture()) }.getOrNull()
 }
 AndroidView(modifier=modifier, factory={ctx->ImageView(ctx).apply{scaleType=ImageView.ScaleType.FIT_CENTER}}, update={view->view.setImageDrawable(drawable)})
}

@Composable
private fun DroppingCardFace(code:String,modifier:Modifier=Modifier){
 var entered by remember(code) { mutableStateOf(false) }
 LaunchedEffect(code) { entered=true }
 val dropY by animateDpAsState(targetValue=if(entered)0.dp else (-48).dp,animationSpec=tween(350),label="card-drop")
 CardFace(code,modifier.offset(y=dropY),false)
}

@Composable
private fun CardBack(modifier:Modifier=Modifier,opponent:Boolean=false){
 Box(modifier.clip(RoundedCornerShape(5.dp))){
  RealCardArtwork("cards/card_back_blue.svg",Modifier.fillMaxSize())
 }
}

@Composable
private fun TrickPile(count:Int,modifier:Modifier,label:String,opponent:Boolean,columns:Int){
 Column(modifier.clip(RoundedCornerShape(9.dp))
  .background(if(opponent)Color(0xDD42151E) else Color(0xDD102D25))
  .border(1.dp,if(opponent)Color(0xFFE98B96) else Gold,RoundedCornerShape(9.dp))
  .padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally,
  verticalArrangement=Arrangement.spacedBy(3.dp)){
  Text("$label: $count",color=if(opponent)Color(0xFFFFC1C1) else Gold,fontSize=9.sp,fontWeight=FontWeight.Black)
  (0 until count.coerceIn(0,7)).toList().chunked(columns).forEach{row->
   Row(horizontalArrangement=Arrangement.spacedBy(3.dp)){
    row.forEach{CardBack(Modifier.size(25.dp,35.dp),opponent)}
   }
  }
 }
}

@Composable
private fun MenuAction(label:String,onClick:()->Unit){
 Button(onClick=onClick,modifier=Modifier.fillMaxWidth().padding(vertical=4.dp).heightIn(min=48.dp),shape=RoundedCornerShape(14.dp)){Text(label,fontWeight=FontWeight.SemiBold)}
}

private fun JSONArray.toCardCodes():List<String> = (0 until length()).map{optString(it)}
private fun JSONArray.toCardCodesWithSeats():List<Pair<Int,String>> = (0 until length()).mapNotNull{index->optJSONObject(index)?.let{it.optInt("seat") to it.optString("card")}}
private fun suitOrder(code:String)=when(code.substringBefore(":")){"HEARTS"->0;"DIAMONDS"->1;"CLUBS"->2;"SPADES"->3;else->4}
private fun rankOrder(code:String)=listOf("TWO","THREE","FOUR","FIVE","SIX","SEVEN","EIGHT","NINE","TEN","JACK","QUEEN","KING","ACE").indexOf(code.substringAfter(":")).let{if(it<0)99 else it}
private fun scoreForTeamNumber(seat:Int,s0:Int,s1:Int)=if(seat%2==0)s0 else s1
private fun scoreForTeam(seat:Int,s0:Int,s1:Int)=if(seat%2==0)"$s0 / 7" else "$s1 / 7"
private fun relativeSeatName(seat:Int,mySeat:Int)=when((seat-mySeat+4)%4){0->"شما";1->"چپ";2->"یار";else->"راست"}
