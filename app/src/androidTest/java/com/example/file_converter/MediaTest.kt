package com.example.file_converter

import android.media.MediaExtractor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*
import org.junit.Assert.*
import java.io.File
import kotlinx.coroutines.*

class MediaTest {
    @Test fun export()=runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val app=instrumentation.targetContext
        val root=File(app.cacheDir,"videoTest").apply {mkdirs()}
        try {
            val input=File(root,"source.mp4")
            instrumentation.context.assets.open("sample.mp4").use { src->input.outputStream().use {src.copyTo(it)} }
            for(tool in listOf(Tool.Frame,Tool.Audio,Tool.Gif,Tool.Silent,Tool.Video)){
                val output=File(root,tool.name+"."+tool.ext)
                withTimeout(90000){exportMedia(app,input,Options(tool,start=1,end=3,height=360),output)}
                assertTrue(output.length()>0)
                if(tool==Tool.Frame)continue
                if(tool==Tool.Gif){
                    val movie=android.graphics.Movie.decodeFile(output.path)
                    assertEquals(2000,movie.duration())
                    continue
                }
                val extractor=MediaExtractor()
                try {
                    extractor.setDataSource(output.path)
                    val tracks=List(extractor.trackCount){extractor.getTrackFormat(it)}
                    assertEquals(if(tool==Tool.Video)2 else 1,tracks.size)
                    assertTrue(tracks.all {it.getLong("durationUs") in 1700000..2300000})
                    if(tool==Tool.Audio)assertTrue(tracks.first().getString("mime")!!.startsWith("audio/"))
                    if(tool!=Tool.Audio)assertEquals(360,tracks.first {it.containsKey("height")}.getInteger("height"))
                    android.util.Log.i("Quality","$tool ${output.length()} bytes")
                } finally { extractor.release() }
            }
        }finally{root.deleteRecursively()}
        Unit
    }
}
