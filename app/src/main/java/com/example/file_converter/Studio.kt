package com.example.file_converter

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import java.io.File
import java.util.UUID

data class Look(val mode:Int=0,val accent:String="38393B")
data class Progress(val label:Int,val index:Int=0,val total:Int=0)
class Studio(val app:Application):AndroidViewModel(app){
    private val prefs=app.getSharedPreferences("studio",0)
    private val files=Files(app)
    private val work=File(app.cacheDir,"work")
    var tab by mutableIntStateOf(0)
    var settings by mutableStateOf(false)
    var look by mutableStateOf(Look(prefs.getInt("mode",0),prefs.getString("accent",null)?:"38393B"))
    var rememberQuality by mutableStateOf(prefs.getBoolean("remember",true))
    var folder by mutableStateOf(prefs.getString("folder",null)?.let(Uri::parse))
    var sources by mutableStateOf(emptyList<Source>())
    var options by mutableStateOf(Options())
    var results by mutableStateOf(emptyList<ResultFile>())
    var history by mutableStateOf(loadHistory())
    var message by mutableStateOf<String?>(null)
    var quick by mutableStateOf<Tool?>(null)
    var pending:Tool?=null
    var append=false
    data class Request(val inputs:List<Uri>,val tool:Tool?)
    val queue=mutableStateListOf<Request>()
    fun next(){
        if(queue.isEmpty() || status.value!=null)return
        val item=queue.removeAt(0)
        select(item.inputs,item.tool,instant=item.tool==Tool.Pdf)
    }
    fun expand(){
        val snapshot=sources
        runTask {
            val expanded=withContext(Dispatchers.IO){
                val list=mutableListOf<Source>()
                for(s in snapshot){
                    if(s.page!=null){
                        if(list.size>=MAX)throw Problem(R.string.too_many)
                        list.add(s.copy(order=list.size))
                        continue
                    }
                    val temp=File.createTempFile("pages",".pdf",app.cacheDir)
                    try {
                        app.contentResolver.openInputStream(s.uri)!!.use { src-> temp.outputStream().use {src.transfer(it,100L*1024*1024)} }
                        android.os.ParcelFileDescriptor.open(temp,android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                            android.graphics.pdf.PdfRenderer(fd).use { pdf ->
                                val indices=s.page?.let {listOf(it)}?:pages(options.range,pdf.pageCount)
                                if(list.size+indices.size>MAX)throw Problem(R.string.too_many)
                                indices.forEach { p ->list.add(s.copy(page=p,order=list.size)) }
                            }
                        }
                    } finally {temp.delete()}
                }
                list
            }
            sources=expanded
            options=options.copy(range="")
        }
    }
    private var job:Job?=null
    private val status=MutableStateFlow<Progress?>(null)
    val progress=status.asStateFlow()
    init {
        viewModelScope.launch(Dispatchers.IO){
            if(!prefs.getBoolean("clean3",false)){
                File(app.filesDir,"ocr").deleteRecursively()
                File(app.cacheDir,"camera").deleteRecursively()
                for(type in listOf("Image","PDF","Text","Archive","Video","Audio","Binary"))
                    app.deleteSharedPreferences("presets_"+type)
                prefs.edit().remove("profile").putBoolean("clean3",true).apply()
            }
            work.listFiles()?.filter { it.lastModified()<System.currentTimeMillis()-86400000L }
                ?.forEach { it.deleteRecursively() }
        }
    }
    fun appearance(value:Look){
        look=value
        prefs.edit().putInt("mode",look.mode).putString("accent",look.accent).apply()
    }
    fun remember(value:Boolean){
        rememberQuality=value
        prefs.edit().putBoolean("remember",value).apply()
    }
    fun destination(uri:Uri?){
        try {
            val flags=Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            if(uri!=null) app.contentResolver.takePersistableUriPermission(uri,flags)
            folder?.takeIf { it!=uri }?.let { runCatching { app.contentResolver.releasePersistableUriPermission(it,flags) } }
            folder=uri
            prefs.edit().putString("folder",uri?.toString()).apply()
        } catch(_:Exception){ message=app.getString(R.string.folder) }
    }
    private fun loadHistory()=runCatching {
        val array=JSONArray(prefs.getString("history","[]"))
        List(array.length()){ i ->
            val item=array.getJSONArray(i)
            ResultFile(Uri.parse(item.getString(0)),item.getString(1),item.getString(2),item.getLong(3),item.optLong(4),item.optInt(5))
        }
    }.getOrDefault(emptyList())
    fun record(items:List<ResultFile>){
        history=items.distinctBy { it.uri }.take(100)
        val data=JSONArray()
        history.forEach { data.put(JSONArray().put(it.uri.toString()).put(it.name).put(it.mime).put(it.bytes).put(it.created).put(it.pages)) }
        prefs.edit().putString("history",data.toString()).apply()
    }
    fun receive(intent:Intent){
        if(intent.action in listOf(Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE)){
            val tool=when(intent.component?.shortClassName){
                ".Pdf" -> Tool.Pdf
                else -> null
            }
            try {
                val items=incoming(intent)
                if(sources.isNotEmpty() || status.value!=null){
                    if(queue.size>=10)throw Problem(R.string.too_many)
                    queue.add(Request(items,tool))
                } else select(items,tool,instant=tool==Tool.Pdf)
            }
            catch(_:Exception){ message=app.getString(R.string.unreadable) }
        } else when(intent.action){
            "com.example.file_converter.pdf" -> quick=Tool.Pdf
        }
    }

    fun select(uris:List<Uri>,requested:Tool?,add:Boolean=false,instant:Boolean=false){
        if(uris.isEmpty()) return
        val old=if(add) sources else emptyList()
        runTask {
            val fresh=withContext(Dispatchers.IO){
                val unique=uris.distinct().filter { uri -> old.none { it.uri==uri } }
                if(unique.size+old.size>MAX) throw Problem(R.string.too_many)
                val first=(old.maxOfOrNull { it.order }?:-1)+1
                old+unique.mapIndexed { i,uri ->
                    ensureActive()
                    status.value=Progress(R.string.processing,i,unique.size)
                    files.inspect(uri,first+i)
                }
            }
            val kind=fresh.first().kind
            val mixed=fresh.any {it.kind!=kind}
            val onlyZip=mixed || kind==Kind.Binary || (fresh.size>1 && kind in listOf(Kind.Audio,Kind.Video))
            if(onlyZip && (fresh.size<2 || requested!=null && requested!=Tool.Zip)) throw Problem(R.string.unsupported)
            if(requested!=null && requested!=Tool.Zip && requested !in toolsFor(kind)) throw Problem(R.string.unsupported)
            if(!add){
                val tool=if(onlyZip) Tool.Zip else requested?:toolsFor(kind).first()
                options=Options(tool,safeName(fresh.first().name.substringBeforeLast('.')),
                    quality=if(rememberQuality) prefs.getInt("quality",85).coerceIn(1,100) else 85,
                    edge=if(rememberQuality) prefs.getInt("edge",2200).coerceIn(320,4096) else 2200)
            }
            sources=fresh
            settings=false
            results=emptyList()
            if(instant && kind==Kind.Image) export()
        }
    }
    fun runTask(action:suspend ()->Unit){
        if(status.value!=null)return
        message=null
        status.value=Progress(R.string.processing)
        job=viewModelScope.launch {
            try { action() }
            catch(c:CancellationException){ message=app.getString(R.string.cancelled);throw c }
            catch(e:Problem){ message=listOf(app.getString(e.id),e.detail).filter(String::isNotBlank).joinToString("\n") }
            catch(_:OutOfMemoryError){ message=app.getString(R.string.memory) }
            catch(_:IllegalArgumentException){ message=app.getString(R.string.invalid) }
            catch(_:SecurityException){ message=app.getString(R.string.missing) }
            catch(_:java.io.FileNotFoundException){ message=app.getString(R.string.missing) }
            catch(_:com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException){ message=app.getString(R.string.locked) }
            catch(_:Exception){ message=app.getString(R.string.error) }
            finally { status.value=null }
        }
    }
    fun convert()=runTask { export() }

    private suspend fun export(){
        val inputs=sources
        val opt=options
        val target=folder
        if(target==null && Build.VERSION.SDK_INT<29) throw Problem(R.string.folder)
        if(rememberQuality) prefs.edit().putInt("quality",opt.quality).putInt("edge",opt.edge).apply()
        val dir=File(work,UUID.randomUUID().toString())
        try {
            val engine=Engine(app,dir,opt){ i,n -> status.value=Progress(R.string.processing,i,n) }
            val batch=withContext(Dispatchers.IO){
                check(dir.mkdirs())
                engine.process(inputs)
            }
            val saved=files.save(batch,opt.tool.mime,target){ i,n -> status.value=Progress(R.string.saving,i,n) }
            results=saved.map { it.copy(pages=if(opt.tool==Tool.Split) 1 else engine.pageCount) }
            record(results+history)
        } finally { withContext(NonCancellable+Dispatchers.IO){ dir.deleteRecursively() } }
    }
    fun cancel(){ job?.cancel() }
    fun manage(file:ResultFile,newName:String?){
        runTask {
            val updated=withContext(Dispatchers.IO){
                val cr=app.contentResolver
                val doc=android.provider.DocumentsContract.isDocumentUri(app,file.uri)
                if(file.uri.authority!="media" && !doc) throw Problem(R.string.missing)
                if(newName==null){
                    val removed=if(doc) android.provider.DocumentsContract.deleteDocument(cr,file.uri)
                        else cr.delete(file.uri,null,null)==1
                    if(!removed) throw Problem(R.string.missing)
                    null
                } else {
                    val name=safeName(newName)+"."+file.name.substringAfterLast('.')
                    val uri=if(doc) android.provider.DocumentsContract.renameDocument(cr,file.uri,name) ?: throw Problem(R.string.missing)
                    else {
                        val values=android.content.ContentValues().apply { put("_display_name",name) }
                        if(cr.update(file.uri,values,null,null)!=1) throw Problem(R.string.missing)
                        file.uri
                    }
                    val actual=cr.query(uri,arrayOf("_display_name"),null,null,null)?.use { if(it.moveToFirst())it.getString(0) else null }
                    file.copy(uri=uri,name=actual?:name)
                }
            }
            fun replace(items:List<ResultFile>)=items.mapNotNull { if(it.uri==file.uri) updated else it }
            record(replace(history))
            results=replace(results)
        }
    }
    fun copyTo(file:ResultFile,tree:Uri){
        runTask {
            val dir=File(work,UUID.randomUUID().toString())
            try {
                val tmp=withContext(Dispatchers.IO){
                    check(dir.mkdirs())
                    val target=File(dir,safeName(file.name.substringBeforeLast('.'))+"."+safeName(file.name.substringAfterLast('.')))
                    val stream=app.contentResolver.openInputStream(file.uri) ?: throw Problem(R.string.missing)
                    stream.use { input -> target.outputStream().use { input.transfer(it,MAX_BYTES) } }
                    target
                }
                val saved=files.save(listOf(tmp),file.mime,tree){_,_->}
                record(saved.map { it.copy(pages=file.pages) }+history)
                message=app.getString(R.string.done)+" · "+saved.single().name
            } finally { withContext(NonCancellable+Dispatchers.IO){dir.deleteRecursively()} }
        }
    }
    fun back(){
        when {
            status.value!=null -> cancel()
            settings -> settings=false
            results.isNotEmpty() -> results=emptyList()
            sources.isNotEmpty() -> sources=emptyList()
            else -> tab=0
        }
        message=null
    }
}
