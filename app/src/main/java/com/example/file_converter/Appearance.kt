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

val palettes=linkedMapOf("Graphite" to "45565C","Sage" to "48745E","Steel" to "42678F",
    "Sand" to "926130","Rose" to "99415E","Lavender" to "795B9D")
fun scheme(hex:String,dark:Boolean,black:Boolean):ColorScheme {
    val seed=Color(android.graphics.Color.parseColor("#$hex"))
    val ink=if(dark) Color.White else Color.Black
    val paper=if(dark) Color.Black else Color.White
    val base=if(black) paper else lerp(if(dark) Color(0xff101214) else Color(0xfffafbfb),seed,.035f)
    val primary=lerp(seed,ink,if(dark) .64f else .24f)
    val accent=if(dark) primary else if(primary.luminance()>.18f) lerp(seed,Color.Black,.61f) else primary
    val container=lerp(base,seed,if(dark) .32f else .16f)
    val fg=if(dark)Color(0xfff0f3f4) else lerp(ink,base,.1f)
    val muted=if(dark)Color(0xffbbc1c3) else lerp(ink,base,.32f)
    val neutral=if(dark) lerp(Color(0xff202325),seed,.08f) else lerp(base,ink,.055f)
    return (if(dark) darkColorScheme() else lightColorScheme()).copy(
        primary=accent,onPrimary=paper,primaryContainer=container,onPrimaryContainer=fg,
        secondary=accent,onSecondary=paper,secondaryContainer=container,onSecondaryContainer=fg,
        tertiary=accent,onTertiary=paper,tertiaryContainer=container,onTertiaryContainer=fg,
        background=base,onBackground=fg,surface=base,onSurface=fg,surfaceTint=accent,
        surfaceVariant=neutral,onSurfaceVariant=muted,outline=lerp(base,ink,.52f),outlineVariant=lerp(base,ink,.18f),
        surfaceContainerLowest=base,surfaceContainerLow=lerp(base,ink,.035f),surfaceContainer=neutral,
        surfaceContainerHigh=lerp(base,ink,.1f),surfaceContainerHighest=lerp(base,ink,.14f),
        inverseSurface=fg,inverseOnSurface=base,inversePrimary=container)
}
@Composable fun StudioTheme(look:Look,content:@Composable ()->Unit){
    val dark=look.mode>=2 || look.mode==0 && isSystemInDarkTheme()
    val context=LocalContext.current
    val colors=remember(look,dark){
        if(Build.VERSION.SDK_INT>=31 && look.accent=="dynamic"){
            val c=if(dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if(look.mode==3)c.copy(surface=Color.Black,background=Color.Black) else c
        } else scheme(look.accent,dark,look.mode==3)
    }
    val activity=context as? MainActivity
    SideEffect {
        activity?.window?.let { window ->
            androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
                isAppearanceLightStatusBars=!dark
                isAppearanceLightNavigationBars=!dark
            }
        }
    }
    MaterialTheme(colorScheme=colors,shapes=Shapes(small=RoundedCornerShape(8.dp),medium=RoundedCornerShape(12.dp),
        large=RoundedCornerShape(16.dp),extraLarge=RoundedCornerShape(18.dp)),content=content)
}
@Composable fun Choices(labels:List<String>,selected:Int,change:(Int)->Unit){
    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        labels.forEachIndexed { index,label ->
            FilterChip(selected==index,{change(index)},{Text(label)})
        }
    }
}
@Composable fun Settings(vm:Studio,activity:MainActivity){
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(tr(R.string.appearance),style=MaterialTheme.typography.titleLarge)
        Choices(listOf(tr(R.string.system),tr(R.string.light),tr(R.string.dark),"AMOLED"),vm.look.mode){ vm.appearance(vm.look.copy(mode=it)) }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            for((name,color) in palettes) FilterChip(vm.look.accent==color,{vm.appearance(vm.look.copy(accent=color))},
                {Text(name)},leadingIcon={Box(Modifier.size(16.dp).background(Color(android.graphics.Color.parseColor("#$color")),RoundedCornerShape(8.dp)))})
            if(Build.VERSION.SDK_INT>=31) FilterChip(vm.look.accent=="dynamic",{vm.appearance(vm.look.copy(accent="dynamic"))},{Text("Dynamic Color")})
        }
        var hex by remember(vm.look.accent){ mutableStateOf(vm.look.accent.takeUnless { it=="dynamic" }.orEmpty()) }
        OutlinedTextField(hex,{ value ->
            hex=value.removePrefix("#").filter { it.digitToIntOrNull(16)!=null }.take(6).uppercase()
            if(hex.length==6) vm.appearance(vm.look.copy(accent=hex))
        },label={ Text(tr(R.string.custom)+" · HEX") },prefix={ Text("#") },singleLine=true)
        var example by remember { mutableStateOf(true) }
        Surface(shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainer){
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                Button({example=!example},enabled=example){Text(tr(R.string.preview))}
                Spacer(Modifier.weight(1f))
                Switch(example,{example=it})
            }
        }
        TextButton({vm.appearance(Look())}){ Text(tr(R.string.reset)) }
        HorizontalDivider()
        Destination(vm,activity)
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(tr(R.string.remember),Modifier.weight(1f))
            Switch(vm.rememberQuality,vm::remember)
        }
        Text(tr(R.string.ocr_info))
        TextButton(vm::clearCache){Text(tr(R.string.cache_clear))}
        Text("File Converter 2.2  ·  AndroidX, PDFBox, Tesseract4Android, PaddleOCR · Apache 2.0 · ONNX Runtime · MIT")
        TextButton({runCatching { activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/speedyticket/File_Converter"))) }.onFailure { vm.message=activity.getString(R.string.missing) }}){ Text(tr(R.string.about)) }
    }
}
