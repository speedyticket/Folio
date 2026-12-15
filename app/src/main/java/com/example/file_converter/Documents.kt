package com.example.file_converter

import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.text.*
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.ensureActive
import java.io.*
import kotlin.coroutines.coroutineContext
import kotlin.math.*

class Documents(val dir:File,val opt:Options){
    private fun memory()=MemoryUsageSetting.setupTempFileOnly(512L*1024*1024).setTempDir(dir)
    private fun fresh()=PDDocument(memory())
    private fun name(index:Int)=File(dir,safeName(opt.name)+(if(index==0) "" else "_%03d".format(java.util.Locale.ROOT,index))+".pdf")

    // Keep compressed pages on disk. Check the actual PDF size before export.
    suspend fun photos(images:List<File>,layers:List<List<Line>>):List<File>{
        if(opt.tool==Tool.Searchable && layers.all { it.isEmpty() }) throw Problem(R.string.empty)
        val limit=if(opt.limit==0) Long.MAX_VALUE else opt.limit*1024L*1024
        val results=mutableListOf<File>()
        suspend fun part(group:List<File>){
            val target=name(if(group.size==images.size) 0 else results.size+1)
            fresh().use { doc ->
                val font=if(layers.isEmpty())null else com.tom_roush.pdfbox.pdmodel.font.PDType0Font.load(doc,File("/system/fonts/Roboto-Regular.ttf"))
                for(file in group){
                    coroutineContext.ensureActive()
                    val image=file.inputStream().use { JPEGFactory.createFromStream(doc,it) }
                    val w=image.width.toFloat()
                    val h=image.height.toFloat()
                    val scale=842f/max(w,h)
                    val paper=when(opt.paper){
                        1 -> PDRectangle.A4
                        2 -> PDRectangle(842f,595f)
                        3 -> PDRectangle.LETTER
                        else -> PDRectangle(w*scale+2*opt.margin,h*scale+2*opt.margin)
                    }
                    val page=PDPage(paper)
                    doc.addPage(page)
                    val k=min((paper.width-2*opt.margin)/w,(paper.height-2*opt.margin)/h)
                    PDPageContentStream(doc,page).use {
                        it.drawImage(image,(paper.width-w*k)/2,(paper.height-h*k)/2,w*k,h*k)
                        if(font!=null){
                            it.setRenderingMode(com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode.NEITHER)
                            for(line in layers[images.indexOf(file)]){
                                val r=line.rect
                                val str=line.text.map { ch -> try {font.encode(ch.toString());ch} catch(_:IllegalArgumentException){' '} }.joinToString("")
                                val width=font.getStringWidth(str)
                                if(width<=0)continue
                                val size=max(.1f,r.height()*h*k*.6f)
                                it.beginText()
                                it.setFont(font,size)
                                it.setHorizontalScaling(r.width()*w*k*100000f/(width*size))
                                it.newLineAtOffset((paper.width-w*k)/2+r.left*w*k,(paper.height+h*k)/2-(r.bottom-r.height()*.22f)*h*k)
                                it.showText(str)
                                it.endText()
                            }
                        }
                    }
                }
                doc.save(target)
            }
            if(target.length()<=limit) results.add(target)
            else {
                target.delete()
                if(group.size==1) throw Problem(R.string.too_small)
                part(group.take(group.size/2))
                part(group.drop(group.size/2))
            }
        }
        var batch=mutableListOf<File>()
        var bytes=0L
        for(image in images){
            if(batch.isNotEmpty() && bytes+image.length()>limit){
                part(batch)
                batch=mutableListOf()
                bytes=0
            }
            batch.add(image)
            bytes+=image.length()+2048
        }
        part(batch)
        return results
    }

    suspend fun edit(inputs:List<Pair<File,Source>>,outputs:MutableList<File>,text:MutableList<String>,tick:(Int,Int)->Unit){
        var total=0
        fresh().use { merged ->
            for((file,source) in inputs){
                PDDocument.load(file,memory()).use { doc ->
                    if(doc.isEncrypted) throw Problem(R.string.locked)
                    val indices=source.page?.let {listOf(it)}?:pages(opt.range,doc.numberOfPages)
                    total+=indices.size
                    if(total>MAX) throw Problem(R.string.too_many)
                    for((i,p) in indices.withIndex()){
                        coroutineContext.ensureActive()
                        tick(i,indices.size)
                        val original=doc.getPage(p)
                        fun copyTo(dest:PDDocument){
                            val page=dest.importPage(original)
                            page.resources=original.resources
                            page.rotation=(original.rotation+source.rotation)%360
                        }
                        when(opt.tool){
                            Tool.Text -> text.add(PDFTextStripper().apply { startPage=p+1; endPage=p+1 }.getText(doc).trim())
                            Tool.Split -> fresh().use { single ->
                                copyTo(single)
                                val target=name(outputs.size+1)
                                single.save(target)
                                outputs.add(target)
                            }
                            else -> copyTo(merged)
                        }
                        if(outputs.sumOf { it.length() }>MAX_BYTES || text.sumOf { it.length }>500000) throw Problem(R.string.large)
                    }
                    // Clone resources before closing the input scratch file.
                    if(opt.tool==Tool.Pdf){
                        val clone=com.tom_roush.pdfbox.multipdf.PDFCloneUtility(merged)
                        for(i in merged.numberOfPages-indices.size until merged.numberOfPages){
                            val page=merged.getPage(i)
                            val dict=page.cosObject
                            for(key in dict.keySet().toList()){
                                if(key!=com.tom_roush.pdfbox.cos.COSName.PARENT && key!=com.tom_roush.pdfbox.cos.COSName.CONTENTS)
                                    dict.setItem(key,clone.cloneForNewDocument(dict.getItem(key)))
                            }
                        }
                    }
                }
            }
            if(opt.tool==Tool.Pdf){
                val target=name(0)
                merged.save(target)
                outputs.add(target)
            }
        }
    }

    suspend fun txt(input:File,tick:(Int,Int)->Unit):File{
        val bytes=input.readBytes()
        val charset=when {
            bytes.take(2)==listOf((-1).toByte(),(-2).toByte()) || bytes.take(2)==listOf((-2).toByte(),(-1).toByte()) -> Charsets.UTF_16
            else -> charset(opt.encoding)
        }
        val text=charset.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
            .replace("\r\n","\n").replace('\r','\n').replace("\t","    ")
        if(text.length>200000 || '\u0000' in text) throw Problem(R.string.large)
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=12f }
        val layout=StaticLayout.Builder.obtain(text,0,text.length,paint,515).build()
        val file=name(0)
        val pdf=PdfDocument()
        try {
            var start=0
            var number=0
            while(start<layout.lineCount){
                coroutineContext.ensureActive()
                if(++number>MAX) throw Problem(R.string.too_many)
                tick(start,layout.lineCount)
                val top=layout.getLineTop(start)
                var end=start
                while(end+1<layout.lineCount && layout.getLineBottom(end+1)-top<=762) end++
                val page=pdf.startPage(PdfDocument.PageInfo.Builder(595,842,number).create())
                try {
                    page.canvas.clipRect(40,40,555,40+layout.getLineBottom(end)-top)
                    page.canvas.translate(40f,40f-top)
                    layout.draw(page.canvas)
                } finally { pdf.finishPage(page) }
                start=end+1
            }
            file.outputStream().use { pdf.writeTo(it) }
        } finally { pdf.close() }
        return file
    }
}
