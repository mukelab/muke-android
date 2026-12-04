package top.mukee.app

import android.content.Intent
import android.net.Uri
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import io.noties.markwon.Markwon
import kotlinx.serialization.json.*
import top.mukee.app.generated.ApiContract

@Composable
fun Photos(vm: MukeViewModel,images: List<JsonObject>) {
    val urls=images.map{it["url"].text()}
    Column(Modifier.clip(RoundedCornerShape(16.dp)),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        images.take(4).chunked(2).forEachIndexed { rowIndex,row ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                row.forEachIndexed { columnIndex,image ->
                    val index=rowIndex*2+columnIndex
                    Box(Modifier.weight(1f).height(if(images.size==1)280.dp else 160.dp).clickable{vm.showGallery(urls,urls[index])}) {
                        AsyncImage(vm.api.mediaUrl(image["url"].text()),"图片 ${index+1}",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                        if(index==3 && images.size>4)Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.4f)),contentAlignment=Alignment.Center){Text("+${images.size-4}",color=Color.White,style=MaterialTheme.typography.headlineSmall)}
                    }
                }
            }
        }
    }
}

@Composable
fun MediaViewer(vm: MukeViewModel) {
    val urls=vm.gallery.takeIf{vm.previewImage in it}?:listOf(vm.previewImage!!)
    val pager=rememberPagerState(initialPage=urls.indexOf(vm.previewImage).coerceAtLeast(0),pageCount={urls.size})
    var zoomed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest={vm.previewImage=null},properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            HorizontalPager(pager,modifier=Modifier.fillMaxSize(),userScrollEnabled=!zoomed) { page ->
                var scale by remember(page){mutableFloatStateOf(1f)}
                var offset by remember(page){mutableStateOf(Offset.Zero)}
                LaunchedEffect(pager.currentPage){scale=1f;offset=Offset.Zero;zoomed=false}
                val transform=rememberTransformableState { factor,pan,_ ->
                    scale=(scale*factor).coerceIn(1f,5f);offset=if(scale==1f)Offset.Zero else offset+pan;zoomed=scale>1f
                }
                AsyncImage(vm.api.mediaUrl(urls[page]),"图片 ${page+1}",contentScale=ContentScale.Fit,
                    modifier=Modifier.fillMaxSize().pointerInput(page){detectTapGestures(onDoubleTap={scale=if(scale>1f)1f else 2.5f;offset=Offset.Zero;zoomed=scale>1f})}.transformable(transform,canPan={scale>1f})
                        .graphicsLayer{scaleX=scale;scaleY=scale;translationX=offset.x;translationY=offset.y})
            }
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha=.5f)),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick={vm.previewImage=null}){CompositionLocalProvider(LocalContentColor provides Color.White){AppIcon("关闭","关闭图片")}}
                Text("${pager.currentPage+1} / ${urls.size}",color=Color.White)
            }
        }
    }
}

@Composable
fun Markdown(text: String,base: String="") {
    val context=LocalContext.current
    val markwon=remember(context){Markwon.builder(context).usePlugin(io.noties.markwon.html.HtmlPlugin.create()).usePlugin(io.noties.markwon.image.ImagesPlugin.create()).build()}
    val ink=MaterialTheme.colorScheme.onSurface.toArgb()
    AndroidView(factory={TextView(it).apply{setTextIsSelectable(true);textSize=17f;setLineSpacing(0f,1.3f)}},
        update={view->view.setTextColor(ink);view.setLinkTextColor(TwitterBlue.toArgb());markwon.setMarkdown(view,text.replace("](/","]($base/").replace("src=\"/","src=\"$base/").replace("src='/","src='$base/"))},modifier=Modifier.fillMaxWidth())
}

@Composable
fun Detail(vm: MukeViewModel,item: JsonObject) {
    var comment by rememberSaveable(item["id"].text(),vm.detailKind){mutableStateOf("")}
    var replyId by rememberSaveable(item["id"].text(),vm.detailKind){mutableStateOf("")}
    var replyName by rememberSaveable(item["id"].text(),vm.detailKind){mutableStateOf("")}
    val focus=remember{FocusRequester()}
    val context=LocalContext.current
    val options=vm.state["options"] as? JsonObject
    val provider=options?.get("comment_provider").text()
    val closed=provider=="off" || (options?.get("comment_scope").text()=="article" && vm.detailKind=="post")
    val native=provider.isEmpty() && !closed
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.clickable{vm.navigate("个人主页")}){ProfileAvatar(vm)}
                        Column(Modifier.weight(1f)) {
                            val profile=vm.state["profile"] as? JsonObject
                            Text(profile?.get("name").text(),fontWeight=FontWeight.Bold)
                            Text("@${profile?.get("handle").text()}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PostMenu(vm,item,vm.detailKind)
                    }
                    if(vm.detailKind=="article")Text(item["title"].text(),style=MaterialTheme.typography.headlineSmall)
                    if(vm.detailKind=="article")Markdown(item["content"].text(),vm.api.base)
                    else androidx.compose.foundation.text.selection.SelectionContainer{Text(item["content"].text(),style=MaterialTheme.typography.bodyLarge)}
                    Photos(vm,item.rows("images"))
                    Text(displayTime(item["created_at"].text()),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    PostActions(vm,item,vm.detailKind,onReply={if(native)focus.requestFocus()else if(!closed)context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(contentUrl(vm.api.base,item,vm.detailKind))))})
                }
                HorizontalDivider()
            }
            if(native) {
                if(vm.comments.isEmpty())item{EmptyState("说说你的想法","成为第一个回复的人。")}
                items(vm.comments,key={it["id"].text()}) { row ->
                    Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Avatar(row["author"].text(),size=36)
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(row["author"].text(),fontWeight=FontWeight.Bold)
                            if(row["reply_name"].text().isNotEmpty())Text("回复 @${row["reply_name"].text()}",color=TwitterBlue,style=MaterialTheme.typography.bodySmall)
                            Text(row["content"].text())
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                                Text(relativeTime(row["created_at"].text()),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                                TextButton(onClick={replyId=row["id"].text();replyName=row["author"].text();focus.requestFocus()}){Text("回复")}
                            }
                        }
                    };HorizontalDivider()
                }
            } else item {
                Column(Modifier.padding(24.dp)) {
                    Text(if(closed)"评论已关闭"else"在网站参与讨论",style=MaterialTheme.typography.titleMedium)
                    if(!closed)TextButton(onClick={context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(contentUrl(vm.api.base,item,vm.detailKind))))}){Text("打开评论",color=TwitterBlue)}
                }
            }
        }
        if(native) {
            HorizontalDivider()
            if(replyId.isNotEmpty())Row(Modifier.padding(start=16.dp),verticalAlignment=Alignment.CenterVertically){Text("回复 @$replyName",Modifier.weight(1f),color=TwitterBlue);IconButton(onClick={replyId="";replyName=""}){AppIcon("关闭","取消回复",Modifier.size(18.dp))}}
            Row(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                ProfileAvatar(vm,32)
                TextField(comment,{comment=it},modifier=Modifier.weight(1f).focusRequester(focus),placeholder={Text("发布你的回复")},maxLines=4,
                    colors=TextFieldDefaults.colors(focusedContainerColor=Color.Transparent,unfocusedContainerColor=Color.Transparent,focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
                Button(onClick={vm.comment(comment,replyId){comment="";replyId="";replyName=""}},enabled=comment.isNotBlank() && comment.codePointCount(0,comment.length)<=1000 && !vm.busy,
                    contentPadding=PaddingValues(horizontal=16.dp),colors=ButtonDefaults.buttonColors(containerColor=TwitterBlue)){Text("回复")}
            }
        }
    }
}

@Composable
fun Composer(vm: MukeViewModel,editor: Editor) {
    val article=editor.operation==ApiContract.saveArticles
    val newPost=!article && editor.fixed["id"].text()=="0"
    val initial=if(newPost)vm.postDraft else editor.initial
    var content by rememberSaveable(editor){mutableStateOf(initial["content"].text())}
    var title by rememberSaveable(editor){mutableStateOf(initial["title"].text())}
    var tags by rememberSaveable(editor){mutableStateOf(initial["tags"].text())}
    var format by rememberSaveable(editor){mutableStateOf(initial["format"].text().ifEmpty{"md"})}
    var draft by rememberSaveable(editor){mutableStateOf(initial["draft"].text()=="1")}
    var selected by rememberSaveable(editor){mutableStateOf((initial["photos"] as? JsonArray).orEmpty().map{it.text()})}
    var keep by rememberSaveable(editor){mutableStateOf(editor.images.map{it["ref"].text()})}
    var preview by rememberSaveable(editor){mutableStateOf(false)}
    var leave by remember { mutableStateOf(false) }
    val context=LocalContext.current
    val options=vm.state["options"] as? JsonObject
    val imageLimit=options?.get("post_max_images").text().toIntOrNull()?:9
    val charLimit=options?.get("post_max_chars").text().toIntOrNull()?:5000
    val count=content.codePointCount(0,content.length)
    val dirty=content!=editor.initial["content"].text() || title!=editor.initial["title"].text() || tags!=editor.initial["tags"].text() ||
        selected.isNotEmpty() || keep!=editor.images.map{it["ref"].text()} || (article && (draft!=(editor.initial["draft"].text()=="1") || format!=editor.initial["format"].text()))
    fun close(){if(!vm.busy){if(dirty)leave=true else vm.back()}}
    BackHandler { close() }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val accepted=uris.map{it.toString()}.filterNot{it in selected}.take((imageLimit-keep.size-selected.size).coerceAtLeast(0))
        accepted.forEach{context.contentResolver.takePersistableUriPermission(Uri.parse(it),Intent.FLAG_GRANT_READ_URI_PERMISSION)}
        selected=selected+accepted
        if(accepted.size<uris.size)vm.message="最多选择 $imageLimit 张图片"
    }
    val articlePicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->if(uri!=null)vm.insertImage(uri){url->content+=if(format=="html")"\n<img src=\"${vm.api.mediaUrl(url)}\" alt=\"\">"else"\n![](${vm.api.mediaUrl(url)})"}}
    fun save(asDraft: Boolean=draft) {
        vm.saveEditor(if(article)mapOf("title" to title,"content" to content,"tags" to tags,"format" to format,"draft" to if(asDraft)"1"else"0")else mapOf("content" to content),keep,selected.map{Uri.parse(it)})
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={close()},enabled=!vm.busy){AppIcon("关闭","关闭编辑")}
            Text(editor.title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Button(onClick={save()},enabled=!vm.busy && if(article)title.isNotBlank() && content.isNotBlank() else (content.isNotBlank() || selected.isNotEmpty() || keep.isNotEmpty()) && count<=charLimit,
                colors=ButtonDefaults.buttonColors(containerColor=TwitterBlue),contentPadding=PaddingValues(horizontal=20.dp)) {
                Text(if(article && draft)"保存草稿"else if(editor.initial["id"]!=null)"保存"else"发布")
            }
        }
        if(vm.busy)LinearProgressIndicator(Modifier.fillMaxWidth(),color=TwitterBlue)
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
            item {
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    ProfileAvatar(vm,40)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                        if(article)BasicTextField(title,{title=it},modifier=Modifier.fillMaxWidth(),textStyle=MaterialTheme.typography.headlineSmall.copy(color=MaterialTheme.colorScheme.onSurface),cursorBrush=SolidColor(TwitterBlue),decorationBox={inner->if(title.isEmpty())Text("添加标题",style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);inner()})
                        if(preview)Markdown(content,vm.api.base)else BasicTextField(content,{content=it},modifier=Modifier.fillMaxWidth().heightIn(min=200.dp),
                            textStyle=MaterialTheme.typography.bodyLarge.copy(color=MaterialTheme.colorScheme.onSurface),cursorBrush=SolidColor(TwitterBlue),
                            decorationBox={inner->if(content.isEmpty())Text(if(article)"写下你的文章…"else"有什么新鲜事？",style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant);inner()})
                    }
                }
            }
            if(article)item {
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(tags,{tags=it},label={Text("标签，以逗号分隔")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        FilterChip(format=="md",onClick={format="md"},label={Text("Markdown")})
                        FilterChip(format=="html",onClick={format="html"},label={Text("HTML")})
                        Spacer(Modifier.weight(1f));Text("草稿");Switch(draft,{draft=it})
                    }
                }
            }
            items(editor.images.filter{it["ref"].text() in keep}){image->
                SelectedPhoto(vm.api.mediaUrl(image["url"].text())){keep=keep-image["ref"].text()}
            }
            items(selected,key={it}){uri->SelectedPhoto(uri){selected=selected-uri}}
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
            CompositionLocalProvider(LocalContentColor provides TwitterBlue) {
                IconButton(onClick={if(article)articlePicker.launch("image/*")else picker.launch(arrayOf("image/*"))},enabled=!vm.busy && (article || selected.size+keep.size<imageLimit)){AppIcon("照片","添加图片")}
                if(article)TextButton(onClick={preview=!preview}){Text(if(preview)"编辑"else"预览",color=TwitterBlue)}
            }
            Spacer(Modifier.weight(1f))
            if(!article) {
                Text("${selected.size+keep.size}/$imageLimit 张",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(16.dp))
                Text("$count / $charLimit",color=if(count>charLimit)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelSmall)
            }
        }
    }
    if(leave)AlertDialog(onDismissRequest={leave=false},title={Text("保留这次编辑？")},text={Text(if(newPost)"保存草稿，下次继续写。"else"离开后，未保存的修改将丢失。")},
        confirmButton={TextButton(onClick={leave=false;if(newPost)vm.savePostDraft(content,selected)else save()}){Text(if(newPost)"保存草稿"else"保存")}},
        dismissButton={Row{TextButton(onClick={leave=false}){Text("继续编辑")};TextButton(onClick={leave=false;if(newPost)vm.discardPostDraft();vm.back()}){Text("放弃",color=MaterialTheme.colorScheme.error)}}})
}

@Composable
private fun SelectedPhoto(url: String,onRemove:()->Unit) {
    Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp))) {
        AsyncImage(url,"待发布图片",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        IconButton(onClick=onRemove,modifier=Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color.Black.copy(alpha=.6f),CircleShape)) {
            CompositionLocalProvider(LocalContentColor provides Color.White){AppIcon("关闭","移除图片")}
        }
    }
}
