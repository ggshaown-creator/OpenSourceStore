package com.ggshaown.opensourcestore

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class Pick(val group:String,val key:String,val name:String,val description:String,val note:String="")
private val chinesePicks=listOf(
    Pick("实用工具","localsend/localsend","LocalSend","跨平台局域网文件传输"),
    Pick("实用工具","zhanghai/MaterialFiles","质感文件 Material Files","开源文件管理器"),
    Pick("影音下载","JunkFood02/Seal","Seal","音视频下载工具；请尊重内容授权"),
    Pick("高级玩机","aistra0528/Hail","雹 Hail","应用冻结工具","部分功能需额外授权"),
    Pick("高级玩机","RikkaApps/Shizuku","Shizuku","ADB / Root 权限桥接","请核实系统兼容性")
)
@Composable fun ChineseRecommendations(onOpen:(Project)->Unit,onFavorite:(Project)->Unit,isFavorite:(Project)->Boolean){
    var group by remember{mutableStateOf("全部")}
    var expanded by remember{mutableStateOf(true)}
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row{Text("中文应用推荐",fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));TextButton(onClick={expanded=!expanded}){Text(if(expanded)"收起" else "展开")}}
            if(expanded){
                Text("首批精选 · 具有中文资料或本地化支持 · 官方仓库",style=MaterialTheme.typography.bodySmall)
                listOf(listOf("全部","实用工具"),listOf("影音下载","高级玩机")).forEach{row->
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){row.forEach{g->FilterChip(selected=group==g,onClick={group=g},label={Text(g)})}}
                }
                chinesePicks.filter{group=="全部"||it.group==group}.forEach{a->
                    val p=Project("GitHub",a.key,a.name,a.description,"https://github.com/"+a.key)
                    HorizontalDivider()
                    Text(a.name,fontWeight=FontWeight.Bold)
                    Text(a.description,style=MaterialTheme.typography.bodyMedium)
                    if(a.note.isNotBlank())Text(a.note,style=MaterialTheme.typography.labelSmall)
                    Row{TextButton(onClick={onOpen(p)}){Text("查看版本 ›")};TextButton(onClick={onFavorite(p)}){Text(if(isFavorite(p))"取消收藏" else "收藏")}}
                }
                Text("版本与 APK 以官方 Release 为准；没有发布的项目仍可查看仓库。",style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
