package com.example.file_converter

import android.graphics.*
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import java.io.File
import kotlinx.coroutines.*
import android.os.Debug

class QualityTest {
    val app=InstrumentationRegistry.getInstrumentation().targetContext
    val root=File(app.cacheDir,"quality").apply {mkdirs()}
    @After fun done(){root.deleteRecursively()}
    fun engine(o:Options)=Engine(app,File(root,java.util.UUID.randomUUID().toString()).apply {mkdirs()},o){_,_->}
    fun source(file:File,k:Kind=Kind.Image)=Source(Uri.fromFile(file),file.name,k,0,0)
    @Test fun archives()=runBlocking {
        val files=listOf("one/документ.txt","two/документ.txt","image.png").mapIndexed { i,path ->
            File(root,path).apply {
                parentFile!!.mkdirs()
                if(i==2) Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888).write(this,Tool.PNG,100)
                else writeText("Привет $i")
            }
        }
        val sources=files.map {source(it,if(it.extension=="png")Kind.Image else Kind.Binary)}
        val zip=engine(Options(Tool.Zip,"Пакет")).process(sources).single()
        assertEquals("Пакет.zip",zip.name)
        java.util.zip.ZipFile(zip).use { archive ->
            assertEquals(3,archive.size())
            files.forEachIndexed { i,file ->
                val entry=archive.getEntry("${i+1}_"+file.name)
                archive.getInputStream(entry).use {assertArrayEquals(file.readBytes(),it.readBytes())}
            }
        }
    }
    @Test fun hundred()=runBlocking {
        val random=java.util.Random(42)
        val image=Bitmap.createBitmap(3024,4032,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(image)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize=56f }
        val inputs=List(100){ i ->
            val file=File(root,"page$i.jpg")
            canvas.drawColor(Color.rgb(245,243,235))
            canvas.save()
            canvas.rotate(random.nextFloat()*4-2,1500f,2000f)
            repeat(45){row ->
                canvas.drawText("Страница $i, строка $row. Значение ${random.nextLong()} в таблице измерений.",120f,160f+row*82,paint)
            }
            canvas.restore()
            image.write(file,Tool.JPEG,92)
            source(file)
        }
        image.recycle()
        var peak=0
        val watch=launch(Dispatchers.Default){while(isActive){peak=maxOf(peak,Debug.getPss().toInt());delay(200)}}
        val start=System.currentTimeMillis()
        val result=engine(Options()).process(inputs).single()
        watch.cancelAndJoin()
        android.util.Log.i("Quality","100 pages ms=${System.currentTimeMillis()-start} peakKiB=$peak bytes=${result.length()} input=${inputs.sumOf {File(it.uri.path!!).length()}}")
        android.os.ParcelFileDescriptor.open(result,android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            android.graphics.pdf.PdfRenderer(fd).use {assertEquals(100,it.pageCount)}
        }
    }
}
