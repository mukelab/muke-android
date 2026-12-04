package top.mukee.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.serialization.json.*

@Composable
fun Plugin(vm:MukeViewModel) {
    val page=vm.nativePage
    var menu by remember { mutableStateOf(false) }
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick={vm.pluginSettings()}){Text("配置")}
                Button(onClick={vm.syncPlugin()},enabled=!vm.busy && vm.plugin?.get("enabled").text()=="true"){Text("立即同步")}
                Spacer(Modifier.weight(1f))
                Box {
                    IconButton(onClick={menu=true}){AppIcon("更多","插件操作")}
                    DropdownMenu(menu,{menu=false}) {
                        if(vm.plugin?.get("installation") is JsonObject)DropdownMenuItem(text={Text("更新插件")},onClick={menu=false;vm.updatePlugin()})
                        if(vm.plugin?.get("supports_history").text()=="true")DropdownMenuItem(text={Text("同步历史")},onClick={menu=false;vm.syncPlugin(true)})
                        DropdownMenuItem(text={Text(if(vm.plugin?.get("enabled").text()=="true")"停用"else"启用")},onClick={menu=false;vm.togglePlugin()})
                        DropdownMenuItem(text={Text("清空动态",color=MaterialTheme.colorScheme.error)},onClick={menu=false;vm.purgePlugin()})
                        DropdownMenuItem(text={Text("移除插件",color=MaterialTheme.colorScheme.error)},onClick={menu=false;vm.removePlugin()})
                    }
                }
            }
        }
        if(vm.nativePages.size>1)item {
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                items(vm.nativePages){candidate->FilterChip(selected=page==candidate,onClick={vm.nativePage=candidate},label={Text(candidate["title"].text())})}
            }
        }
        if(page==null)item{Text("该插件尚未提供原生页面，可以在此管理配置。")}
        else {
            items(page.rows("actions").filter { it["bindings"]==null }){action->OutlinedButton(onClick={vm.pluginAction(action)}){Text(action["title"].text())}}
            val rows=resolve(vm.pluginData,page["collection"].text()).flatMap{if(it is JsonArray)it.toList()else listOf(it)}.mapNotNull{it as? JsonObject}
            items(rows){row->NativeRow(vm,page,row)}
            if(page["paginated"].text()=="true" && vm.pluginData["next_cursor"].text().isNotEmpty())item{TextButton(onClick={vm.morePlugin()},enabled=!vm.busy){Text("加载更多")}}
        }
    }
}

@Composable
fun NativeRow(vm:MukeViewModel,page:JsonObject,row:JsonObject) {
    OutlinedCard(Modifier.fillMaxWidth(),colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            val title=resolve(row,page["title_field"].text()).firstOrNull().text()
            if(title.isNotEmpty())Text(title,style=MaterialTheme.typography.titleMedium)
            val subtitle=resolve(row,page["subtitle_field"].text()).firstOrNull().text()
            if(subtitle.isNotEmpty())Text(subtitle,style=MaterialTheme.typography.labelMedium)
            val time=resolve(row,page["time_field"].text()).firstOrNull().text()
            if(time.isNotEmpty())Text(displayTime(time),style=MaterialTheme.typography.labelMedium)
            val template=page["image_template"].text()
            if(template.isNotEmpty()) {
                val url=Regex("\\{([^}]+)\\}").replace(template){match->android.net.Uri.encode(resolve(row,match.groupValues[1]).firstOrNull().text())}
                AsyncImage(vm.api.mediaUrl(url),"插件图片",modifier=Modifier.fillMaxWidth().height(240.dp).clickable{val full=url.replace("&thumb=1","");vm.showGallery(listOf(full),full)})
            }
            val markdown=page["markdown_field"].text()
            if(markdown.isNotEmpty())Markdown(resolve(row,markdown).firstOrNull().text(),vm.api.base)
            page.rows("actions").filter{it["bindings"]!=null}.forEach { action->TextButton(onClick={vm.pluginAction(action,row)}){Text(action["title"].text())} }
            page.rows("children").forEach{child->
                val rows=resolve(row,child["collection"].text()).flatMap{if(it is JsonArray)it.toList()else listOf(it)}.mapNotNull{it as? JsonObject}
                if(rows.isNotEmpty())Text(child["title"].text(),style=MaterialTheme.typography.titleSmall)
                rows.forEach{NativeRow(vm,child,it)}
            }
        }
    }
}

