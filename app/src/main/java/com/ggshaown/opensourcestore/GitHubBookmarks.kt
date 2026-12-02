package com.ggshaown.opensourcestore

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.net.URI
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

private data class GitHubLink(val id:String,val title:String,val url:String,val tag:String)
private fun validGitHubUrl(s:String)=runCatching{
    val u=URI(s)
    u.scheme.equals("https",true)&&u.userInfo==null&&(u.port==-1||u.port==443)&&u.host?.lowercase() in setOf("github.com","gist.github.com")&&!u.rawPath.isNullOrBlank()&&u.rawPath!="/"
}.getOrDefault(false)
private class LinkStore(context:Context){
    private val prefs=context.applicationContext.getSharedPreferences("github_links_v1",Context.MODE_PRIVATE)
    fun read():List<GitHubLink> = runCatching{
        val a=JSONArray(prefs.getString("links","[]"))
        (0 until a.length()).mapNotNull{ i->
            val o=a.getJSONObject(i)
            val u=o.getString("url")
            if(validGitHubUrl(u))GitHubLink(o.getString("id"),o.optString("title"),u,o.optString("tag")) else null
        }
    }.getOrDefault(emptyList())
    fun write(links:List<GitHubLink>):Boolean{
        val a=JSONArray()
        links.forEach{a.put(JSONObject().put("id",it.id).put("title",it.title).put("url",it.url).put("tag",it.tag))}
        return prefs.edit().putString("links",a.toString()).commit()
    }
}
@Composable fun GitHubBookmarks(){
    val ctx=LocalContext.current
    val store=remember{LinkStore(ctx)}
    val clipboard=remember{ctx.getSystemService(ClipboardManager::class.java)}
    var links by remember{mutableStateOf(store.read())}
    var search by remember{mutableStateOf("")}
    var activeTag by remember{mutableStateOf("")}
    var editing by remember{mutableStateOf<String?>(null)}
    var title by remember{mutableStateOf("")}
    var url by remember{mutableStateOf("")}
    var tag by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    var notice by remember{mutableStateOf("")}
    var removing by remember{mutableStateOf<GitHubLink?>(null)}
    fun save(items:List<GitHubLink>):Boolean{
        if(!store.write(items)){notice="保存失败，请重试";return false}
        links=items
        if(activeTag.isNotBlank()&&items.none{it.tag==activeTag})activeTag=""
        return true
    }
    fun edit(item:GitHubLink?){
        title=item?.title.orEmpty();url=item?.url.orEmpty();tag=item?.tag.orEmpty()
        error="";editing=item?.id?:""
    }
    Text("GitHub 网页书签",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
    Text("独立于项目收藏，无需登录。可保存仓库、Release、Issues、Wiki、Gist 和代码页面。",style=MaterialTheme.typography.bodySmall)
    Button(onClick={edit(null)},modifier=Modifier.fillMaxWidth()){Text("＋ 添加 GitHub 网址")}
    OutlinedTextField(search,{search=it},label={Text("搜索名称、网址或标签")},singleLine=true,modifier=Modifier.fillMaxWidth())
    val tags=links.map{it.tag}.filter{it.isNotBlank()}.distinct().sorted()
    if(tags.isNotEmpty()){
        (listOf("")+tags).chunked(2).forEach{row->
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                row.forEach{t->FilterChip(selected=activeTag==t,onClick={activeTag=t},label={Text(t.ifBlank{"全部"},maxLines=1)},modifier=Modifier.weight(1f))}
            }
        }
    }
    val shown=links.filter{(activeTag.isBlank()||it.tag==activeTag)&&(it.title.contains(search,true)||it.url.contains(search,true)||it.tag.contains(search,true))}
    Text("显示 "+shown.size+" / "+links.size+" 个网址",style=MaterialTheme.typography.labelMedium)
    if(notice.isNotBlank())Text(notice)
    if(shown.isEmpty())Text("暂无匹配网址，点击上方按钮添加。")
    shown.forEach{item->
        key(item.id){
            Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                    Text(item.title,fontWeight=FontWeight.Bold)
                    Text(item.url,style=MaterialTheme.typography.bodySmall)
                    if(item.tag.isNotBlank())Text("标签："+item.tag,color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelMedium)
                    Row{
                        TextButton(onClick={runCatching{DeviceTools.openWebsite(ctx,item.url)}.onFailure{notice="无法打开链接"}}){Text("打开")}
                        TextButton(onClick={clipboard.setPrimaryClip(ClipData.newPlainText("GitHub URL",item.url));notice="网址已复制"}){Text("复制")}
                        TextButton(onClick={edit(item)}){Text("编辑")}
                        TextButton(onClick={removing=item}){Text("删除")}
                    }
                }
            }
        }
    }
    if(editing!=null)AlertDialog(onDismissRequest={editing=null},title={Text(if(editing=="")"添加 GitHub 网址" else "编辑网址")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        OutlinedTextField(title,{title=it.take(100)},label={Text("名称（选填）")},singleLine=true)
        OutlinedTextField(url,{url=it.take(4096);error=""},label={Text("GitHub HTTPS 网址")},maxLines=3)
        TextButton(onClick={url=clipboard.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.take(4096).orEmpty();error=""}){Text("粘贴网址")}
        OutlinedTextField(tag,{tag=it.take(30)},label={Text("标签（如：玩机教程）")},singleLine=true)
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }},confirmButton={TextButton(onClick={
        val u=url.trim()
        if(!validGitHubUrl(u)){error="请输入 https://github.com 或 https://gist.github.com 的有效网址"}
        else if(links.any{it.url==u&&it.id!=editing}){error="此网址已经收藏"}
        else{
            val id=editing.orEmpty().ifBlank{UUID.randomUUID().toString()}
            val item=GitHubLink(id,title.trim().ifBlank{URI(u).path.trim('/').take(100).ifBlank{"GitHub"}},u,tag.trim())
            val items=if(links.any{it.id==id})links.map{if(it.id==id)item else it} else listOf(item)+links
            if(save(items)){editing=null;notice="网址已保存"}else error="保存失败"
        }
    }){Text("保存")}},dismissButton={TextButton(onClick={editing=null}){Text("取消")}})
    removing?.let{item->AlertDialog(onDismissRequest={removing=null},title={Text("删除网址？")},text={Text(item.title)},confirmButton={TextButton(onClick={if(save(links.filterNot{it.id==item.id})){removing=null;notice="已删除"}}){Text("删除")}},dismissButton={TextButton(onClick={removing=null}){Text("取消")}})}
}
