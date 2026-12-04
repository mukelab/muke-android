package top.mukee.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*

@Composable
fun ManagementCollection(vm:MukeViewModel) {
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=16.dp,vertical=8.dp)) {
        if(vm.manageSection=="模型")item{OutlinedButton(onClick={vm.editModel()}){Text("新增模型配置")}}
        if(vm.manageSection=="评论")item{Row(Modifier.padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("all" to "全部","approved" to "已发布","pending" to "待审核","spam" to "垃圾").forEach{(value,label)->FilterChip(selected=vm.commentFilter==value,onClick={vm.commentFilter=value;vm.refresh()},label={Text(label)})}}}
        if(vm.manageSection=="任务")item{OutlinedButton(onClick={vm.backupSettings()}){Text("定期备份设置")}}
        if(vm.manageSection=="任务")items((vm.taskData["backup"] as? JsonObject)?.rows("files").orEmpty()){file->Text("备份：${file["name"].text()} · ${file["bytes"].text()} 字节")}
        if(vm.items.isEmpty() && !vm.busy)item{Column(Modifier.fillMaxWidth().padding(32.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(if(vm.query.isNotBlank())"没有找到相关内容" else if(vm.tab=="动态")"故事，从这一刻开始" else "暂无${vm.manageSection.ifEmpty{vm.tab}}",style=MaterialTheme.typography.titleLarge)
            Text(if(vm.query.isNotBlank())"试试其他关键词。" else "新的内容会显示在这里。",color=MaterialTheme.colorScheme.onSurfaceVariant)
        }}
        items(vm.items) { item ->
            Column(Modifier.fillMaxWidth().padding(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                when(vm.manageSection) {
                            "评论"->{Text(item["author"].text());Text(item["target_label"].text());Text(item["content"].text());Text(item["status"].text());Row{TextButton(onClick={vm.moderate(item,"approve")}){Text("通过")};TextButton(onClick={vm.pendingDelete={vm.moderate(item,"delete")}}){Text("删除")};TextButton(onClick={vm.moderate(item,"spam")}){Text("垃圾")}}}
                            "设备"->{Text(item["name"].text());TextButton(onClick={vm.revoke(item)}){Text("撤销登录")}}
                            "任务"->{Text("#${item["id"].text()} ${taskKind(item["kind"].text())} · ${taskState(item["state"].text())}");Text(item["phase"].text());Text(item["error"].text());Text(item["log_tail"].text().takeLast(1000));Row{TextButton(onClick={vm.taskLog(item)}){Text("查看日志")};if(item["state"].text() in listOf("queued","running"))TextButton(onClick={vm.cancelTask(item)}){Text("取消任务")}}}
                            "模型"->{Text(item["name"].text());Text(item["model"].text());Row{TextButton(onClick={vm.editModel(item)}){Text("编辑")};TextButton(onClick={vm.modelTest(item)}){Text("测试")};TextButton(onClick={vm.deleteModel(item)}){Text("删除")}}}
                        }
                    if(item["created_at"].text().isNotEmpty())Text(displayTime(item["created_at"].text()),style=MaterialTheme.typography.labelMedium)
            }
            HorizontalDivider()
        }
        if(vm.nextCursor!=null)item{TextButton(onClick={vm.more()},enabled=!vm.busy){Text("加载更多")}}
    }
}

