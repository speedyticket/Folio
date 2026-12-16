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
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException


private fun List<Source>.available():List<Tool>{
    val kind=first().kind
    if(any {it.kind!=kind} || kind==Kind.Binary || size>1 && kind in listOf(Kind.Audio,Kind.Video))return listOf(Tool.Zip)
    return toolsFor(kind)+if(size>1 && none {it.page!=null})listOf(Tool.Zip) else emptyList()
}

@Composable fun Editor(vm:Studio,a:MainActivity){
    val sources=vm.sources
    if(sources.isEmpty())return
    val kind=sources.first().kind
    val tools=remember(sources,vm.options.tool){
        if(sources.size==1 && vm.options.tool==Tool.Zip) listOf(Tool.Zip) else sources.available()
    }
    val o=vm.options
    val state=rememberLazyListState()
    val scope=rememberCoroutineScope()
    var expanded by rememberSaveable {mutableStateOf(false)}
    val pdf=kind==Kind.PDF && o.tool!=Tool.Zip
    val photo=kind==Kind.Image && o.tool!=Tool.Zip
    val spacing=with(LocalDensity.current){80.dp.toPx()}
    fun move(i:Int,j:Int){
        if(i in vm.sources.indices && j in vm.sources.indices){
            vm.sources=vm.sources.toMutableList().apply {add(j,removeAt(i))}
            if(state.layoutInfo.visibleItemsInfo.none {it.index==j+1})
                scope.launch {state.animateScrollToItem(j+1)}
        }
    }
    Column(Modifier.fillMaxSize()){
        LazyColumn(Modifier.weight(1f),state=state,contentPadding=PaddingValues(horizontal=18.dp)){
            item {
                Column(Modifier.fillMaxWidth().animateContentSize(),verticalArrangement=Arrangement.spacedBy(9.dp)){
                    if(tools.size>1) Choices(tools.map {if(it==Tool.Split)tr(R.string.split_short) else it.ext.uppercase()},
                        tools.indexOf(o.tool)){ vm.options=o.copy(tool=tools[it]) }
                    OutlinedTextField(o.name,{ vm.options=o.copy(name=it.take(75)) },Modifier.fillMaxWidth(),
                        singleLine=true,label={Text(tr(R.string.name))},suffix={Text("."+o.tool.ext)})
                    if(o.tool!=Tool.Zip){
                        Row(Modifier.fillMaxWidth().clickable {expanded=!expanded}.heightIn(min=48.dp),
                            verticalAlignment=Alignment.CenterVertically){
                            MarkIcon(Mark.Sliders,20.dp)
                            Text(tr(R.string.options),Modifier.weight(1f).padding(start=10.dp),fontWeight=FontWeight.Medium)
                            Icon(if(expanded)Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,null)
                        }
                        if(expanded) OptionsPanel(vm,kind)
                    }
                    if(Build.VERSION.SDK_INT<29 || vm.folder!=null || expanded)Destination(vm,a)
                    HorizontalDivider()
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text(tr(R.string.batch,sources.size),Modifier.weight(1f),fontWeight=FontWeight.Bold)
                        if(pdf && sources.any {it.page==null}) TextButton(vm::expand){Text(tr(R.string.visual))}
                        if(o.tool==Tool.Zip) IconButton({a.pick(Tool.Zip,true)}){
                            Icon(Icons.Default.Add,tr(R.string.add))
                        } else if(photo || pdf) IconButton({a.pick(o.tool,true,if(photo)"image/*" else "application/pdf")}){
                            Icon(Icons.Default.Add,tr(R.string.add))
                        }
                    }
                }
            }
            itemsIndexed(sources,key={_,s->s.order}){ i,s ->
                val up=tr(R.string.up)
                val down=tr(R.string.down)
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().heightIn(min=80.dp).semantics {
                    customActions=buildList {
                        if(i>0)add(CustomAccessibilityAction(up){move(i,i-1);true})
                        if(i<sources.lastIndex)add(CustomAccessibilityAction(down){move(i,i+1);true})
                    }
                },verticalAlignment=Alignment.CenterVertically){
                    val drag=tr(R.string.drag)
                    Row(Modifier.width(86.dp).height(72.dp).semantics {contentDescription=drag}
                        .pointerInput(s.order){
                            var delta=0f
                            var scrolling:Job?=null
                            var direction=0
                            fun stop(){scrolling?.cancel();direction=0}
                            try {detectDragGesturesAfterLongPress(onDragStart={delta=0f},onDragEnd={stop()},onDragCancel={stop()}){ change,offset ->
                                change.consume()
                                val info=state.layoutInfo
                                val y=(info.visibleItemsInfo.firstOrNull {it.key==s.order}?.offset?:0)+change.position.y
                                val edge=when {
                                    y<spacing*.5f -> -1
                                    y>info.viewportEndOffset-spacing*.5f -> 1
                                    else -> 0
                                }
                                if(edge!=direction){
                                    stop()
                                    direction=edge
                                    if(edge!=0) scrolling=scope.launch {
                                        while(isActive){
                                            delay(220)
                                            val pos=vm.sources.indexOfFirst {it.order==s.order}
                                            if(pos+edge !in vm.sources.indices)break
                                            move(pos,pos+edge)
                                            state.scrollToItem((state.firstVisibleItemIndex+edge).coerceAtLeast(0))
                                        }
                                    }
                                }
                                delta+=offset.y
                                if(kotlin.math.abs(delta)>spacing*.65f){
                                    val index=vm.sources.indexOfFirst {it.order==s.order}
                                    val dir=if(delta>0)1 else -1
                                    move(index,index+dir)
                                    delta-=dir*spacing
                                }
                            }
                            } finally {stop()}
                        },verticalAlignment=Alignment.CenterVertically){
                        Text((i+1).toString(),Modifier.width(30.dp),fontSize=13.sp)
                        if(photo || pdf) Thumbnail(s) else MarkIcon(Mark.File)
                    }
                    Column(Modifier.weight(1f).padding(start=8.dp)){
                        Text(s.name,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp,lineHeight=18.sp)
                        s.page?.let {Text(tr(R.string.page)+" "+(it+1),fontSize=12.sp)}
                    }
                    if(photo || pdf) IconButton({vm.sources=sources.toMutableList().apply {set(i,s.copy(rotation=(s.rotation+90)%360))}}){
                        Icon(Icons.Default.Refresh,tr(R.string.rotate))
                    }
                    Box {
                        IconButton({menu=true}){Icon(Icons.Default.MoreVert,tr(R.string.more))}
                        DropdownMenu(menu,{menu=false}){
                            if(i>0)DropdownMenuItem({Text(up)},{menu=false;move(i,i-1)})
                            if(i<sources.lastIndex)DropdownMenuItem({Text(down)},{menu=false;move(i,i+1)})
                            DropdownMenuItem({Text(tr(R.string.remove))},{
                                menu=false
                                val rest=sources.toMutableList().apply { removeAt(i) }
                                if(rest.isEmpty()) vm.back()
                                else {
                                    val available=rest.available()
                                    if(o.tool!=Tool.Zip && o.tool !in available)vm.options=o.copy(tool=available.first())
                                    vm.sources=rest
                                }
                            })
                        }
                    }
                }
                HorizontalDivider()
            }
        }
        if(o.tool==Tool.Pdf) TextButton({vm.convert(true)},Modifier.fillMaxWidth(),enabled=o.name.isNotBlank()){
            Text(tr(R.string.share_now))
        }
        Box(Modifier.padding(18.dp,6.dp)){
            Primary(tr(if(o.tool==Tool.Pdf)R.string.pdf else if(o.tool==Tool.Zip)R.string.create_zip else R.string.convert),Mark.Arrow,o.name.isNotBlank()){vm.convert()}
        }
    }
}

private val previews=Dispatchers.IO.limitedParallelism(2)
@Composable fun Thumbnail(source:Source){
    val app=LocalContext.current.applicationContext
    val image by produceState<ImageBitmap?>(null,source.uri,source.page){
        value=null
        value=withContext(previews){
            if(source.kind==Kind.PDF){
                try {
                    app.contentResolver.openFileDescriptor(source.uri,"r")?.use { fd ->
                        if(fd.statSize>=0) return@withContext renderThumb(fd,source.page?:0)
                    }
                } catch(_:IOException){ /* Fall back to a local copy for non-seekable providers. */ }
                catch(_:SecurityException){return@withContext null}
            }
            val file=File.createTempFile("thumb",".tmp",app.cacheDir)
            try {
                app.contentResolver.openInputStream(source.uri)?.use { stream ->
                    file.outputStream().use {stream.transfer(it,100L*1024*1024)}
                }
                if(source.kind==Kind.Image) decode(file,source.copy(rotation=0),160).asImageBitmap()
                else renderThumb(ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY),source.page?:0)
            } catch(e:CancellationException){throw e}
            catch(_:Exception){null}
            finally {file.delete()}
        }
    }
    Box(Modifier.size(54.dp).background(MaterialTheme.colorScheme.surfaceContainer),contentAlignment=Alignment.Center){
        image?.let {Image(it,null,Modifier.fillMaxSize().graphicsLayer(rotationZ=source.rotation.toFloat()),contentScale=ContentScale.Fit)}
            ?:MarkIcon(Mark.File)
    }
}

@Composable fun OptionsPanel(vm:Studio,kind:Kind){
    val o=vm.options
    if(kind==Kind.PDF && vm.sources.none {it.page!=null}){
        OutlinedTextField(o.range,{vm.options=o.copy(range=it.take(800))},Modifier.fillMaxWidth(),
            label={Text(tr(R.string.pages))},singleLine=true)
    }
    if(kind==Kind.Image || o.tool in listOf(Tool.JPEG,Tool.PNG,Tool.WebP)){
        if(o.tool!=Tool.PNG){
            Text(tr(R.string.quality)+"   "+o.quality+"%")
            Slider(o.quality.toFloat(),{vm.options=o.copy(quality=it.toInt())},valueRange=1f..100f)
        }
        Text(tr(R.string.size)+"   "+o.edge)
        Slider(o.edge.toFloat(),{vm.options=o.copy(edge=it.toInt())},valueRange=320f..4096f)
    }
    if(kind==Kind.Image && o.tool==Tool.Pdf){
        Text(tr(R.string.paper))
        Choices(listOf(tr(R.string.natural),"A4",tr(R.string.landscape),"Letter"),o.paper){vm.options=o.copy(paper=it)}
        Text(tr(R.string.margin)+"   "+o.margin)
        Slider(o.margin.toFloat(),{vm.options=o.copy(margin=it.toInt())},valueRange=0f..72f)
    }
    if(o.tool==Tool.Video){
        val sizes=listOf(360,480,720,1080)
        Choices(sizes.map {it.toString()+"p"},sizes.indexOf(o.height)){vm.options=o.copy(height=sizes[it])}
    }
    if(o.tool==Tool.Audio){
        val rates=listOf(96,128,192,256)
        Choices(rates.map {it.toString()+" kbps"},rates.indexOf(o.bitrate)){vm.options=o.copy(bitrate=rates[it])}
    }
}

private fun renderThumb(fd:ParcelFileDescriptor,index:Int):ImageBitmap?=fd.use {
    try {
        PdfRenderer(fd).use { doc ->
            doc.openPage(index).use { page ->
                val k=160f/maxOf(page.width,page.height)
                android.graphics.Bitmap.createBitmap(maxOf(1,(page.width*k).toInt()),maxOf(1,(page.height*k).toInt()),
                    android.graphics.Bitmap.Config.ARGB_8888).apply {
                    eraseColor(android.graphics.Color.WHITE)
                    page.render(this,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }.asImageBitmap()
            }
        }
    } catch(_:Exception){null}
}
