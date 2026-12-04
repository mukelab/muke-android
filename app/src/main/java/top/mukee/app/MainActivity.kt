package top.mukee.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.*

class MainActivity : ComponentActivity() {
    private val model: MukeViewModel by viewModels()
    private var inboxRequested by mutableStateOf(false)
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        inboxRequested=intent.getBooleanExtra("inbox",false)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        inboxRequested=intent.getBooleanExtra("inbox",false)
        setContent { MukeTheme { Surface(Modifier.fillMaxSize()) { MukeApp(model)
            LaunchedEffect(inboxRequested,model.signedIn,model.busy) {
                if(inboxRequested && model.signedIn && !model.busy){model.navigate("通知");inboxRequested=false}
            } } } }
    }
}

@Composable
fun Login(vm:MukeViewModel) {
    var server by rememberSaveable { mutableStateOf(vm.api.base) }
    var user by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=28.dp,vertical=48.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        item { Text("木刻",color=TwitterBlue,style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Black) }
        item { Column { Text("记录此刻。",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
            Text("连接你的站点，分享日常与灵感。",Modifier.padding(top=12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant) } }
        item { OutlinedTextField(server,{server=it},label={Text("站点地址")},placeholder={Text("https://blog.example.com")},modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri)) }
        item { OutlinedTextField(user,{user=it},label={Text("用户名")},modifier=Modifier.fillMaxWidth(),singleLine=true) }
        item { OutlinedTextField(password,{password=it},label={Text("密码")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password)) }
        item { Button(onClick={vm.login(server,user,password)},modifier=Modifier.fillMaxWidth().height(52.dp),enabled=!vm.busy && server.isNotBlank() && user.isNotBlank() && password.isNotBlank()){Text("登录木刻")} }
    }
}

fun displayTime(value:String):String = runCatching {
    java.time.Instant.parse(value).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
}.getOrDefault(value)
fun eventLabel(item:JsonObject):String {
    val resource=mapOf("posts" to "动态","articles" to "文章","comments" to "评论","tasks" to "任务","plugins" to "插件")[item["resource"].text()]?:"内容"
    val operation=mapOf("insert" to "新增","update" to "更新","delete" to "删除")[item["operation"].text()]?:"变更"
    return "$resource #${item["resource_id"].text()} · $operation"
}
