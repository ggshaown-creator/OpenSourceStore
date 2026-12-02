package com.ggshaown.opensourcestore

import android.Manifest
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StoreApp() }
    }
}

private val light = lightColorScheme(primary=Color(0xFF24764E), primaryContainer=Color(0xFFD8F3E2), background=Color(0xFFF2F2F6), surface=Color.White)
private val dark = darkColorScheme(primary=Color(0xFF8FD9AC), primaryContainer=Color(0xFF1E4F36), background=Color(0xFF14181A), surface=Color(0xFF22292B))
private data class Source(val name:String,val url:String,val glyph:String,val tint:Long,val native:Boolean=false)
private val sources=listOf(
    Source("GitHub","https://github.com","GH",0xFF44444C,true),
    Source("GitLab","https://gitlab.com","GL",0xFFE17737,true),
    Source("F-Droid","https://f-droid.org","FD",0xFF36A575),
    Source("IzzyOnDroid","https://apt.izzysoft.de/fdroid/","IZ",0xFF5979C4),
    Source("Google Play","https://play.google.com/store/apps","GP",0xFF397ACD),
    Source("Galaxy Store","https://galaxystore.samsung.com/","GS",0xFFBE6B9E),
    Source("APKMirror","https://www.apkmirror.com/","AM",0xFFEF8538),
    Source("APKPure","https://apkpure.com/","AP",0xFF399D76),
    Source("LSPosed","https://github.com/Xposed-Modules-Repo","LS",0xFFAA6DC6),
    Source("KernelSU","https://modules.kernelsu.org/","KS",0xFF667681),
    Source("Magisk","https://github.com/Magisk-Modules-Alt-Repo","M",0xFFCF5C79),
    Source("Shizuku 资源","https://github.com/timschneeb/awesome-shizuku","S",0xFF5874C8)
)
private data class Category(val name:String,val query:String,val tint:Long)
private val categories=listOf(
    Category("One UI","Samsung One UI Android",0xFF477BC8),Category("SystemUI","Android SystemUI",0xFF647F99),
    Category("RRO","Android RRO overlay",0xFF39869E),Category("主题","Android theme",0xFFB96880),
    Category("字体","Android font",0xFFB58B4E),Category("模块","Android module",0xFF64994F),
    Category("LSPosed","LSPosed module",0xFFD96392),Category("Shizuku","Shizuku Android",0xFF5860AF),
    Category("Root","Android root",0xFF8B69B2),Category("KernelSU","KernelSU module",0xFF696260),
    Category("Magisk","Magisk module",0xFFBD4265),Category("Samsung DeX","Samsung DeX",0xFF497D9D),
    Category("折叠屏","Android foldable",0xFFA07AC4),Category("Galaxy Watch","Galaxy Watch",0xFFCC895F),
    Category("系统工具","Android system tools",0xFF4F8E83),Category("下载工具","Android downloader",0xFF587EC4),
    Category("广告拦截","Android adblock",0xFF479A72),Category("影音娱乐","Android media player",0xFF6778B4)
)

@Composable private fun Panel(content:@Composable ColumnScope.()->Unit) {
    Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(17.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    }
}
@Composable private fun Heading(text:String) {
    Text(text,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun StoreApp(){
    val ctx=LocalContext.current
    val store=remember{LocalStore(ctx)}
    val scope=rememberCoroutineScope()
    val snackbar=remember{SnackbarHostState()}
    var tab by remember{mutableIntStateOf(0)}
    var favoritesTab by remember{mutableIntStateOf(0)}
    var theme by remember{mutableStateOf(store.theme())}
    var tracked by remember{mutableStateOf(store.tracked())}
    var custom by remember{mutableStateOf(store.customSources())}
    var daily by remember{mutableStateOf(store.daily())}
    var source by remember{mutableStateOf("GitHub")}
    var query by remember{mutableStateOf("")}
    var homeQuery by remember{mutableStateOf("")}
    var results by remember{mutableStateOf<List<Project>>(emptyList())}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var job by remember{mutableStateOf<Job?>(null)}
    var project by remember{mutableStateOf<Project?>(null)}
    var release by remember{mutableStateOf<Release?>(null)}
    var releaseError by remember{mutableStateOf("")}
    var loading by remember{mutableStateOf(false)}
    var screen by remember{mutableStateOf("")}
    var dialog by remember{mutableStateOf("")}
    var input by remember{mutableStateOf("")}
    var binding by remember{mutableStateOf<Project?>(null)}
    var selectedPackage by remember{mutableStateOf("")}
    var bindingFilter by remember{mutableStateOf("")}
    var bindingLimit by remember{mutableIntStateOf(40)}
    var importing by remember{mutableStateOf(false)}
    var importError by remember{mutableStateOf("")}
    var apps by remember{mutableStateOf<List<Installed>>(emptyList())}
    var filter by remember{mutableStateOf("")}
    var scanning by remember{mutableStateOf(false)}
    var candidates by remember{mutableStateOf<List<UpdateCandidate>>(emptyList())}
    var checking by remember{mutableStateOf(false)}
    var report by remember{mutableStateOf("")}
    var inspection by remember{mutableStateOf<DeviceTools.Inspection?>(null)}
    var inspecting by remember{mutableStateOf(false)}
    val night=when(theme){"浅色"->false;"深色"->true;else->isSystemInDarkTheme()}
    fun message(s:String){scope.launch{snackbar.showSnackbar(s)}}
    fun save(items:List<Tracked>){tracked=items;store.save(items)}
    fun toggle(p:Project){if(tracked.any{it.project.id==p.id})save(tracked.filterNot{it.project.id==p.id})else save(tracked+Tracked(p))}
    fun web(url:String){runCatching{DeviceTools.openWebsite(ctx,url)}.onFailure{message(it.message?:"无法打开网页")}}
    fun select(p:Project){project=p;screen="";release=null;releaseError=""}
    fun search(s:String,q:String){
        tab=1;project=null;screen="";source=s;query=q;results=emptyList();error=""
        job?.cancel()
        if(q.isBlank()){busy=false;return}
        busy=true
        job=scope.launch{
            try{results=ProjectApi.search(s,q)}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"搜索失败"}finally{if(isActive)busy=false}
        }
    }
    fun scan(){if(scanning)return;scanning=true;scope.launch{
        try{apps=withContext(Dispatchers.IO){DeviceTools.installed(ctx,true)}}catch(e:Exception){message(e.message?:"扫描失败")}finally{scanning=false}
    }}
    fun beginBinding(p:Project){binding=p;selectedPackage=tracked.firstOrNull{it.project.id==p.id}?.packageId.orEmpty();bindingFilter="";bindingLimit=40;scan()}
    fun check(){
        if(checking)return
        project=null;screen="updates";checking=true;candidates=emptyList();report=""
        scope.launch{
            try{
                val current=withContext(Dispatchers.IO){DeviceTools.installed(ctx,true)};apps=current
                val installed=current.associateBy{it.packageId}
                val bound=tracked.filter{it.packageId.isNotBlank()}
                val found=mutableListOf<UpdateCandidate>();var failed=0;var unknown=0
                for(t in bound.take(20)){
                    val a=installed[t.packageId];if(a==null){unknown++;continue}
                    try{val r=ProjectApi.latest(t.project);val comparison=Versions.compare(r.tag,a.versionName)
                        if(comparison==null)unknown++ else if(comparison>0)found.add(UpdateCandidate(t.project.id,a.versionName,r.tag))
                        candidates=found.toList()
                    }catch(e:CancellationException){throw e}catch(e:Exception){failed++}
                }
                report="已检查 "+minOf(20,bound.size)+" 项；失败 "+failed+" 项；无法比较 "+unknown+" 项。每次最多检查 20 项。"
            }catch(e:CancellationException){throw e}catch(e:Exception){report=e.message?:"检查失败"}finally{checking=false}
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->if(!granted)message("未授权通知，仍可手动检查")}
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){inspection=null;inspecting=true;screen="inspect";scope.launch{
            try{inspection=DeviceTools.inspect(ctx,uri)}catch(e:Exception){message(e.message?:"APK 检查失败")}finally{inspecting=false}
        }}
    }
    LaunchedEffect(project?.id){
        val p=project?:return@LaunchedEffect
        release=null;releaseError="";loading=true
        try{release=ProjectApi.latest(p)}catch(e:CancellationException){throw e}catch(e:Exception){releaseError=e.message?:"版本读取失败"}finally{loading=false}
    }
    LaunchedEffect(Unit){scan();if(daily)UpdateWorker.schedule(ctx,true)}
    BackHandler(project!=null||screen.isNotBlank()||tab!=0){if(project!=null)project=null else if(screen.isNotBlank())screen="" else tab=0}

    MaterialTheme(colorScheme=if(night)dark else light){
        val c=MaterialTheme.colorScheme
        val nav=listOf("首页" to Icons.Rounded.Home,"发现" to Icons.Rounded.Explore,"分类" to Icons.Rounded.Apps,"收藏" to Icons.Rounded.Favorite,"设置" to Icons.Rounded.Settings)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.background,if(night)Color(0xFF1C2826)else Color(0xFFE0EFE8),c.background))).statusBarsPadding().navigationBarsPadding()){
            key(tab,screen,project?.id){
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start=18.dp,end=18.dp,top=18.dp,bottom=110.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                    val p=project
                    if(p!=null){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            IconButton(onClick={project=null}){Icon(Icons.Rounded.ArrowBack,"返回")}
                            Text(p.title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                            IconButton(onClick={toggle(p)}){Icon(if(tracked.any{it.project.id==p.id})Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,"收藏",tint=c.primary)}
                        }
                        Panel{
                            Text(p.key,fontWeight=FontWeight.Bold);Text(p.summary.ifBlank{"暂无介绍"})
                            TextButton(onClick={web(p.url)}){Text("查看项目与 README ↗")}
                            Text("绑定包名："+tracked.firstOrNull{it.project.id==p.id}?.packageId.orEmpty().ifBlank{"未绑定"})
                            OutlinedButton(onClick={beginBinding(p)}){Text("绑定 / 修改本机应用")}
                        }
                        Panel{
                            Heading("最新发布")
                            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(releaseError.isNotBlank())Text(releaseError,color=c.error)
                            release?.let{r->
                                Text(r.tag,style=MaterialTheme.typography.titleLarge,color=c.primary)
                                Text(r.notes.ifBlank{"暂无说明"}.take(6000))
                                TextButton(onClick={web(r.url)}){Text("发布原页 ↗")}
                                if(r.assets.isEmpty())Text("暂无 APK 资源")
                                r.assets.forEach{a->Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(a.name,Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis)
                                    IconButton(onClick={runCatching{DeviceTools.download(ctx,a)}.onSuccess{message("已交给系统下载管理器；下载后请检查 APK")}.onFailure{message(it.message?:"下载失败")}}){Icon(Icons.Rounded.Download,"下载",tint=c.primary)}
                                }}
                            }
                        }
                    }else if(screen.isNotBlank()){
                        Row(verticalAlignment=Alignment.CenterVertically){IconButton(onClick={screen=""}){Icon(Icons.Rounded.ArrowBack,"返回")};Heading(when(screen){"updates"->"应用更新";"apps"->"本机应用";"extract"->"APK 提取";else->"APK 检查"})}
                        when(screen){
                            "updates"->{
                                Panel{
                                    Text("已绑定 "+tracked.count{it.packageId.isNotBlank()}+" 个项目",fontWeight=FontWeight.Bold)
                                    Text("项目版本较高时仅提示候选；请下载 APK 后核对包名、versionCode 和签名。")
                                    Button(onClick={check()},enabled=!checking){Text("检查更新")}
                                    OutlinedButton(onClick={dialog="bindrepo";input="";importError=""},enabled=!importing){Text("＋ 添加应用绑定")}
                                    Text("也可在发现页搜索项目，再从项目详情绑定本机应用。",style=MaterialTheme.typography.bodySmall)
                                    if(checking)LinearProgressIndicator(Modifier.fillMaxWidth())
                                    if(report.isNotBlank())Text(report)
                                }
                                tracked.filter{it.packageId.isNotBlank()}.forEach{t->Panel{
                                    Text(t.project.title,fontWeight=FontWeight.Bold)
                                    Text(apps.firstOrNull{it.packageId==t.packageId}?.label?:t.packageId)
                                    Text(t.packageId,style=MaterialTheme.typography.bodySmall)
                                    Row{TextButton(onClick={beginBinding(t.project)}){Text("修改绑定")};TextButton(onClick={select(t.project)}){Text("项目详情")}}
                                }}
                                candidates.forEach{a->tracked.firstOrNull{it.project.id==a.projectId}?.let{t->Panel{
                                    Text(t.project.title,fontWeight=FontWeight.Bold);Text(a.installed+" → "+a.remote,color=c.primary)
                                    TextButton(onClick={select(t.project)}){Text("待验证更新 ›")}
                                }}}
                            }
                            "extract"-> ApkExportScreen()
                            "apps"->{
                                OutlinedTextField(filter,{filter=it},label={Text("搜索应用")},modifier=Modifier.fillMaxWidth())
                                if(scanning)LinearProgressIndicator(Modifier.fillMaxWidth())
                                Text("本机应用："+apps.size)
                                apps.filter{it.label.contains(filter,true)||it.packageId.contains(filter,true)}.take(150).forEach{a->Panel{
                                    Text(a.label,fontWeight=FontWeight.Bold);Text(a.packageId);Text(a.versionName+" · "+a.versionCode)
                                    Row{TextButton(onClick={runCatching{ctx.packageManager.getLaunchIntentForPackage(a.packageId)?.let{ctx.startActivity(it)}?:kotlin.error("没有启动入口")}.onFailure{message(it.message?:"打开失败")}}){Text("打开")}
                                    TextButton(onClick={runCatching{ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.packageId)))}.onFailure{message("无法打开详情")}}){Text("系统详情")}}
                                }}
                            }
                            else->Panel{
                                Text("选择单体 APK，检查版本与签名。")
                                Button(onClick={pick.launch(arrayOf("*/*"))},enabled=!inspecting){Text("选择 APK")}
                                if(inspecting)LinearProgressIndicator(Modifier.fillMaxWidth())
                                inspection?.let{a->Text(a.packageId,fontWeight=FontWeight.Bold);Text(a.version+" · "+a.versionCode);Text("本机："+(a.installedVersion?:"未安装"));Text(a.message,color=if(a.allowed)c.primary else c.error)
                                    Button(onClick={runCatching{DeviceTools.install(ctx,a)}.onFailure{message(it.message?:"安装器启动失败")}},enabled=a.allowed){Text("系统安装")}
                                }
                            }
                        }
                    }else when(tab){
                        0->{
                            Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.Cloud,null,tint=c.primary,modifier=Modifier.size(32.dp));Spacer(Modifier.width(10.dp));Text("开源商店",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));IconButton(onClick={check()}){Icon(Icons.Rounded.Notifications,"更新")}}
                            TextField(homeQuery,{homeQuery=it},singleLine=true,placeholder={Text("搜索应用或开源项目")},leadingIcon={Icon(Icons.Rounded.Search,null)},trailingIcon={IconButton(onClick={search("GitHub",homeQuery)}){Icon(Icons.Rounded.ArrowForward,"搜索")}},shape=RoundedCornerShape(28.dp),colors=TextFieldDefaults.colors(focusedContainerColor=c.surface,unfocusedContainerColor=c.surface,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent),modifier=Modifier.fillMaxWidth())
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Brush.horizontalGradient(listOf(c.primaryContainer,c.surface))).clickable{search("GitHub","android open source")}.padding(24.dp)){
                                Column(verticalArrangement=Arrangement.spacedBy(13.dp)){
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf(0xFF35A878,0xFFF29C88,0xFF6BAFE5,0xFFE18EBD,0xFFE9C36D).forEach{Box(Modifier.size(12.dp).clip(CircleShape).background(Color(it)))}}
                                    Text("探索新体验",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold,color=c.primary);Text("发现优质开源项目与实用工具");Text("立即探索 ›",color=c.primary,fontWeight=FontWeight.Bold)
                                }
                            }
                            Panel{Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Rounded.Refresh,null,tint=c.primary,modifier=Modifier.size(28.dp));Spacer(Modifier.width(10.dp));Column(Modifier.weight(1f)){Text("本机应用更新",fontWeight=FontWeight.Bold);Text(if(candidates.isEmpty())"跟踪已绑定项目" else candidates.size.toString()+" 个更新候选",style=MaterialTheme.typography.bodySmall)};TextButton(onClick={check()}){Text("检查 ›")}}}
                            Surface(Modifier.fillMaxWidth().clickable{screen="extract"},shape=RoundedCornerShape(24.dp),color=c.surface){
                                Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(c.primaryContainer),contentAlignment=Alignment.Center){Icon(Icons.Rounded.Archive,null,tint=c.primary,modifier=Modifier.size(28.dp))}
                                    Spacer(Modifier.width(12.dp));Column(Modifier.weight(1f)){Text("APK 提取",fontWeight=FontWeight.Bold);Text("备份已安装应用 · 支持分包",style=MaterialTheme.typography.bodySmall)};Icon(Icons.Rounded.ChevronRight,null,tint=c.primary)
                                }
                            }
                            Heading("软件来源")
                            sources.chunked(3).forEach{row->Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                row.forEach{s->Surface(Modifier.weight(1f).height(122.dp).clickable{if(s.native)search(s.name,"android")else web(s.url)},shape=RoundedCornerShape(24.dp),color=c.surface){
                                    Column(Modifier.padding(horizontal=5.dp,vertical=9.dp),verticalArrangement=Arrangement.SpaceBetween,horizontalAlignment=Alignment.CenterHorizontally){
                                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Color(s.tint).copy(alpha=.13f)),contentAlignment=Alignment.Center){
                                            Icon(when(s.name){"GitHub"->Icons.Rounded.Code;"GitLab"->Icons.Rounded.AccountTree;"F-Droid"->Icons.Rounded.Android;"IzzyOnDroid"->Icons.Rounded.Inventory2;"Google Play"->Icons.Rounded.PlayArrow;"Galaxy Store"->Icons.Rounded.Storefront;"APKMirror"->Icons.Rounded.Layers;"APKPure"->Icons.Rounded.Verified;"LSPosed"->Icons.Rounded.Extension;"KernelSU"->Icons.Rounded.Memory;"Magisk"->Icons.Rounded.Terminal;else->Icons.Rounded.Security},null,tint=Color(s.tint),modifier=Modifier.size(28.dp))
                                        }
                                        Text(s.name,maxLines=2,style=MaterialTheme.typography.labelLarge,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                                        Text(if(s.native)"站内搜索" else "网页入口",style=MaterialTheme.typography.labelSmall)
                                    }
                                }}
                                repeat(3-row.size){Spacer(Modifier.weight(1f))}
                            }}
                            custom.forEach{u->Panel{Text(u,maxLines=2,overflow=TextOverflow.Ellipsis);Row{TextButton(onClick={web(u)}){Text("打开")};TextButton(onClick={custom=custom-u;store.saveSources(custom)}){Text("删除")}}}}
                            OutlinedButton(onClick={dialog="source";input=""}){Text("＋ 添加软件来源")}
                            Heading("实用工具")
                            Panel{TextButton(onClick={screen="extract"}){Text("APK 提取 / 备份")};TextButton(onClick={screen="apps";filter="";scan()}){Text("本机应用管理")};TextButton(onClick={screen="inspect"}){Text("APK 安装包检查")};TextButton(onClick={runCatching{ctx.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))}.onFailure{message("请打开系统下载管理")}}){Text("下载管理")}}
                        }
                        1->{
                            Heading("发现开源项目")
                            ChineseRecommendations(onOpen={select(it)},onFavorite={toggle(it)},isFavorite={p->tracked.any{it.project.id==p.id}})
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("GitHub","GitLab").forEach{s->FilterChip(selected=source==s,onClick={source=s;job?.cancel();busy=false;results=emptyList();error=""},label={Text(s)})}}
                            OutlinedTextField(query,{query=it},label={Text("关键词")},singleLine=true,modifier=Modifier.fillMaxWidth())
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){Button(onClick={search(source,query)},enabled=!busy&&query.isNotBlank()){Text("搜索")};OutlinedButton(onClick={dialog="repo";input="";importError=""}){Text("导入仓库")}}
                            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(error.isNotBlank())Text(error,color=c.error)
                            if(results.isEmpty()&&!busy&&error.isBlank())Text("搜索公开项目或导入仓库链接。")
                            results.forEach{a->Panel{Text(a.title,fontWeight=FontWeight.Bold);Text(a.key,style=MaterialTheme.typography.bodySmall);Text(a.summary.take(240));Row{TextButton(onClick={select(a)}){Text("查看")};TextButton(onClick={toggle(a)}){Text(if(tracked.any{it.project.id==a.id})"取消收藏" else "收藏")}}}}
                        }
                        2->{
                            Heading("分类")
                            Text("按主题搜索公开项目")
                            categories.chunked(2).forEach{row->Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                row.forEach{a->Box(Modifier.weight(1f).height(135.dp).clip(RoundedCornerShape(27.dp)).background(Brush.verticalGradient(listOf(Color(a.tint),Color(a.tint).copy(alpha=.72f)))).clickable{search("GitHub",a.query)}.padding(16.dp)){
                                    Icon(Icons.Rounded.Apps,null,tint=Color.White.copy(alpha=.8f),modifier=Modifier.align(Alignment.TopEnd).size(44.dp))
                                    Column(Modifier.align(Alignment.BottomStart)){Text(a.name,color=Color.White,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleMedium);Text("浏览项目 ›",color=Color.White,style=MaterialTheme.typography.labelSmall)}
                                }}
                                if(row.size==1)Spacer(Modifier.weight(1f))
                            }}
                            Text("Root 与系统模块需自行核实兼容性；不自动刷入模块。")
                        }
                        3->{
                            Heading("收藏")
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                FilterChip(selected=favoritesTab==0,onClick={favoritesTab=0},label={Text("项目收藏")})
                                FilterChip(selected=favoritesTab==1,onClick={favoritesTab=1},label={Text("GitHub 网址")})
                            }
                            if(favoritesTab==1){GitHubBookmarks()}else{
                                if(tracked.isEmpty())Text("收藏项目后即可在这里查看并绑定本机应用。")
                                tracked.forEach{t->Panel{Text(t.project.title,fontWeight=FontWeight.Bold);Text(t.project.key);Text(t.packageId.ifBlank{"尚未绑定"});Row{TextButton(onClick={select(t.project)}){Text("详情")};TextButton(onClick={beginBinding(t.project)}){Text("绑定")};TextButton(onClick={toggle(t.project)}){Text("删除")}}}}
                            }
                        }
                        else->{
                            Heading("设置")
                            GitHubAccountPanel(onOpen={select(it)},onImport={projects->save((tracked+projects.filter{p->tracked.none{it.project.id==p.id}}.map{Tracked(it)}).distinctBy{it.project.id})})
                            Panel{Text("外观",fontWeight=FontWeight.Bold);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf("系统","浅色","深色").forEach{t->FilterChip(selected=theme==t,onClick={theme=t;store.setTheme(t)},label={Text(t)})}}}
                            Panel{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("每日更新候选检查",fontWeight=FontWeight.Bold);Text("系统后台调度，最多 20 个绑定项目")};Switch(checked=daily,onCheckedChange={daily=it;store.setDaily(it);UpdateWorker.schedule(ctx,it);if(it&&Build.VERSION.SDK_INT>=33)permission.launch(Manifest.permission.POST_NOTIFICATIONS)})}}
                            Panel{Heading("关于开源商店");Text("v1.0.3 · Smart Core 初版");Text("独立开发，不隶属于三星或其他商店。网页入口暂不支持站内更新检测。");TextButton(onClick={web("https://github.com/ggshaown-creator/OpenSourceStore")}){Text("源码与发布页面")}}
                        }
                    }
                }
            }
            Surface(Modifier.align(Alignment.BottomCenter).padding(horizontal=14.dp,vertical=10.dp).fillMaxWidth(),shape=RoundedCornerShape(36.dp),color=c.surface.copy(alpha=.78f),shadowElevation=3.dp,border=BorderStroke(1.dp,c.onSurface.copy(alpha=.08f))){
                Row(Modifier.padding(7.dp),horizontalArrangement=Arrangement.SpaceEvenly){
                    nav.forEachIndexed{i,pair->Column(Modifier.weight(1f).clip(RoundedCornerShape(30.dp)).clickable{tab=i;screen="";project=null}.background(if(tab==i)c.primaryContainer.copy(alpha=.9f)else Color.Transparent).padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Icon(pair.second,pair.first,tint=if(tab==i)c.primary else c.onSurface,modifier=Modifier.size(23.dp))
                        Text(pair.first,style=MaterialTheme.typography.labelSmall,color=if(tab==i)c.primary else c.onSurface)
                    }}
                }
            }
            SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter).padding(bottom=86.dp))
        }
        if(dialog.isNotBlank())AlertDialog(
            onDismissRequest={if(!importing)dialog=""},
            title={Text(when(dialog){"repo"->"导入仓库";"bindrepo"->"添加应用绑定";else->"添加来源"})},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(dialog=="bindrepo")Text("先输入应用官方 GitHub / GitLab 仓库地址，再选择本机对应应用。")
                OutlinedTextField(input,{input=it;importError=""},label={Text("HTTPS 地址")},singleLine=true,enabled=!importing)
                if(importing)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(importError.isNotBlank())Text(importError,color=c.error)
            }},
            confirmButton={TextButton(enabled=!importing&&input.isNotBlank(),onClick={
                val kind=dialog;val value=input.trim()
                if(kind=="repo"||kind=="bindrepo"){
                    importing=true;importError=""
                    scope.launch{
                        try{
                            val p=ProjectApi.importUrl(value)
                            if(tracked.none{it.project.id==p.id})save(tracked+Tracked(p))
                            dialog=""
                            if(kind=="bindrepo")beginBinding(p) else select(p)
                        }catch(e:CancellationException){throw e}
                        catch(e:Exception){importError=e.message?:"导入失败"}
                        finally{importing=false}
                    }
                }else if(runCatching{val u=java.net.URI(value);u.scheme=="https"&&u.host!=null&&u.userInfo==null}.getOrDefault(false)){
                    custom=(custom+value).distinct();store.saveSources(custom);dialog=""
                }else importError="请输入有效 HTTPS 地址"
            }){Text(if(dialog=="bindrepo")"下一步" else "确认")}},
            dismissButton={TextButton(enabled=!importing,onClick={dialog=""}){Text("取消")}}
        )
        binding?.let{p->
            val matches=apps.filter{it.label.contains(bindingFilter,true)||it.packageId.contains(bindingFilter,true)}
            AlertDialog(onDismissRequest={binding=null},title={Text("绑定 "+p.title)},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text("选择与此仓库对应的已安装应用，确认后保存。")
                OutlinedTextField(bindingFilter,{bindingFilter=it;bindingLimit=40},label={Text("应用名称或包名")},singleLine=true,modifier=Modifier.fillMaxWidth())
                if(scanning)LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("找到 "+matches.size+" 个应用",style=MaterialTheme.typography.labelMedium)
                if(matches.isEmpty()&&!scanning)Text("未找到应用，请尝试其他关键词或刷新。")
                Column(Modifier.heightIn(max=260.dp).verticalScroll(rememberScrollState())){
                    matches.take(bindingLimit).forEach{a->
                        Row(Modifier.fillMaxWidth().clickable{selectedPackage=a.packageId}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
                            RadioButton(selected=selectedPackage==a.packageId,onClick={selectedPackage=a.packageId})
                            Column(Modifier.weight(1f)){Text(a.label,fontWeight=FontWeight.Bold);Text(a.packageId,style=MaterialTheme.typography.bodySmall);Text(a.versionName,style=MaterialTheme.typography.labelSmall)}
                        }
                    }
                    if(matches.size>bindingLimit)TextButton(onClick={bindingLimit+=40}){Text("查看更多")}
                }
                if(selectedPackage.isNotBlank())Text("已选："+selectedPackage,style=MaterialTheme.typography.bodySmall,color=c.primary)
                TextButton(onClick={scan()},enabled=!scanning){Text("刷新应用列表")}
                if(tracked.any{it.project.id==p.id&&it.packageId.isNotBlank()})TextButton(onClick={save(tracked.filterNot{it.project.id==p.id}+Tracked(p));binding=null;message("已解除绑定")}){Text("解除现有绑定")}
            }},confirmButton={TextButton(enabled=!scanning&&apps.any{it.packageId==selectedPackage},onClick={
                val pkg=selectedPackage
                save(tracked.filterNot{it.project.id==p.id}+Tracked(p,pkg))
                binding=null;message("绑定成功："+pkg)
            }){Text("确认绑定")}},dismissButton={TextButton(onClick={binding=null}){Text("取消")}})
        }
    }
}
