package com.example.file_converter

import android.graphics.*
import androidx.exifinterface.media.ExifInterface
import java.io.*
import kotlin.math.*

fun decode(file:File,s:Source,edge:Int):Bitmap {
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
        m.postRotate((s.rotation+(exif?.rotationDegrees?:0)).toFloat())
        val rect=RectF(0f,0f,input.width.toFloat(),input.height.toFloat())
        m.mapRect(rect)
        val scale=min(1f,edge/max(rect.width(),rect.height()))
        m.postTranslate(-rect.left,-rect.top)
        m.postScale(scale,scale)
        val w=rect.width()*scale
        val h=rect.height()*scale
        val out=Bitmap.createBitmap(max(1,w.roundToInt()),max(1,h.roundToInt()),Bitmap.Config.ARGB_8888)
        val paint=Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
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
