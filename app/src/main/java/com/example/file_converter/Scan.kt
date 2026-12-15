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

import android.graphics.Bitmap
import android.graphics.Color as Pixel
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

private fun luminance(p:Int)=(Pixel.red(p)*3+Pixel.green(p)*6+Pixel.blue(p))/10

fun correctLight(bitmap:Bitmap,normalize:Boolean,mode:Int){
    val w=bitmap.width
    val h=bitmap.height
    val row=IntArray(w)
    val bg=if(normalize)Bitmap.createScaledBitmap(bitmap,24,24,true) else null
    for(y in 0 until h){
        bitmap.getPixels(row,0,w,0,y,w,1)
        for(x in row.indices){
            val p=row[x]
            val factor=if(bg==null)1f else 242f/max(100,luminance(bg.getPixel(x*24/w,y*24/h)))
            fun adjust(v:Int)=min(255,(v*factor).roundToInt())
            val gray=adjust(luminance(p))
            val v=if(mode==2)if(gray>165)255 else 0 else gray
            row[x]=if(mode==0)Pixel.argb(Pixel.alpha(p),adjust(Pixel.red(p)),adjust(Pixel.green(p)),adjust(Pixel.blue(p)))
                else Pixel.argb(Pixel.alpha(p),v,v,v)
        }
        bitmap.setPixels(row,0,w,0,y,w,1)
    }
    if(bg!==bitmap)bg?.recycle()
}

private val full=listOf(0f,0f,1f,0f,1f,1f,0f,1f)
fun boundary(bitmap:Bitmap):List<Float>{
    val w=bitmap.width
    val h=bitmap.height
    val edge=mutableListOf<Int>()
    for(i in 0..39){
        val x=(w-1)*i/39
        val y=(h-1)*i/39
        for(p in listOf(bitmap.getPixel(x,0),bitmap.getPixel(x,h-1),bitmap.getPixel(0,y),bitmap.getPixel(w-1,y)))edge.add(luminance(p))
    }
    val threshold=max(115,edge.sorted()[80]+40)
    val points=full.toMutableList()
    val best=FloatArray(4){Float.MAX_VALUE}
    for(y in 1 until h-1 step 3)for(x in 1 until w-1 step 3){
        if(luminance(bitmap.getPixel(x,y))<threshold || luminance(bitmap.getPixel(x+1,y+1))<threshold)continue
        val a=x.toFloat()/w
        val b=y.toFloat()/h
        for(i in 0..3){
            val score=abs(a-full[2*i])+abs(b-full[2*i+1])
            if(score<best[i]){
                best[i]=score
                points[2*i]=a
                points[2*i+1]=b
            }
        }
    }
    return if(best.any {it>.65f})full else points
}

@Composable fun Corners(s:Source,done:(List<Float>)->Unit,cancel:()->Unit){
    val app=LocalContext.current.applicationContext
    val image by produceState<Bitmap?>(null,s){
        value=withContext(Dispatchers.IO){
            val tmp=File.createTempFile("sheet",".tmp",app.cacheDir)
            try{
                app.contentResolver.openInputStream(s.uri)!!.use {src->tmp.outputStream().use {src.transfer(it,100L*1024*1024)}}
                decode(tmp,s.copy(corners=emptyList()),900)
            }catch(_:Exception){null}finally{tmp.delete()}
        }
    }
    Dialog(cancel){
        Surface(shape=RoundedCornerShape(14.dp)){
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp)){
                Text(tr(R.string.corners))
                image?.let { bitmap ->
                    var points by remember(bitmap){mutableStateOf(s.corners.ifEmpty {boundary(bitmap)})}
                    Box(Modifier.padding(vertical=16.dp).fillMaxWidth().aspectRatio(bitmap.width.toFloat()/bitmap.height)){
                        Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize())
                        Canvas(Modifier.fillMaxSize().pointerInput(bitmap){
                            var n=0
                            detectDragGestures(onDragStart={pos ->
                                n=(0..3).minBy {hypot(pos.x-points[it*2]*size.width,pos.y-points[it*2+1]*size.height)}
                            }){change,_ ->
                                change.consume()
                                points=points.toMutableList().apply {
                                    this[n*2]=(change.position.x/this@pointerInput.size.width).coerceIn(0f,1f)
                                    this[n*2+1]=(change.position.y/this@pointerInput.size.height).coerceIn(0f,1f)
                                }
                            }
                        }){
                            fun pt(i:Int)=Offset(points[i*2]*size.width,points[i*2+1]*size.height)
                            repeat(4){
                                drawLine(Color(0xff00b79b),pt(it),pt((it+1)%4),5f)
                                drawCircle(Color(0xff007460),11.dp.toPx(),pt(it))
                                drawCircle(Color.White,6.dp.toPx(),pt(it))
                            }
                        }
                    }
                    FlowRow{
                        TextButton({points=boundary(bitmap)}){Text(tr(R.string.detect))}
                        TextButton({done(emptyList())}){Text(tr(R.string.original_color)+" 1:1")}
                        Button({done(points)}){Text("OK")}
                    }
                }?:Text(tr(R.string.processing))
            }
        }
    }
}
