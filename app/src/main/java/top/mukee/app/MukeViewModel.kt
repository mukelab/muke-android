package top.mukee.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import top.mukee.app.generated.ApiContract
import top.mukee.app.generated.Operation

class Field(val key: String, val title: String, val type: String = "text", val required: Boolean = false, val choices: List<String> = emptyList(), val labels: Map<String,String> = emptyMap(), val valueType:String = "")
data class Editor(val title: String, val fields: List<Field>, val operation: Operation, val initial: JsonObject = JsonObject(emptyMap()), val fixed: JsonObject = JsonObject(emptyMap()), val params: Map<String,String> = emptyMap(), val images: List<JsonObject> = emptyList(), val photos: Boolean = false)

class MukeViewModel(application: Application) : AndroidViewModel(application) {
    val api = (application as MukeApplication).api
    var signedIn by mutableStateOf(api.authenticated)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf("")
    var message by mutableStateOf("")
    var tab by mutableStateOf("动态")
    var state by mutableStateOf(JsonObject(emptyMap()))
    var items by mutableStateOf<List<JsonObject>>(emptyList())
    var detail by mutableStateOf<JsonObject?>(null)
    var detailKind by mutableStateOf("post")
    var comments by mutableStateOf<List<JsonObject>>(emptyList())
    var editor by mutableStateOf<Editor?>(null)
    var plugin by mutableStateOf<JsonObject?>(null)
    var nativePages by mutableStateOf<List<JsonObject>>(emptyList())
    var nativePage by mutableStateOf<JsonObject?>(null)
    var modelChoices by mutableStateOf<List<JsonObject>>(emptyList())
    var pluginData by mutableStateOf(JsonObject(emptyMap()))
    var nextCursor by mutableStateOf<String?>(null)
    var previewImage by mutableStateOf<String?>(null)
    var gallery by mutableStateOf<List<String>>(emptyList())
    var screen by mutableStateOf("首页")
    var searchSubmitted by mutableStateOf(false)
    var total by mutableIntStateOf(0)
    var liked by mutableStateOf<Set<String>>(emptySet())
    var bookmarks by mutableStateOf<List<JsonObject>>(emptyList())
    var searchHistory by mutableStateOf<List<String>>(emptyList())
    var unread by mutableStateOf(false)
    var readEvent by mutableLongStateOf(0L)
    var postDraft by mutableStateOf(JsonObject(emptyMap()))
    private var local: ClientStore? = null
    private fun loadLocal() {
        local=ClientStore(getApplication(),api.base)
        bookmarks=local!!.bookmarks;searchHistory=local!!.searches;postDraft=local!!.draft;readEvent=local!!.readEvent
    }
    fun navigate(destination: String) {
        if(busy)return
        screen=destination;drafts=destination=="草稿";searchSubmitted=false
        select(when(destination){"通知"->"消息";"插件"->"插件";"设置"->"管理";"草稿"->"文章";else->"动态"})
    }
    fun changeFeed(value: String) {
        if(busy || tab==value)return
        tab=value;items=emptyList();nextCursor=null;run{load()}
    }
    fun search(value: String) {
        if(busy)return
        query=value.trim().take(200);searchSubmitted=query.isNotBlank()
        if(searchSubmitted){searchHistory=(listOf(query)+searchHistory).distinct().take(8);local?.searches=searchHistory}
        items=emptyList();nextCursor=null;run{load()}
    }
    fun clearSearchHistory(){searchHistory=emptyList();local?.searches=emptyList()}
    fun showGallery(urls: List<String>, selected: String){gallery=urls;previewImage=selected}
    fun bookmark(item: JsonObject,kind: String) {
        bookmarks=updateBookmarks(bookmarks,item,kind);local?.bookmarks=bookmarks
    }
    fun isBookmarked(item: JsonObject,kind: String)=bookmarks.any{bookmarkKey(it,it["bookmark_kind"].text())==bookmarkKey(item,kind)}
    fun savePostDraft(content: String,photos: List<String>) {
        postDraft=payload("content" to JsonPrimitive(content),"photos" to JsonArray(photos.map{JsonPrimitive(it)}))
        local?.draft=postDraft;editor=null;message="草稿已保存在此设备"
    }
    fun discardPostDraft(){postDraft=JsonObject(emptyMap());local?.draft=postDraft}
    fun markNotificationsRead(){readEvent=items.maxOfOrNull{it["id"].text().toLongOrNull()?:0}?:readEvent;local?.readEvent=readEvent;unread=false}
    fun like(item: JsonObject)=run {
        val result=api.call(ApiContract.setPostLike,mapOf("id" to item["id"].text()),payload("token" to JsonPrimitive(local!!.visitor),"liked" to JsonPrimitive(item["id"].text() !in liked)))
        val id=item["id"].text()
        liked=if(result["liked"].text()=="true")liked+id else liked-id
        val updated=JsonObject(item+mapOf("like_count" to result.getValue("count")))
        if(tab=="动态")items=items.map{if(it["id"].text()==id)updated else it}
        if(detailKind=="post" && detail?.get("id").text()==id)detail=updated
        bookmarks=bookmarks.map{if(it["bookmark_kind"].text()=="post" && it["id"].text()==id)JsonObject(updated+mapOf("bookmark_kind" to JsonPrimitive("post")))else it}
        local?.bookmarks=bookmarks
    }

    var drafts by mutableStateOf(false)
    var liveStatus by mutableStateOf("")
    var query by mutableStateOf("")
    var manageSection by mutableStateOf("")
    var confirmationMessage by mutableStateOf("确认执行这项操作？删除后无法撤销。")
    var pendingDelete by mutableStateOf<(() -> Unit)?>(null)

    init { if (signedIn) run { state = api.call(ApiContract.getState); loadLocal(); load() } }
    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""
        viewModelScope.launch {
            try { block() } catch (exception: Exception) { if (exception is kotlinx.coroutines.CancellationException) throw exception; error = exception.message ?: "操作失败"; signedIn = api.authenticated }
            finally { busy = false }
        }
    }
    fun login(server: String, user: String, password: String) = run {
        api.login(server,user,password); state = api.call(ApiContract.getState); loadLocal();screen="首页";tab="动态";drafts=false;searchSubmitted=false;query="";manageSection="";detail=null;editor=null;plugin=null;revisions=null;revisionPreview=null;logText=null;items=emptyList();nextCursor=null;signedIn=true;load()
    }
    fun logout() = run { val device=api.tokens?.device_id;api.logout();device?.let{PushConnection.clear(getApplication(),it)}; signedIn=false; items=emptyList();detail=null;editor=null;plugin=null;state=JsonObject(emptyMap());local=null;bookmarks=emptyList();liked=emptySet();query="";nextCursor=null;screen="首页";tab="动态";drafts=false;manageSection="";revisions=null;logText=null;unread=false }
    fun select(value: String) { if (busy) return;revisions=null;revisionPreview=null;logText=null; tab=value;detail=null;plugin=null;editor=null;manageSection="";query="";items=emptyList();nextCursor=null;run { load() } }
    suspend fun load(append: Boolean = false) {
        if(screen=="书签" || (screen=="搜索" && !searchSubmitted)){items=emptyList();nextCursor=null;return}

        val operation = when(tab) { "动态"->ApiContract.listPosts;"文章"->ApiContract.listArticles;"插件"->ApiContract.listPlugins;"消息"->ApiContract.events;else->when(manageSection){"评论"->ApiContract.listModeration;"任务"->ApiContract.listTasks;"设备"->ApiContract.listDevices;"模型"->ApiContract.listModels;else->null} }
        if(operation == null){state=api.call(ApiContract.getState);return}
        val params = mutableMapOf<String,String>()
        if(query.isNotBlank())params["q"]=query
        if(operation==ApiContract.listModeration)params["status"]=commentFilter
        if(tab=="文章" && drafts)params["draft"]="1"
        if(append && nextCursor!=null)params[if(tab=="消息")"before" else "cursor"]=nextCursor!!
        if(tab=="消息" && !append)params["before"]="0"
        val response=api.call(operation,params)
        if(operation==ApiContract.listTasks)taskData=response
        val key=when(operation){ApiContract.listPosts->"posts";ApiContract.listArticles->"articles";ApiContract.listPlugins->"plugins";ApiContract.events->"events";ApiContract.listModeration->"comments";ApiContract.listTasks->"jobs";ApiContract.listDevices->"devices";else->"profiles"}
        val received=response.rows(key)
        total=response["total"].text().toIntOrNull()?:received.size
        if(operation==ApiContract.events)unread=(if(append)items+received else received).any{(it["id"].text().toLongOrNull()?:0)>readEvent}
        items=if(append)(items+received).distinctBy { it["id"].text() }else received
        nextCursor=if(tab=="消息" && received.size<100)null else response["next_cursor"].text().ifEmpty { null }
        if(operation==ApiContract.listPosts && !append) {
            val responseLikes=api.call(ApiContract.listLikes,mapOf("token" to local!!.visitor))
            liked=(responseLikes["liked"] as? JsonArray).orEmpty().map{it.text()}.toSet()
        }
    }
    fun openEvent(item:JsonObject) {
        if(busy)return
        if(item["operation"].text()=="delete"){message="这条内容已删除";return}
        when(item["resource"].text()) {
            "posts","articles" -> openPost(payload("id" to JsonPrimitive(item["resource_id"].text())),if(item["resource"].text()=="posts")"post" else "article")
            "tasks","comments" -> manage(if(item["resource"].text()=="tasks")"任务" else "评论")
            "plugins" -> navigate("插件")
        }
    }
    fun more()=run { load(true) }
    fun refresh()=run { if(local==null){state=api.call(ApiContract.getState);loadLocal()};liveStatus=""; if(manageSection=="部署"){deploymentStatus=api.call(ApiContract.getDeployment);return@run};if(plugin!=null)reloadPlugin()else if(detail!=null)loadDetail(detail!!,detailKind)else load() }
    fun openPost(item: JsonObject, kind: String)=run { loadDetail(item,kind) }
    private suspend fun loadDetail(item: JsonObject,kind: String) {
        val result=api.call(if(kind=="post")ApiContract.getPost else ApiContract.getArticle,mapOf("id" to item["id"].text()))
        val selected=if(kind=="post")result.rows("posts").firstOrNull()else result["article"] as? JsonObject
        require(selected!=null){"内容不存在"}
        val replies=api.call(ApiContract.listComments,mapOf("kind" to kind,"target" to item["id"].text())).rows("comments")
        detailKind=kind;detail=selected;comments=replies
    }
    fun comment(content: String,replyTo: String="",onSent:()->Unit={})=run {
        val profile=state["profile"] as? JsonObject
        api.call(ApiContract.createComment,body=payload("kind" to JsonPrimitive(detailKind),"target" to detail!!["id"]!!,"author" to JsonPrimitive(profile?.get("name").text().ifEmpty{"管理员"}),"content" to JsonPrimitive(content),"reply_to" to JsonPrimitive(replyTo.toLongOrNull()?:0)))
        onSent();loadDetail(detail!!,detailKind);message=if((state["options"] as? JsonObject)?.get("comment_moderation").text()=="pre")"评论已提交，等待审核" else "评论已发表"
    }
    fun editPost(item: JsonObject?=null) {
        if(busy)return
        editor=Editor(if(item==null)"发布动态" else "编辑动态",listOf(Field("content","内容","multiline")),ApiContract.savePost,item?:JsonObject(emptyMap()),payload("id" to (item?.get("id")?:JsonPrimitive(0))),images=item?.rows("images").orEmpty(),photos=true)
    }
    fun editArticle(item: JsonObject?=null) {
        if(busy)return
        editor=Editor(if(item==null)"写文章" else "编辑文章",listOf(Field("title","标题",required=true),Field("content","正文","multiline",true),Field("format","格式","select",choices=listOf("md","html")),Field("tags","标签"),Field("draft","草稿","boolean")),ApiContract.saveArticle,item?:payload("format" to JsonPrimitive("md"),"draft" to JsonPrimitive(1)),if(item==null)JsonObject(emptyMap())else payload("id" to item.getValue("id")))
    }
    fun deleteItem(item: JsonObject,kind: String) { pendingDelete={run {
        api.call(if(kind=="post")ApiContract.deletePost else ApiContract.deleteArticle,mapOf("id" to item["id"].text()))
        if(detail?.get("id").text()==item["id"].text() && detailKind==kind)detail=null
        items=items.filterNot{it["id"]==item["id"]}
        bookmarks=bookmarks.filterNot{bookmarkKey(it,it["bookmark_kind"].text())==bookmarkKey(item,kind)};local?.bookmarks=bookmarks
        load();message="已删除"
    }} }
    fun pinItem(item: JsonObject)=run {
        val pinned=if(item["pinned"].text()=="1")0 else 1
        api.call(ApiContract.updatePost,mapOf("id" to item["id"].text()),payload("pinned" to JsonPrimitive(pinned)))
        if(detail!=null)loadDetail(item,"post")
        load();message=if(pinned==1)"已置顶"else"已取消置顶"
    }
    fun manage(section: String){if(busy)return;screen="设置";tab="管理";manageSection=section;items=emptyList();nextCursor=null;run{load()}}
    fun moderate(item:JsonObject,action:String)=run{api.call(ApiContract.updateComment,mapOf("id" to item["id"].text()),payload("op" to JsonPrimitive(action)));load()}
    fun cancelTask(item:JsonObject)=run{api.call(ApiContract.cancelTask,mapOf("id" to item["id"].text()));load()}
    fun revoke(item:JsonObject){pendingDelete={run{api.call(ApiContract.revokeDevice,mapOf("deviceId" to item["id"].text()));if(item["id"].text()==api.tokens?.device_id){api.tokens?.device_id?.let{PushConnection.clear(getApplication(),it)};api.clearSession();signedIn=false}else load()}}}
    fun deploy()=run{val result=api.call(ApiContract.createDeployment);message="部署任务 #${result["task_id"].text()} 已排队"}
    fun syncComments()=run{val result=api.call(ApiContract.syncComments);message="评论同步任务 #${result["task_id"].text()} 已排队，可在任务页查看进度；完成后部署生效"}
    fun export()=run{val result=api.call(ApiContract.createExport);message="导出任务 #${result["task_id"].text()} 已排队"}
    fun profile(){if(busy)return;editor=Editor("个人资料",listOf(Field("cover_badge","封面角标"),Field("name","名称",required=true),Field("handle","用户名",required=true),Field("bio","介绍","multiline",true)),ApiContract.profile,JsonObject((state["profile"] as? JsonObject).orEmpty()+mapOf("cover_badge" to ((state["options"] as? JsonObject)?.get("cover_badge")?:JsonPrimitive("")))))}
    fun password(){editor=Editor("修改密码",listOf(Field("current","当前密码","password",true),Field("next","新密码（至少 10 位）","password",true)),ApiContract.changePassword)}
    fun settings(){
        val options=state["options"] as? JsonObject?:return
        val groups=wireJson.parseToJsonElement(top.mukee.app.generated.settingsJson).jsonArray
        val fields=groups.flatMap { group -> group.jsonArray[1].jsonArray.map { entry ->
            val row=entry.jsonArray
            val choices=(row.getOrNull(4) as? JsonArray)?.associate { it.jsonArray[0].text() to it.jsonArray[1].text() }.orEmpty()
            Field(row[0].text(),row[1].text(),row[2].text(),choices=choices.keys.toList(),labels=choices)
        } }
        editor=Editor("站点设置",fields,ApiContract.settings,options)
    }
    fun openPlugin(item:JsonObject)=run{
        plugin=item
        modelChoices=api.call(ApiContract.listModels).rows("profiles")
        val descriptor=api.call(ApiContract.getPluginNative,mapOf("pluginId" to item["id"].text()))
        val native=descriptor["native"] as? JsonObject
        nativePages=if(native?.get("version").text()=="1")native!!.rows("pages")else emptyList()
        nativePage=nativePages.firstOrNull();if(item["enabled"].text()=="true")loadPluginData()else pluginData=JsonObject(emptyMap())
    }
    private suspend fun loadPluginData(){pluginData=api.call(ApiContract.getPluginData,mapOf("pluginId" to plugin!!["id"].text()))["data"] as? JsonObject?:JsonObject(emptyMap())}
    fun morePlugin()=run {
        val page=nativePage?:return@run
        val cursor=pluginData["next_cursor"].text().ifEmpty{return@run}
        val response=api.call(ApiContract.getPluginData,mapOf("pluginId" to plugin!!["id"].text(),"cursor" to cursor))["data"] as JsonObject
        val collection=page["collection"].text()
        val rows=(pluginData.rows(collection)+response.rows(collection)).distinctBy{it["id"].text()}
        pluginData=JsonObject(pluginData+mapOf(collection to JsonArray(rows),"next_cursor" to (response["next_cursor"]?:JsonNull)))
    }
    private suspend fun reloadPlugin() {
        val id=plugin?.get("id").text()
        plugin=api.call(ApiContract.listPlugins).rows("plugins").firstOrNull{it["id"].text()==id}
        if(plugin?.get("enabled").text()=="true")loadPluginData()else pluginData=JsonObject(emptyMap())
    }
    fun togglePlugin()=run {
        val selected=plugin?:return@run
        api.call(ApiContract.savePlugin,mapOf("pluginId" to selected["id"].text()),payload("enabled" to JsonPrimitive(if(selected["enabled"].text()=="true")0 else 1)))
        reloadPlugin()
    }
    fun removePlugin(){val selected=plugin?:return;pendingDelete={run{api.call(ApiContract.removePlugin,mapOf("pluginId" to selected["id"].text()));plugin=null;load()}}}
    fun installPlugin(){editor=Editor("安装插件",listOf(Field("source_kind","来源类型","select",choices=listOf("github","local"),labels=mapOf("github" to "GitHub 仓库","local" to "服务器目录")),Field("source","仓库地址或目录",required=true),Field("path","仓库内插件目录")),ApiContract.installPlugin,payload("source_kind" to JsonPrimitive("github")))}
    fun editModel(item:JsonObject?=null){editor=Editor("模型配置",listOf(Field("name","名称",required=true),Field("protocol","协议","select",choices=listOf("responses","chat_completions","anthropic")),Field("base_url","接口基础地址",required=true),Field("model","模型名称",required=true),Field("api_key","API Key（留空保留）","password"),Field("max_tokens","输出上限","number",true)),ApiContract.saveModel,item?:payload("protocol" to JsonPrimitive("responses"),"base_url" to JsonPrimitive("https://api.openai.com/v1"),"max_tokens" to JsonPrimitive(2048)),fixed=if(item==null)JsonObject(emptyMap())else payload("id" to item.getValue("id")))}
    fun pluginSettings(){
        val selected=plugin?:return
        val fields=selected.rows("fields")
        editor=Editor("插件配置",fields.map{
            val options=when(val raw=it["options"]){is JsonObject->raw.mapValues{entry->entry.value.text()};is JsonArray->raw.mapIndexed{index,label->index.toString() to label.text()}.toMap();else->emptyMap()}
            Field(it["key"].text(),it["label"].text(),when(it["type"].text()){ "number"->"number";"password"->"password";"checkbox","boolean"->"boolean";"select"->"select";else->"text"},choices=options.keys.toList(),labels=options)
        },ApiContract.savePlugin,JsonObject(fields.associate{it["key"].text() to (it["value"]?:JsonPrimitive(""))}),params=mapOf("pluginId" to selected["id"].text()))
    }
    fun syncPlugin(all:Boolean=false)=run{val result=api.call(ApiContract.syncPlugin,mapOf("pluginId" to plugin!!["id"].text()),payload("all" to JsonPrimitive(if(all)1 else 0)));message="检查任务 #${result["task_id"].text()} 已排队"}
    fun pluginAction(action:JsonObject,item:JsonObject=JsonObject(emptyMap())) {
        val values=(action["values"] as? JsonObject)?.toMutableMap()?:mutableMapOf()
        (action["bindings"] as? JsonObject)?.forEach{(key,path)->values[key]=resolve(item,path.text()).firstOrNull()?:JsonNull}
        val initial=mutableMapOf<String,JsonElement>()
        (action["initial_bindings"] as? JsonObject)?.forEach{(key,path)->resolve(item,path.text()).firstOrNull()?.let{initial[key]=it}}
        (action["data_bindings"] as? JsonObject)?.forEach{(key,path)->resolve(pluginData,path.text()).firstOrNull()?.let{initial[key]=it}}
        val fields=action.rows("fields").map { field ->
            val key=field["key"].text()
            field["default"]?.let{initial.putIfAbsent(key,it)}
            val labels=if(field["choices_source"].text()=="models")modelChoices.associate{it["id"].text() to (it["name"].text()+" · "+it["model"].text())}else(field["labels"] as? JsonObject)?.mapValues{it.value.text()}.orEmpty()
            val choices=if(field["choices_source"].text()=="models")labels.keys.toList()else(field["choices"] as? JsonArray)?.map{it.text()}.orEmpty()
            Field(key,field["title"].text(),field["type"].text().ifEmpty{"text"},field["required"].text()=="true",choices,labels,field["value_type"].text())
        }
        val operation=if(action["target"].text()=="sync")ApiContract.syncPlugin else ApiContract.pluginAction
        val perform:()->Unit={
            if(fields.isEmpty() && action["upload"].text()!="true")run {
                val body=if(operation==ApiContract.syncPlugin)payload("params" to JsonObject(values))else JsonObject(values)
                val result=api.call(operation,mapOf("pluginId" to plugin!!["id"].text()),body)
                loadPluginData()
                message=if(operation==ApiContract.syncPlugin)"任务 #${result["task_id"].text()} 已排队" else "操作完成"
            } else editor=Editor(action["title"].text(),fields,operation,initial=JsonObject(initial),fixed=JsonObject(values),params=mapOf("pluginId" to plugin!!["id"].text()),photos=action["upload"].text()=="true")
        }
        if(action["confirm"].text()=="true")pendingDelete=perform else perform()
    }
    fun saveEditor(values:Map<String,String>,keep:List<String>,uris:List<Uri>)=run {
        val form=editor?:return@run
        val fields=form.fields.associate{field->
            val text=values[field.key].orEmpty()
            require(!field.required || text.isNotBlank()){ "请填写${field.title}" }
            field.key to when(if(field.valueType=="integer")"number"else field.type){"number"->JsonPrimitive(text.toLongOrNull()?:throw IllegalArgumentException("${field.title}必须为整数"));"boolean"->if(form.operation in listOf(ApiContract.pluginAction,ApiContract.syncPlugin))JsonPrimitive(text=="true"||text=="1")else JsonPrimitive(if(text=="true"||text=="1")1 else 0);else->JsonPrimitive(text)}
        }
        var body=JsonObject(fields+form.fixed)
        if(form.operation==ApiContract.syncPlugin)body=payload("params" to body)
        if(form.operation==ApiContract.savePlugin)body=payload("values" to body)
        if(form.operation==ApiContract.savePost)body=JsonObject(body+mapOf("keep" to JsonArray(keep.map{JsonPrimitive(it)})))
        val files=uris.mapIndexed{index,uri->"photo-$index" to readFile(uri,uploadLimit())}
        if(form.operation==ApiContract.pluginAction && form.photos)body=JsonObject(body+mapOf("count" to JsonPrimitive(files.size)))
        api.call(form.operation,form.params,body,files)
        if(form.operation==ApiContract.savePost && form.fixed["id"].text()=="0")discardPostDraft()
        editor=null;message="已保存"
        if(form.operation==ApiContract.changePassword){api.tokens?.device_id?.let{PushConnection.clear(getApplication(),it)};api.clearSession();signedIn=false;return@run}
        state=api.call(ApiContract.getState)
        if(plugin!=null)reloadPlugin()else if(detail!=null)loadDetail(detail!!,detailKind)else load()
    }
    suspend fun watchChanges() {
        val device=api.tokens?.device_id ?: return
        val prefs=getApplication<Application>().getSharedPreferences("event-cursors",0)
        val cursorKey=api.base+"/"+device
        var after=prefs.getString(cursorKey,null)
        if(after==null){
            try { after=api.call(ApiContract.events,mapOf("before" to "0")).rows("events").firstOrNull()?.get("id").text().ifEmpty{"0"};unread=(after.toLongOrNull()?:0)>readEvent }
            catch(error:Exception){if(error is kotlinx.coroutines.CancellationException)throw error;after="0"}
        }
        unread=(after?.toLongOrNull()?:0)>readEvent
        var initialized=true
        while(api.authenticated) {
            try {
                val response=api.call(ApiContract.events,mapOf("after" to (after?:"0")))
                val rows=response.rows("events")
                if(initialized && rows.isNotEmpty()) {
                    liveStatus="有新的内容，点击刷新"
                    unread=rows.any{(it["id"].text().toLongOrNull()?:0)>readEvent} || unread
                    if(tab=="消息" && !busy && screen=="通知") { items=(rows.reversed()+items).distinctBy{it["id"].text()} }
                }
                if(response["reset"].text()=="true")liveStatus="离线期间有历史消息过期，请刷新内容"
                after=response["next_cursor"].text()
                prefs.edit().putString(cursorKey,after).apply()
                if(rows.size==100)continue
                initialized=true
            } catch(exception:Exception) {
                if(exception is kotlinx.coroutines.CancellationException)throw exception
                liveStatus="实时连接暂不可用，将自动重试"
                signedIn=api.authenticated
            }
            kotlinx.coroutines.delay(5000)
        }
    }
    var taskData by mutableStateOf(JsonObject(emptyMap()))
    var logTitle by mutableStateOf("")
    var logText by mutableStateOf<String?>(null)
    var revisions by mutableStateOf<List<JsonObject>?>(null)
    var revisionPreview by mutableStateOf<JsonObject?>(null)
    var revisionCursor: String? = null
    var commentFilter by mutableStateOf("all")
    var deploymentStatus by mutableStateOf(JsonObject(emptyMap()))

    fun taskLog(item: JsonObject) = run {
        logTitle = "任务 #${item["id"].text()}"
        logText = api.call(ApiContract.getTaskLog, mapOf("id" to item["id"].text()))["output"].text().ifEmpty { "暂无日志" }
    }
    fun modelTest(item: JsonObject) = run {
        val result = api.call(ApiContract.testModel, body=payload("id" to item.getValue("id")))
        message = "连通成功 · ${result["ms"].text()} ms ${result["text"].text().take(80)}"
    }
    fun deleteModel(item: JsonObject) {
        pendingDelete = { run { api.call(ApiContract.deleteModel,mapOf("id" to item["id"].text()));load() } }
    }
    fun backupSettings() = run {
        taskData=api.call(ApiContract.listTasks)
        editor=Editor("定期备份",listOf(Field("enabled","启用定期备份","boolean"),Field("interval_hours","备份间隔（小时）","number",true),Field("keep","保留份数","number",true)),ApiContract.backupSettings,taskData["backup"] as? JsonObject ?: JsonObject(emptyMap()))
    }
    fun deploymentSettings() {
        editor=Editor("Netlify 配置",listOf(Field("site","站点 ID",required=true),Field("token","访问令牌（留空保留）","password")),ApiContract.deploymentSettings,state["netlify"] as? JsonObject ?: JsonObject(emptyMap()))
    }
    fun autoDeploymentSettings() {
        editor=Editor("自动部署",listOf(Field("auto_deploy","启用自动部署","boolean"),Field("auto_deploy_debounce","静默等待（分钟）","number",true)),ApiContract.settings,state["netlify"] as? JsonObject ?: JsonObject(emptyMap()))
    }
    fun deployment() = run { deploymentStatus=api.call(ApiContract.getDeployment);manageSection="部署" }
    fun cancelDeployment()=run {api.call(ApiContract.cancelDeployment);deploymentStatus=api.call(ApiContract.getDeployment);message="已请求取消部署"}
    fun commentSettings() {
        val fields=listOf(
            Field("comment_provider","评论系统","select",choices=listOf("","off","giscus","waline","twikoo","custom"),labels=mapOf("" to "自带评论","off" to "关闭评论","custom" to "自定义页面")),
            Field("comment_moderation","审核策略","select",choices=listOf("","pre"),labels=mapOf("" to "先发后审","pre" to "先审后发")),
            Field("comment_scope","评论范围","select",choices=listOf("","article"),labels=mapOf("" to "动态和文章","article" to "仅文章")),
            Field("comment_rate_seconds","评论间隔（秒）","number",true),
            Field("giscus_repo","GitHub 仓库"),Field("giscus_repo_id","仓库 ID"),Field("giscus_category_id","分类 ID"),
            Field("comment_embed_url","外部评论地址"),Field("smtp_host","SMTP 服务器"),Field("smtp_port","SMTP 端口","number",true),Field("smtp_user","SMTP 账号"),Field("smtp_pass","SMTP 授权码（留空保留）","password"),Field("notify_email","通知邮箱"),Field("akismet_key","Akismet Key","password")
        )
        val values=(state["options"] as? JsonObject).orEmpty()+(state["comment_settings"] as? JsonObject).orEmpty()
        editor=Editor("评论设置",fields,ApiContract.settings,JsonObject(values))
    }
    fun showRevisions(append:Boolean=false)=run {
        val params=mutableMapOf("id" to detail!!["id"].text())
        if(append && revisionCursor!=null)params["cursor"]=revisionCursor!!
        val result=api.call(ApiContract.listRevisions,params)
        revisions=if(append)revisions.orEmpty()+result.rows("revisions")else result.rows("revisions")
        revisionCursor=result["next_cursor"].text().ifEmpty{null}
    }
    fun previewRevision(item:JsonObject)=run {
        revisionPreview=api.call(ApiContract.getRevision,mapOf("id" to detail!!["id"].text(),"revision" to item["id"].text()))["revision"] as? JsonObject
    }
    fun restoreRevision() {
        val selected=revisionPreview?:return
        confirmationMessage="恢复会覆盖当前文章，当前版本会保留在历史记录中。"
        pendingDelete={run {
            api.call(ApiContract.restoreRevision,mapOf("id" to detail!!["id"].text(),"revision" to selected["id"].text()))
            revisions=null;revisionPreview=null;loadDetail(detail!!,"article");message="历史版本已恢复"
        }}
    }
    suspend fun readFile(uri:Uri, limit:Int): ByteArray=withContext(Dispatchers.IO) {
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
            val output=java.io.ByteArrayOutputStream()
            val buffer=ByteArray(8192)
            while(true) {
                val count=stream.read(buffer)
                if(count<0)break
                require(output.size()+count<=limit){"文件超过 ${limit/1048576} MB"}
                output.write(buffer,0,count)
            }
            output.toByteArray()
        } ?: throw IllegalArgumentException("无法读取文件")
    }
    fun uploadProfile(uri:Uri,cover:Boolean)=run {
        api.call(if(cover)ApiContract.saveCover else ApiContract.saveAvatar,files=listOf("photo" to readFile(uri,uploadLimit())))
        state=api.call(ApiContract.getState);message="图片已更新"
    }
    private fun uploadLimit():Int = ((state["options"] as? JsonObject)?.get("upload_max_mb")?.text()?.toIntOrNull()?:16).coerceIn(1,100)*1048576
    fun removeProfile(cover:Boolean) {pendingDelete={run {api.call(if(cover)ApiContract.removeCover else ApiContract.removeAvatar);state=api.call(ApiContract.getState)}}}
    fun insertImage(uri:Uri,onUploaded:(String)->Unit)=run {
        val result=api.call(ApiContract.uploadMedia,files=listOf("photo" to readFile(uri,uploadLimit())))
        onUploaded(result["url"].text())
    }
    fun downloadTo(uri:Uri,site:Boolean)=run {
        val bytes=api.download(if(site)ApiContract.downloadSite else ApiContract.downloadBackup)
        withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalArgumentException("无法保存文件")
        }
        message="文件已保存"
    }
    fun importBackup(uri:Uri) {confirmationMessage="导入会整体替换动态、文章、评论和设置（保留账号）。请先确认已有备份。";pendingDelete={run {
        val data=wireJson.parseToJsonElement(readFile(uri,64*1048576).decodeToString()).jsonObject
        val result=api.call(ApiContract.importBackup,body=data)
        state=api.call(ApiContract.getState)
        message="已恢复 ${result["posts"].text()} 条动态、${result["articles"].text()} 篇文章"
    }}}
    fun purgePlugin() {val selected=plugin?:return;pendingDelete={run {api.call(ApiContract.purgePluginPosts,mapOf("pluginId" to selected["id"].text()));reloadPlugin();message="插件动态已清空"}}}
    fun updatePlugin()=run {
        val installation=plugin?.get("installation") as? JsonObject?:return@run
        val result=api.call(ApiContract.installPlugin,body=payload("source_kind" to installation.getValue("kind"),"source" to installation.getValue("source"),"path" to (installation["path"]?:JsonPrimitive(""))))
        message="更新任务 #${result["task_id"].text()} 已排队"
    }
    fun discoverPlugin(values:Map<String,String>)=run {
        val result=api.call(ApiContract.discoverPlugins,body=JsonObject(values.mapValues{JsonPrimitive(it.value)}))
        message="仓库扫描任务 #${result["task_id"].text()} 已排队，请在任务页查看结果"
    }
    fun back(){if(busy)return;when{editor!=null->editor=null;logText!=null->logText=null;revisionPreview!=null->revisionPreview=null;revisions!=null->revisions=null;detail!=null->detail=null;plugin!=null->{plugin=null;nativePage=null};manageSection.isNotEmpty()->manageSection="";screen!="首页"->navigate("首页")}}
}
fun resolve(value:JsonElement,path:String):List<JsonElement> = path.split('.').fold(listOf(value)){values,key->values.flatMap{item->if(key=="*")(item as? JsonArray)?.toList().orEmpty()else listOfNotNull((item as? JsonObject)?.get(key))}}
