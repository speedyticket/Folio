package com.example.file_converter

import android.content.*
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import kotlinx.coroutines.*

class MainActivity:ComponentActivity(){
    private val vm:Studio by viewModels()
    private val documents=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){ vm.select(it,vm.pending,vm.append) }
    private val photos=registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()){ vm.select(it,vm.pending,vm.append) }
    private val folder=registerForActivityResult(ActivityResultContracts.OpenDocumentTree()){ it?.let(vm::destination) }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if(savedInstanceState==null) vm.receive(intent)
        setContent {
            val ctx=androidx.compose.runtime.remember(vm.locale){if(vm.locale.isEmpty())this else createConfigurationContext(
                android.content.res.Configuration(resources.configuration).apply {setLocale(java.util.Locale.forLanguageTag(vm.locale))})}
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.activity.compose.LocalActivityResultRegistryOwner provides this,
                androidx.compose.ui.platform.LocalConfiguration provides ctx.resources.configuration,
                androidx.compose.ui.platform.LocalResources provides ctx.resources
            ){ StudioTheme(vm.look){ Workspace(vm,this) } }
        }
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
                clipData=ClipData.newRawUri(getString(R.string.app_name),uris.first()).also { clip ->
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            attempt { startActivity(if(share) Intent.createChooser(outgoing,null) else outgoing) }
        }
    }
}
