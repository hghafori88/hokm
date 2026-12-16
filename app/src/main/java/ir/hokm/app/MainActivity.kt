package ir.hokm.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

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
 val bg=Color(0xFF082B22);val panel=Color(0xFF123D31);val gold=Color(0xFFD8B46A)
 MaterialTheme(colorScheme=darkColorScheme(primary=gold,secondary=Color(0xFFB8D5C5),background=bg,surface=panel,onSurface=Color(0xFFF4F0E6))){
  Surface(Modifier.fillMaxSize(),color=bg){
   Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
    Text("حُکم",fontSize=30.sp,fontWeight=FontWeight.Bold,color=gold)
    Text("چهار بازیکن • یک میز • یک حکم",color=Color(0xFFCAD9D0),fontSize=13.sp)
    Spacer(Modifier.height(18.dp))
    if(state==null){
     Text("بازی چندنفره محلی",fontSize=21.sp,fontWeight=FontWeight.Bold,color=gold)
     Spacer(Modifier.height(10.dp))
     Text(manager.status,color=Color.White,textAlign=TextAlign.Center)
     Text(info,color=Color(0xFFB8D5C5),textAlign=TextAlign.Center)
     Spacer(Modifier.height(16.dp))
     MenuAction("بازی آزمایشی با ۳ بات"){manager.stop();soloMode=true;seats.clear();match=HokmMatch();info="شما بازیکن اول هستید؛ سه بات بازی را کامل می‌کنند.";advanceBots()}
     MenuAction("ایجاد میز (میزبان)"){soloMode=false;requestNearby{manager.startHosting("میز حکم")}}
     MenuAction("جست‌وجوی میزهای نزدیک"){requestNearby{manager.startDiscovery()}}
     Text("بازیکنان و میزهای پیدا شده",color=gold,fontWeight=FontWeight.Bold)
     manager.peers.forEach{peer->MenuAction("پیوستن به "+peer.name){manager.connect(peer)}}
     if(manager.isHost){
      Text("بازیکنان متصل: "+(manager.connected.size+1)+" از ۴",color=Color.White)
      if(manager.connected.size==3)Text("در حال آماده‌سازی مسابقه...",color=gold)
     }
     if(manager.connected.isNotEmpty())MenuAction("قطع اتصال"){manager.stop();match=null;gameState=null;seats.clear()}
    }else{
     GameTable(state=state,mySeat=mySeat,onTrump={suit->
      if(soloMode){if(match?.chooseTrump(0,suit)==true)advanceBots()}else if(manager.isHost){if(match?.chooseTrump(0,suit)==true)publish()}else manager.sendToHost(JSONObject().put("type","TRUMP").put("suit",suit.name))
     },onPlay={code->
      val card=HokmMatch.parseCard(code)
      if(card!=null){if(soloMode){if(match?.playCard(0,card)==true)advanceBots()}else if(manager.isHost){if(match?.playCard(0,card)==true)publish()}else manager.sendToHost(JSONObject().put("type","PLAY").put("card",code))}
     })
     Spacer(Modifier.height(12.dp))
     Text(manager.status,color=Color(0xFFB8D5C5),fontSize=12.sp)
     MenuAction("خروج از میز"){manager.stop();match=null;gameState=null;seats.clear();info="از میز خارج شدید."}
    }
    Spacer(Modifier.height(24.dp))
    Text("نسخه ۰٫۳ • بازی محلی با Nearby Connections",fontSize=11.sp,color=Color(0xFF9DB9AA),textAlign=TextAlign.Center)
   }
  }
 }
}

@Composable
private fun GameTable(state:JSONObject,mySeat:Int,onTrump:(ir.hokm.engine.Suit)->Unit,onPlay:(String)->Unit){
 val phase=state.optString("phase");val hakim=state.optInt("hakimSeat");val current=state.optInt("currentSeat")
 val hand=state.optJSONArray("hand")?:JSONArray();val table=state.optJSONArray("table")?:JSONArray()
 val gold=Color(0xFFD8B46A)
 Text("دست شماره "+state.optInt("handNumber"),color=gold,fontSize=18.sp,fontWeight=FontWeight.Bold)
 Text("تیم شما: "+if(mySeat%2==0)"تیم ۱" else "تیم ۲",color=Color.White)
 Text("امتیاز تیم‌ها: "+state.optInt("score0")+"  -  "+state.optInt("score1"),color=gold,fontSize=22.sp,fontWeight=FontWeight.Bold)
 Text("دورهای برده‌شده: "+state.optInt("tricks0")+"  -  "+state.optInt("tricks1"),color=Color(0xFFCAD9D0))
 Spacer(Modifier.height(12.dp))
 if(phase=="SELECT_TRUMP"){
  if(mySeat==hakim){
   Text("شما حاکم هستید؛ خال حکم را انتخاب کنید",color=gold,textAlign=TextAlign.Center)
   listOf(ir.hokm.engine.Suit.HEARTS,ir.hokm.engine.Suit.DIAMONDS,ir.hokm.engine.Suit.CLUBS,ir.hokm.engine.Suit.SPADES).forEach{s->MenuAction(HokmMatch.suitFa(s.name)){onTrump(s)}}
  }else Text("منتظر انتخاب حکم توسط حاکم هستیم...",color=Color.White)
 }else if(phase=="FINISHED"){
  val winner=if(state.optInt("score0")>=7)"تیم ۱" else "تیم ۲"
  Text("مسابقه تمام شد؛ برنده: "+winner,color=gold,fontSize=24.sp,fontWeight=FontWeight.Bold)
 }else{
  Text("خال حکم: "+HokmMatch.suitFa(state.optString("trump")),color=gold,fontSize=18.sp)
  Text(if(current==mySeat)"نوبت شماست؛ یک کارت انتخاب کنید" else "نوبت بازیکن "+(current+1),color=Color.White)
  Text("کارت‌های روی میز",color=gold,fontWeight=FontWeight.Bold)
  for(i in 0 until table.length()){
   val play=table.optJSONObject(i)?:continue
   Text("بازیکن "+(play.optInt("seat")+1)+" : "+HokmMatch.cardFa(play.optString("card")),color=Color.White)
  }
  if(current==mySeat){
   Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
    for(i in 0 until hand.length()){
     val code=hand.optString(i)
     OutlinedButton(onClick={onPlay(code)},shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(horizontal=10.dp,vertical=12.dp)){
      Text(HokmMatch.cardFa(code),fontWeight=FontWeight.Bold)
     }
    }
   }
  }
 }
}

@Composable
private fun MenuAction(label:String,onClick:()->Unit){
 Button(onClick=onClick,modifier=Modifier.fillMaxWidth().padding(vertical=4.dp).heightIn(min=48.dp),shape=RoundedCornerShape(14.dp)){Text(label,fontWeight=FontWeight.SemiBold)}
}
