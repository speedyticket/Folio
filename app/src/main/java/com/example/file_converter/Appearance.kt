package com.example.file_converter

import android.os.Build
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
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

val palettes=linkedMapOf("Graphite" to "38393B","Sage" to "48745E","Steel" to "42678F",
    "Sand" to "926130","Rose" to "99415E","Lavender" to "795B9D")
fun scheme(hex:String,dark:Boolean,black:Boolean):ColorScheme {
    val seed=Color(android.graphics.Color.parseColor("#$hex"))
    val ink=if(dark) Color.White else Color.Black
    val paper=if(dark) Color.Black else Color.White
    val base=if(black) paper else lerp(if(dark) Color(0xff141416) else Color(0xfffafafa),seed,.035f)
    val primary=lerp(seed,ink,if(dark) .74f else .18f)
    val accent=if(dark) primary else if(primary.luminance()>.18f) lerp(seed,Color.Black,.61f) else primary
    val container=lerp(base,seed,if(dark) .32f else .16f)
    val fg=if(dark)Color(0xfff2f2f2) else lerp(ink,base,.1f)
    val muted=if(dark)Color(0xffbbc1c3) else lerp(ink,base,.32f)
    val neutral=if(dark) lerp(Color(0xff222224),seed,.08f) else lerp(base,ink,.055f)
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
        } else scheme(if(look.accent=="dynamic") "38393B" else look.accent,dark,look.mode==3)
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
    val c=MaterialTheme.colorScheme
    FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)){
        labels.forEachIndexed { index,label ->
            val active=index==selected
            Box(Modifier.selectable(active,role=Role.RadioButton){change(index)}.heightIn(min=48.dp),
                contentAlignment=Alignment.Center){
                Text(label,Modifier.background(if(active)c.primary else c.surfaceContainer,RoundedCornerShape(6.dp))
                    .padding(11.dp,8.dp),fontSize=14.sp,color=if(active)c.onPrimary else c.onSurface)
            }
        }
    }
}

@Composable fun Settings(vm:Studio,activity:MainActivity){
    val c=MaterialTheme.colorScheme
    val current=vm.look.accent
    val seed=if(current=="dynamic")"38393B" else current
    var hex by rememberSaveable(current){mutableStateOf(seed)}
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal=20.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text(tr(R.string.appearance),fontWeight=FontWeight.Bold)
        val system=isSystemInDarkTheme()
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf(tr(R.string.system),tr(R.string.light),tr(R.string.dark),"AMOLED").forEachIndexed { i,name ->
                val selected=vm.look.mode==i
                val sample=scheme(seed,i>=2 || i==0 && system,i==3)
                val shape=RoundedCornerShape(9.dp)
                Column(Modifier.weight(1f).selectable(selected,role=Role.RadioButton){vm.appearance(vm.look.copy(mode=i))},
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Column(Modifier.fillMaxWidth().background(sample.background,shape)
                        .border(if(selected)2.dp else 1.dp,if(selected)c.primary else c.outlineVariant,shape).padding(10.dp)){
                        if(i==0) Row {
                            Text("A",Modifier.background(Color.Black).padding(horizontal=3.dp),color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold)
                            Text("a",Modifier.background(Color.White).padding(horizontal=3.dp),color=Color.Black,fontSize=20.sp,fontWeight=FontWeight.Bold)
                        } else Text("Aa",color=sample.onSurface,fontSize=20.sp,fontWeight=FontWeight.Bold)
                        Spacer(Modifier.height(9.dp))
                        Box(Modifier.fillMaxWidth().height(9.dp).background(sample.primary,RoundedCornerShape(3.dp)))
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth(if(selected)1f else .65f).height(5.dp).background(sample.outlineVariant))
                    }
                    Text(name,Modifier.padding(top=6.dp),fontSize=12.sp,lineHeight=16.sp,fontWeight=if(selected)FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        HorizontalDivider()
        Text(tr(R.string.palette),fontWeight=FontWeight.Bold)
        val names=listOf(R.string.graphite,R.string.sage,R.string.steel,R.string.sand,R.string.rose,R.string.lavender)
        palettes.values.toList().chunked(3).forEachIndexed { row,values ->
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                values.forEachIndexed { index,color ->
                    val selected=current==color
                    val light=scheme(color,false,false)
                    val dark=scheme(color,true,false)
                    Column(Modifier.weight(1f).selectable(selected,role=Role.RadioButton){vm.appearance(vm.look.copy(accent=color))}){
                        Row(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(7.dp))){
                            Box(Modifier.weight(2f).fillMaxHeight().background(light.primary),contentAlignment=Alignment.Center){
                                if(selected)MarkIcon(Mark.Check,20.dp,Color.White)
                            }
                            Box(Modifier.weight(1f).fillMaxHeight().background(dark.primary))
                            Box(Modifier.weight(1f).fillMaxHeight().background(light.primaryContainer))
                        }
                        Text(tr(names[row*3+index]),Modifier.padding(top=3.dp),fontSize=13.sp,lineHeight=16.sp)
                    }
                }
            }
        }
        if(Build.VERSION.SDK_INT>=31) Row(verticalAlignment=Alignment.CenterVertically){
            Text(tr(R.string.dynamic_color),Modifier.weight(1f))
            Switch(current=="dynamic",{vm.appearance(vm.look.copy(accent=if(it)"dynamic" else "38393B"))})
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            OutlinedTextField(hex,{ value ->
                hex=value.removePrefix("#").uppercase().filter {it in "0123456789ABCDEF"}.take(6)
            },Modifier.weight(1f),label={Text(tr(R.string.custom)+" · HEX")},prefix={Text("#")},singleLine=true)
            Spacer(Modifier.width(10.dp))
            Button({vm.appearance(vm.look.copy(accent=hex))},enabled=hex.length==6 && hex!=current,shape=RoundedCornerShape(8.dp)){
                Text(tr(R.string.apply_color))
            }
        }
        val preview=if(hex.length==6 && hex!=seed)scheme(hex,c.background.luminance()<.5f,vm.look.mode==3) else c
        Row(Modifier.fillMaxWidth().background(preview.primary,RoundedCornerShape(10.dp)).padding(16.dp),
            verticalAlignment=Alignment.CenterVertically){
            Text(tr(R.string.preview),Modifier.weight(1f),color=preview.onPrimary,fontWeight=FontWeight.Medium)
            Paper(preview.onPrimary,Mark.Plus,36.dp)
        }
        TextButton({vm.appearance(Look());hex=Look().accent}){Text(tr(R.string.reset))}
        HorizontalDivider()
        Destination(vm,activity)
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(tr(R.string.remember),Modifier.weight(1f))
            Switch(vm.rememberQuality,vm::remember)
        }
        Text("File Converter 3.0  ·  AndroidX, PDFBox",fontSize=12.sp,color=c.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
    }
}
