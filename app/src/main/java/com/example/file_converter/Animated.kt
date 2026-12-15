package com.example.file_converter

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.*
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

// GIF89a, global 3:3:2 palette. Dictionary reset before a change in code width.
suspend fun animation(input:File,out:File,opt:Options){
    val reader=MediaMetadataRetriever()
    try {
        reader.setDataSource(input.path)
        val start=opt.start*1000L
        val duration=reader.extractMetadata(9)!!.toLong()
        val end=minOf(duration,if(opt.end==0)duration else opt.end*1000L)
        if(end<=start || end-start>12000)throw Problem(R.string.gif_time)
        out.outputStream().buffered().use { stream ->
            fun byte(v:Int)=stream.write(v)
            fun word(v:Int){byte(v);byte(v shr 8)}
            fun ascii(s:String)=stream.write(s.toByteArray(Charsets.US_ASCII))
            var width=0
            var height=0
            for(time in start until end step 125L){
                coroutineContext.ensureActive()
                val raw=reader.getFrameAtTime(time*1000,MediaMetadataRetriever.OPTION_CLOSEST)?:throw IOException()
                if(time==start){
                    val k=minOf(1f,480f/maxOf(raw.width,raw.height))
                    width=maxOf(1,(raw.width*k).toInt())
                    height=maxOf(1,(raw.height*k).toInt())
                    ascii("GIF89a")
                    word(width);word(height);byte(247);word(0)
                    repeat(256){i->byte((i shr 5)*255/7);byte(((i shr 2) and 7)*255/7);byte((i and 3)*85)}
                    byte(33);byte(255);byte(11);ascii("NETSCAPE2.0");byte(3);byte(1);word(0);byte(0)
                }
                val b=Bitmap.createScaledBitmap(raw,width,height,true)
                val data=IntArray(width*height)
                b.getPixels(data,0,width,0,0,width,height)
                b.recycle()
                if(raw!==b)raw.recycle()
                byte(33);byte(249);byte(4);byte(4);word(12+(((time-start)/125)%2).toInt());word(0)
                byte(44);word(0);word(0);word(width);word(height);byte(0);byte(8)
                val block=ByteArray(255)
                var n=0
                var bits=0
                var value=0
                fun emit(code:Int){
                    value=value or (code shl bits)
                    bits+=9
                    while(bits>=8){
                        block[n++]=value.toByte()
                        if(n==255){byte(n);stream.write(block);n=0}
                        value=value ushr 8
                        bits-=8
                    }
                }
                val dict=HashMap<Int,Int>()
                emit(256)
                var prefix=-1
                for(pixel in data){
                    val index=((pixel shr 16) and 224) or ((pixel shr 11) and 28) or ((pixel shr 6) and 3)
                    val key=(prefix shl 8) or index
                    val code=dict[key]
                    if(code!=null)prefix=code else {
                        if(prefix>=0){
                            emit(prefix)
                            if(dict.size>=248){emit(256);dict.clear()} else dict[key]=258+dict.size
                        }
                        prefix=index
                    }
                }
                emit(prefix);emit(257)
                if(bits>0)emit(0)
                if(n>0){byte(n);stream.write(block,0,n)}
                byte(0)
            }
            byte(59)
        }
    } finally {reader.release()}
}
