package com.example.file_converter

import android.graphics.*
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import android.content.Context
import java.io.*
import kotlin.math.*

fun decode(file:File,s:Source,edge:Int,contrast:Boolean=false):Bitmap {
    val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
    BitmapFactory.decodeFile(file.path,opts)
    if(opts.outWidth<=0 || opts.outHeight<=0) throw Problem(R.string.unreadable,s.name)
    opts.inSampleSize=sample(opts.outWidth,opts.outHeight,edge)
    opts.inJustDecodeBounds=false
    val input=BitmapFactory.decodeFile(file.path,opts) ?: throw Problem(R.string.unreadable,s.name)
    try {
        val exif=try { ExifInterface(file) } catch(_:IOException){ null }
        val m=Matrix()
        if(exif?.isFlipped==true) m.postScale(-1f,1f)
        m.postRotate((s.rotation+(exif?.rotationDegrees?:0)+s.tilt).toFloat())
        val rect=RectF(0f,0f,input.width.toFloat(),input.height.toFloat())
        m.mapRect(rect)
        val scale=min(1f,edge/max(rect.width(),rect.height()))
        m.postTranslate(-rect.left,-rect.top)
        m.postScale(scale,scale)
        val w=rect.width()*scale
        val h=rect.height()*scale
        val (left,top,right,bottom)=s.crop
        m.postTranslate(-left*w/100,-top*h/100)
        val out=Bitmap.createBitmap(max(1,(w*(100-left-right)/100).roundToInt()),
            max(1,(h*(100-top-bottom)/100).roundToInt()),Bitmap.Config.ARGB_8888)
        val paint=Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if(contrast) paint.colorFilter=ColorMatrixColorFilter(floatArrayOf(
            .4f,.8f,.2f,0f,-50f, .4f,.8f,.2f,0f,-50f, .4f,.8f,.2f,0f,-50f, 0f,0f,0f,1f,0f))
        Canvas(out).drawBitmap(input,m,paint)
        return out
    } finally { input.recycle() }
}

@Suppress("DEPRECATION")
fun Bitmap.write(file:File,tool:Tool,quality:Int){
    val format=when(tool){
        Tool.PNG -> Bitmap.CompressFormat.PNG
        Tool.WebP -> if(android.os.Build.VERSION.SDK_INT>=30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        else -> Bitmap.CompressFormat.JPEG
    }
    if(format==Bitmap.CompressFormat.JPEG) Canvas(this).drawColor(Color.WHITE,PorterDuff.Mode.DST_OVER)
    file.outputStream().use { if(!compress(format,quality,it)) throw IOException() }
}

class Reader(private val context:Context,private val lang:String):Closeable {
    private var engine:TessBaseAPI?=null
    fun read(bitmap:Bitmap):String {
        val api=engine ?: start().also { engine=it }
        Canvas(bitmap).drawColor(Color.WHITE,PorterDuff.Mode.DST_OVER)
        api.setImage(bitmap)
        return try { api.utF8Text.orEmpty().trim() } finally { api.clear() }
    }
    private fun start():TessBaseAPI {
        val root=File(context.filesDir,"ocr")
        val dir=File(root,"tessdata").apply { mkdirs() }
        synchronized(Reader::class.java){
            for(code in lang.split('+')){
                val file=File(dir,"$code.traineddata")
                if(!file.exists()){
                    val tmp=File(dir,"$code.tmp")
                    context.assets.open(file.name).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    if(!tmp.renameTo(file)) throw IOException()
                }
            }
        }
        val api=TessBaseAPI()
        if(!api.init(root.path,lang)) { api.recycle(); throw Problem(R.string.ocr_fail) }
        return api
    }
    override fun close(){ engine?.recycle() }
}
