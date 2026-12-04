package top.mukee.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*

@OptIn(ExperimentalMaterial3Api::class,ExperimentalFoundationApi::class)
@Composable
fun SocialScreen(vm: MukeViewModel,scrollRequest: Int) {
    val listState=rememberLazyListState()
    LaunchedEffect(scrollRequest){if(scrollRequest>0)listState.animateScrollToItem(0)}
    when(vm.screen) {
        "首页","搜索" -> {
            val labels=listOf("动态","文章")
            val pager=rememberPagerState(initialPage=labels.indexOf(vm.tab).coerceAtLeast(0),pageCount={2})
            val scope=rememberCoroutineScope()
            LaunchedEffect(pager.currentPage,vm.busy){if(!vm.busy)vm.changeFeed(labels[pager.currentPage])}
            Column {
                if(vm.screen=="搜索")SearchBar(vm)
                FeedTabs(labels[pager.currentPage],labels){scope.launch{pager.animateScrollToPage(labels.indexOf(it))}}
                HorizontalPager(pager,modifier=Modifier.weight(1f),verticalAlignment=Alignment.Top) { page ->
                    val state=rememberLazyListState()
                    LaunchedEffect(scrollRequest){if(scrollRequest>0)state.animateScrollToItem(0)}
                    if(vm.tab!=labels[page])Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){CircularProgressIndicator(color=TwitterBlue)}
                    else if(vm.screen=="搜索" && !vm.searchSubmitted)LazyColumn(state=state) {
                        item{EmptyState("搜索你的世界","查找动态、文章正文或标签。")}
                        if(vm.searchHistory.isNotEmpty())item{Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){Text("最近搜索",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium);TextButton(onClick={vm.clearSearchHistory()}){Text("清除")}}}
                        items(vm.searchHistory){value->Row(Modifier.fillMaxWidth().clickable{vm.search(value)}.padding(20.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)){AppIcon("搜索");Text(value)}}
                    } else FeedList(vm,state)
                }
            }
        }
        "个人主页" -> PullToRefreshBox(isRefreshing=vm.busy,onRefresh={vm.refresh()}) {
            LazyColumn(state=listState,contentPadding=PaddingValues(bottom=88.dp)) {
                item{ProfileHeader(vm)}
                stickyHeader{Surface{FeedTabs(vm.tab,listOf("动态","文章")){vm.changeFeed(it)}}}
                items(vm.items,key={it["id"].text()}){TimelineRow(vm,it)}
                if(vm.items.isEmpty() && !vm.busy)item{EmptyState("记录你的第一刻","发布的动态和文章会出现在这里。")}
                item{MoreItems(vm)}
            }
        }
        "书签" -> LazyColumn(state=listState,contentPadding=PaddingValues(bottom=88.dp)) {
            item{Text("保存在此设备，随时回来阅读。",Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            if(vm.bookmarks.isEmpty())item{EmptyState("把喜欢的内容留在这里","点击动态或文章下方的书签图标，即可收藏。")}
            items(vm.bookmarks,key={bookmarkKey(it,it["bookmark_kind"].text())}){TimelineRow(vm,it,it["bookmark_kind"].text())}
        }
        "草稿" -> PullToRefreshBox(isRefreshing=vm.busy,onRefresh={vm.refresh()}) {
            LazyColumn(state=listState) {
                if(vm.postDraft.isNotEmpty())item {
                    Column(Modifier.fillMaxWidth().clickable{vm.editPost()}.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("动态草稿 · 此设备",color=TwitterBlue,style=MaterialTheme.typography.labelLarge)
                        Text(vm.postDraft["content"].text().ifBlank{"图片草稿"},maxLines=4)
                        Row {TextButton(onClick={vm.editPost()}){Text("继续编辑")};TextButton(onClick={vm.pendingDelete={vm.discardPostDraft()}}){Text("删除草稿")}}
                    };HorizontalDivider()
                }
                item{Text("文章草稿",Modifier.padding(16.dp),style=MaterialTheme.typography.titleMedium)}
                items(vm.items,key={it["id"].text()}){TimelineRow(vm,it,"article")}
                if(vm.items.isEmpty() && vm.postDraft.isEmpty() && !vm.busy)item{EmptyState("灵感可以稍后继续","保存的动态草稿和文章草稿会显示在这里。")}
                item{MoreItems(vm)}
            }
        }
        "通知" -> {
            var filter by rememberSaveable { mutableStateOf("全部") }
            Column {
                FeedTabs(filter,listOf("全部","评论")){filter=it}
                PullToRefreshBox(isRefreshing=vm.busy,onRefresh={vm.refresh()}) {
                    LazyColumn(state=listState) {
                        val rows=vm.items.filter{filter=="全部" || it["resource"].text()=="comments"}
                        if(rows.isEmpty() && !vm.busy)item{EmptyState("暂时没有通知",if(filter=="评论")"新的评论活动会显示在这里。"else"内容更新和任务进度会显示在这里。")}
                        items(rows,key={it["id"].text()}) { item ->
                            val fresh=(item["id"].text().toLongOrNull()?:0)>vm.readEvent
                            Row(Modifier.fillMaxWidth().background(if(fresh)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background).clickable{vm.openEvent(item)}.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                                CompositionLocalProvider(LocalContentColor provides TwitterBlue){AppIcon(if(item["resource"].text()=="comments")"评论"else"通知")}
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                    Text(eventLabel(item),fontWeight=if(fresh)FontWeight.Bold else FontWeight.Normal)
                                    Text(displayTime(item["created_at"].text()),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                                }
                            };HorizontalDivider()
                        }
                        item{MoreItems(vm)}
                    }
                }
            }
        }
        "插件" -> PullToRefreshBox(isRefreshing=vm.busy,onRefresh={vm.refresh()}) {
            LazyColumn(state=listState) {
                item{Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){Text("内容与订阅",style=MaterialTheme.typography.titleLarge);OutlinedButton(onClick={vm.installPlugin()}){Text("安装插件")}}}
                if(vm.items.isEmpty() && !vm.busy)item{EmptyState("让内容连接起来","安装插件，查看订阅和更多内容。")}
                items(vm.items,key={it["id"].text()}){item ->
                    Row(Modifier.fillMaxWidth().clickable{vm.openPlugin(item)}.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Avatar(item["name"].text(),size=46)
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Text(item["name"].text(),style=MaterialTheme.typography.titleMedium)
                            Text(item["description"].text(),color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if(item["enabled"].text()=="true")"已启用"else"已停用",color=if(item["enabled"].text()=="true")TwitterBlue else MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.labelMedium)
                        }
                        AppIcon("下一页")
                    };HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun SearchBar(vm: MukeViewModel) {
    var text by rememberSaveable(vm.query){mutableStateOf(vm.query)}
    Row(Modifier.padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
        TextField(text,{text=it},modifier=Modifier.weight(1f),placeholder={Text("搜索木刻")},singleLine=true,shape=CircleShape,
            leadingIcon={AppIcon("搜索")},trailingIcon={if(text.isNotEmpty())IconButton(onClick={text="";vm.search("")}){AppIcon("关闭","清除搜索",Modifier.size(18.dp))}},
            colors=TextFieldDefaults.colors(focusedContainerColor=MaterialTheme.colorScheme.surfaceVariant,unfocusedContainerColor=MaterialTheme.colorScheme.surfaceVariant,
                focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent),
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={vm.search(text)}))
        TextButton(onClick={vm.search(text)}){Text("搜索")}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedList(vm: MukeViewModel,state: LazyListState) {
    PullToRefreshBox(isRefreshing=vm.busy,onRefresh={vm.refresh()},modifier=Modifier.fillMaxSize()) {
        LazyColumn(state=state,modifier=Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=88.dp)) {
            if(vm.screen=="搜索" && vm.searchSubmitted)item{Text("${vm.total} 条结果",Modifier.padding(16.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}
            if(vm.items.isEmpty() && !vm.busy)item{EmptyState(if(vm.screen=="搜索")"没有找到相关内容"else"故事，从这一刻开始",if(vm.screen=="搜索")"试试其他关键词。"else"点击右下角，分享你的第一条动态。")}
            items(vm.items,key={it["id"].text()}){TimelineRow(vm,it)}
            item{MoreItems(vm)}
        }
    }
}

@Composable
private fun MoreItems(vm: MukeViewModel) {
    val cursor=vm.nextCursor
    var attempted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cursor,vm.busy) { if(cursor!=null && !vm.busy && attempted!=cursor){attempted=cursor;vm.more()} }
    if(cursor!=null)Box(Modifier.fillMaxWidth().padding(12.dp),contentAlignment=Alignment.Center) {
        if(vm.busy)CircularProgressIndicator(Modifier.size(24.dp),color=TwitterBlue,strokeWidth=2.dp)
        else TextButton(onClick={vm.more()}){Text("加载更多")}
    }
}
