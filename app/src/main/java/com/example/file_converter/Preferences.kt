package com.example.file_converter

import android.os.Build
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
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

import kotlinx.coroutines.*
import androidx.compose.animation.Crossfade

data class Operation(val title:Int,val mark:Mark,val note:String,val tool:Tool,val mime:String){
    fun open(a:MainActivity)=a.pick(tool,mime=mime)
}
val operations=listOf(
    Operation(R.string.photo,Mark.Sheets,"JPG, PNG → PDF",Tool.Pdf,"image/*"),
    Operation(R.string.quick_image,Mark.Photo,"JPG, PNG, WebP",Tool.JPEG,"image/*"),
    Operation(R.string.merge,Mark.Sheets,"PDF",Tool.Pdf,"application/pdf"),
    Operation(R.string.split,Mark.File,"PDF",Tool.Split,"application/pdf"),
    Operation(R.string.to_images,Mark.Photo,"PDF → PNG",Tool.PNG,"application/pdf"),
    Operation(R.string.video_tool,Mark.Media,"MP4",Tool.Video,"video/*"),
    Operation(R.string.audio_tool,Mark.Media,"M4A",Tool.Audio,"audio/*"),
    Operation(R.string.create_zip,Mark.File,"ZIP",Tool.Zip,"*/*")
)
val settingNames=listOf(R.string.appearance,R.string.quick_actions,R.string.saving_files,R.string.conversion,
    R.string.language,R.string.storage,R.string.github,R.string.licenses)
private val hints=listOf(R.string.style_hint,R.string.quick_hint,R.string.destination_hint,R.string.defaults,
    R.string.system,R.string.storage_hint,R.string.source_code,R.string.dependencies)
private val symbols=listOf(Mark.Sliders,Mark.Tools,Mark.File,Mark.Arrow,Mark.Language,Mark.History,Mark.Link,Mark.Sheets)

@Composable fun Settings(vm:Studio,activity:MainActivity){
    val c=MaterialTheme.colorScheme
    val languages=listOf(tr(R.string.system_language),"Русский","English")
    val codes=listOf("","ru","en")
    val lang=codes.indexOf(vm.locale).coerceAtLeast(0)
    val storage=tr(R.string.storage)
    val scope=rememberCoroutineScope()
    Crossfade(vm.section,label="settings"){ page ->
        if(page==0) Appearance(vm)
        else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=20.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)){
            when(page){
                -1 -> {
                    settingNames.forEachIndexed { i,name ->
                        val group=when(i){0->R.string.personal;2->R.string.general;6->R.string.about_app;else->null}
                        if(group!=null)Text(tr(group),Modifier.padding(top=10.dp,bottom=3.dp),fontWeight=FontWeight.Bold,
                            color=c.primary,fontSize=17.sp)
                        Row(Modifier.fillMaxWidth().clickable {
                            if(i==6)runCatching {activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://github.com/speedyticket/File_Converter")))}
                                .onFailure {vm.message=vm.localized().getString(R.string.missing)}
                            else vm.section=i
                        }.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
                            MarkIcon(symbols[i],22.dp)
                            Column(Modifier.weight(1f).padding(horizontal=15.dp)){
                                Text(tr(name),fontWeight=FontWeight.Medium)
                                Text(if(i==4) languages[lang] else tr(hints[i]),color=c.onSurfaceVariant,fontSize=13.sp,lineHeight=18.sp)
                            }
                            MarkIcon(Mark.Arrow,16.dp,c.onSurfaceVariant)
                        }
                        if(i !in listOf(1,5,7)) HorizontalDivider()
                    }
                    Row(Modifier.padding(vertical=24.dp),verticalAlignment=Alignment.CenterVertically){
                        androidx.compose.ui.viewinterop.AndroidView(factory={android.widget.ImageView(it).apply {
                            setImageResource(R.mipmap.file_converter)
                        }},modifier=Modifier.size(40.dp))
                        Text(tr(R.string.app_name)+"  3.1.2",Modifier.padding(start=12.dp),color=c.onSurfaceVariant)
                    }
                }
                1 -> {
                    var slot by rememberSaveable {mutableIntStateOf(0)}
                    Choices(listOf(tr(R.string.left_slot),tr(R.string.right_slot)),slot){slot=it}
                    operations.forEachIndexed { i,op ->
                        Row(Modifier.fillMaxWidth().selectable(vm.slots[slot]==i){
                            vm.slots=if(vm.slots[1-slot]==i) vm.slots.reversed() else vm.slots.toMutableList().apply {set(slot,i)}
                            vm.saveDefaults()
                        }.heightIn(min=50.dp),verticalAlignment=Alignment.CenterVertically){
                            MarkIcon(op.mark)
                            Text(tr(op.title),Modifier.weight(1f).padding(horizontal=12.dp))
                            if(i==vm.slots[slot])MarkIcon(Mark.Check)
                            else if(i in vm.slots)Text(tr(if(slot==0)R.string.right_slot else R.string.left_slot),fontSize=12.sp)
                        }
                        HorizontalDivider()
                    }
                }
                2 -> {
                    Text(vm.folder?.lastPathSegment?:tr(if(Build.VERSION.SDK_INT>=29)R.string.downloads else R.string.choose),fontWeight=FontWeight.Bold)
                    Text(tr(R.string.saved_hint),color=c.onSurfaceVariant)
                    Destination(vm,activity)
                }
                3 -> {
                    Text(tr(R.string.quality)+"   "+vm.quality+"%")
                    Slider(vm.quality.toFloat(),{vm.quality=it.toInt()},valueRange=1f..100f,
                        onValueChangeFinished={vm.setQuality()})
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(tr(R.string.remember),Modifier.weight(1f))
                        Switch(vm.rememberQuality,vm::remember)
                    }
                }
                4 -> Choices(languages,lang){vm.locale=codes[it];vm.saveDefaults()}
                5 -> {
                    var bytes by remember {mutableLongStateOf(-1)}
                    var confirm by remember {mutableStateOf(false)}
                    suspend fun measure()=withContext(Dispatchers.IO){vm.scratch().sumOf { f -> f.walkTopDown().filter {it.isFile}.sumOf {it.length()} }}
                    LaunchedEffect(Unit){bytes=measure()}
                    Text(if(bytes<0) storage else android.text.format.Formatter.formatFileSize(vm.localized(),bytes),fontSize=28.sp)
                    TextButton({scope.launch {
                        withContext(Dispatchers.IO){vm.scratch().forEach {it.deleteRecursively()}}
                        bytes=measure()
                    }},enabled=bytes>0 && vm.progress.collectAsState().value==null){Text(tr(R.string.clear_temp))}
                    HorizontalDivider()
                    Text(tr(R.string.history)+" · "+vm.history.size)
                    Text(tr(R.string.keep),color=c.onSurfaceVariant)
                    TextButton({confirm=true},enabled=vm.history.isNotEmpty()){Text(tr(R.string.clear))}
                    if(confirm)AlertDialog({confirm=false},text={Text(tr(R.string.keep))},
                        confirmButton={TextButton({vm.record(emptyList());confirm=false}){Text(tr(R.string.clear))}},
                        dismissButton={TextButton({confirm=false}){Text(tr(R.string.cancel))}})
                }
                7 -> {
                    Text("AndroidX · Jetpack Compose · Media3 · Kotlin · Coroutines · PDFBox Android",fontWeight=FontWeight.Medium)
                    Text("Apache License 2.0")
                    HorizontalDivider()
                    Text("Bouncy Castle 1.84 · MIT")
                    Text("Guava · Apache License 2.0")
                }
            }
        }
    }
}
