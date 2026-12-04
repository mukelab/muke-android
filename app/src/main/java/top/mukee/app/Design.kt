package top.mukee.app

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.serialization.json.*

val TwitterBlue = Color(0xFF1D9BF0)
val LikePink = Color(0xFFF91880)

@Composable
fun MukeTheme(content: @Composable () -> Unit) {
    val dark=isSystemInDarkTheme()
    val ink=if(dark)Color(0xFFE7E9EA) else Color(0xFF0F1419)
    val background=if(dark)Color.Black else Color.White
    val colors=if(dark)darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme=colors.copy(primary=ink,onPrimary=background,secondary=TwitterBlue,onSecondary=Color.White,
            background=background,surface=background,onSurface=ink,onBackground=ink,
            surfaceVariant=if(dark)Color(0xFF16181C)else Color(0xFFF7F9F9),
            onSurfaceVariant=if(dark)Color(0xFF8B98A5)else Color(0xFF536471),
            outline=if(dark)Color(0xFF536471)else Color(0xFFCFD9DE),
            outlineVariant=if(dark)Color(0xFF2F3336)else Color(0xFFEFF3F4),
            surfaceContainer=background,surfaceContainerLow=background,surfaceContainerHigh=background,
            secondaryContainer=TwitterBlue.copy(alpha=.12f)),
        typography=Typography(
            headlineLarge=androidx.compose.ui.text.TextStyle(fontSize=32.sp,fontWeight=FontWeight.ExtraBold,lineHeight=40.sp),
            headlineSmall=androidx.compose.ui.text.TextStyle(fontSize=25.sp,fontWeight=FontWeight.Bold,lineHeight=32.sp),
            titleLarge=androidx.compose.ui.text.TextStyle(fontSize=20.sp,fontWeight=FontWeight.Bold,lineHeight=26.sp),
            titleMedium=androidx.compose.ui.text.TextStyle(fontSize=16.sp,fontWeight=FontWeight.Bold,lineHeight=22.sp),
            bodyLarge=androidx.compose.ui.text.TextStyle(fontSize=17.sp,lineHeight=26.sp),
            bodyMedium=androidx.compose.ui.text.TextStyle(fontSize=15.sp,lineHeight=22.sp),
            labelLarge=androidx.compose.ui.text.TextStyle(fontSize=14.sp,fontWeight=FontWeight.Bold)),
        shapes=Shapes(small=RoundedCornerShape(8.dp),medium=RoundedCornerShape(16.dp),large=RoundedCornerShape(20.dp)),content=content)
}

@Composable
fun AppIcon(name: String, description: String? = null, modifier: Modifier = Modifier.size(24.dp), selected: Boolean = false) {
    val path=when(name) {
        "首页","动态" -> "M3,10 L12,3 L21,10 L21,21 L15,21 L15,14 L9,14 L9,21 L3,21 Z"
        "文章","草稿" -> "M5,3 L19,3 L19,21 L5,21 Z M8,7 L16,7 M8,11 L16,11 M8,15 L14,15"
        "插件" -> "M3,3 L10,3 L10,10 L3,10 Z M14,3 L21,3 L21,10 L14,10 Z M3,14 L10,14 L10,21 L3,21 Z M14,14 L21,14 L21,21 L14,21 Z"
        "通知","消息" -> "M4,17 C7,14 5,5 12,4 C19,5 17,14 20,17 Z M10,21 L14,21 M12,2 L12,4"
        "评论" -> "M21,11 C21,5 17,3 12,3 C7,3 3,6 3,11 C3,16 7,19 12,19 L16,22 L16,18 C19,17 21,15 21,11 Z"
        "个人主页","管理" -> "M8,7 A4,4 0,1 0,16 7 A4,4 0,1 0,8 7 M3,21 C3,11 21,11 21,21"
        "返回" -> "M20,12 L4,12 M11,5 L4,12 L11,19"
        "关闭" -> "M5,5 L19,19 M19,5 L5,19"
        "刷新" -> "M20,10 A8,8 0,1 0,20 16 M20,3 L20,10 L13,10"
        "搜索" -> "M16,10 A6,6 0,1 0,4 10 A6,6 0,1 0,16 10 M15,15 L21,21"
        "撰写" -> "M4,20 L5,14 L16,3 L21,8 L10,19 Z M13,6 L18,11"
        "更多" -> "M4,12 L4.1,12 M12,12 L12.1,12 M20,12 L20.1,12"
        "点赞" -> "M12,21 C9,18 2,13 2,7 C2,1 10,1 12,6 C14,1 22,1 22,7 C22,13 15,18 12,21 Z"
        "书签" -> "M6,3 L18,3 L18,21 L12,17 L6,21 Z"
        "分享" -> "M12,16 L12,2 M7,7 L12,2 L17,7 M4,13 L4,21 L20,21 L20,13"
        "照片" -> "M3,3 L21,3 L21,21 L3,21 Z M3,17 L9,11 L14,16 L17,13 L21,17 M16,7 L16.1,7"
        "设置" -> "M4,6 L20,6 M4,12 L20,12 M4,18 L20,18 M8,3 L8,9 M16,9 L16,15 M10,15 L10,21"
        "置顶" -> "M8,3 L16,3 L15,11 L19,15 L5,15 L9,11 Z M12,15 L12,22"
        "链接" -> "M10,14 L14,10 M8,10 L5,13 A4,4 0,0 0,11 19 L14,16 M10,8 L13,5 A4,4 0,0 1,19 11 L16,14"
        "勾选" -> "M4,12 L9,17 L20,6"
        else -> "M9,5 L16,12 L9,19"
    }
    val color=LocalContentColor.current
    val vector=remember(name,color,selected) {
        ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
            addPath(PathParser().parsePathString(path).toNodes(),fill=if(selected && name in listOf("点赞","书签"))SolidColor(color)else null,
                stroke=SolidColor(color),strokeLineWidth=if(selected)2.6f else 1.8f,
                strokeLineCap=androidx.compose.ui.graphics.StrokeCap.Round,strokeLineJoin=androidx.compose.ui.graphics.StrokeJoin.Round)
        }.build()
    }
    Icon(rememberVectorPainter(vector),description,modifier)
}

@Composable
fun Avatar(name: String,url: String="",size: Int=40) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(TwitterBlue.copy(alpha=.12f)),contentAlignment=Alignment.Center) {
        if(url.isNotEmpty())AsyncImage(url,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        else Text(name.ifEmpty{"木"}.take(1),color=TwitterBlue,fontWeight=FontWeight.Bold,fontSize=(size*.43f).sp)
    }
}

@Composable
fun ProfileAvatar(vm: MukeViewModel,size: Int=42) {
    val profile=vm.state["profile"] as? JsonObject
    Avatar(profile?.get("name").text(),vm.api.mediaUrl(profile?.get("avatar").text()),size)
}

@Composable
fun ProfileHeader(vm: MukeViewModel) {
    val profile=vm.state["profile"] as? JsonObject
    Column {
        Box(Modifier.fillMaxWidth().height(140.dp).background(MaterialTheme.colorScheme.secondaryContainer)) {
            val cover=profile?.get("cover").text()
            if(cover.isNotEmpty())AsyncImage(vm.api.mediaUrl(cover),"封面",Modifier.fillMaxSize().clickable{vm.showGallery(listOf(cover),cover)},contentScale=ContentScale.Crop)
        }
        Column(Modifier.padding(horizontal=16.dp)) {
            Row(Modifier.fillMaxWidth().height(54.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                Box(Modifier.offset(y=(-24).dp).border(4.dp,MaterialTheme.colorScheme.background,CircleShape).padding(4.dp)) { ProfileAvatar(vm,76) }
                OutlinedButton(onClick={vm.profile()}){Text("编辑个人资料")}
            }
            Text(profile?.get("name").text().ifEmpty{"木刻"},style=MaterialTheme.typography.headlineSmall)
            Text("@${profile?.get("handle").text()}",color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(profile?.get("bio").text().isNotEmpty())Text(profile?.get("bio").text(),Modifier.padding(vertical=12.dp))
            Text(vm.api.base.removePrefix("https://").removePrefix("http://"),color=TwitterBlue,modifier=Modifier.padding(bottom=16.dp))
        }
    }
}

@Composable
fun FeedTabs(selected: String,labels: List<String>,onSelect:(String)->Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                val active=selected==label
                Column(Modifier.weight(1f).clickable{onSelect(label)},horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(label,Modifier.padding(vertical=16.dp),fontWeight=FontWeight.Bold,color=if(active)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(if(active)TwitterBlue else Color.Transparent))
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
fun TimelineRow(vm: MukeViewModel,item: JsonObject,kind: String=if(vm.tab=="文章")"article"else"post") {
    val article=kind=="article"
    val profile=vm.state["profile"] as? JsonObject
    val source=item["source"].text()
    val meta=item["meta"] as? JsonObject
    val sourceAvatar=(meta?.get("avatar") as? JsonObject)?.get("url").text()
    val feed=meta.takeIf{sourceAvatar.isNotEmpty()}
    val name=feed?.get("name").text().ifEmpty{profile?.get("name").text().ifEmpty{"木刻"}}
    Row(Modifier.fillMaxWidth().clickable{vm.openPost(item,kind)}.padding(start=12.dp,end=12.dp,top=12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Box(Modifier.clickable{vm.navigate("个人主页")}) {
            if(feed!=null)Avatar(name,vm.api.mediaUrl(sourceAvatar))else ProfileAvatar(vm,40)
        }
        Column(Modifier.weight(1f)) {
            if(item["pinned"].text()=="1")Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                AppIcon("置顶",modifier=Modifier.size(13.dp));Text("已置顶",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        Text(name,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,false))
                        Text("· ${relativeTime(item["created_at"].text())}",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall,maxLines=1)
                    }
                    Text("@${feed?.get("handle").text().ifEmpty{profile?.get("handle").text()}}"+if(source.isNotEmpty())" · $source"else"",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                PostMenu(vm,item,kind)
            }
            if(article)Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.surfaceVariant,border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(if(item["draft"].text()=="1")"文章 · 草稿" else "文章",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelMedium)
                    Text(item["title"].text(),style=MaterialTheme.typography.titleLarge)
                    if(item["tags"].text().isNotEmpty())Text(item["tags"].text(),color=TwitterBlue)
                }
            } else {
                Text(item["content"].text(),maxLines=10,overflow=TextOverflow.Ellipsis)
                if(item.rows("images").isNotEmpty()) { Spacer(Modifier.height(10.dp));Photos(vm,item.rows("images")) }
            }
            PostActions(vm,item,kind)
        }
    }
    HorizontalDivider()
}

fun contentUrl(base: String,item: JsonObject,kind: String)=base+if(kind=="article")"/article/${item["id"].text()}/"else"/?post=${item["id"].text()}"

@Composable
fun PostMenu(vm: MukeViewModel,item: JsonObject,kind: String) {
    var expanded by remember { mutableStateOf(false) }
    val clipboard=LocalContext.current.getSystemService(android.content.ClipboardManager::class.java)
    val context=LocalContext.current
    Box {
        IconButton(onClick={expanded=true},modifier=Modifier.size(40.dp)){AppIcon("更多","更多操作",Modifier.size(20.dp))}
        DropdownMenu(expanded,onDismissRequest={expanded=false}) {
            if(kind=="article" || item["source"].text().isEmpty())DropdownMenuItem(text={Text("编辑")},onClick={expanded=false;if(kind=="article")vm.editArticle(item)else vm.editPost(item)})
            DropdownMenuItem(text={Text("复制链接")},onClick={expanded=false;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("链接",contentUrl(vm.api.base,item,kind)));vm.message="链接已复制"})
            if(item["link"].text().startsWith("https://") || item["link"].text().startsWith("http://"))DropdownMenuItem(text={Text("查看原文")},onClick={expanded=false;context.startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(item["link"].text())))})
            if(kind=="post")DropdownMenuItem(text={Text(if(item["pinned"].text()=="1")"取消置顶"else"置顶到主页")},onClick={expanded=false;vm.pinItem(item)})
            if(vm.detail!=null && kind=="article")DropdownMenuItem(text={Text("历史版本")},onClick={expanded=false;vm.showRevisions()})
            DropdownMenuItem(text={Text("删除",color=MaterialTheme.colorScheme.error)},onClick={expanded=false;vm.deleteItem(item,kind)})
        }
    }
}

@Composable
fun PostActions(vm: MukeViewModel,item: JsonObject,kind: String,onReply: (() -> Unit)?=null) {
    val context=LocalContext.current
    val options=vm.state["options"] as? JsonObject
    val giscus=options?.get("comment_provider").text()=="giscus"
    val counts=item["giscus_counts"] as? JsonObject
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        if(options?.get("comment_provider").text()!="off" && !(kind=="post" && options?.get("comment_scope").text()=="article"))ActionIcon("评论",(if(giscus)counts?.get("comments")else item["comment_count"]).text().ifEmpty{"0"}){if(onReply!=null)onReply()else vm.openPost(item,kind)}
        if(kind=="post") {
            val selected=item["id"].text() in vm.liked
            ActionIcon("点赞",(if(giscus)counts?.get("likes")else item["like_count"]).text().ifEmpty{"0"},selected,if(selected)LikePink else MaterialTheme.colorScheme.onSurfaceVariant) {
                if(giscus)context.startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(contentUrl(vm.api.base,item,kind))))else vm.like(item)
            }
        }
        ActionIcon("书签",selected=vm.isBookmarked(item,kind),color=if(vm.isBookmarked(item,kind))TwitterBlue else MaterialTheme.colorScheme.onSurfaceVariant){vm.bookmark(item,kind)}
        ActionIcon("分享") {
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_TEXT,contentUrl(vm.api.base,item,kind))},"分享"))
        }
    }
}

@Composable
fun ActionIcon(name: String,label: String="",selected: Boolean=false,color: Color=MaterialTheme.colorScheme.onSurfaceVariant,onClick:()->Unit) {
    CompositionLocalProvider(LocalContentColor provides color) {
        Row(Modifier.heightIn(min=48.dp).widthIn(min=48.dp).clip(CircleShape).clickable(onClick=onClick).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            AppIcon(name,if(selected)"取消$name"else name,Modifier.size(19.dp),selected)
            if(label.isNotEmpty())Text(label,style=MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun EmptyState(title: String,description: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal=32.dp,vertical=48.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(title,style=MaterialTheme.typography.headlineSmall)
        Text(description,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsRow(title: String,onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(vertical=18.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
        AppIcon("下一页",modifier=Modifier.size(20.dp))
    }
    HorizontalDivider()
}

fun relativeTime(value: String,now: java.time.Instant=java.time.Instant.now()): String = runCatching {
    val then=java.time.Instant.parse(value)
    val seconds=java.time.Duration.between(then,now).seconds.coerceAtLeast(0)
    when {seconds<60->"刚刚";seconds<3600->"${seconds/60}分钟";seconds<86400->"${seconds/3600}小时";seconds<604800->"${seconds/86400}天";else->then.atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("yyyy/M/d"))}
}.getOrDefault(value)
