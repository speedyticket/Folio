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
import androidx.compose.foundation.gestures.animateScrollBy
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
    val kind=if(opt.tool==Tool.Zip)Kind.Binary else vm.sources.first().kind
    val tools=toolsFor(kind)
    val read=opt.tool==Tool.Scan || opt.tool==Tool.Text || opt.tool==Tool.Inspect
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
    val list=rememberLazyListState()
    var edgeScroll by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(drag,edgeScroll){
        val id=drag?:return@LaunchedEffect
        if(edgeScroll==0f)return@LaunchedEffect
        while(isActive){
            val from=vm.sources.indexOfFirst {it.order==id}
            val to=from+if(edgeScroll>0)1 else -1
            if(from<0 || to !in vm.sources.indices)break
            list.animateScrollBy(step*edgeScroll)
            if(drag==id)vm.sources=vm.sources.toMutableList().apply {add(to,removeAt(from))}
            delay(180)
        }
    }
    Column(Modifier.fillMaxSize()){
        LazyColumn(Modifier.weight(1f),state=list,contentPadding=PaddingValues(horizontal=18.dp,vertical=8.dp)){
            item {
                Choices(tools.map { when(it){
                    Tool.Pdf -> tr(if(kind==Kind.PDF) R.string.merge else R.string.photo).takeUnless {kind==Kind.Text}?:"PDF"
                    Tool.Split -> tr(R.string.split)
                    Tool.Text -> tr(R.string.text)
                    Tool.Scan -> "OCR"
                    Tool.Searchable -> "PDF + OCR"
                    Tool.Compress -> tr(R.string.compress_pdf)
                    Tool.LongImage -> tr(R.string.join)
                    Tool.Unzip -> tr(R.string.unpack)
                    Tool.Inspect -> tr(R.string.contents_zip)
                    Tool.Video -> "MP4"
                    Tool.Audio -> "AAC"
                    Tool.Frame -> tr(R.string.frame)
                    Tool.Gif -> "GIF"
                    Tool.Silent -> tr(R.string.silent)
                    else -> it.name
                } },tools.indexOf(opt.tool)){ vm.options=opt.copy(tool=tools[it],pack=false,autoSaveText=false,shareResult=false,limit=0) }
                OutlinedTextField(opt.name,{vm.options=opt.copy(name=it.take(75))},Modifier.fillMaxWidth(),label={Text(tr(R.string.name))},singleLine=true,suffix={Text("."+opt.tool.ext)})
                if(kind==Kind.PDF && vm.sources.any {it.page==null}){
                    OutlinedTextField(opt.range,{vm.options=opt.copy(range=it.take(1000))},Modifier.fillMaxWidth(),label={Text(tr(R.string.pages))})
                    TextButton(vm::expand){Text(tr(R.string.visual))}
                }
                if(opt.tool in listOf(Tool.Compress,Tool.Searchable) && kind==Kind.PDF) Text(tr(R.string.raster),color=MaterialTheme.colorScheme.error)
                if(kind in listOf(Kind.Audio,Kind.Video)) MediaPanel(vm)
                if(kind==Kind.Image && opt.tool in listOf(Tool.Pdf,Tool.Searchable)){
                    Choices(listOf(tr(R.string.balanced),tr(R.string.ai),tr(R.string.high),tr(R.string.small)),opt.profile.ordinal){
                        val p=Profile.entries[it]
                        vm.options=opt.copy(profile=p,quality=p.quality,edge=p.edge)
                    }
                    if(opt.profile==Profile.AI) Text(tr(R.string.hint_ai),style=MaterialTheme.typography.bodySmall)
                }
                TextButton({more=!more}){Text(tr(R.string.more));Text(if(more)"  −" else "  +")}
                if(more) Presets(vm,kind)
                if(more) OptionsPanel(vm,kind)
                if(!read || opt.autoSaveText) Destination(vm,a)
                if(kind in listOf(Kind.Image,Kind.PDF)) FlowRow {
                    TextButton({a.pick(opt.tool,true,if(kind==Kind.Image)"image/*" else "application/pdf")}){Text("+ "+tr(R.string.add))}
                    if(kind==Kind.Image) TextButton({a.capture(true)}){Text(tr(R.string.camera))}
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
            itemsIndexed(vm.sources,key={_,s->s.uri.toString()+"#"+s.order}) { index,s ->
                Row(Modifier.fillMaxWidth().height(86.dp).background(if(drag==s.order)MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .pointerInput(s.uri){
                        var shift=0f
                        detectDragGesturesAfterLongPress(
                            onDragStart={drag=s.order;shift=0f},onDragEnd={drag=null;edgeScroll=0f},onDragCancel={drag=null;edgeScroll=0f}
                        ){ change,offset ->
                            change.consume()
                            shift+=offset.y
                            val from=vm.sources.indexOfFirst { it.order==s.order }
                            val info=list.layoutInfo
                            val row=info.visibleItemsInfo.firstOrNull {it.index==from+1}
                            val pointer=(row?.offset?:0)+change.position.y
                            edgeScroll=when {
                                pointer>info.viewportEndOffset-step*.36f -> 1f
                                pointer<step*.36f -> -1f
                                else -> 0f
                            }
                            if(edgeScroll!=0f)return@detectDragGesturesAfterLongPress
                            val to=(from+(shift/step).toInt()).coerceIn(0,vm.sources.lastIndex)
                            if(from>=0 && to!=from){
                                vm.sources=vm.sources.toMutableList().apply {add(to,removeAt(from))}
                                shift-=(to-from)*step
                            }
                        }
                    },verticalAlignment=Alignment.CenterVertically){
                    Text("${index+1}",Modifier.width(34.dp))
                    if(kind==Kind.Image) Thumbnail(s,Modifier.size(64.dp).clickable {edit=s})
                    if(kind==Kind.PDF && s.page!=null) PdfThumb(s)
                    Text(s.name+(if(s.rotation!=0)" · ${s.rotation}°" else ""),Modifier.weight(1f).padding(6.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(kind==Kind.Image) IconButton({edit=s}){Icon(Icons.Default.Edit,tr(R.string.edit))}
                    if(kind==Kind.PDF && opt.tool!=Tool.Text) TextButton({vm.sources=vm.sources.map { if(it==s) s.copy(rotation=(s.rotation+90)%360) else it }}){Text("↻")}
                    IconButton({vm.sources=vm.sources-s}){Icon(Icons.Default.Close,tr(R.string.remove))}
                }
            }
        }
        Surface(shadowElevation=3.dp){
            Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Button({vm.convert()},Modifier.fillMaxWidth().heightIn(min=50.dp),enabled=opt.name.isNotBlank()){Text(tr(if(opt.shareResult && (!read || opt.autoSaveText))R.string.make_share else label))}
                if(!read && !opt.shareResult) TextButton({vm.convert(true)},enabled=opt.name.isNotBlank()){Text(tr(R.string.make_share))}
            }
        }
    }
    edit?.let { original ->
        var draft by remember(original){mutableStateOf(original)}
        var adjust by remember { mutableStateOf(false) }
        if(adjust) Corners(draft,{draft=draft.copy(corners=it);adjust=false},{adjust=false})
        else
        Dialog({edit=null}){
            Surface(shape=RoundedCornerShape(18.dp)){
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)){
                    Thumbnail(draft,Modifier.fillMaxWidth().height(190.dp),650)
                    TextButton({adjust=true}){Text(tr(R.string.scan_mode))}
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
        val languages=listOf("Paddle","rus+eng","rus","eng")
        Choices(listOf("PP-OCRv5","Tesseract RU + EN","RU","EN"),languages.indexOf(o.language)){vm.options=o.copy(language=languages[it])}
    }
    if(kind==Kind.Image){
        Choices(listOf(tr(R.string.original_color),tr(R.string.gray),tr(R.string.bw)),o.color){vm.options=o.copy(color=it)}
        Row(verticalAlignment=Alignment.CenterVertically){
            Checkbox(o.normalize,{vm.options=o.copy(normalize=it)})
            Text(tr(R.string.fix_light))
        }
        if(o.tool in listOf(Tool.Pdf,Tool.Searchable)){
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
    if(o.tool in listOf(Tool.JPEG,Tool.PNG,Tool.WebP,Tool.Split)) Row(verticalAlignment=Alignment.CenterVertically){
        Checkbox(o.pack,{vm.options=o.copy(pack=it)})
        Text("ZIP")
    }
    if(kind==Kind.Image || o.tool in listOf(Tool.Scan,Tool.JPEG,Tool.PNG,Tool.WebP,Tool.Compress,Tool.Searchable)){
        Text(tr(R.string.size)+"  "+o.edge)
        Slider(o.edge.toFloat(),{vm.options=o.copy(edge=it.toInt())},valueRange=600f..4000f)
        if(o.tool!=Tool.Scan && o.tool!=Tool.PNG){
            Text(tr(R.string.quality)+"  "+o.quality)
            Slider(o.quality.toFloat(),{vm.options=o.copy(quality=it.toInt())},valueRange=40f..100f)
        }
    }
}
