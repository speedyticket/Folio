package com.example.file_converter

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.ensureActive
import java.io.*
import kotlin.coroutines.coroutineContext

const val MAX_BYTES=512L*1024*1024
class Engine(val context:Context,val dir:File,val opt:Options,val tick:(Int,Int)->Unit){
    private val docs=Documents(dir,opt)
    private val outputs=mutableListOf<File>()
    private val text=mutableListOf<String>()
    private val photos=mutableListOf<File>()
    private val reader=Reader(context,opt.language)
    private var count=0

    suspend fun process(sources:List<Source>,edited:String?):Pair<List<File>,String?> {
        PDFBoxResourceLoader.init(context)
        val pdfs=mutableListOf<Pair<File,Source>>()
        if(edited!=null){
            if(edited.isBlank()) throw Problem(R.string.empty)
            val file=File(dir,safeName(opt.name)+".txt")
            file.writeText(edited)
            return listOf(file) to null
        }
        reader.use {
            for((i,s) in sources.withIndex()){
                coroutineContext.ensureActive()
                tick(i,sources.size)
                val file=File(dir,"input$i")
                val limit=if(s.kind==Kind.Text) 1048576L else 100L*1024*1024
                val stream=context.contentResolver.openInputStream(s.uri) ?: throw Problem(R.string.unreadable,s.name)
                stream.use { input -> file.outputStream().use { input.transfer(it,limit) } }
                if(dir.usableSpace<32L*1024*1024 || dir.listFiles().orEmpty().sumOf { it.length() }>MAX_BYTES) throw Problem(R.string.large)
                when(s.kind){
                    Kind.Text -> outputs.add(docs.txt(file,tick))
                    Kind.Image -> {
                        if(!opt.firstFrame && animated(file)) throw Problem(R.string.animation,s.name)
                        consume(decode(file,s,opt.edge,opt.contrast))
                    }
                    Kind.PDF -> if(opt.tool in listOf(Tool.Pdf,Tool.Split,Tool.Text)){
                        pdfs.add(file to s)
                        continue
                    } else render(file,s)
                }
                file.delete()
            }
        }
        if(pdfs.isNotEmpty()) docs.edit(pdfs,outputs,text,tick)
        if(photos.isNotEmpty()) outputs.addAll(docs.photos(photos))
        if(text.isNotEmpty()){
            if(text.all { it.isBlank() }) throw Problem(R.string.empty)
            return emptyList<File>() to text.joinToString("\n\n———\n\n") { it.ifBlank { context.getString(R.string.empty_page) } }
        }
        if(outputs.isEmpty() || outputs.sumOf { it.length() }>MAX_BYTES) throw Problem(R.string.large)
        return outputs to null
    }

    private suspend fun consume(bitmap:Bitmap){
        try {
            coroutineContext.ensureActive()
            if(++count>MAX) throw Problem(R.string.too_many)
            when(opt.tool){
                Tool.Scan -> {
                    text.add(reader.read(bitmap))
                    if(text.sumOf { it.length }>500000) throw Problem(R.string.large)
                }
                Tool.Pdf -> {
                    val photo=File(dir,"photo$count.jpg")
                    bitmap.write(photo,Tool.JPEG,opt.quality)
                    photos.add(photo)
                }
                else -> {
                    val out=File(dir,safeName(opt.name)+"_"+count.toString().padStart(3,'0')+"."+opt.tool.ext)
                    bitmap.write(out,opt.tool,opt.quality)
                    outputs.add(out)
                    if(outputs.sumOf { it.length() }>MAX_BYTES) throw Problem(R.string.large)
                }
            }
        } finally { bitmap.recycle() }
    }

    private suspend fun render(file:File,s:Source){
        ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { pdf ->
                val selected=pages(opt.range,pdf.pageCount)
                for((i,p) in selected.withIndex()){
                    coroutineContext.ensureActive()
                    tick(i,selected.size)
                    pdf.openPage(p).use { page ->
                        val k=minOf(opt.edge.toDouble()/maxOf(page.width,page.height), kotlin.math.sqrt(6500000.0/page.width/page.height))
                        val bitmap=Bitmap.createBitmap(maxOf(1,(page.width*k).toInt()),maxOf(1,(page.height*k).toInt()),Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        } catch(t:Throwable){ bitmap.recycle(); throw t }
                        consume(bitmap)
                    }
                }
            }
        }
    }

    private fun animated(file:File)=RandomAccessFile(file,"r").use { input ->
        val header=ByteArray(32)
        input.read(header)
        val h=String(header,Charsets.ISO_8859_1)
        if(h.startsWith("GIF8")) return@use true
        if(h.startsWith("WEBPVP8X",8)) return@use header[20].toInt() and 2 !=0
        if(h.startsWith("\u0089PNG")){
            input.seek(8)
            while(input.filePointer+12<=input.length()){
                val size=input.readInt().toLong() and 0xffffffffL
                when(input.readInt()){
                    0x6163544c -> return@use true
                    0x49444154 -> break
                }
                input.seek(input.filePointer+size+4)
            }
        }
        false
    }
}
