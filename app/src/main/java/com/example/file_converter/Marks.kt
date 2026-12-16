package com.example.file_converter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*

enum class Mark { Home, Tools, History, Language, Link, Photo, Sheets, Plus, File, Arrow, Sliders, Check, Media }

@Composable fun MarkIcon(mark:Mark, size:Dp=23.dp, ink:Color=LocalContentColor.current){
    Canvas(Modifier.size(size)){
        scale(this.size.width/24f, pivot=Offset.Zero){
            val pen=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round)
            fun line(vararg points:Int){
                drawPath(Path().apply {
                    moveTo(points[0].toFloat(),points[1].toFloat())
                    for(i in 2 until points.size step 2) lineTo(points[i].toFloat(),points[i+1].toFloat())
                },ink,style=pen)
            }
            fun rect(x:Float,y:Float,w:Float,h:Float)=drawRoundRect(ink,Offset(x,y),Size(w,h),CornerRadius(2f),pen)
            when(mark){
                Mark.Language -> {
                    drawCircle(ink,9f,Offset(12f,12f),style=pen)
                    drawOval(ink,Offset(8f,3f),Size(8f,18f),style=pen)
                    line(3,12,21,12)
                }
                Mark.Link -> {line(10,4,4,4,4,20,20,20,20,14);line(10,14,21,3);line(13,3,21,3,21,11)}
                Mark.Home -> line(3,10,12,3,21,10,21,21,15,21,15,14,9,14,9,21,3,21,3,10)
                Mark.Tools -> for(x in listOf(3f,14f))for(y in listOf(3f,14f)) rect(x,y,7f,7f)
                Mark.History -> {
                    drawArc(ink,207f,298f,false,Offset(3f,3f),Size(18f,18f),style=pen)
                    line(2,4,2,9,7,9)
                    line(12,7,12,12,16,14)
                }
                Mark.Photo -> {
                    rect(2f,4f,20f,16f)
                    drawCircle(ink,1.8f,Offset(8f,9f))
                    line(3,18,8,13,11,16,16,10,21,15)
                }
                Mark.Sheets -> {
                    rect(7f,2f,14f,17f)
                    line(3,6,3,22,17,22)
                    line(11,7,17,7)
                    line(11,11,15,11)
                }
                Mark.File -> {
                    line(5,2,14,2,20,8,20,22,5,22,5,2)
                    line(14,2,14,8,20,8)
                    line(9,14,16,14)
                    line(9,17,13,17)
                }
                Mark.Plus -> { line(3,12,21,12); line(12,3,12,21) }
                Mark.Arrow -> {line(3,12,21,12);line(14,5,21,12,14,19)}
                Mark.Sliders -> for((x,y) in listOf(8 to 7,16 to 17)){
                    drawCircle(ink,3f,Offset(x.toFloat(),y.toFloat()),style=pen)
                    line(2,y,x-3,y)
                    line(x+3,y,22,y)
                }
                Mark.Check -> line(3,12,10,19,21,5)
                Mark.Media -> {rect(2f,4f,20f,16f);line(10,8,16,12,10,16,10,8)}
            }
        }
    }
}

// One dot grid, three states of a file: empty, add, ready.
@Composable fun Paper(ink:Color,mark:Mark?,width:Dp=64.dp){
    Canvas(Modifier.size(width,width)){
        val step=size.width/20
        for(x in 1..19)for(y in 1..19){
            val rear=(x==1 && y in 5..19 || y==19 && x in 1..15)
            val front=x in 5..19 && y in 1..16 && x-y<=13
            if(rear || front && (x==5 || x==19 || y==1 || y==16 || x-y==13 || y==6 && x>=14 || x==14 && y<=6))
                drawCircle(ink,step*.36f,Offset(x*step,y*step))
        }
        if(mark!=null){
            fun stroke(a:Int,b:Int,c:Int,d:Int)=drawLine(ink,Offset(a*step,b*step),Offset(c*step,d*step),step*1.1f)
            if(mark==Mark.Plus){stroke(9,10,15,10);stroke(12,7,12,13)}
            else {stroke(9,10,11,12);stroke(11,12,15,8)}
        }
    }
}
