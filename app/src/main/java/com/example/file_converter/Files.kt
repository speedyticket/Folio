package com.example.file_converter

import android.content.*
import android.net.Uri
import android.os.Build
import android.provider.*
import androidx.core.content.IntentCompat
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID
import kotlin.coroutines.coroutineContext

data class Source(val uri:Uri,val name:String,val kind:Kind,val date:Long,val order:Int,
                  val rotation:Int=0,val crop:List<Int> = listOf(0,0,0,0),val tilt:Int=0,
                  val page:Int?=null,val corners:List<Float> = emptyList())
data class ResultFile(val uri:Uri,val name:String,val mime:String,val bytes:Long)
class Problem(val id:Int,val detail:String=""):IOException()
fun incoming(intent:Intent):List<Uri> {
    val items=linkedSetOf<Uri>()
    when(intent.action){
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent,Intent.EXTRA_STREAM,Uri::class.java)?.let(items::add)
        Intent.ACTION_SEND_MULTIPLE -> items.addAll(IntentCompat.getParcelableArrayListExtra(intent,Intent.EXTRA_STREAM,Uri::class.java).orEmpty())
        else -> return emptyList()
    }
    intent.clipData?.let { clip ->
        if(clip.itemCount>MAX) throw Problem(R.string.too_many)
        repeat(clip.itemCount){ clip.getItemAt(it).uri?.let(items::add) }
    }
    if(items.isEmpty() || items.any { it.scheme!="content" || it.authority.isNullOrBlank() ||
        it.authority=="com.example.file_converter.camera" }) throw Problem(R.string.unreadable)
    return items.toList()
}

class Files(private val app:Context){
    private val cr=app.contentResolver
    fun inspect(uri:Uri,order:Int):Source {
        var name="File ${order+1}"
        var date=0L
        cr.query(uri,null,null,null,null)?.use { c ->
            if(c.moveToFirst()){
                fun value(key:String)=c.getColumnIndex(key).takeIf { it>=0 }?.let { c.getString(it) }
                name=value("_display_name")?:name
                date=value("last_modified")?.toLongOrNull() ?: ((value("date_modified")?.toLongOrNull()?:0)*1000)
            }
        }
        val mime=cr.getType(uri).orEmpty()
        val header=cr.openInputStream(uri)?.buffered()?.use { stream ->
            val bytes=ByteArray(16)
            val n=stream.read(bytes)
            if(n<=0) throw Problem(R.string.unreadable,name)
            String(bytes,0,n,Charsets.ISO_8859_1)
        } ?: throw Problem(R.string.unreadable,name)
        val kind=when {
            mime.startsWith("video/") -> Kind.Video
            mime.startsWith("audio/") -> Kind.Audio
            name.endsWith(".zip",true) || mime=="application/zip" -> Kind.Archive
            header.startsWith("%PDF") || mime=="application/pdf" -> Kind.PDF
            mime.startsWith("image/") || name.substringAfterLast('.').lowercase() in listOf("png","jpg","jpeg","webp","bmp","heif","heic","gif","avif") -> Kind.Image
            name.endsWith(".txt",true) || mime=="text/plain" -> Kind.Text
            else -> Kind.Binary
        }
        return Source(uri,name,kind,date,order)
    }

    suspend fun save(files:List<File>,mime:String,folder:Uri?,progress:(Int,Int)->Unit):List<ResultFile>{
        val created=mutableListOf<Uri>()
        try {
            return withContext(Dispatchers.IO) {
            val result=files.mapIndexed { i,file ->
                coroutineContext.ensureActive()
                progress(i,files.size)
                if(file.length()==0L) throw Problem(R.string.empty)
                val uri=if(folder!=null){
                    val parent=DocumentsContract.buildDocumentUriUsingTree(folder,DocumentsContract.getTreeDocumentId(folder))
                    DocumentsContract.createDocument(cr,parent,outputMime(file,mime),file.name)
                } else if(Build.VERSION.SDK_INT>=29){
                    cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply {
                        put("_display_name",file.name)
                        put("mime_type",outputMime(file,mime))
                        put("relative_path","Download/File Converter")
                        put("is_pending",1)
                    })
                } else null
                if(uri==null) throw Problem(R.string.folder)
                created.add(uri)
                val out=cr.openOutputStream(uri,"w") ?: throw IOException()
                out.use { sink -> file.inputStream().use { it.transfer(sink,file.length()) } }
                val name=cr.query(uri,arrayOf("_display_name"),null,null,null)?.use { if(it.moveToFirst()) it.getString(0) else null }
                ResultFile(uri,name?:file.name,outputMime(file,mime),file.length())
            }
            if(folder==null) for(uri in created){
                coroutineContext.ensureActive()
                if(cr.update(uri,ContentValues().apply { put("is_pending",0) },null,null)!=1) throw IOException()
            }
            coroutineContext.ensureActive()
            result
            }
        } catch(e:Throwable){
            withContext(NonCancellable+Dispatchers.IO){
            for(uri in created) runCatching { if(folder==null) cr.delete(uri,null,null) else DocumentsContract.deleteDocument(cr,uri) }
            }
            throw e
        }
    }
}

private fun outputMime(file:File,mime:String)=if(mime!="*/*") mime else
    android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())?:"application/octet-stream"

suspend fun InputStream.transfer(out:OutputStream,limit:Long){
    val buffer=ByteArray(65536)
    var total=0L
    while(true){
        coroutineContext.ensureActive()
        val n=read(buffer)
        if(n<0) break
        total+=n
        if(total>limit) throw Problem(R.string.large)
        out.write(buffer,0,n)
    }
    if(total==0L) throw Problem(R.string.empty)
}
