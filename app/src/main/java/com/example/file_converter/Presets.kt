package com.example.file_converter

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as tr
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.style.TextOverflow

import org.json.JSONObject

private fun Options.json()=JSONObject().apply {
    put("tool",tool.name)
    put("profile",profile.name)
    put("limit",limit)
    put("quality",quality)
    put("edge",edge)
    put("contrast",contrast)
    put("normalize",normalize)
    put("color",color)
    put("paper",paper)
    put("margin",margin)
    put("pack",pack)
    put("language",language)
    put("encoding",encoding)
    put("height",height)
    put("bitrate",bitrate)
    put("autoSaveText",autoSaveText)
    put("autoSheet",autoSheet)
    put("shareResult",shareResult)
}
private fun Options.load(j:JSONObject)=copy(tool=Tool.valueOf(j.getString("tool")),
    profile=Profile.valueOf(j.getString("profile")),limit=j.getInt("limit"),quality=j.getInt("quality"),
    edge=j.getInt("edge"),contrast=j.getBoolean("contrast"),normalize=j.getBoolean("normalize"),
    color=j.getInt("color"),paper=j.getInt("paper"),margin=j.getInt("margin"),pack=j.getBoolean("pack"),
    language=j.getString("language"),encoding=j.getString("encoding"),height=j.getInt("height"),bitrate=j.getInt("bitrate"),
    autoSaveText=j.optBoolean("autoSaveText"),shareResult=j.optBoolean("shareResult"),autoSheet=j.optBoolean("autoSheet"))

@Composable fun Presets(vm:Studio,kind:Kind){
    val prefs=remember(kind){vm.app.getSharedPreferences("presets_"+kind.name,0)}
    var names by remember(kind){mutableStateOf(prefs.all.keys.sorted())}
    var name by rememberSaveable {mutableStateOf("")}
    val o=vm.options
    Text(tr(R.string.saved_ops),style=MaterialTheme.typography.titleMedium)
    if(kind==Kind.Image) Row(verticalAlignment=Alignment.CenterVertically){
        Checkbox(o.autoSheet,{vm.options=o.copy(autoSheet=it)})
        Text(tr(R.string.detect))
    }
    if(o.tool in listOf(Tool.Scan,Tool.Text)) Row(verticalAlignment=Alignment.CenterVertically){
        Checkbox(o.autoSaveText,{vm.options=o.copy(autoSaveText=it)})
        Text(tr(R.string.auto_txt))
    }
    if(o.tool !in listOf(Tool.Scan,Tool.Text,Tool.Inspect) || o.autoSaveText && o.tool!=Tool.Inspect) Row(verticalAlignment=Alignment.CenterVertically){
        Checkbox(o.shareResult,{vm.options=o.copy(shareResult=it)})
        Text(tr(R.string.auto_send))
    }
    FlowRow {
        for(key in names){
            AssistChip({vm.options=vm.options.load(JSONObject(prefs.getString(key,null)!!))},{Text(key)})
            IconButton({prefs.edit().remove(key).apply();names=names-key}){Icon(Icons.Default.Close,tr(R.string.remove))}
        }
    }
    Row(verticalAlignment=Alignment.CenterVertically){
        OutlinedTextField(name,{name=it.take(30)},Modifier.weight(1f),label={Text(tr(R.string.preset))},singleLine=true)
        TextButton({
            prefs.edit().putString(name.trim(),vm.options.json().toString()).apply()
            names=prefs.all.keys.sorted()
            name=""
        },enabled=name.isNotBlank() && name.trim() !in names){ Text(tr(R.string.save)) }
    }
}
