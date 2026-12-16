package com.example.file_converter

import android.content.*
import android.graphics.*
import android.provider.MediaStore
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelProvider
import org.junit.*
import org.junit.Assert.*
import kotlinx.coroutines.*
import java.io.File

class ShareTest {
    @Test fun shareAndReplace(){
        val app=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=app.getSharedPreferences("studio",0)
        val originalHistory=prefs.getString("history",null)
        val tmp=File(app.cacheDir,"share.png")
        val bitmap=Bitmap.createBitmap(640,240,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        Canvas(bitmap).drawText("Android Studio",30f,90f,Paint().apply {textSize=44f})
        bitmap.write(tmp,Tool.PNG,100)
        val items=runBlocking { Files(app).save(listOf(tmp,tmp),"image/png",null){_,_->} }
        try {
            val uris=ArrayList(items.map { it.uri })
            val first=Intent(Intent.ACTION_SEND_MULTIPLE).setClassName(app,app.packageName+".Pdf")
                .setType("image/png").putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<MainActivity>(first).use { scenario ->
                lateinit var vm:Studio
                scenario.onActivity { vm=ViewModelProvider(it)[Studio::class.java] }
                runBlocking { withTimeout(10000){ while(vm.progress.value!=null) delay(50) } }
                assertEquals(uris,vm.sources.map { it.uri })
                assertEquals(Tool.Pdf,vm.options.tool)
                assertTrue(vm.results.isEmpty())
                scenario.onActivity {vm.convert()}
                runBlocking { withTimeout(10000){ while(vm.progress.value!=null) delay(50) } }
                val result=vm.results.single()
                assertEquals(2,result.pages)
                assertTrue(result.bytes>0)
                app.contentResolver.delete(result.uri,null,null)
                scenario.recreate()
                scenario.onActivity { assertSame(vm,ViewModelProvider(it)[Studio::class.java]) }
                lateinit var active:MainActivity
                scenario.onActivity {
                    active=it
                    it.startActivity(Intent(Intent.ACTION_SEND).setClassName(app,app.packageName+".Pdf")
                        .setType("image/png").putExtra(Intent.EXTRA_STREAM,uris[1])
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }
                runBlocking { withTimeout(10000){ while(vm.queue.isEmpty())delay(50) } }
                assertEquals(uris,vm.sources.map {it.uri})
                InstrumentationRegistry.getInstrumentation().runOnMainSync {vm.next()}
                runBlocking { withTimeout(10000){ while(vm.sources.size!=1 || vm.progress.value!=null) delay(50) } }
                assertEquals(uris[1],vm.sources.single().uri)
                assertTrue(vm.results.isEmpty())
                // ActivityScenario matches teardown events against its initial launch intent.
                InstrumentationRegistry.getInstrumentation().runOnMainSync { active.intent=first }
            }
        } finally { prefs.edit().putString("history",originalHistory).apply(); items.forEach {app.contentResolver.delete(it.uri,null,null)}; tmp.delete() }
    }
}
