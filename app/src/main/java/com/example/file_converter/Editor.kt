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

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import java.io.File

@Composable fun Editor(vm:Studio,a:MainActivity){
    val opt=vm.options
    val kind=vm.sources.first().kind
    val tools=toolsFor(kind)
    val read=opt.tool==Tool.Scan || opt.tool==Tool.Text
    val label=when(opt.tool){
        Tool.Scan -> R.string.scan
        Tool.Text -> R.string.text
        Tool.Pdf -> R.string.pdf
        else -> R.string.convert
    }
    var more by rememberSaveable { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Source?>(null) }
    var drag by remember { mutableStateOf<Int?>(null) }
    val step=with(LocalDensity.current){ 86.dp.toPx() }
    Column(Modifier.fillMaxSize()){
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(horizontal=18.dp,vertical=8.dp)){
            item {
                Choices(tools.map { when(it){
                    Tool.Pdf -> tr(if(kind==Kind.PDF) R.string.merge else R.string.photo).takeUnless {kind==Kind.Text}?:"PDF"
                    Tool.Split -> tr(R.string.split)
                    Tool.Text -> tr(R.string.text)
                    Tool.Scan -> "OCR"
                    else -> it.name
                } },tools.indexOf(opt.tool)){ vm.options=opt.copy(tool=tools[it]) }
                OutlinedTextField(opt.name,{vm.options=opt.copy(name=it.take(75))},Modifier.fillMaxWidth(),label={Text(tr(R.string.name))},singleLine=true,suffix={Text("."+opt.tool.ext)})
                if(kind==Kind.PDF) OutlinedTextField(opt.range,{vm.options=opt.copy(range=it.take(1000))},Modifier.fillMaxWidth(),label={Text(tr(R.string.pages))})
                if(kind==Kind.Image && opt.tool==Tool.Pdf){
                    Choices(listOf(tr(R.string.balanced),tr(R.string.ai),tr(R.string.high),tr(R.string.small)),opt.profile.ordinal){
                        val p=Profile.entries[it]
                        vm.options=opt.copy(profile=p,quality=p.quality,edge=p.edge)
                    }
                    if(opt.profile==Profile.AI) Text(tr(R.string.hint_ai),style=MaterialTheme.typography.bodySmall)
                }
                TextButton({more=!more}){Text(tr(R.string.more));Text(if(more)"  −" else "  +")}
                if(more) OptionsPanel(vm,kind)
                if(!read) Destination(vm,a)
                if(kind!=Kind.Text) FlowRow {
                    TextButton({a.pick(opt.tool,true,if(kind==Kind.Image)"image/*" else "application/pdf")}){Text("+ "+tr(R.string.add))}
                    if(kind==Kind.Image && opt.tool==Tool.Scan) TextButton({a.capture(true)}){Text(tr(R.string.camera))}
                    var menu by remember {mutableStateOf(false)}
                    if(vm.sources.size>1) Box {
                        TextButton({menu=true}){Text(tr(R.string.sort))}
                        DropdownMenu(menu,{menu=false}){
                            listOf(R.string.original,R.string.name,R.string.date).forEachIndexed { index,id ->
                                DropdownMenuItem({Text(tr(id))},{
                                    menu=false
                                    vm.sources=when(index){
                                        1 -> vm.sources.sortedBy { it.name.lowercase() }
                                        2 -> vm.sources.sortedBy { it.date }
                                        else -> vm.sources.sortedBy { it.order }
                                    }
                                })
                            }
                        }
                    }
                }
                if(vm.sources.size>1) Text(tr(R.string.order_hint),style=MaterialTheme.typography.bodySmall)
            }
            itemsIndexed(vm.sources,key={_,s->s.uri.toString()}) { index,s ->
                Row(Modifier.fillMaxWidth().height(86.dp).background(if(drag==s.order)MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .pointerInput(s.uri){
                        var shift=0f
                        detectDragGesturesAfterLongPress(
                            onDragStart={drag=s.order;shift=0f},onDragEnd={drag=null},onDragCancel={drag=null}
                        ){ change,offset ->
                            change.consume()
                            shift+=offset.y
                            val from=vm.sources.indexOfFirst { it.uri==s.uri }
                            val to=(from+(shift/step).toInt()).coerceIn(0,vm.sources.lastIndex)
                            if(from>=0 && to!=from){
                                vm.sources=vm.sources.toMutableList().apply {add(to,removeAt(from))}
                                shift-=(to-from)*step
                            }
                        }
                    },verticalAlignment=Alignment.CenterVertically){
                    Text("${index+1}",Modifier.width(34.dp))
                    if(kind==Kind.Image) Thumbnail(s,Modifier.size(64.dp).clickable {edit=s})
                    Text(s.name+(if(s.rotation!=0)" · ${s.rotation}°" else ""),Modifier.weight(1f).padding(6.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(kind==Kind.Image) IconButton({edit=s}){Icon(Icons.Default.Edit,tr(R.string.edit))}
                    if(kind==Kind.PDF && opt.tool in listOf(Tool.Pdf,Tool.Split)) TextButton({vm.sources=vm.sources.map { if(it==s) s.copy(rotation=(s.rotation+90)%360) else it }}){Text("↻")}
                    IconButton({vm.sources=vm.sources-s}){Icon(Icons.Default.Close,tr(R.string.remove))}
                }
            }
        }
        Surface(shadowElevation=3.dp){
            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Button({vm.convert()},Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=opt.name.isNotBlank()){Text(tr(label))}
                if(!read) TextButton({vm.convert(true)},enabled=opt.name.isNotBlank()){Text(tr(R.string.make_share))}
            }
        }
    }
    edit?.let { original ->
        var draft by remember(original){mutableStateOf(original)}
        Dialog({edit=null}){
            Surface(shape=RoundedCornerShape(18.dp)){
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)){
                    Thumbnail(draft,Modifier.fillMaxWidth().height(190.dp),650)
                    TextButton({draft=draft.copy(rotation=(draft.rotation+90)%360)}){Text(tr(R.string.rotate))}
                    Text(tr(R.string.tilt)+"  "+draft.tilt)
                    Slider(draft.tilt.toFloat(),{draft=draft.copy(tilt=it.toInt())},valueRange=-15f..15f)
                    Text(tr(R.string.crop))
                    draft.crop.forEachIndexed { i,value ->
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(listOf("←","↑","→","↓")[i]+" $value",Modifier.width(50.dp))
                            Slider(value.toFloat(),{draft=draft.copy(crop=draft.crop.toMutableList().apply {set(i,it.toInt())})},valueRange=0f..48f)
                        }
                    }
                    Button({vm.sources=vm.sources.map { if(it==original) draft else it };edit=null}){Text("OK")}
                }
            }
        }
    }
}

@Composable fun Thumbnail(source:Source,modifier:Modifier,edge:Int=160){
    val app=LocalContext.current.applicationContext
    val image by produceState<ImageBitmap?>(null,source,edge){
        if(edge>160) delay(120) // Debounce crop gestures before reopening a remote document.
        value=withContext(Dispatchers.IO){
            val file=File.createTempFile("thumb",".tmp",app.cacheDir)
            try {
                app.contentResolver.openInputStream(source.uri)?.use { stream ->
                    file.outputStream().use { stream.transfer(it,100L*1024*1024) }
                }
                decode(file,source,edge).asImageBitmap()
            } catch(e:CancellationException){throw e}
            catch(_:Exception){null}
            finally { file.delete() }
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer),contentAlignment=Alignment.Center){
        image?.let { Image(it,source.name,Modifier.fillMaxSize(),contentScale=ContentScale.Fit) }
    }
}
@Composable fun OptionsPanel(vm:Studio,kind:Kind){
    val o=vm.options
    if(kind==Kind.Text){
        val enc=listOf("UTF-8","windows-1251","UTF-16")
        Choices(enc,enc.indexOf(o.encoding)){vm.options=o.copy(encoding=enc[it])}
    }
    if(o.tool==Tool.Scan){
        val languages=listOf("rus+eng","rus","eng")
        Choices(listOf("RU + EN","RU","EN"),languages.indexOf(o.language)){vm.options=o.copy(language=languages[it])}
    }
    if(kind==Kind.Image){
        if(o.tool==Tool.Pdf){
            Choices(listOf(tr(R.string.natural),"A4",tr(R.string.landscape),"Letter"),o.paper){vm.options=o.copy(paper=it)}
            Text(tr(R.string.margin)+"  "+o.margin)
            Slider(o.margin.toFloat(),{vm.options=o.copy(margin=it.toInt())},valueRange=0f..60f)
            OutlinedTextField(if(o.limit==0)"" else o.limit.toString(),{
                if(it.isEmpty() || it.all(Char::isDigit) && it.length<=3) vm.options=o.copy(limit=it.toIntOrNull()?:0)
            },keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),label={Text(tr(R.string.limit))})
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Checkbox(o.firstFrame,{vm.options=o.copy(firstFrame=it)})
            Text(tr(R.string.animation))
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Checkbox(o.contrast,{vm.options=o.copy(contrast=it)})
            Text(tr(R.string.contrast))
        }
    }
    if(kind==Kind.Image || o.tool in listOf(Tool.Scan,Tool.JPEG,Tool.PNG,Tool.WebP)){
        Text(tr(R.string.size)+"  "+o.edge)
        Slider(o.edge.toFloat(),{vm.options=o.copy(edge=it.toInt())},valueRange=600f..4000f)
        if(o.tool!=Tool.Scan && o.tool!=Tool.PNG){
            Text(tr(R.string.quality)+"  "+o.quality)
            Slider(o.quality.toFloat(),{vm.options=o.copy(quality=it.toInt())},valueRange=40f..100f)
        }
    }
}
