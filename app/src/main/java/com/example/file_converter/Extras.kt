package com.example.file_converter

import android.content.Context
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
@androidx.annotation.OptIn(UnstableApi::class)
suspend fun exportMedia(app:Context,input:File,opt:Options,out:File){
    try { withContext(Dispatchers.Main){
        val item=MediaItem.fromUri(Uri.fromFile(input))
        val audio=opt.tool==Tool.Audio
        val edited=EditedMediaItem.Builder(item).setRemoveVideo(audio)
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
