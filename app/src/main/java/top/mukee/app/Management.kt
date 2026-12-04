package top.mukee.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.serialization.json.*

@Composable
fun Management(vm: MukeViewModel) {
    LazyColumn(contentPadding=PaddingValues(horizontal=20.dp,vertical=12.dp)) {
        item{Text("账号与偏好",Modifier.padding(vertical=12.dp),style=MaterialTheme.typography.titleLarge)}
        item{SettingsRow("个人资料"){vm.profile()}}
        item{SettingsRow("站点设置"){vm.settings()}}
        item{SettingsRow("评论与邮件设置"){vm.commentSettings()}}
        item{SettingsRow("修改密码"){vm.password()}}
        item{SettingsRow("通知与推送"){vm.manage("推送")}}
        item{Text("内容与工具",Modifier.padding(vertical=20.dp),style=MaterialTheme.typography.titleLarge)}
        items(listOf("评论","任务","设备","模型")){label->SettingsRow(label){vm.manage(label)}}
        item{SettingsRow("发布与部署"){vm.deployment()}}
        item{SettingsRow("备份与恢复"){vm.manage("备份与恢复")}}
        item{TextButton(onClick={vm.logout()},enabled=!vm.busy,modifier=Modifier.padding(vertical=20.dp)){Text("退出登录",color=MaterialTheme.colorScheme.error)}}
    }
}

@Composable
fun BackupScreen(vm: MukeViewModel) {
    val backup=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->uri?.let{vm.downloadTo(it,false)}}
    val restore=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->uri?.let{vm.importBackup(it)}}
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item{Text("导出与恢复",style=MaterialTheme.typography.titleLarge)}
        item{Text("JSON 备份包含动态、文章、原生评论、设置和上传图片。导入会整体替换这些内容，账号保持不变；壁纸原图及插件业务表使用服务器完整备份。",color=MaterialTheme.colorScheme.onSurfaceVariant)}
        item{SettingsRow("导出 JSON 备份"){backup.launch("muke-backup-${java.time.LocalDate.now()}.json")}}
        item{SettingsRow("从文件恢复"){restore.launch(arrayOf("application/json"))}}
        item{SettingsRow("服务器定期备份"){vm.backupSettings()}}
    }
}

@Composable
fun Deployment(vm:MukeViewModel) {
    val download=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->uri?.let{vm.downloadTo(it,true)}}
    val netlify=vm.state["netlify"] as? JsonObject
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item{Text("静态发布",style=MaterialTheme.typography.titleLarge)}
        item{Button(onClick={vm.export()},enabled=!vm.busy){Text("生成静态站点")}}
        item{OutlinedButton(onClick={download.launch("muke-static-site.zip")}){Text("下载站点 ZIP")}}
        item{Text("Netlify",style=MaterialTheme.typography.titleLarge)}
        item{Text(if(netlify?.get("has_token").text()=="true")"已配置：${netlify?.get("site").text()}" else "先保存站点 ID 和访问令牌")}
        item{OutlinedButton(onClick={vm.deploymentSettings()}){Text("配置部署凭据")}}
        item{OutlinedButton(onClick={vm.autoDeploymentSettings()}){Text("配置自动部署")}}
        item{FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Button(onClick={vm.deploy()},enabled=!vm.busy && netlify?.get("has_token").text()=="true"){Text("立即部署")}
            if((vm.state["capabilities"] as? JsonObject)?.get("comment_sync").text()=="true")TextButton(onClick={vm.syncComments()},enabled=!vm.busy){Text("同步评论")}
            OutlinedButton(onClick={vm.cancelDeployment()},enabled=!vm.busy){Text("取消部署")}
        }}
        item{Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            val status=vm.deploymentStatus
            Text("状态：${taskState(status["state"].text())}")
            status["message"].text().takeIf{it.isNotEmpty()}?.let{Text(it)}
            status["error"].text().takeIf{it.isNotEmpty()}?.let{Text(it)}
            status["url"].text().takeIf{it.isNotEmpty()}?.let{SelectionContainer{Text(it)}}
        }
        }
        item{TextButton(onClick={vm.manage("任务")}){Text("查看任务进度与日志")}}
    }
}

@Composable
fun RevisionList(vm:MukeViewModel) {
    val preview=vm.revisionPreview
    LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(preview!=null) {
            item{Text(preview["title"].text(),style=MaterialTheme.typography.titleLarge)}
            item{Text("保存于 ${displayTime(preview["saved_at"].text())}")}
            item{Markdown(preview["content"].text(),vm.api.base)}
            item{Button(onClick={vm.restoreRevision()},enabled=!vm.busy){Text("恢复此版本")}}
        } else {
            item{Text("文章历史版本",style=MaterialTheme.typography.titleLarge)}
            if(vm.revisions.isNullOrEmpty())item{Text("暂无历史版本；修改并保存文章后会保留上一版。")}
            items(vm.revisions.orEmpty()){row->OutlinedButton(onClick={vm.previewRevision(row)},modifier=Modifier.fillMaxWidth()){Column{Text(row["title"].text());Text(displayTime(row["saved_at"].text()))}}}
            if(vm.revisionCursor!=null)item{TextButton(onClick={vm.showRevisions(true)}){Text("更多历史版本")}}
        }
    }
}

fun taskState(value:String):String = mapOf("queued" to "排队中","running" to "执行中","succeeded" to "已完成","failed" to "失败","cancelled" to "已取消","interrupted" to "已中断","idle" to "暂无任务","done" to "已完成")[value]?:value.ifEmpty{"暂无任务"}
fun taskKind(value:String):String = mapOf("image" to "图片处理","plugin_sync" to "插件同步","plugin_install" to "插件安装","plugin_discover" to "仓库扫描","comment_sync" to "评论同步","export" to "静态导出","deploy" to "站点部署","backup" to "完整备份")[value]?:value

@Composable
fun PushSettings(vm: MukeViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { PushConnection.preferences(context) }
    var status by remember { mutableStateOf(preferences.getString("status", "尚未启用后台推送").orEmpty()) }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if(key == "status") status=prefs.getString(key, "").orEmpty()
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val enable = {
        org.unifiedpush.android.connector.UnifiedPush.tryUseCurrentOrDefaultDistributor(context as android.app.Activity) { selected ->
            if(selected) vm.api.tokens?.device_id?.let {
                PushConnection.status(context,"正在连接推送服务")
                org.unifiedpush.android.connector.UnifiedPush.register(context, it, "木刻内容与任务通知")
            } else PushConnection.status(context,"请先安装并打开 UnifiedPush 推送服务，例如 ntfy，再启用推送")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if(allowed) enable() else PushConnection.status(context,"需要允许通知，才能显示后台消息")
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("后台消息推送",style=MaterialTheme.typography.titleLarge)
        Text(status)
        Text("使用 UnifiedPush 接收加密消息，需要手机安装推送服务。")
        OutlinedButton(onClick={
            if(android.os.Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS) else enable()
        }) { Text("启用 / 重新连接推送") }
        Row {
            TextButton(onClick={vm.run {
                vm.api.tokens?.device_id?.let { vm.api.call(top.mukee.app.generated.ApiContract.testPush,mapOf("deviceId" to it));vm.message="测试消息已发送，请检查系统通知" }
            }}) { Text("测试通知") }
            TextButton(onClick={vm.run {
                vm.api.tokens?.device_id?.let { vm.api.call(top.mukee.app.generated.ApiContract.removePush,mapOf("deviceId" to it));PushConnection.clear(context,it);PushConnection.status(context,"已关闭推送") }
            }}) { Text("关闭推送") }
        }
        TextButton(onClick={context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://unifiedpush.org/users/distributors/")))}){Text("安装推送服务")}
    }
}
