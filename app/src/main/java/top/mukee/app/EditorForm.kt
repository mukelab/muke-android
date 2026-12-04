package top.mukee.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import top.mukee.app.generated.ApiContract

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorForm(vm: MukeViewModel,editor: Editor) {
    val original=remember(editor){editor.fields.associate{it.key to editor.initial[it.key].text()}}
    var values by rememberSaveable(editor){mutableStateOf(original)}
    var photos by rememberSaveable(editor){mutableStateOf(emptyList<String>())}
    var discard by remember { mutableStateOf(false) }
    BackHandler(values!=original || photos.isNotEmpty()) { if(!vm.busy)discard=true }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()){photos=it.map{uri->uri.toString()}}
    val avatar=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->uri?.let{vm.uploadProfile(it,false)}}
    val cover=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->uri?.let{vm.uploadProfile(it,true)}}
    LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        if(editor.operation==ApiContract.profile)item {
            Column {
                ProfileAvatar(vm,72)
                Row {TextButton(onClick={avatar.launch("image/*")}){Text("更换头像")};TextButton(onClick={vm.removeProfile(false)}){Text("移除头像")}}
                Row {TextButton(onClick={cover.launch("image/*")}){Text("更换封面")};TextButton(onClick={vm.removeProfile(true)}){Text("移除封面")}}
            }
        }
        if(editor.operation==ApiContract.installPlugin)item{TextButton(onClick={vm.discoverPlugin(values)},enabled=!vm.busy){Text("扫描仓库内的插件")}}
        items(editor.fields,key={it.key}){field ->
            when(field.type) {
                "boolean" -> Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(field.title,Modifier.weight(1f));Switch(values[field.key] in listOf("1","true"),{values=values+(field.key to if(it)"1"else"0")})
                }
                "select" -> {
                    var expanded by remember { mutableStateOf(false) }
                    val selected=values[field.key].orEmpty()
                    ExposedDropdownMenuBox(expanded,{expanded=it}) {
                        OutlinedTextField(field.labels[selected]?:selected,{},readOnly=true,label={Text(field.title)},modifier=Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)})
                        ExposedDropdownMenu(expanded,{expanded=false}) {
                            field.choices.forEach{choice->DropdownMenuItem(text={Text(field.labels[choice]?:choice)},onClick={values=values+(field.key to choice);expanded=false})}
                        }
                    }
                }
                else -> OutlinedTextField(values[field.key].orEmpty(),{values=values+(field.key to it)},label={Text(field.title)},modifier=Modifier.fillMaxWidth(),
                    minLines=if(field.type=="multiline")4 else 1,singleLine=field.type!="multiline",
                    keyboardOptions=KeyboardOptions(keyboardType=when(field.type){"number"->KeyboardType.Number;"password"->KeyboardType.Password;else->KeyboardType.Text}),
                    visualTransformation=if(field.type=="password")PasswordVisualTransformation()else VisualTransformation.None)
            }
        }
        if(editor.photos)item {
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                photos.forEach { AsyncImage(it,"已选图片",Modifier.fillMaxWidth().height(160.dp)) }
                OutlinedButton(onClick={picker.launch("image/*")}){Text("选择照片（已选 ${photos.size} 张）")}
            }
        }
        item {Button(onClick={vm.saveEditor(values,emptyList(),photos.map{android.net.Uri.parse(it)})},modifier=Modifier.fillMaxWidth().height(50.dp),enabled=!vm.busy && editor.fields.all{!it.required || values[it.key].orEmpty().isNotBlank()}){Text("保存")}}
    }
    if(discard)AlertDialog(onDismissRequest={discard=false},title={Text("放弃修改？")},text={Text("未保存的修改将丢失。")},
        confirmButton={TextButton(onClick={discard=false;vm.back()}){Text("放弃",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={discard=false}){Text("继续编辑")}})
}
