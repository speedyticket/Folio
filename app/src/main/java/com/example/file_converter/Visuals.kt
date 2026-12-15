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

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

@Composable fun Mark(scan:Boolean,side:Int=32){
    val ink=MaterialTheme.colorScheme.primary
    val paper=MaterialTheme.colorScheme.surfaceContainer
    Canvas(Modifier.size(side.dp)){
        val u=size.width/32
        fun p(x:Int,y:Int)=Offset(x*u,y*u)
        fun line(x:Int,y:Int,x2:Int,y2:Int)=drawLine(ink,p(x,y),p(x2,y2),2*u,StrokeCap.Round)
        if(scan){
            for(i in 0..3)rotate(i*90f){line(3,10,3,4);line(3,4,10,4)}
            line(10,11,22,11);line(16,11,16,22);line(13,22,19,22)
        }else{
            rotate(-12f){drawRoundRect(ink,p(4,5),Size(18*u,23*u),CornerRadius(3*u),style=Stroke(1.7f*u))}
            drawRoundRect(paper,p(10,3),Size(18*u,23*u),CornerRadius(3*u))
            drawRoundRect(ink,p(10,3),Size(18*u,23*u),CornerRadius(3*u),style=Stroke(1.8f*u))
            line(15,10,23,10);line(15,15,23,15);line(15,20,19,20)
        }
    }
}

@Composable fun EmptyFiles(){
    Column(Modifier.fillMaxWidth().padding(vertical=28.dp,horizontal=20.dp),horizontalAlignment=Alignment.CenterHorizontally,
        verticalArrangement=Arrangement.spacedBy(10.dp)){
        Icon(Icons.Default.DateRange,null,Modifier.size(32.dp),tint=MaterialTheme.colorScheme.primary)
        Text(tr(R.string.none),fontWeight=FontWeight.Medium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        Text(tr(R.string.tip),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium,
            textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}
