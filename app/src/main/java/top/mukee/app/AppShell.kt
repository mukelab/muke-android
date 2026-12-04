package top.mukee.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import top.mukee.app.generated.ApiContract

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MukeApp(vm: MukeViewModel) {
    val backDispatcher=androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val snackbar=remember { SnackbarHostState() }
    val drawer=rememberDrawerState(DrawerValue.Closed)
    val scope=rememberCoroutineScope()
    val savedPages=rememberSaveableStateHolder()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var scrollRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(vm.signedIn,lifecycle) { if(vm.signedIn)lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){vm.watchChanges()} }
    LaunchedEffect(vm.error,vm.message) {
        val text=vm.error.ifEmpty{vm.message}
        if(text.isNotEmpty()){snackbar.showSnackbar(text);if(vm.error==text)vm.error="";if(vm.message==text)vm.message=""}
    }
    val nested=vm.editor!=null || vm.detail!=null || vm.plugin!=null || vm.manageSection.isNotEmpty() || vm.revisions!=null || vm.logText!=null
    val secondary=vm.screen in listOf("个人主页","书签","草稿","设置")
    val composing=vm.editor?.operation in listOf(ApiContract.savePosts,ApiContract.saveArticles)
    BackHandler(drawer.isOpen || nested || secondary) { if(drawer.isOpen)scope.launch{drawer.close()}else vm.back() }
    ModalNavigationDrawer(drawerState=drawer,gesturesEnabled=vm.signedIn && !nested,drawerContent={
        ModalDrawerSheet(Modifier.width(300.dp),drawerContainerColor=MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    ProfileAvatar(vm,48)
                    IconButton(onClick={scope.launch{drawer.close()}}){AppIcon("关闭","关闭侧栏")}
                }
                val profile=vm.state["profile"] as? JsonObject
                Text(profile?.get("name").text(),style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(top=14.dp))
                Text("@${profile?.get("handle").text()}",color=MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                listOf("个人主页","书签","草稿","插件","设置").forEach { destination ->
                    Row(Modifier.fillMaxWidth().clickable{scope.launch{drawer.close()};vm.navigate(destination)}.padding(vertical=18.dp),horizontalArrangement=Arrangement.spacedBy(20.dp),verticalAlignment=Alignment.CenterVertically) {
                        AppIcon(destination);Text(destination,style=MaterialTheme.typography.titleLarge)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical=16.dp))
                Text("木刻",fontWeight=FontWeight.Bold,color=TwitterBlue)
                Text(vm.api.base,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(top=8.dp))
            }
        }
    }) {
        Scaffold(snackbarHost={SnackbarHost(snackbar)},containerColor=MaterialTheme.colorScheme.background,
            topBar={if(vm.signedIn && !composing)Column {
                TopAppBar(title={
                    Text(vm.editor?.title ?: when {
                        vm.revisionPreview!=null->"版本预览"
                        vm.revisions!=null->"历史版本"
                        vm.logText!=null->vm.logTitle
                        vm.detail!=null->if(vm.detailKind=="article")"文章"else"动态"
                        vm.plugin!=null->vm.plugin?.get("name").text()
                        vm.manageSection.isNotEmpty()->vm.manageSection
                        vm.screen=="首页"->"木刻"
                        else->vm.screen
                    },fontWeight=FontWeight.Bold,color=if(vm.screen=="首页" && !nested)TwitterBlue else MaterialTheme.colorScheme.onSurface)
                },navigationIcon={
                    if(nested || secondary)IconButton(onClick={backDispatcher?.onBackPressed()},enabled=!vm.busy){AppIcon("返回","返回")}
                    else IconButton(onClick={scope.launch{drawer.open()}},modifier=Modifier.semantics{contentDescription="打开侧栏"}){ProfileAvatar(vm,32)}
                },actions={
                    if(vm.screen=="通知" && !nested)IconButton(onClick={vm.markNotificationsRead()}){AppIcon("勾选","全部标为已读")}
                    else if(nested || vm.screen=="设置")IconButton(onClick={vm.refresh()},enabled=!vm.busy && vm.editor==null){AppIcon("刷新","刷新")}
                },colors=TopAppBarDefaults.topAppBarColors(containerColor=MaterialTheme.colorScheme.background),windowInsets=WindowInsets.statusBars)
                HorizontalDivider()
            }},
            floatingActionButton={if(vm.signedIn && !nested && vm.screen in listOf("首页","搜索","个人主页","书签"))FloatingActionButton(
                onClick={if(vm.tab=="文章")vm.editArticle()else vm.editPost()},shape=CircleShape,containerColor=TwitterBlue,contentColor=Color.White,
                modifier=Modifier.size(56.dp)) { AppIcon("撰写",if(vm.tab=="文章")"写文章"else"发布动态") }},
            bottomBar={if(vm.signedIn && !nested && !secondary)Column {
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().navigationBarsPadding().height(56.dp),verticalAlignment=Alignment.CenterVertically) {
                    listOf("首页","搜索","通知","插件").forEach { destination ->
                        val selected=vm.screen==destination
                        Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                            IconButton(onClick={if(selected)scrollRequest++ else vm.navigate(destination)}) {
                                BadgedBox(badge={if(destination=="通知" && vm.unread)Badge(containerColor=TwitterBlue)}) {
                                    AppIcon(destination,destination,Modifier.size(26.dp),selected)
                                }
                            }
                        }
                    }
                }
            }}
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
                if(vm.busy && !composing)LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),color=TwitterBlue)
                if(vm.liveStatus.isNotEmpty() && vm.signedIn && !nested && vm.screen=="首页")TextButton(onClick={vm.refresh()},modifier=Modifier.fillMaxWidth()){Text(vm.liveStatus,color=TwitterBlue)}
                when {
                    !vm.signedIn->Login(vm)
                    composing->Composer(vm,vm.editor!!)
                    vm.editor!=null->EditorForm(vm,vm.editor!!)
                    vm.logText!=null->LazyColumn(contentPadding=PaddingValues(16.dp)){item{androidx.compose.foundation.text.selection.SelectionContainer{Text(vm.logText!!)}}}
                    vm.revisions!=null->RevisionList(vm)
                    vm.detail!=null->Detail(vm,vm.detail!!)
                    vm.plugin!=null->Plugin(vm)
                    vm.manageSection=="部署"->Deployment(vm)
                    vm.manageSection=="备份与恢复"->BackupScreen(vm)
                    vm.manageSection=="推送"->LazyColumn(contentPadding=PaddingValues(20.dp)){item{PushSettings(vm)}}
                    vm.screen=="设置" && vm.manageSection.isEmpty()->Management(vm)
                    vm.screen=="设置"->ManagementCollection(vm)
                    else->savedPages.SaveableStateProvider(vm.screen) { SocialScreen(vm,scrollRequest) }
                }
            }
        }
    }
    if(vm.previewImage!=null)MediaViewer(vm)
    vm.pendingDelete?.let { action ->
        fun dismiss(){vm.pendingDelete=null;vm.confirmationMessage="确认执行这项操作？删除后无法撤销。"}
        AlertDialog(onDismissRequest={dismiss()},title={Text("确认操作")},text={Text(vm.confirmationMessage)},
            confirmButton={TextButton(onClick={dismiss();action()}){Text("确认",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={dismiss()}){Text("取消")}})
    }
}
