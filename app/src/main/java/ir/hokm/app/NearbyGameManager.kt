package ir.hokm.app
import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.*
import org.json.JSONObject

data class NearbyPeer(val id:String,val name:String)
/** Google Nearby Connections P2P_STAR transport; host remains authoritative. */
class NearbyGameManager(context:Context){
 private val client=Nearby.getConnectionsClient(context.applicationContext)
 private val serviceId=context.packageName+".hokm"
 val peers=mutableStateListOf<NearbyPeer>()
 val connected=mutableStateListOf<String>()
 var status by mutableStateOf("آماده اتصال")
  private set
 var isHost=false
  private set
 var hostEndpoint:String?=null
  private set
 var onMessage:((String,JSONObject)->Unit)?=null
 var onChanged:(()->Unit)?=null
 private val payload=object:PayloadCallback(){
  override fun onPayloadReceived(id:String,p:Payload){
   val b=p.asBytes()?:return
   val j=runCatching{JSONObject(String(b,Charsets.UTF_8))}.getOrNull()?:return
   onMessage?.invoke(id,j)
  }
  override fun onPayloadTransferUpdate(id:String,u:PayloadTransferUpdate)=Unit
 }
 private val lifecycle=object:ConnectionLifecycleCallback(){
  override fun onConnectionInitiated(id:String,info:ConnectionInfo){client.acceptConnection(id,payload);status="تأیید اتصال "+info.endpointName}
  override fun onConnectionResult(id:String,r:ConnectionResolution){
   if(r.status.isSuccess){
    if(!connected.contains(id))connected.add(id)
    if(!isHost){hostEndpoint=id;sendToHost(JSONObject().put("type","JOIN"))}
    status="اتصال برقرار شد"
   }else status="اتصال ناموفق: "+r.status.statusCode
   onChanged?.invoke()
  }
  override fun onDisconnected(id:String){
   connected.remove(id);if(hostEndpoint==id)hostEndpoint=null
   status="ارتباط بازیکن قطع شد";onChanged?.invoke()
  }
 }
 private val discovery=object:EndpointDiscoveryCallback(){
  override fun onEndpointFound(id:String,info:DiscoveredEndpointInfo){if(peers.none{it.id==id})peers.add(NearbyPeer(id,info.endpointName))}
  override fun onEndpointLost(id:String){peers.removeAll{it.id==id}}
 }
 fun startHosting(name:String){
  isHost=true;status="در انتظار سه بازیکن"
  client.startAdvertising(name,serviceId,lifecycle,AdvertisingOptions.Builder().setStrategy(Strategy.P2P_STAR).build())
   .addOnSuccessListener{status="میز ساخته شد؛ منتظر سه بازیکن";onChanged?.invoke()}
   .addOnFailureListener{status="خطا در ایجاد میز: "+it.localizedMessage;onChanged?.invoke()}
 }
 fun startDiscovery(){
  isHost=false;peers.clear();status="جست‌وجوی میزهای نزدیک"
  client.startDiscovery(serviceId,discovery,DiscoveryOptions.Builder().setStrategy(Strategy.P2P_STAR).build())
   .addOnSuccessListener{status="یک میز را انتخاب کنید";onChanged?.invoke()}
   .addOnFailureListener{status="خطا در جست‌وجو: "+it.localizedMessage;onChanged?.invoke()}
 }
 fun connect(p:NearbyPeer){
  status="اتصال به "+p.name
  client.requestConnection("بازیکن",p.id,lifecycle).addOnFailureListener{status="اتصال ناموفق: "+it.localizedMessage;onChanged?.invoke()}
 }
 fun sendToHost(j:JSONObject){hostEndpoint?.let{send(it,j)}}
 fun send(id:String,j:JSONObject){
  runCatching{client.sendPayload(id,Payload.fromBytes(j.toString().toByteArray(Charsets.UTF_8)))}
   .onFailure{status="خطا در ارسال: "+it.localizedMessage;onChanged?.invoke()}
 }
 fun stop(){
  client.stopAdvertising();client.stopDiscovery();client.stopAllEndpoints()
  connected.clear();peers.clear();hostEndpoint=null;status="اتصال‌ها بسته شدند";onChanged?.invoke()
 }
}
