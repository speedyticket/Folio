package com.example.file_converter

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.*
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.ensureActive
import java.io.*
import kotlin.coroutines.coroutineContext
import kotlin.math.*

class Documents(val dir:File,val opt:Options){
    private fun memory()=MemoryUsageSetting.setupTempFileOnly(512L*1024*1024).setTempDir(dir)
    private fun fresh()=PDDocument(memory())
    private fun name(index:Int)=File(dir,safeName(opt.name)+(if(index==0) "" else "_%03d".format(java.util.Locale.ROOT,index))+".pdf")

    // Keep compressed pages on disk. Check the actual PDF size before export.
    suspend fun photos(images:List<File>):File {
        val target=name(0)
        fresh().use { doc ->
            for(file in images){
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
                    }
            }
            doc.save(target)
        }
        return target
    }

    suspend fun edit(inputs:List<Pair<File,Source>>,outputs:MutableList<File>,tick:(Int,Int)->Unit):Int{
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
                            Tool.Split -> fresh().use { single ->
                                copyTo(single)
                                val target=name(outputs.size+1)
                                single.save(target)
                                outputs.add(target)
                            }
                            else -> copyTo(merged)
                        }
                        if(outputs.sumOf { it.length() }>MAX_BYTES) throw Problem(R.string.large)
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
        return total
    }
}
