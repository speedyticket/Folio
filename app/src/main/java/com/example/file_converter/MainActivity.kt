package com.example.file_converter

import android.content.*
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File

class MainActivity:ComponentActivity(){
    private val vm:Studio by viewModels()
    private val documents=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){ vm.select(it,vm.pending,vm.append) }
    private val photos=registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()){ vm.select(it,vm.pending,vm.append) }
    private val folder=registerForActivityResult(ActivityResultContracts.OpenDocumentTree()){ it?.let(vm::destination) }
    private val camera=registerForActivityResult(ActivityResultContracts.TakePicture()){ ok ->
        if(ok) vm.camera?.let { vm.select(listOf(it),if(vm.append)vm.options.tool else vm.pending,vm.append) }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null || vm.sources.isEmpty() && vm.progress.value==null) vm.receive(intent)
        setContent { StudioTheme(vm.look){ Workspace(vm,this) } }
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent)
        setIntent(intent)
        vm.receive(intent)
    }
    private fun attempt(action:()->Unit){
        try { action() } catch(_:Exception){ vm.message=getString(R.string.missing) }
    }
    fun pick(tool:Tool?=null,add:Boolean=false,mime:String="*/*")=attempt {
        vm.pending=tool
        vm.append=add
        if(mime=="image/*") photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        else documents.launch(arrayOf(mime))
    }
    fun chooseFolder()=attempt { folder.launch(vm.folder) }
    fun capture(add:Boolean,tool:Tool=Tool.Scan)=attempt {
        vm.pending=tool
        vm.append=add
        val file=File.createTempFile("shot",".jpg",File(cacheDir,"camera").apply { mkdirs() })
        val uri=FileProvider.getUriForFile(this,"$packageName.camera",file)
        vm.camera=uri
        camera.launch(uri)
    }
    fun sendText(value:String)=attempt {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,value),null))
    }
    fun deliver(files:List<ResultFile>,share:Boolean){
        vm.runTask {
            val uris=ArrayList(files.map { it.uri })
            withContext(Dispatchers.IO){
                for(uri in uris) if(contentResolver.openAssetFileDescriptor(uri,"r")?.use { true }!=true) throw Problem(R.string.missing)
            }
            val action=when {
                !share -> Intent.ACTION_VIEW
                uris.size>1 -> Intent.ACTION_SEND_MULTIPLE
                else -> Intent.ACTION_SEND
            }
            val outgoing=Intent(action).apply {
                val mime=if(files.all {it.mime==files.first().mime})files.first().mime else "*/*"
                if(!share) setDataAndType(uris.first(),mime)
                else {
                    type=mime
                    if(uris.size==1) putExtra(Intent.EXTRA_STREAM,uris.first())
                    else putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris)
                }
                clipData=ClipData.newRawUri("File Converter",uris.first()).also { clip ->
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            attempt { startActivity(if(share) Intent.createChooser(outgoing,null) else outgoing) }
        }
    }
}
