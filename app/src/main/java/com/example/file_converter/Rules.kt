package com.example.file_converter

enum class Kind { Image, PDF, Text }
enum class Tool(val ext:String, val mime:String) {
    Pdf("pdf","application/pdf"), Scan("txt","text/plain"), Text("txt","text/plain"),
    Split("pdf","application/pdf"), PNG("png","image/png"), JPEG("jpg","image/jpeg"), WebP("webp","image/webp")
}
fun toolsFor(kind:Kind) = when(kind) {
    Kind.Image -> listOf(Tool.Pdf,Tool.Scan,Tool.JPEG,Tool.PNG,Tool.WebP)
    Kind.PDF -> listOf(Tool.Pdf,Tool.Split,Tool.Text,Tool.Scan,Tool.PNG,Tool.JPEG,Tool.WebP)
    Kind.Text -> listOf(Tool.Pdf)
}
enum class Profile(val edge:Int,val quality:Int) {
    Balanced(2200,85), AI(2600,89), High(3600,96), Small(1400,70)
}
data class Options(
    val tool:Tool=Tool.Pdf, val name:String="Document", val profile:Profile=Profile.Balanced,
    val range:String="", val limit:Int=0, val paper:Int=0, val margin:Int=0,
    val quality:Int=profile.quality, val edge:Int=profile.edge, val contrast:Boolean=false,
    val language:String="rus+eng", val encoding:String="UTF-8", val firstFrame:Boolean=false
)
const val MAX=200
fun pages(spec:String,count:Int):List<Int> {
    require(count>0)
    if(spec.isBlank()) {
        require(count<=MAX)
        return (0 until count).toList()
    }
    val result=mutableListOf<Int>()
    for(item in spec.split(',')) {
        val ends=item.split('-').map { it.trim().toInt() }
        require(ends.size<=2 && ends.all { it in 1..count })
        val a=ends.first()
        val b=ends.last()
        require(kotlin.math.abs(a-b)<MAX)
        for(p in if(a<=b) a..b else a downTo b) {
            require(result.size<MAX)
            result.add(p-1)
        }
    }
    return result
}
fun safeName(name:String)=name.replace(Regex("""[\p{Cntrl}/\\:*?"<>|]"""),"_")
    .trim().trim('.').take(75).ifBlank { "Document" }

fun sample(w:Int,h:Int,edge:Int):Int {
    require(w in 1..100000 && h in 1..100000 && edge>0)
    var factor=1
    while(maxOf(w,h)/factor>edge*1.5 || w.toLong()*h/factor/factor>8500000) factor*=2
    return factor
}
