package com.ggshaown.opensourcestore

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*

data class ExportApp(val pkg: String,val label: String,val version: String,val code: Long,val system: Boolean,val parts: Int,val bytes: Long)
data class Exported(val uri: Uri,val name: String,val mime: String)
object ApkExporter {
    @Suppress("DEPRECATION")
    fun list(context: Context): List<ExportApp> {
        val pm=context.packageManager
        return pm.getInstalledPackages(0).mapNotNull{ p->
            val info=p.applicationInfo?:return@mapNotNull null
            val files=listOfNotNull(info.sourceDir)+info.splitSourceDirs.orEmpty().toList()
            ExportApp(p.packageName,info.loadLabel(pm).toString(),p.versionName.orEmpty(),DeviceTools.code(p),info.flags and ApplicationInfo.FLAG_SYSTEM != 0,files.size,files.sumOf{File(it).length()})
        }.sortedBy{it.label.lowercase()}
    }
    private fun safe(s:String)=s.replace(Regex("[^A-Za-z0-9._-]"),"_").take(100)
    private suspend fun copy(file:File,out:OutputStream){
        file.inputStream().use{input->
            val buffer=ByteArray(128*1024)
            while(true){currentCoroutineContext().ensureActive();val n=input.read(buffer);if(n<0)break;out.write(buffer,0,n)}
        }
    }
    @Suppress("DEPRECATION")
    suspend fun export(context:Context,tree:Uri,pkg:String):Exported=withContext(Dispatchers.IO){
        val pm=context.packageManager
        val p=pm.getPackageInfo(pkg,0)
        val info=p.applicationInfo?:error("无法读取应用")
        val base=File(info.sourceDir)
        val splits=info.splitSourceDirs.orEmpty().map{File(it)}
        val all=listOf(base)+splits
        require(all.all{it.isFile&&it.canRead()}){"安装包无法读取"}
        val zipped=splits.isNotEmpty()
        val mime=if(zipped)"application/zip" else "application/vnd.android.package-archive"
        val suffix=if(zipped)".zip" else ".apk"
        val filename=safe(p.packageName)+"-"+safe(p.versionName.orEmpty().ifBlank{DeviceTools.code(p).toString()})+"-"+UUID.randomUUID().toString().take(6)+suffix
        val resolver=context.contentResolver
        val parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
        val uri=DocumentsContract.createDocument(resolver,parent,mime,filename)?:error("无法在所选目录创建文件")
        try{
            val output=resolver.openOutputStream(uri,"w")?:error("无法写入文件")
            output.use{out->
                if(zipped){
                    ZipOutputStream(out).use{zip->
                        zip.putNextEntry(ZipEntry("base.apk"));copy(base,zip);zip.closeEntry()
                        splits.forEachIndexed{i,f->
                            zip.putNextEntry(ZipEntry("split-"+i+"-"+safe(f.name)));copy(f,zip);zip.closeEntry()
                        }
                    }
                }else copy(base,out)
            }
            Exported(uri,filename,mime)
        }catch(e:Exception){runCatching{DocumentsContract.deleteDocument(resolver,uri)};throw e}
    }
    fun share(context:Context,files:List<Exported>){
        require(files.isNotEmpty())
        val send=Intent(if(files.size==1)Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
        send.type=if(files.map{it.mime}.distinct().size==1)files.first().mime else "*/*"
        if(files.size==1)send.putExtra(Intent.EXTRA_STREAM,files.first().uri)
        else send.putParcelableArrayListExtra(Intent.EXTRA_STREAM,ArrayList(files.map{it.uri}))
        val clip=ClipData.newUri(context.contentResolver,"APK backup",files.first().uri)
        files.drop(1).forEach{clip.addItem(ClipData.Item(it.uri))}
        send.clipData=clip;send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send,"分享安装包"))
    }
}
@Composable private fun ExportIcon(pkg:String){
    val ctx=LocalContext.current
    val bmp by produceState<ImageBitmap?>(initialValue=null,key1=pkg){
        value=withContext(Dispatchers.IO){runCatching{ctx.packageManager.getApplicationIcon(pkg).toBitmap(96,96).asImageBitmap()}.getOrNull()}
    }
    if(bmp!=null)Image(bmp!!,null,Modifier.size(44.dp)) else Icon(Icons.Rounded.Android,null,Modifier.size(44.dp))
}
@Composable fun ApkExportScreen(){
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var all by remember{mutableStateOf<List<ExportApp>>(emptyList())}
    var loading by remember{mutableStateOf(true)}
    var search by remember{mutableStateOf("")}
    var system by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf<Set<String>>(emptySet())}
    var shown by remember{mutableIntStateOf(30)}
    var busy by remember{mutableStateOf(false)}
    var progress by remember{mutableStateOf("")}
    var exported by remember{mutableStateOf<List<Exported>>(emptyList())}
    var failures by remember{mutableStateOf<List<String>>(emptyList())}
    LaunchedEffect(Unit){
        try{all=withContext(Dispatchers.IO){ApkExporter.list(ctx)}}catch(e:Exception){progress=e.message?:"读取失败"}finally{loading=false}
    }
    val folder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null&&selected.isNotEmpty()&&!busy){
            val targets=all.filter{it.pkg in selected}
            busy=true;exported=emptyList();failures=emptyList()
            scope.launch{
                try{
                    targets.forEachIndexed{i,a->
                        progress="正在提取 "+(i+1)+"/"+targets.size+"："+a.label
                        try{exported=exported+ApkExporter.export(ctx,uri,a.pkg)}
                        catch(e:CancellationException){throw e}
                        catch(e:Exception){failures=failures+(a.label+"："+(e.message?:"失败"))}
                    }
                    progress="提取结束：成功 "+exported.size+"，失败 "+failures.size
                }finally{busy=false}
            }
        }
    }
    val filtered=all.filter{(system||!it.system)&&(it.label.contains(search,true)||it.pkg.contains(search,true))}
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("安装包备份",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
            Text("单体应用保存为 APK；分包应用保存为 ZIP，含 base 与全部已安装分包。ZIP 不是可直接安装的 APK。不包含应用数据。")
            OutlinedTextField(search,{search=it;shown=30},singleLine=true,label={Text("搜索名称或包名")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
            Row(verticalAlignment=Alignment.CenterVertically){Text("显示系统应用",Modifier.weight(1f));Switch(system,{system=it;shown=30},enabled=!busy)}
            Text("匹配 "+filtered.size+" 个 · 已选 "+selected.size+" 个")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                TextButton(onClick={selected=selected+filtered.map{it.pkg}},enabled=!busy&&filtered.isNotEmpty()){Text("全选匹配")}
                TextButton(onClick={selected=emptySet()},enabled=!busy&&selected.isNotEmpty()){Text("清空")}
            }
            Button(onClick={runCatching{folder.launch(null)}.onFailure{progress="无法打开目录选择器"}},enabled=!busy&&selected.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text("选择目录并提取 ("+selected.size+")")}
            if(loading||busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(busy)Text("提取中，请留在此页面。")
            if(progress.isNotBlank())Text(progress)
            if(exported.isNotEmpty()&&!busy)OutlinedButton(onClick={runCatching{ApkExporter.share(ctx,exported)}.onFailure{progress=it.message?:"无法分享"}}){Text("分享 "+exported.size+" 个文件")}
            failures.take(10).forEach{Text(it,color=MaterialTheme.colorScheme.error)}
        }
    }
    filtered.take(shown).forEach{a->
        key(a.pkg){
            Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
                Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                    Checkbox(a.pkg in selected,{checked->selected=if(checked)selected+a.pkg else selected-a.pkg},enabled=!busy)
                    ExportIcon(a.pkg)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){
                        Text(a.label,fontWeight=FontWeight.Bold)
                        Text(a.pkg,style=MaterialTheme.typography.bodySmall)
                        Text(a.version+" · "+String.format(java.util.Locale.ROOT,"%.1f MB",a.bytes/1048576.0),style=MaterialTheme.typography.bodySmall)
                        Text((if(a.system)"系统 · " else "")+(if(a.parts>1)a.parts.toString()+" 个 APK 分包" else "单体 APK"),style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
    if(shown<filtered.size)OutlinedButton(onClick={shown+=30},modifier=Modifier.fillMaxWidth()){Text("查看更多")}
}
