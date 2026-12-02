package com.ggshaown.opensourcestore

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.*

private class AccountVault(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("github_account",Context.MODE_PRIVATE)
    private val alias="opensourcestore.github.aes.v1"
    fun clientId()=prefs.getString("client_id","").orEmpty()
    fun setClientId(id:String){prefs.edit().putString("client_id",id).apply()}
    private fun keys()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    @Synchronized private fun key():SecretKey {
        val existing=keys().getKey(alias,null) as? SecretKey
        if(existing!=null)return existing
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    fun save(token:String,login:String){
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        val data=Base64.encodeToString(cipher.doFinal(token.toByteArray(Charsets.UTF_8)),Base64.NO_WRAP)
        val iv=Base64.encodeToString(cipher.iv,Base64.NO_WRAP)
        check(prefs.edit().putString("cipher",data).putString("iv",iv).putString("login",login).commit()){"无法保存授权"}
    }
    fun token():String?=runCatching{
        val data=prefs.getString("cipher",null)?:return null
        val iv=prefs.getString("iv",null)?:return null
        val k=keys().getKey(alias,null) as? SecretKey?:return null
        val c=Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE,k,GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)))
        String(c.doFinal(Base64.decode(data,Base64.NO_WRAP)),Charsets.UTF_8)
    }.getOrNull()
    fun login()=prefs.getString("login","").orEmpty()
    fun clear(){prefs.edit().remove("cipher").remove("iv").remove("login").apply()}
}
private data class DeviceGrant(val code:String,val userCode:String,val expiresAt:Long,val interval:Long)
private object GitHubAccountApi{
    private fun form(s:String)=URLEncoder.encode(s,"UTF-8")
    private fun request(url:String,token:String?=null,fields:Map<String,String>?=null):String{
        val c=URL(url).openConnection() as HttpURLConnection
        try{
            c.instanceFollowRedirects=false
            c.connectTimeout=12000;c.readTimeout=15000
            c.setRequestProperty("Accept","application/json")
            c.setRequestProperty("User-Agent","OpenSourceStore/1.0.3")
            if(token!=null)c.setRequestProperty("Authorization","Bearer "+token)
            if(fields!=null){
                c.requestMethod="POST";c.doOutput=true
                c.setRequestProperty("Content-Type","application/x-www-form-urlencoded")
                c.outputStream.use{it.write(fields.entries.joinToString("&"){(k,v)->form(k)+"="+form(v)}.toByteArray(Charsets.UTF_8))}
            }
            val status=c.responseCode
            if(status !in 200..299)error("GitHub 请求失败（HTTP "+status+"）")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()}
        }finally{c.disconnect()}
    }
    suspend fun start(client:String)=withContext(Dispatchers.IO){
        val j=JSONObject(request("https://github.com/login/device/code",fields=mapOf("client_id" to client,"scope" to "")))
        if(j.has("error"))error("GitHub 授权启动失败："+j.optString("error"))
        DeviceGrant(j.getString("device_code"),j.getString("user_code"),SystemClock.elapsedRealtime()+j.getLong("expires_in")*1000,j.optLong("interval",5).coerceAtLeast(5))
    }
    suspend fun await(client:String,g:DeviceGrant):String{
        var interval=g.interval
        while(SystemClock.elapsedRealtime()<g.expiresAt){
            delay(interval*1000)
            if(SystemClock.elapsedRealtime()>=g.expiresAt)break
            val j=withContext(Dispatchers.IO){JSONObject(request("https://github.com/login/oauth/access_token",fields=mapOf("client_id" to client,"device_code" to g.code,"grant_type" to "urn:ietf:params:oauth:grant-type:device_code")))}
            if(j.has("access_token")){
                val scopes=j.optString("scope").split(","," ").filter{it.isNotBlank()}
                require(scopes.all{it=="read:user"}){"授权范围超出公开资料读取；请在 GitHub 撤销授权"}
                return j.getString("access_token")
            }
            when(val err=j.optString("error")){
                "authorization_pending"->Unit
                "slow_down"->interval+=5
                else->error("授权未完成："+err)
            }
        }
        error("设备授权码已过期，请重新绑定")
    }
    suspend fun login(token:String)=withContext(Dispatchers.IO){JSONObject(request("https://api.github.com/user",token)).getString("login")}
    suspend fun projects(token:String,stars:Boolean)=withContext(Dispatchers.IO){
        val result=mutableListOf<Project>()
        for(page in 1..5){
            val endpoint=if(stars)"https://api.github.com/user/starred?per_page=100&page="+page else "https://api.github.com/user/repos?visibility=public&affiliation=owner&sort=updated&per_page=100&page="+page
            val items=JSONArray(request(endpoint,token))
            for(i in 0 until items.length()){
                val j=items.getJSONObject(i)
                if(!j.optBoolean("private")&&j.optString("visibility","public")=="public"){
                    result.add(Project("GitHub",j.getString("full_name"),j.getString("name"),j.optString("description","").let{if(it=="null")"" else it},j.getString("html_url")))
                }
            }
            if(items.length()<100)break
        }
        result.distinctBy{it.id}
    }
}
@Composable fun GitHubAccountPanel(onOpen:(Project)->Unit,onImport:(List<Project>)->Unit){
    val ctx=LocalContext.current
    val vault=remember{AccountVault(ctx)}
    val scope=rememberCoroutineScope()
    var client by remember{mutableStateOf(vault.clientId())}
    var login by remember{mutableStateOf(vault.login())}
    var token by remember{mutableStateOf<String?>(null)}
    var grant by remember{mutableStateOf<DeviceGrant?>(null)}
    var busy by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var job by remember{mutableStateOf<Job?>(null)}
    var items by remember{mutableStateOf<List<Project>>(emptyList())}
    var mode by remember{mutableStateOf("")}
    var limit by remember{mutableIntStateOf(20)}
    LaunchedEffect(Unit){
        token=withContext(Dispatchers.IO){vault.token()}
        if(token==null){login="";vault.clear()}
    }
    fun load(stars:Boolean){
        val t=token?:return
        busy=true;message="";items=emptyList();mode=if(stars)"星标收藏" else "我的仓库";limit=20
        job=scope.launch{
            try{items=GitHubAccountApi.projects(t,stars);message="读取 "+items.size+" 个公开仓库（最多 500 个）"}
            catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.message?:"读取失败"}
            finally{busy=false}
        }
    }
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("GitHub 账号",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
            if(token==null){
                Text("通过 GitHub 官方设备授权登录。仅访问公开仓库与公开星标，不请求仓库写入权限。")
                OutlinedTextField(client,{client=it},label={Text("OAuth App Client ID")},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
                Text("首次使用需注册自己的 GitHub OAuth App 并启用 Device Flow；Client ID 不是密码。",style=MaterialTheme.typography.bodySmall)
                Button(enabled=!busy&&client.trim().matches(Regex("[A-Za-z0-9_]{8,100}")),onClick={
                    busy=true;message="";grant=null
                    val id=client.trim();vault.setClientId(id)
                    job=scope.launch{
                        try{
                            val g=GitHubAccountApi.start(id);grant=g
                            val t=GitHubAccountApi.await(id,g)
                            val who=GitHubAccountApi.login(t)
                            withContext(Dispatchers.IO){vault.save(t,who)}
                            token=t;login=who;message="绑定成功"
                        }catch(e:CancellationException){throw e}
                        catch(e:Exception){message=e.message?:"授权失败"}
                        finally{grant=null;busy=false}
                    }
                }){Text("绑定 GitHub")}
                grant?.let{g->
                    Text("设备授权码："+g.userCode,style=MaterialTheme.typography.titleLarge)
                    Row{
                        TextButton(onClick={ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("GitHub code",g.userCode))}){Text("复制授权码")}
                        TextButton(onClick={runCatching{DeviceTools.openWebsite(ctx,"https://github.com/login/device")}.onFailure{message="无法打开浏览器"}}){Text("打开 GitHub")}
                    }
                    Text("仅在 GitHub 官方网站输入设备码并确认授权。")
                }
            }else{
                Text("已绑定 @"+login,color=MaterialTheme.colorScheme.primary,fontWeight=FontWeight.Bold)
                Row{TextButton(enabled=!busy,onClick={load(false)}){Text("我的仓库")};TextButton(enabled=!busy,onClick={load(true)}){Text("星标收藏")}}
                TextButton(enabled=!busy,onClick={vault.clear();token=null;login="";items=emptyList();mode="";message="已退出本机；可在 GitHub 设置撤销授权"}){Text("解除本机绑定")}
                if(mode.isNotBlank())Text(mode,style=MaterialTheme.typography.titleMedium)
                if(items.isNotEmpty()){
                    TextButton(onClick={onImport(items);message="已导入本地收藏（保留已有应用绑定）"}){Text("全部导入收藏")}
                    items.take(limit).forEach{p->
                        HorizontalDivider();Text(p.title,fontWeight=FontWeight.Bold);Text(p.key,style=MaterialTheme.typography.bodySmall)
                        Row{TextButton(onClick={onOpen(p)}){Text("查看项目与版本")};TextButton(onClick={onImport(listOf(p));message="已收藏 "+p.title}){Text("收藏")}}
                    }
                    if(items.size>limit)TextButton(onClick={limit+=20}){Text("查看更多")}
                }
            }
            if(busy){LinearProgressIndicator(Modifier.fillMaxWidth());TextButton(onClick={job?.cancel();busy=false;grant=null}){Text("取消")}}
            if(message.isNotBlank())Text(message)
        }
    }
}
