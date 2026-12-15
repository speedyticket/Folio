package com.example.file_converter

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.assertTrue

class CorpusTest {
    @Test fun corpus()=runBlocking {
        val inst=InstrumentationRegistry.getInstrumentation()
        val assets=inst.context.assets
        val app=inst.targetContext
        for(mode in listOf("Paddle","fast")){
            Reader(app,"rus+eng").use { fast ->
                Neural(app).use { neural ->
                    for(name in listOf("book","ui","tiny","angle","shadow","perspective","columns","dark","receipt","blur")){
                        val image=assets.open("$name.png").use {
                            BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply {inMutable=true})!!
                        }
                        val start=System.currentTimeMillis()
                        val text=if(mode=="fast")fast.read(image) else neural.read(image).joinToString(" "){it.text}
                        val elapsed=System.currentTimeMillis()-start
                        image.recycle()
                        val line=text.replace(Regex("\\s+")," ").trim()
                        android.util.Log.i("Corpus","$mode|$name|$elapsed|${android.os.Debug.getPss()}|$line")
                        if(name=="book")assertTrue(line.contains("Глава"))
                    }
                }
            }
        }
    }
}
