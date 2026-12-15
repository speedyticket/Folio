package com.example.file_converter

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as tr
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.*
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File

@Composable fun PdfThumb(s:Source){
    val app=LocalContext.current.applicationContext
    val thumb by produceState<ImageBitmap?>(null,s.uri,s.page){
        value=withContext(Dispatchers.IO){
            val tmp=File.createTempFile("preview",".pdf",app.cacheDir)
            try {
                val cr=app.contentResolver
                val fd=cr.openFileDescriptor(s.uri,"r")?:return@withContext null
                val local=if(fd.statSize<0){
                    fd.close()
                    cr.openInputStream(s.uri)!!.use {input ->tmp.outputStream().use {input.transfer(it,100L*1024*1024)}}
                    ParcelFileDescriptor.open(tmp,ParcelFileDescriptor.MODE_READ_ONLY)
                } else fd
                local.use { PdfRenderer(it).use { renderer ->
                    renderer.openPage(s.page!!).use { page ->
                        val k=180f/maxOf(page.width,page.height)
                        val b=Bitmap.createBitmap(maxOf(1,(page.width*k).toInt()),maxOf(1,(page.height*k).toInt()),Bitmap.Config.ARGB_8888)
                        b.eraseColor(android.graphics.Color.WHITE)
                        page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        b.asImageBitmap()
                    }
                } }
            } catch(c:CancellationException){throw c}
            catch(_:Exception){null}
            finally {tmp.delete()}
        }
    }
    Box(Modifier.size(62.dp)){
        thumb?.let {Image(it,null,Modifier.fillMaxSize().graphicsLayer {rotationZ=s.rotation.toFloat()})}
        Text("#${s.page!!+1}",Modifier.background(MaterialTheme.colorScheme.surface).padding(2.dp),fontSize=11.sp)
    }
}

@Composable fun MediaPanel(vm:Studio){
    val o=vm.options
    val uri=vm.sources.first().uri
    val detail by produceState("",uri){
        value=withContext(Dispatchers.IO){
            val m=android.media.MediaMetadataRetriever()
            try {
                m.setDataSource(vm.app,uri)
                listOfNotNull(m.extractMetadata(12),m.extractMetadata(9)?.toLongOrNull()?.let { "${it/1000} s" },
                    m.extractMetadata(18)?.let { it+" × "+m.extractMetadata(19) },
                    m.extractMetadata(20)?.toLongOrNull()?.let { "${it/1000} kbps" }).joinToString(" · ")
            }catch(_:Exception){""} finally {m.release()}
        }
    }
    Text(detail,Modifier.padding(vertical=12.dp))
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        for(i in 0..if(o.tool==Tool.Frame)0 else 1){
            val v=if(i==0)o.start else o.end
            OutlinedTextField(if(v==0)"" else v.toString(),{
                if(it.length<=6 && it.all(Char::isDigit)){
                    val number=it.toIntOrNull()?:0
                    vm.options=if(i==0)o.copy(start=number) else o.copy(end=number)
                }
            },Modifier.weight(1f),label={Text(tr(if(i==0)R.string.start_s else R.string.end_s))},
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
        }
    }
    if(o.tool==Tool.Gif) Text(tr(R.string.gif_time))
    else if(o.tool==Tool.Audio){
        val rates=listOf(64,128,192,256)
        Choices(rates.map {"$it kbps"},rates.indexOf(o.bitrate)){vm.options=o.copy(bitrate=rates[it])}
    }else if(o.tool!=Tool.Frame){
        val sizes=listOf(360,480,720,1080)
        Choices(sizes.map {"${it}p"},sizes.indexOf(o.height)){vm.options=o.copy(height=sizes[it])}
    }
}
