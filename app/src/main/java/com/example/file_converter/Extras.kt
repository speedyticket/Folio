package com.example.file_converter

import android.graphics.*
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import java.io.*
import java.util.zip.*
import kotlinx.coroutines.*
import kotlin.coroutines.coroutineContext

suspend fun archive(file:File,entries:List<Pair<String,InputStreamFactory>>):File {
    var remaining=MAX_BYTES
    ZipOutputStream(file.outputStream().buffered()).use { zip ->
        entries.forEachIndexed { index,(name,open) ->
            zip.putNextEntry(ZipEntry("${index+1}_"+safeName(name)))
            open().use { src ->
                val buffer=ByteArray(65536)
                while(true){
                    coroutineContext.ensureActive()
                    val n=src.read(buffer)
                    if(n<0)break
                    remaining-=n
                    if(remaining<0)throw Problem(R.string.large)
                    zip.write(buffer,0,n)
                }
            }
            zip.closeEntry()
        }
    }
    return file
}
typealias InputStreamFactory=()->InputStream
suspend fun unpack(input:File,dir:File,listOnly:Boolean):Pair<List<File>,String?> {
    val files=mutableListOf<File>()
    val lines=mutableListOf<String>()
    var remaining=MAX_BYTES
    val root=File(dir,"unpacked").apply {mkdirs()}
    ZipFile(input).use { zip ->
        if(zip.size()>MAX) throw Problem(R.string.too_many)
        for(entry in zip.entries()){
            coroutineContext.ensureActive()
            if(entry.isDirectory)continue
            val name=entry.name.replace('\\','/')
            if(name.startsWith("/") || ".." in name.split('/') || name.length>500)throw Problem(R.string.unsupported)
            lines.add("$name · ${entry.size} B")
            if(listOnly)continue
            val dest=File(root,"${files.size+1}_"+safeName(name.substringAfterLast('/')))
            val crc=CRC32()
            zip.getInputStream(entry).use { src ->
                CheckedInputStream(src,crc).use { checked ->dest.outputStream().use { checked.transfer(it,remaining) } }
            }
            if(crc.value!=entry.crc)throw IOException()
            remaining-=dest.length()
            files.add(dest)
        }
    }
    if(lines.isEmpty())throw Problem(R.string.empty)
    return files to if(listOnly)lines.joinToString("\n") else null
}

suspend fun stitch(files:List<File>,out:File):File {
    val dimensions=files.map {
        val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
        BitmapFactory.decodeFile(it.path,opts)
        opts.outWidth to opts.outHeight
    }
    val ratio=dimensions.sumOf { it.second.toDouble()/it.first }
    val width=minOf(dimensions.minOf {it.first},kotlin.math.sqrt(8000000/ratio).toInt(),(30000/ratio).toInt())
    if(width<300)throw Problem(R.string.large)
    val heights=dimensions.map { maxOf(1,(width.toDouble()*it.second/it.first).toInt()) }
    val bitmap=Bitmap.createBitmap(width,heights.sum(),Bitmap.Config.ARGB_8888)
    try{
        val canvas=Canvas(bitmap)
        var y=0
        files.forEachIndexed { i,f ->
            coroutineContext.ensureActive()
            val part=BitmapFactory.decodeFile(f.path)?:throw IOException()
            try {canvas.drawBitmap(part,null,Rect(0,y,width,y+heights[i]),Paint(Paint.FILTER_BITMAP_FLAG))}
            finally {part.recycle()}
            y+=heights[i]
        }
        bitmap.write(out,Tool.JPEG,93)
        return out
    } finally {bitmap.recycle()}
}

@androidx.annotation.OptIn(UnstableApi::class)
suspend fun exportMedia(app:Context,input:File,opt:Options,out:File){
    if(opt.tool==Tool.Gif)return animation(input,out,opt)
    require(opt.end==0 || opt.end>opt.start)
    if(opt.tool==Tool.Frame){
        val retriever=MediaMetadataRetriever()
        try {
            retriever.setDataSource(input.path)
            val b=retriever.getFrameAtTime(opt.start*1000000L,MediaMetadataRetriever.OPTION_CLOSEST)?:throw IOException()
            try {b.write(out,Tool.JPEG,95)} finally {b.recycle()}
        } finally {retriever.release()}
        return
    }
    try { withContext(Dispatchers.Main){
        val clip=MediaItem.ClippingConfiguration.Builder().setStartPositionMs(opt.start*1000L)
        if(opt.end>0)clip.setEndPositionMs(opt.end*1000L)
        val item=MediaItem.Builder().setUri(Uri.fromFile(input)).setClippingConfiguration(clip.build()).build()
        val audio=opt.tool==Tool.Audio
        val edited=EditedMediaItem.Builder(item).setRemoveAudio(opt.tool==Tool.Silent).setRemoveVideo(audio)
        if(!audio) edited.setEffects(Effects(emptyList(),listOf(Presentation.createForHeight(opt.height))))
        else edited.setEffects(Effects(listOf(androidx.media3.common.audio.SonicAudioProcessor().apply {
            setOutputSampleRateHz(48000)
        }),emptyList()))
        val enc=DefaultEncoderFactory.Builder(app)
            .setRequestedAudioEncoderSettings(AudioEncoderSettings.Builder().setBitrate(opt.bitrate*1000).build())
            .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(opt.height*opt.height*4).build()).build()
        val done=CompletableDeferred<Unit>()
        val transformer=Transformer.Builder(app).setEncoderFactory(enc)
            .setAudioMimeType(MimeTypes.AUDIO_AAC).setVideoMimeType(MimeTypes.VIDEO_H264)
            .addListener(object:Transformer.Listener{
                override fun onCompleted(composition:Composition,exportResult:ExportResult){done.complete(Unit)}
                override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){done.completeExceptionally(exportException)}
            }).build()
        try {transformer.start(edited.build(),out.path);done.await()}
        finally {if(!done.isCompleted)transformer.cancel()}
    } } catch(error:ExportException){
        if(opt.tool==Tool.Audio || error.errorCode!=ExportException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED)throw Problem(R.string.media_error)
        out.delete()
        cpuVideo(input,out,opt)
    }
}
