package top.mukee.app

import android.content.Context
import kotlinx.serialization.json.*

class ClientStore(context: Context, server: String) {
    private val siteKey=java.security.MessageDigest.getInstance("SHA-256").digest(server.toByteArray()).joinToString(""){"%02x".format(it)}
    private val preferences=context.getSharedPreferences("client-$siteKey",Context.MODE_PRIVATE)
    val visitor: String = preferences.getString("visitor",null) ?: java.util.UUID.randomUUID().toString().replace("-","").also {
        preferences.edit().putString("visitor",it).apply()
    }
    var bookmarks: List<JsonObject>
        get()=wireJson.parseToJsonElement(preferences.getString("bookmarks","[]")!!).jsonArray.map{it.jsonObject}
        set(value){preferences.edit().putString("bookmarks",JsonArray(value).toString()).apply()}
    var draft: JsonObject
        get()=wireJson.parseToJsonElement(preferences.getString("draft","{}")!!).jsonObject
        set(value){preferences.edit().putString("draft",value.toString()).apply()}
    var searches: List<String>
        get()=wireJson.parseToJsonElement(preferences.getString("searches","[]")!!).jsonArray.map{it.text()}
        set(value){preferences.edit().putString("searches",JsonArray(value.map{JsonPrimitive(it)}).toString()).apply()}
    var readEvent: Long
        get()=preferences.getLong("read-event",0)
        set(value){preferences.edit().putLong("read-event",value).apply()}
}

fun bookmarkKey(item: JsonObject, kind: String) = "$kind:${item["id"].text()}"
fun updateBookmarks(saved: List<JsonObject>, item: JsonObject, kind: String): List<JsonObject> {
    val key=bookmarkKey(item,kind)
    return if(saved.any{bookmarkKey(it,it["bookmark_kind"].text())==key})saved.filterNot{bookmarkKey(it,it["bookmark_kind"].text())==key}
    else listOf(JsonObject(item+mapOf("bookmark_kind" to JsonPrimitive(kind))))+saved
}
