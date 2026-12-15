package com.example.file_converter

import android.graphics.Bitmap
import android.media.*
import java.io.*
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.*

// Slow fallback for devices without a usable recordable EGL configuration.
suspend fun cpuVideo(input:File,out:File,opt:Options){
    val reader=MediaMetadataRetriever()
    val audio=MediaExtractor()
    try {
        reader.setDataSource(input.path)
        val start=opt.start*1000000L
        val duration=reader.extractMetadata(9)!!.toLong()*1000L
        val end=if(opt.end==0)duration else min(duration,opt.end*1000000L)
        require(end>start)
        if(end-start>60000000L)throw Problem(R.string.short_video)
        val first=reader.getFrameAtTime(start,MediaMetadataRetriever.OPTION_CLOSEST)?:throw IOException()
        val h=opt.height
        val w=(first.width.toDouble()*h/first.height/2).roundToInt()*2
        first.recycle()
        require(w in 16..2160)
        val fps=24
        val format=MediaFormat.createVideoFormat("video/avc",w,h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE,h*h*4)
            setInteger(MediaFormat.KEY_FRAME_RATE,fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
        }
        val encoder=MediaCodec.createEncoderByType("video/avc")
        try {
            encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val mux=MediaMuxer(out.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                var sound=-1
                if(opt.tool!=Tool.Silent){
                    audio.setDataSource(input.path)
                    val index=(0 until audio.trackCount).firstOrNull {audio.getTrackFormat(it).getString("mime")!!.startsWith("audio/")}
                    if(index!=null){
                        val f=audio.getTrackFormat(index)
                        if(f.getString("mime")!="audio/mp4a-latm")throw Problem(R.string.unsupported)
                        audio.selectTrack(index)
                        audio.seekTo(start,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        sound=mux.addTrack(f)
                    }
                }
                var track=-1
                var frame=0
                var eos=false
                var idle=0
                val info=MediaCodec.BufferInfo()
                val pixels=IntArray(w*h)
                while(true){
                    coroutineContext.ensureActive()
                    if(++idle>1200)throw IOException()
                    val idx=if(eos)-1 else encoder.dequeueInputBuffer(10000)
                    if(idx>=0){
                        idle=0
                        val time=frame++*1000000L/fps
                        eos=start+time>=end
                        if(!eos){
                            val raw=reader.getFrameAtTime(start+time,MediaMetadataRetriever.OPTION_CLOSEST)?:throw IOException()
                            val b=Bitmap.createScaledBitmap(raw,w,h,true)
                            b.getPixels(pixels,0,w,0,0,w,h)
                            b.recycle()
                            if(raw!==b)raw.recycle()
                            val image=encoder.getInputImage(idx)?:throw IOException()
                            val planes=image.planes
                            for(y in 0 until h)for(x in 0 until w){
                                val p=pixels[y*w+x]
                                val r=p shr 16 and 255
                                val g=p shr 8 and 255
                                val blue=p and 255
                                planes[0].putAt(x,y,16+((66*r+129*g+25*blue+128) shr 8))
                                if(x%2==0 && y%2==0){
                                    planes[1].putAt(x/2,y/2,128+((-38*r-74*g+112*blue+128) shr 8))
                                    planes[2].putAt(x/2,y/2,128+((112*r-94*g-18*blue+128) shr 8))
                                }
                            }
                        }
                        encoder.queueInputBuffer(idx,0,if(eos)0 else w*h*3/2,time,if(eos)MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    }
                    val id=encoder.dequeueOutputBuffer(info,10000)
                    if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                        track=mux.addTrack(encoder.outputFormat)
                        mux.start()
                    } else if(id>=0){
                        idle=0
                        if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0)
                            mux.writeSampleData(track,encoder.getOutputBuffer(id)!!,info)
                        encoder.releaseOutputBuffer(id,false)
                        if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0)break
                    }
                }
                if(sound>=0){
                    val data=ByteBuffer.allocateDirect(1024*1024)
                    while(audio.sampleTime in 0 until end){
                        coroutineContext.ensureActive()
                        if(audio.sampleTime>=start){
                            data.clear()
                            val n=audio.readSampleData(data,0)
                            if(n<0)break
                            info.set(0,n,audio.sampleTime-start,0)
                            mux.writeSampleData(sound,data,info)
                        }
                        if(!audio.advance())break
                    }
                }
                mux.stop()
            } finally {mux.release()}
        } finally {encoder.release()}
    } finally {audio.release();reader.release()}
}
private fun Image.Plane.putAt(x:Int,y:Int,value:Int){
    buffer.put(y*rowStride+x*pixelStride,value.coerceIn(0,255).toByte())
}
