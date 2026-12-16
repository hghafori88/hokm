package ir.hokm.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

private val Felt=Color(0xFF07533F)
private val FeltDark=Color(0xFF063A2D)
private val Gold=Color(0xFFE7C47A)
private val Cream=Color(0xFFF7F2E7)
private val Muted=Color(0xFFB7CEC3)
private val Panel=Color(0xFF104B3A)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  window.statusBarColor=android.graphics.Color.rgb(6,58,45)
  window.navigationBarColor=android.graphics.Color.rgb(6,58,45)
  setContent { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl){ HokmApp() } }
 }
}

@Composable
private fun HokmApp(){
 val context=LocalContext.current
 val manager=remember{NearbyGameManager(context)}
 var refresh by remember{mutableIntStateOf(0)}
 var gameState by remember{mutableStateOf<JSONObject?>(null)}
 var match by remember{mutableStateOf<HokmMatch?>(null)}
 val seats=remember{mutableStateMapOf<String,Int>()}
 var info by remember{mutableStateOf("برای شروع، میز بسازید یا به میز نزدیک بپیوندید.")}
 var pendingAction by remember{mutableStateOf<(() -> Unit)?>(null)}
 var soloMode by remember{mutableStateOf(false)}
 val permissionLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){result->
  if(result.values.all{it})pendingAction?.invoke() else info="برای اتصال محلی باید مجوزهای دستگاه تأیید شوند."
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
 fun publish(){
  val m=match?:return
  gameState=m.snapshotFor(0)
  seats.forEach{(endpoint,seat)->manager.send(endpoint,m.snapshotFor(seat))}
 }
 fun advanceBots(){
  if(!soloMode)return
  val m=match?:return
  var safety=0
  while(safety++<60){
   val snapshot=m.snapshotFor(0)
   when(snapshot.optString("phase")){
    "SELECT_TRUMP"->{val hakim=snapshot.optInt("hakimSeat");if(hakim==0)break else if(!m.chooseBotTrump(hakim))break}
    "PLAYING"->{val seat=snapshot.optInt("currentSeat");if(seat==0)break else if(!m.playBotTurn(seat))break}
    else->break
   }
  }
  publish()
 }
 SideEffect {
  manager.onChanged={refresh++}
  manager.onMessage={endpoint,msg->
   if(manager.isHost){
    when(msg.optString("type")){
     "JOIN"->{
      if(!seats.containsKey(endpoint)&&seats.size<3)seats[endpoint]=seats.size+1
      if(seats.size==3&&match==null){match=HokmMatch();info="هر چهار بازیکن متصل شدند؛ حاکم ابتدا پنج کارت دریافت می‌کند."}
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
 MaterialTheme(colorScheme=darkColorScheme(primary=Gold,secondary=Muted,background=FeltDark,surface=Panel,onSurface=Cream)){
  Surface(Modifier.fillMaxSize(),color=FeltDark){
   if(refresh==Int.MIN_VALUE) Spacer(Modifier.height(0.dp))
   if(state==null){
    Column(Modifier.fillMaxSize().padding(horizontal=24.dp,vertical=22.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
     Text("حُکم",fontSize=42.sp,fontWeight=FontWeight.Black,color=Gold)
     Text("بازی چهار نفره ایرانی",fontSize=15.sp,color=Muted)
     Spacer(Modifier.height(34.dp))
     Text("یک میز، چهار بازیکن، یک حکم",fontSize=21.sp,fontWeight=FontWeight.Bold,color=Cream)
     Spacer(Modifier.height(18.dp))
     Text(manager.status,color=Muted,textAlign=TextAlign.Center)
     Text(info,color=Cream,textAlign=TextAlign.Center,fontSize=13.sp)
     Spacer(Modifier.height(26.dp))
     MenuAction("بازی آزمایشی با ۳ بات",true){manager.stop();soloMode=true;seats.clear();match=HokmMatch();info="شما حاکم هستید؛ ابتدا پنج کارت به شما داده می‌شود.";advanceBots()}
     MenuAction("ایجاد میز چندنفره"){soloMode=false;requestNearby{manager.startHosting("میز حکم")}}
     MenuAction("پیوستن به میز نزدیک"){requestNearby{manager.startDiscovery()}}
     manager.peers.forEach{peer->MenuAction("پیوستن به "+peer.name){manager.connect(peer)}}
     if(manager.isHost)Text("بازیکنان متصل: "+(manager.connected.size+1)+" از ۴",color=Gold)
     if(manager.connected.isNotEmpty())MenuAction("قطع اتصال"){manager.stop();match=null;gameState=null;seats.clear()}
    }
   }else{
    GameTable(state=state,mySeat=mySeat,onTrump={suit->
     if(soloMode){if(match?.chooseTrump(0,suit)==true)advanceBots()}
     else if(manager.isHost){if(match?.chooseTrump(0,suit)==true)publish()}
     else manager.sendToHost(JSONObject().put("type","TRUMP").put("suit",suit.name))
    },onPlay={code->
     val card=HokmMatch.parseCard(code)
     if(card!=null){
      if(soloMode){if(match?.playCard(0,card)==true)advanceBots()}
      else if(manager.isHost){if(match?.playCard(0,card)==true)publish()}
      else manager.sendToHost(JSONObject().put("type","PLAY").put("card",code))
     }
    },onExit={manager.stop();match=null;gameState=null;seats.clear();soloMode=false;info="از میز خارج شدید."})
   }
  }
 }
}

@Composable
private fun GameTable(state:JSONObject,mySeat:Int,onTrump:(ir.hokm.engine.Suit)->Unit,onPlay:(String)->Unit,onExit:()->Unit){
 val phase=state.optString("phase")
 val hakim=state.optInt("hakimSeat")
 val current=state.optInt("currentSeat")
 val hand=state.optJSONArray("hand")?:JSONArray()
 val table=state.optJSONArray("table")?:JSONArray()
 val legal=state.optJSONArray("legalCards")?:JSONArray()
 val legalCodes=(0 until legal.length()).map{legal.optString(it)}.toSet()
 Column(Modifier.fillMaxSize().padding(horizontal=12.dp,vertical=8.dp)){
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
   Column {
    Text("حُکم",fontSize=25.sp,fontWeight=FontWeight.Black,color=Gold)
    Text("دست \${state.optInt("handNumber")}",fontSize=11.sp,color=Muted)
   }
   Column(horizontalAlignment=Alignment.CenterHorizontally){
    Text("\${state.optInt("score0")}  :  \${state.optInt("score1")}",fontSize=24.sp,fontWeight=FontWeight.Bold,color=Gold)
    Text("امتیاز تیم ۱  •  تیم ۲",fontSize=10.sp,color=Muted)
   }
   TextButton(onClick=onExit){Text("خروج",color=Muted)}
  }
  Spacer(Modifier.height(5.dp))
  if(phase=="SELECT_TRUMP"){
   if(mySeat==hakim){
    Surface(color=Panel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()){
     Column(Modifier.padding(horizontal=12.dp,vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
      Text("شما حاکم هستید",fontSize=18.sp,fontWeight=FontWeight.Bold,color=Gold)
      Text("با بررسی این ۵ کارت، خال حکم را انتخاب کنید",fontSize=12.sp,color=Cream)
     }
    }
   }else{
    Text("حاکم در حال بررسی پنج کارت اولیه است…",color=Cream,fontSize=15.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
   }
  }else{
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
    Text("حکم: \${HokmMatch.suitFa(state.optString("trump"))}",color=Gold,fontWeight=FontWeight.Bold,fontSize=16.sp)
    Text("دورهای \${state.optInt("tricks0")} : \${state.optInt("tricks1")}",color=Muted,fontSize=12.sp)
   }
  }
  Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
   TableFelt()
   Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween){
    PlayerBadge(seat=(mySeat+2)%4,active=phase=="PLAYING"&&current==(mySeat+2)%4,hakim=hakim==(mySeat+2)%4,caption="حریف")
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
     PlayerBadge(seat=(mySeat+1)%4,active=phase=="PLAYING"&&current==(mySeat+1)%4,hakim=hakim==(mySeat+1)%4,caption="یار")
     TableCards(table,mySeat)
     PlayerBadge(seat=(mySeat+3)%4,active=phase=="PLAYING"&&current==(mySeat+3)%4,hakim=hakim==(mySeat+3)%4,caption="حریف")
    }
    PlayerBadge(seat=mySeat,active=phase=="PLAYING"&&current==mySeat,hakim=hakim==mySeat,caption="شما")
   }
  }
  if(phase=="SELECT_TRUMP"&&mySeat==hakim){
   HandFan(hand,legalCodes=emptySet(),enabled=false,onPlay={})
   Spacer(Modifier.height(8.dp))
   Text("خال حکم را انتخاب کنید",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
    ir.hokm.engine.Suit.values().forEach{suit->
     val label=HokmMatch.suitFa(suit.name)
     Button(onClick={onTrump(suit)},modifier=Modifier.weight(1f).height(48.dp),shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF1A6A51),contentColor=Cream)){
      Text("\${suitSymbol(suit.name)}  $label",fontWeight=FontWeight.Bold,fontSize=14.sp)
     }
    }
   }
  }else if(phase=="PLAYING"||phase=="FINISHED"){
   if(phase=="PLAYING"){
    Text(if(current==mySeat)"نوبت شماست؛ یک کارت مجاز را لمس کنید" else "نوبت بازیکن \${current+1}",color=if(current==mySeat)Gold else Muted,fontSize=12.sp,fontWeight=FontWeight.Bold)
   }else{
    Text("مسابقه تمام شد",fontSize=20.sp,fontWeight=FontWeight.Bold,color=Gold)
   }
   HandFan(hand,legalCodes=legalCodes,enabled=phase=="PLAYING"&&current==mySeat,onPlay=onPlay)
   Text(if(phase=="FINISHED")"بازی به پایان رسید" else "۱۳ کارت شما • بدون اسکرول",fontSize=10.sp,color=Muted,modifier=Modifier.align(Alignment.CenterHorizontally))
  }else{
   Spacer(Modifier.height(8.dp))
  }
 }
}

@Composable
private fun TableFelt(){
 Box(Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.92f).clip(RoundedCornerShape(34.dp)).background(Felt).border(2.dp,Color(0xFF3B8A6C),RoundedCornerShape(34.dp)),contentAlignment=Alignment.Center){
  Box(Modifier.fillMaxWidth(0.78f).fillMaxHeight(0.72f).border(1.dp,Color(0x557CC7A4),RoundedCornerShape(80.dp)))
  Text("HOKM",fontSize=24.sp,fontWeight=FontWeight.Black,color=Color(0x337DC6A4))
 }
}

@Composable
private fun PlayerBadge(seat:Int,active:Boolean,hakim:Boolean,caption:String){
 Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.widthIn(min=58.dp)){
  Box(contentAlignment=Alignment.Center,modifier=Modifier.size(42.dp).shadow(if(active)8.dp else 0.dp,CircleShape).clip(CircleShape).background(if(active)Gold else Color(0xFF164F3D)).border(if(hakim)2.dp else 1.dp,if(hakim)Gold else Color(0x6686B49C),CircleShape)){
   Text(if(seat==0)"شما" else "P\${seat+1}",fontSize=if(seat==0)10.sp else 13.sp,fontWeight=FontWeight.Bold,color=if(active)FeltDark else Cream)
  }
  Text(if(hakim)"حاکم" else caption,fontSize=10.sp,color=if(hakim)Gold else Muted,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
 }
}

@Composable
private fun TableCards(table:JSONArray,mySeat:Int){
 Box(Modifier.width(142.dp).height(128.dp),contentAlignment=Alignment.Center){
  for(i in 0 until table.length()){
   val play=table.optJSONObject(i)?:continue
   val seat=play.optInt("seat")
   val code=play.optString("card")
   val pos=when((seat-mySeat+4)%4){0->Alignment.BottomCenter;1->Alignment.CenterStart;2->Alignment.TopCenter;else->Alignment.CenterEnd}
   Box(Modifier.align(pos).zIndex(i.toFloat())){
    CardFace(code,width=43.dp,height=64.dp,enabled=false)
   }
  }
  if(table.length()==0)Text("میز بازی",color=Color(0x777FC5A6),fontSize=11.sp)
 }
}

@Composable
private fun HandFan(hand:JSONArray,legalCodes:Set<String>,enabled:Boolean,onPlay:(String)->Unit){
 val count=hand.length()
 if(count==0){Spacer(Modifier.height(8.dp));return}
 BoxWithConstraints(Modifier.fillMaxWidth().height(92.dp),contentAlignment=Alignment.TopLeft){
  val cardWidth=if(count<=5) minOf(68.dp,(maxWidth-12.dp*(count-1))/count) else minOf(56.dp,(maxWidth+264.dp)/13)
  val step=if(count<=1)0.dp else if(count<=5)cardWidth+12.dp else (maxWidth-cardWidth)/(count-1)
  for(i in 0 until count){
   val code=hand.optString(i)
   val legal=legalCodes.contains(code)
   Box(Modifier.width(cardWidth).height(88.dp).absoluteOffset(x=step*i).zIndex(i.toFloat())){
    CardFace(code,width=cardWidth,height=88.dp,enabled=enabled&&legal,dimmed=enabled&&!legal,onClick={onPlay(code)})
   }
  }
 }
}

@Composable
private fun CardFace(code:String,width:Dp,height:Dp,enabled:Boolean,onClick:()->Unit={},dimmed:Boolean=false){
 val suit=HokmMatch.cardSuitSymbol(code)
 val rank=HokmMatch.cardRankFa(code)
 val red=suit=="♥"||suit=="♦"
 val ink=if(red)Color(0xFFC52F3D) else Color(0xFF18252B)
 Surface(
  modifier=Modifier.width(width).height(height).shadow(if(enabled)5.dp else 2.dp,RoundedCornerShape(7.dp)).then(if(enabled)Modifier.clickable(onClick=onClick) else Modifier),
  shape=RoundedCornerShape(7.dp),
  color=if(dimmed)Color(0xFFD8D8D4) else Color.White,
  border=BorderStroke(if(enabled)2.dp else 0.7.dp,if(enabled)Gold else Color(0xFFB8B8B0))
 ){
  Column(Modifier.fillMaxSize().padding(horizontal=2.dp,vertical=3.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween){
   Text(rank,fontSize=if(rank.length>3)8.sp else 11.sp,fontWeight=FontWeight.Black,color=ink,maxLines=1,textAlign=TextAlign.Center)
   Text(suit,fontSize=if(width<50.dp)22.sp else 27.sp,fontWeight=FontWeight.Bold,color=ink)
   Text(suit,fontSize=10.sp,color=ink)
  }
 }
}

private fun suitSymbol(suit:String)=when(suit){"HEARTS"->"♥";"DIAMONDS"->"♦";"CLUBS"->"♣";"SPADES"->"♠";else->""}

@Composable
private fun MenuAction(label:String,primary:Boolean=false,onClick:()->Unit){
 Button(onClick=onClick,modifier=Modifier.fillMaxWidth().padding(vertical=5.dp).heightIn(min=52.dp),shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=if(primary)Color(0xFFB88C3E) else Panel,contentColor=if(primary)FeltDark else Cream)){
  Text(label,fontWeight=FontWeight.Bold,fontSize=15.sp)
 }
}
