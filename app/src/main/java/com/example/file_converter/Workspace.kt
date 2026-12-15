package com.example.file_converter

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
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

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.window.Dialog
import android.content.*
import android.text.format.Formatter
import androidx.compose.animation.animateContentSize

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Workspace(vm:Studio,activity:MainActivity){
    val progress by vm.progress.collectAsStateWithLifecycle()
    val tabs=listOf(tr(R.string.home),tr(R.string.tools),tr(R.string.history))
    val icons=listOf(Icons.Default.Home,Icons.Default.Build,Icons.AutoMirrored.Filled.List)
    val main=!vm.settings && vm.sources.isEmpty()
    LaunchedEffect(progress){
        if(progress!=null)activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    var pending by remember { mutableStateOf(false) }
    if(pending && vm.queue.isNotEmpty()) AlertDialog(onDismissRequest={pending=false},
        title={Text(tr(R.string.pending))},text={Text(tr(R.string.replace_warning))},
        confirmButton={TextButton({pending=false;vm.next()}){Text(tr(R.string.open))}},
        dismissButton={TextButton({pending=false}){Text(tr(R.string.cancel))}})
    BackHandler(!main || vm.tab!=0){vm.back()}
    LaunchedEffect(vm.quick){
        vm.quick?.let { activity.pick(it,mime="image/*");vm.quick=null }
    }
    LaunchedEffect(vm.autoShare,progress){
        if(vm.autoShare && progress==null){
            vm.autoShare=false
            activity.deliver(vm.results,true)
        }
    }
    Scaffold(topBar={
        TopAppBar(title={ Text(when {
            vm.settings -> tr(R.string.settings)
            vm.results.isNotEmpty() -> tr(R.string.done)
            vm.text!=null -> tr(R.string.result)
            !main -> tr(R.string.convert)+" · "+vm.sources.size
            vm.tab==0 -> "File Converter"
            else -> tabs[vm.tab]
        },fontWeight=FontWeight.SemiBold) },navigationIcon={
            if(!main) IconButton(vm::back){Icon(Icons.AutoMirrored.Filled.ArrowBack,tr(R.string.back))}
        },actions={
            if(vm.queue.isNotEmpty()) TextButton({if(main)vm.next() else pending=true}){Text(tr(R.string.pending)+" "+vm.queue.size)}
            if(main) IconButton({vm.settings=true}){Icon(Icons.Default.Settings,tr(R.string.settings))}
            else if(!vm.settings) IconButton({vm.results=emptyList();vm.sources=emptyList();vm.text=null;vm.tab=0}){
                Icon(Icons.Default.Home,tr(R.string.home))
            }
        })
    },bottomBar={
        if(main) NavigationBar {
            tabs.forEachIndexed { i,label -> NavigationBarItem(vm.tab==i,{vm.tab=i},{Icon(icons[i],null)},label={Text(label)}) }
        }
    }){ pads ->
        Box(Modifier.padding(pads).fillMaxSize().imePadding()){
            when {
                vm.settings -> Settings(vm,activity)
                vm.results.isNotEmpty() -> LazyColumn(contentPadding=PaddingValues(20.dp)){
                    item {
                        Text("${vm.results.size}  ·  "+Formatter.formatFileSize(activity,vm.results.sumOf { it.bytes }),style=MaterialTheme.typography.headlineSmall)
                        FlowRow {
                            Button({activity.deliver(vm.results,true)}){Text(tr(R.string.share_all))}
                            TextButton(vm::back){Text(tr(if(vm.text==null) R.string.again else R.string.edit))}
                        }
                    }
                    items(vm.results){ FileRow(it,vm,activity,false) }
                }
                vm.text!=null -> Column(Modifier.padding(16.dp)){
                    OutlinedTextField(vm.text.orEmpty(),{vm.text=it},Modifier.fillMaxWidth().weight(1f))
                    FlowRow {
                        TextButton({activity.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("OCR",vm.text))}){Text(tr(R.string.copy))}
                        TextButton({activity.sendText(vm.text.orEmpty())}){Text(tr(R.string.share))}
                        Button({vm.convert()}){Text(tr(R.string.save)+" TXT")}
                    }
                    Destination(vm,activity)
                }
                !main -> Editor(vm,activity)
                else -> LazyColumn(contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                    if(vm.tab==0){
                        item {
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Icon(Icons.Default.Lock,null,Modifier.size(15.dp),tint=MaterialTheme.colorScheme.primary)
                                Text(tr(R.string.local),Modifier.padding(start=7.dp),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(16.dp))
                            Button({activity.pick()},Modifier.fillMaxWidth().heightIn(min=60.dp),shape=RoundedCornerShape(12.dp)){
                                Icon(Icons.Default.Add,null)
                                Text(tr(R.string.pick),Modifier.padding(8.dp),style=MaterialTheme.typography.titleMedium)
                            }
                        }
                        item {
                            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                for((i,label) in listOf(R.string.photo,R.string.scan).withIndex()){
                                    Surface(onClick={activity.pick(if(i==0)Tool.Pdf else Tool.Scan,mime="image/*")},
                                        modifier=Modifier.weight(1f),shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.surfaceContainer,contentColor=MaterialTheme.colorScheme.onSurface){
                                        Column(Modifier.padding(16.dp)){
                                            Mark(i==1)
                                            Spacer(Modifier.height(18.dp))
                                            Text(tr(label),fontWeight=FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            Row(Modifier.fillMaxWidth().padding(top=20.dp),verticalAlignment=Alignment.CenterVertically){
                                Text(tr(R.string.recent),Modifier.weight(1f),fontSize=21.sp,fontWeight=FontWeight.SemiBold)
                                if(vm.history.isNotEmpty()) TextButton({vm.tab=2}){Text(tr(R.string.history))}
                            }
                            HorizontalDivider(Modifier.padding(top=12.dp))
                        }
                    }
                    if(vm.tab==1){
                        item {
                            val tools=listOf(R.string.photo_hint to {activity.pick(mime="image/*")},
                                R.string.pdf_hint to {activity.pick(mime="application/pdf")},
                                R.string.txt_hint to {activity.pick(mime="text/plain")},
                                R.string.scan to {activity.pick(Tool.Scan)},R.string.camera to {activity.capture(false)},
                                R.string.scan_doc to {activity.capture(false,Tool.Pdf)},
                                R.string.video_tool to {activity.pick(mime="video/*")},
                                R.string.audio_tool to {activity.pick(mime="audio/*")},
                                R.string.archive_tool to {activity.pick(Tool.Zip)},
                                R.string.unpack to {activity.pick(mime="application/zip")})
                            val marks=listOf("IMG","PDF","TXT","OCR","CAM","A4","MP4","AAC","ZIP","ZIP")
                            for((i,tool) in tools.withIndex()){
                                val (label,click)=tool
                                Row(Modifier.fillMaxWidth().clickable {click()}.padding(vertical=17.dp),verticalAlignment=Alignment.CenterVertically){
                                    Text(marks[i],Modifier.width(48.dp),color=MaterialTheme.colorScheme.primary,fontSize=12.sp,fontWeight=FontWeight.Bold)
                                    Text(tr(label),Modifier.weight(1f),style=MaterialTheme.typography.bodyLarge)
                                    Text("›",fontSize=23.sp,color=MaterialTheme.colorScheme.primary)
                                }
                                HorizontalDivider()
                            }
                        }
                    } else {
                        if(vm.history.isEmpty()) item {EmptyFiles()}
                        items(vm.history.take(if(vm.tab==0)5 else 100)){FileRow(it,vm,activity,true)}
                        if(vm.tab==2 && vm.history.isNotEmpty()) item { TextButton({vm.record(emptyList())}){Text(tr(R.string.clear))} }
                    }
                }
            }
        }
    }
    progress?.let { p ->
        Dialog(onDismissRequest=vm::cancel){
            Surface(shape=RoundedCornerShape(20.dp)){
                Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                    Text(tr(p.label)+if(p.total>0)"  ${p.index+1} / ${p.total}" else "")
                    if(p.total>1) LinearProgressIndicator({p.index.toFloat()/p.total}) else LinearProgressIndicator()
                    TextButton(vm::cancel){Text(tr(R.string.cancel))}
                }
            }
        }
    }
    vm.message?.let { msg ->
        AlertDialog(onDismissRequest={vm.message=null},text={Text(msg)},confirmButton={TextButton({vm.message=null}){Text("OK")}})
    }
}

@Composable fun FileRow(file:ResultFile,vm:Studio,a:MainActivity,history:Boolean){
    var menu by remember(file){ mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { a.deliver(listOf(file),false) }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text(file.name,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Medium)
            Text(file.mime.substringAfter('/').uppercase()+"  ·  "+Formatter.formatFileSize(a,file.bytes),style=MaterialTheme.typography.bodySmall)
        }
        IconButton({a.deliver(listOf(file),true)}){Icon(Icons.Default.Share,tr(R.string.share))}
        Box {
            var prompt by remember(file){ mutableIntStateOf(0) }
            var name by remember(file){mutableStateOf(file.name.substringBeforeLast('.'))}
            val copy=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()){ uri ->
                if(uri!=null) vm.copyTo(file,uri)
            }
            IconButton({menu=true}){Icon(Icons.Default.MoreVert,tr(R.string.more))}
            DropdownMenu(menu,{menu=false}){
                DropdownMenuItem({Text(tr(R.string.export))},{menu=false;copy.launch(null)})
                DropdownMenuItem({Text(tr(R.string.rename_file))},{menu=false;prompt=1})
                if(history) DropdownMenuItem({Text(tr(R.string.forget))},{vm.record(vm.history-file);menu=false})
                DropdownMenuItem({Text(tr(R.string.delete_file))},{menu=false;prompt=2})
            }
            if(prompt!=0) AlertDialog(onDismissRequest={prompt=0},
                title={Text(tr(if(prompt==1)R.string.rename_file else R.string.delete_file))},
                text={if(prompt==1) OutlinedTextField(name,{name=it.take(75)},singleLine=true) else Text(file.name)},
                dismissButton={TextButton({prompt=0}){Text(tr(R.string.cancel))}},
                confirmButton={TextButton({vm.manage(file,if(prompt==1)name else null);prompt=0},enabled=prompt==2 || name.isNotBlank()){Text("OK")}})
        }
    }
    HorizontalDivider()
}
@Composable fun Destination(vm:Studio,a:MainActivity){
    FlowRow {
        TextButton({a.chooseFolder()}){Text(tr(if(vm.folder==null) R.string.choose else R.string.selected_folder))}
        if(Build.VERSION.SDK_INT>=29) TextButton({vm.destination(null)},enabled=vm.folder!=null){Text(tr(R.string.downloads))}
    }
}
