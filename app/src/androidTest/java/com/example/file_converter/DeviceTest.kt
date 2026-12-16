package com.example.file_converter

import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    val app=InstrumentationRegistry.getInstrumentation().targetContext
    val root=File(app.cacheDir,"integration").apply { mkdirs() }
    @After fun cleanup(){root.deleteRecursively()}
    fun source(file:File,kind:Kind)=Source(Uri.fromFile(file),file.name,kind,0,0)
    fun image(text:String):File{
        val bitmap=Bitmap.createBitmap(980,135,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        Canvas(bitmap).drawText(text,24f,78f,Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=40f })
        val file=File(root,"image.png")
        bitmap.write(file,Tool.PNG,100)
        bitmap.recycle()
        return file
    }
    fun engine(o:Options)=Engine(app,File(root,java.util.UUID.randomUUID().toString()).apply {mkdirs()},o){_,_->}
    @Test fun pageEdits()=runBlocking {
        val s=source(image("Example"),Kind.Image)
        val pdf=engine(Options()).process(listOf(s,s.copy(rotation=90),s)).single()
        val input=source(pdf,Kind.PDF)
        val edited=listOf(input.copy(page=1),input.copy(page=0,rotation=90))
        val split=engine(Options(Tool.Split)).process(edited)
        assertEquals(2,split.size)
        split.forEach { f ->
            PdfRenderer(ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY)).use { doc ->
                assertEquals(1,doc.pageCount)
                doc.openPage(0).use {assertTrue(it.height>it.width)}
            }
        }
    }
    @Test fun many()=runBlocking {
        val s=source(image("Пример"),Kind.Image)
        val pdf=engine(Options()).process(List(101){s.copy(order=it)}).single()
        PdfRenderer(ParcelFileDescriptor.open(pdf,ParcelFileDescriptor.MODE_READ_ONLY)).use {assertEquals(101,it.pageCount)}
        val input=source(pdf,Kind.PDF)
        val images=engine(Options(Tool.PNG,range="101,2,1",edge=800)).process(listOf(input))
        assertEquals(3,images.size)
        val joined=engine(Options(Tool.Pdf,range="3,1")).process(listOf(input,input)).single()
        PdfRenderer(ParcelFileDescriptor.open(joined,ParcelFileDescriptor.MODE_READ_ONLY)).use {assertEquals(4,it.pageCount)}
    }
    @Test fun formats()=runBlocking {
        val s=source(image("PNG to JPEG / WebP"),Kind.Image)
        for(tool in listOf(Tool.PNG,Tool.JPEG,Tool.WebP)){
            val outputs=engine(Options(tool,edge=800)).process(listOf(s,s.copy(rotation=90)))
            assertEquals(2,outputs.size)
            val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
            BitmapFactory.decodeFile(outputs.last().path,bounds)
            assertEquals(tool.mime,bounds.outMimeType)
            assertEquals(800,bounds.outHeight)
        }
    }
    @Test fun cancellation(){
        val s=source(image("Test"),Kind.Image)
        assertThrows(CancellationException::class.java){
            runBlocking { Engine(app,root,Options()){_,_->throw CancellationException()}.process(listOf(s)) }
        }
    }
    @Test fun badImage(){
        val file=File(root,"bad.png").apply {writeText("broken")}
        assertThrows(Problem::class.java){runBlocking{engine(Options()).process(listOf(source(file,Kind.Image)))}}
    }
    @Test fun save()=runBlocking {
        val file=image("Test")
        val item=Files(app).save(listOf(file),"image/png",null){_,_->}.single()
        try { assertArrayEquals(file.readBytes(),app.contentResolver.openInputStream(item.uri)!!.use {it.readBytes()}) }
        finally {app.contentResolver.delete(item.uri,null,null)}
    }
}
