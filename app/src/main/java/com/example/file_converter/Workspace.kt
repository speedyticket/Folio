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
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Workspace(vm:Studio,activity:MainActivity){
    val progress by vm.progress.collectAsStateWithLifecycle()
    val tabs=listOf(tr(R.string.home),tr(R.string.tools),tr(R.string.history))
    LaunchedEffect(vm.send,progress){
        if(vm.send && progress==null){vm.send=false;activity.deliver(vm.results,true)}
    }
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
    val colors=MaterialTheme.colorScheme
    val tabsSettings=tr(R.string.settings)
    val rail=androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width>=with(androidx.compose.ui.platform.LocalDensity.current){700.dp.roundToPx()}
    Scaffold { padding ->
        Row(Modifier.fillMaxSize().padding(padding).imePadding()){
            if(main && rail) NavigationRail(containerColor=colors.surface){
                tabs.forEachIndexed { i,label ->
                    NavigationRailItem(vm.tab==i,{vm.tab=i},{MarkIcon(Mark.entries[i])},label={Text(label)})
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight(),horizontalAlignment=Alignment.CenterHorizontally){
                Row(Modifier.widthIn(max=640.dp).fillMaxWidth().padding(start=if(main)20.dp else 4.dp,end=6.dp)
                    .heightIn(min=72.dp),verticalAlignment=Alignment.CenterVertically){
                    if(!main) IconButton(vm::back){Icon(Icons.AutoMirrored.Filled.ArrowBack,tr(R.string.back))}
                    val title=when {
                        vm.settings -> if(vm.section<0)tr(R.string.settings) else tr(settingNames[vm.section])
                        vm.results.isNotEmpty() -> tr(R.string.done)
                        !main && vm.options.tool==Tool.Zip -> tr(R.string.create_zip)
                        !main -> tr(R.string.convert)
                        vm.tab==0 -> tr(R.string.app_name)
                        else -> tabs[vm.tab]
                    }
                    Text(title,Modifier.weight(1f).semantics {heading()},fontSize=if(main)30.sp else 23.sp,
                        lineHeight=32.sp,letterSpacing=(-.8).sp,fontWeight=FontWeight.Bold)
                    if(vm.queue.isNotEmpty()) TextButton({if(main)vm.next() else pending=true}){Text(tr(R.string.pending)+" "+vm.queue.size)}
                    if(main && vm.tab==2 && vm.history.isNotEmpty()){
                        var menu by remember { mutableStateOf(false) }
                        var ask by remember { mutableStateOf(false) }
                        Box {
                            IconButton({menu=true}){Icon(Icons.Default.MoreVert,tr(R.string.more))}
                            DropdownMenu(menu,{menu=false}){
                                DropdownMenuItem({Text(tr(R.string.clear))},{menu=false;ask=true})
                            }
                        }
                        if(ask) AlertDialog({ask=false},title={Text(tr(R.string.clear))},text={Text(tr(R.string.keep))},
                            confirmButton={TextButton({vm.record(emptyList());ask=false}){Text("OK")}},
                            dismissButton={TextButton({ask=false}){Text(tr(R.string.cancel))}})
                    }
                    if(main) IconButton({vm.settings=true},Modifier.semantics {contentDescription=tabsSettings}){
                        MarkIcon(Mark.Sliders)
                    } else if(!vm.settings) IconButton({vm.results=emptyList();vm.sources=emptyList();vm.tab=0}){
                        Icon(Icons.Default.Home,tr(R.string.home))
                    }
                }
                Box(Modifier.widthIn(max=640.dp).fillMaxWidth().weight(1f)){
                    when {
                        vm.settings -> Settings(vm,activity)
                        vm.results.isNotEmpty() -> Results(vm,activity)
                        !main -> Editor(vm,activity)
                        else -> Crossfade(vm.tab,label="tab"){ index ->
                            LazyColumn(contentPadding=PaddingValues(20.dp,8.dp,20.dp,24.dp)){
                                if(index==1) item { Tools(activity) }
                                else {
                                    if(index==0)item { Home(vm,activity) }
                                    if(vm.history.isEmpty()) item {
                                        Row(Modifier.fillMaxWidth().padding(vertical=28.dp),verticalAlignment=Alignment.CenterVertically){
                                            Paper(colors.onSurfaceVariant,null,46.dp)
                                            Column(Modifier.padding(start=16.dp)){
                                                Text(tr(R.string.none),fontSize=15.sp,fontWeight=FontWeight.Medium)
                                                Text(tr(R.string.tip),fontSize=13.sp,lineHeight=18.sp,color=colors.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    items(vm.history.take(if(index==0)5 else 100),key={it.uri.toString()}){FileRow(it,vm,activity,true)}
                                }
                            }
                        }
                    }
                }
                if(main && !rail){
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth()){
                        tabs.forEachIndexed { i,label ->
                            val active=vm.tab==i
                            val span by animateDpAsState(if(active)36.dp else 0.dp,label="selection")
                            Column(Modifier.weight(1f).selectable(active,role=Role.Tab){vm.tab=i}
                                .padding(bottom=9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                Box(Modifier.width(span).height(3.dp).background(colors.primary))
                                Spacer(Modifier.height(9.dp))
                                val ink=if(active)colors.primary else colors.onSurfaceVariant
                                MarkIcon(Mark.entries[i],22.dp,ink)
                                Text(label,fontSize=12.sp,color=ink,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
                            }
                        }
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
    val single=!history && vm.results.size==1
    Row(verticalAlignment=Alignment.CenterVertically){
    if(!single) Row(Modifier.weight(1f).clickable { a.deliver(listOf(file),false) }.padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        FileInfo(file,Modifier.weight(1f))
        IconButton({a.deliver(listOf(file),true)}){Icon(Icons.Default.Share,tr(R.string.share))}
    }
        Box {
            var prompt by remember(file){ mutableIntStateOf(0) }
            var name by remember(file){mutableStateOf(file.name.substringBeforeLast('.'))}
            val copy=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()){ uri ->
                if(uri!=null) vm.copyTo(file,uri)
            }
            if(single) Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally){
                Paper(MaterialTheme.colorScheme.primary,Mark.Check,86.dp)
                Spacer(Modifier.height(16.dp))
                FileInfo(file,Modifier.fillMaxWidth(),true)
                Spacer(Modifier.height(24.dp))
                Primary(tr(R.string.share),Mark.Arrow){a.deliver(listOf(file),true)}
                Action(tr(R.string.open)){a.deliver(listOf(file),false)}
                Action(tr(R.string.rename_file)){prompt=1}
                Action(tr(R.string.export)){copy.launch(null)}
            } else IconButton({menu=true}){Icon(Icons.Default.MoreVert,tr(R.string.more))}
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
    if(!single) HorizontalDivider()
}
@Composable fun Destination(vm:Studio,a:MainActivity){
    FlowRow {
        TextButton({a.chooseFolder()}){Text(tr(if(vm.folder==null) R.string.choose else R.string.selected_folder))}
        if(Build.VERSION.SDK_INT>=29 && vm.folder!=null) TextButton({vm.destination(null)}){Text(tr(R.string.downloads))}
        else if(Build.VERSION.SDK_INT>=29) Text(tr(R.string.downloads),Modifier.padding(vertical=13.dp),
            color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=13.sp)
    }
}

@Composable fun FileInfo(file:ResultFile,modifier:Modifier,single:Boolean=false){
    val c=MaterialTheme.colorScheme
    val details=listOfNotNull(file.name.substringAfterLast('.',file.mime.substringAfter('/')).uppercase(java.util.Locale.ROOT),
        if(file.bytes>0)Formatter.formatFileSize(androidx.compose.ui.platform.LocalContext.current.createConfigurationContext(androidx.compose.ui.platform.LocalConfiguration.current),file.bytes) else null,
        if(file.pages>0) tr(if(file.pages==1)R.string.one_page else R.string.count_pages,file.pages) else null,
        if(file.created>0) DateFormat.getDateInstance(DateFormat.SHORT,androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).format(Date(file.created)) else null)
    Row(modifier,verticalAlignment=Alignment.CenterVertically){
        if(!single){
            MarkIcon(when {
                file.mime.startsWith("image/")->Mark.Photo
                file.mime.startsWith("audio/") || file.mime.startsWith("video/")->Mark.Media
                else->Mark.File
            },26.dp,c.primary)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f),horizontalAlignment=if(single)Alignment.CenterHorizontally else Alignment.Start){
            Text(file.name,maxLines=if(single)4 else 2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Medium,
                fontSize=if(single)22.sp else 15.sp)
            Text(details.joinToString("  ·  "),fontSize=12.sp,lineHeight=17.sp,color=c.onSurfaceVariant)
        }
    }
}

@Composable fun Primary(label:String,mark:Mark,enabled:Boolean=true,click:()->Unit){
    Button(click,Modifier.fillMaxWidth().heightIn(min=56.dp),enabled=enabled,shape=RoundedCornerShape(10.dp)){
        Text(label,Modifier.weight(1f),fontSize=18.sp)
        MarkIcon(mark)
    }
}
@Composable fun Action(label:String,minHeight:Dp=51.dp,click:()->Unit){
    Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=click).heightIn(min=minHeight),
        verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(1f))
        MarkIcon(Mark.Arrow,17.dp,MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}

@Composable fun Results(vm:Studio,a:MainActivity){
    val files=vm.results
    LazyColumn(contentPadding=PaddingValues(20.dp)){
        if(files.size>1) item {
            Text(tr(R.string.batch,files.size)+"  ·  "+Formatter.formatFileSize(vm.localized(),files.sumOf { it.bytes }),Modifier.padding(bottom=16.dp))
            Primary(tr(R.string.share_all),Mark.Arrow){a.deliver(files,true)}
        }
        if(files.size==1)item {FileRow(files.first(),vm,a,false)}
        item {
            Action(tr(R.string.again)){vm.convert()}
            Action(tr(R.string.change)){vm.back()}
        }
        if(files.size>1) items(files,key={it.uri.toString()}){FileRow(it,vm,a,false)}
    }
}

@Composable fun Home(vm:Studio,a:MainActivity){
    val colors=MaterialTheme.colorScheme
    val hero=if(vm.look.accent=="CE123C")colors.onSurface else colors.primary
    Row(Modifier.fillMaxWidth().background(hero,RoundedCornerShape(14.dp))
        .clickable(role=Role.Button){a.pick()}.padding(20.dp,24.dp),
        verticalAlignment=Alignment.CenterVertically){
        Column(Modifier.weight(1f)){
            Text(tr(R.string.pick),fontSize=22.sp,fontWeight=FontWeight.SemiBold,color=colors.onPrimary)
            Text(tr(R.string.local),fontSize=13.sp,lineHeight=18.sp,color=colors.onPrimary.copy(alpha=.83f))
        }
        Paper(colors.onPrimary,Mark.Plus,66.dp)
    }
    Row(Modifier.padding(vertical=16.dp).height(IntrinsicSize.Min)){
        vm.slots.forEachIndexed { i,index ->
            val entry=operations[index]
            if(i==1)VerticalDivider(Modifier.padding(vertical=8.dp))
            Column(Modifier.weight(1f).clickable(role=Role.Button){
                entry.open(a)
            }.padding(start=if(i==1)18.dp else 2.dp,top=10.dp,bottom=10.dp)){
                MarkIcon(entry.mark,26.dp,colors.primary)
                Text(tr(entry.title),Modifier.padding(top=10.dp),fontWeight=FontWeight.Medium,fontSize=16.sp)
                Text(entry.note,fontSize=12.sp,color=colors.onSurfaceVariant)
            }
        }
    }
    Row(Modifier.fillMaxWidth().clickable {vm.tab=2}.heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
        Text(tr(R.string.recent),Modifier.weight(1f),fontSize=19.sp,fontWeight=FontWeight.SemiBold)
        MarkIcon(Mark.Arrow,20.dp)
    }
    HorizontalDivider()
}
@Composable fun Group(name:String,mark:Mark,first:Boolean=false){
    Row(Modifier.padding(top=if(first) 2.dp else 24.dp,bottom=5.dp),verticalAlignment=Alignment.CenterVertically){
        MarkIcon(mark,20.dp,MaterialTheme.colorScheme.primary)
        Text(name,Modifier.padding(start=10.dp).semantics {heading()},color=MaterialTheme.colorScheme.primary,
            fontWeight=FontWeight.Bold,fontSize=18.sp)
    }
}
@Composable fun Tools(a:MainActivity){
    operations.forEach { op ->
        when(op.title){
            R.string.photo -> Group(tr(R.string.images),Mark.Photo,first=true)
            R.string.merge -> Group("PDF",Mark.Sheets)
            R.string.video_tool -> Group(tr(R.string.media),Mark.Media)
            R.string.create_zip -> Group(tr(R.string.archives),Mark.File)
        }
        val label=if(op.title==R.string.quick_image) R.string.image_formats else op.title
        Action(tr(label),minHeight=57.dp){op.open(a)}
    }
}
