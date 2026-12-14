package com.example.file_converter

import android.app.Application
import android.content.*
import android.net.Uri
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[30])
class StudioTest {
    private val a=Uri.parse("content://gallery/1")
    private val b=Uri.parse("content://gallery/2")
    @Test fun single(){ assertEquals(listOf(a),incoming(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,a))) }
    @Test fun combined(){
        val intent=Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM,arrayListOf(b,a))
        intent.clipData=ClipData.newRawUri("test",a)
        assertEquals(listOf(b,a),incoming(intent))
    }
    @Test fun clipOnly(){assertEquals(listOf(b),incoming(Intent(Intent.ACTION_SEND).apply {clipData=ClipData.newRawUri("",b)}))}
    @Test fun rejectFile(){
        assertThrows(Problem::class.java){ incoming(Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,Uri.parse("file:///data/example"))) }
    }
    @Test fun contrast(){
        for(code in palettes.values+listOf("000000","FFFFFF","FF0000","00FF00","0000FF")){
            for(mode in 0..2){
                val c=scheme(code,mode>0,mode==2)
                for((fg,bg) in listOf(c.primary to c.onPrimary,c.onSurface to c.surface,c.onPrimaryContainer to c.primaryContainer)){
                    val x=fg.luminance()+.05
                    val y=bg.luminance()+.05
                    assertTrue("$code $mode",maxOf(x,y)/minOf(x,y)>=4.5)
                }
            }
        }
    }
    @Test fun persistent(){
        val app=RuntimeEnvironment.getApplication()
        Studio(app).appearance(Look(3,"123456"))
        assertEquals(Look(3,"123456"),Studio(app).look)
    }
}
