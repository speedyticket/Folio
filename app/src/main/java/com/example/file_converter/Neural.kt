package com.example.file_converter

import ai.onnxruntime.*
import android.content.Context
import android.graphics.*
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.*
import kotlinx.coroutines.*
import kotlin.coroutines.coroutineContext

data class Line(val rect:RectF,val text:String,val confidence:Float)

class Neural(private val context:Context):Closeable {
    private val env=OrtEnvironment.getEnvironment()
    private val sessions=mutableMapOf<String,OrtSession>()
    private val letters=listOf("")+context.assets.open("cyrillic.txt").bufferedReader().use {it.readLines()}+" "
    private fun session(key:String)=sessions.getOrPut(key){
        OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            options.setMemoryPatternOptimization(false)
            options.setCPUArenaAllocator(false)
            env.createSession(context.assets.open("$key.onnx").use {it.readBytes()},options)
        }
    }
    private fun predict(b:Bitmap,det:Boolean):FloatArray {
        val n=b.width*b.height
        val pixels=IntArray(n)
        b.getPixels(pixels,0,b.width,0,0,b.width,b.height)
        val data=FloatArray(n*3)
        val mean=floatArrayOf(.485f,.456f,.406f)
        val std=floatArrayOf(.229f,.224f,.225f)
        for(j in 0..2) for(i in pixels.indices){
            val v=(pixels[i] ushr (8*j)) and 255
            data[j*n+i]=if(det) (v/255f-mean[j])/std[j] else v/127.5f-1f
        }
        val net=session(if(det)"PP-OCRv5_mobile_det" else "cyrillic_PP-OCRv5_mobile_rec")
        OnnxTensor.createTensor(env,FloatBuffer.wrap(data),longArrayOf(1,3,b.height.toLong(),b.width.toLong())).use { t ->
            net.run(mapOf(net.inputNames.first() to t)).use { result ->
                val buf=(result[0] as OnnxTensor).floatBuffer
                return FloatArray(buf.remaining()).also {buf.get(it)}
            }
        }
    }
    private fun recognize(bitmap:Bitmap):Pair<String,Float>{
        val scores=predict(bitmap,false)
        var prev=-1
        val str=StringBuilder()
        var conf=0f
        for(i in scores.indices step letters.size){
            var best=0
            for(j in 1 until letters.size) if(scores[i+j]>scores[i+best]) best=j
            if(best!=0 && best!=prev){str.append(letters[best]);conf+=scores[i+best]}
            prev=best
        }
        return str.toString().trim() to conf/max(1,str.length)
    }
    suspend fun read(image:Bitmap):List<Line>{
        Canvas(image).drawColor(Color.WHITE,PorterDuff.Mode.DST_OVER)
        val k=992f/max(image.width,image.height)
        val w=max(32,(image.width*k/32).roundToInt()*32)
        val h=max(32,(image.height*k/32).roundToInt()*32)
        val thumb=Bitmap.createScaledBitmap(image,w,h,true)
        val mask=try {predict(thumb,true)} finally {if(thumb!==image)thumb.recycle()}
        val q=IntArray(mask.size)
        val lines=mutableListOf<Line>()
        var attempts=0
        var inverted=false
        for(seed in mask.indices){
            if(mask[seed]<.3f)continue
            coroutineContext.ensureActive()
            var count=1
            q[0]=seed
            mask[seed]=0f
            var sx=0.0; var sy=0.0; var xx=0.0; var xy=0.0
            var i=0
            while(i<count){
                val p=q[i++]
                val x=p%w;val y=p/w
                sx+=x;sy+=y;xx+=x*x;xy+=x*y
                fun add(j:Int){if(j in mask.indices && mask[j]>=.3f){mask[j]=0f;q[count++]=j}}
                if(x>0)add(p-1)
                if(x<w-1)add(p+1)
                add(p-w);add(p+w)
            }
            if(count<20)continue
            if(++attempts>400)throw Problem(R.string.large)
            val angle=atan((xy-sx*sy/count)/max(.001,xx-sx*sx/count)).let {if(abs(it)<.35)it else 0.0}
            val c=cos(angle).toFloat();val s=sin(angle).toFloat()
            var l=Float.MAX_VALUE;var r=-l;var t=l;var b=r
            for(j in 0 until count){
                val x=q[j]%w;val y=q[j]/w
                val u=x*c+y*s;val v=y*c-x*s
                l=min(l,u);r=max(r,u);t=min(t,v);b=max(b,v)
            }
            if(r-l<4 || b-t<3) continue
            val pad=(b-t+1)*.68f
            val box=RectF(l-pad,t-pad,r+pad,b+pad)
            val width=(48*box.width()/box.height()).roundToInt().coerceIn(32,1800)
            val m=Matrix().apply {
                setScale(w.toFloat()/image.width,h.toFloat()/image.height)
                postRotate(-Math.toDegrees(angle).toFloat())
                postTranslate(-box.left,-box.top)
                postScale(width/box.width(),48/box.height())
            }
            val crop=Bitmap.createBitmap(width,48,Bitmap.Config.ARGB_8888)
            Canvas(crop).apply {drawColor(Color.WHITE);drawBitmap(image,m,Paint(Paint.FILTER_BITMAP_FLAG))}
            val rect=RectF(0f,0f,width.toFloat(),48f)
            val inv=Matrix()
            m.invert(inv);inv.mapRect(rect)
            val reading=try {
                fun flipped():Pair<String,Float>{
                    val reverse=Bitmap.createBitmap(crop,0,0,width,48,Matrix().apply{setRotate(180f)},true)
                    return try {recognize(reverse)} finally {reverse.recycle()}
                }
                if(inverted) flipped() else {
                    val normal=recognize(crop)
                    if(lines.isEmpty() && normal.second<.83f){
                        val alt=flipped()
                        inverted=alt.second>normal.second+.09f
                        if(inverted)alt else normal
                    } else normal
                }
            } finally {crop.recycle()}
            if(reading.first.isNotBlank() && reading.second>.4f)lines.add(Line(rect,reading.first,reading.second))
        }
        val columns=lines.size>=6 && lines.count {it.rect.left>image.width*.45f}>=3 &&
            lines.count {it.rect.right<image.width*.55f}>=3 && lines.none {it.rect.width()>image.width*.55f}
        val sorted=lines.sortedWith(compareBy({columns && it.rect.left>image.width*.45f},{it.rect.centerY()},{it.rect.left}))
        return if(inverted) sorted.reversed() else sorted
    }
    override fun close(){sessions.values.forEach {it.close()}}
}
