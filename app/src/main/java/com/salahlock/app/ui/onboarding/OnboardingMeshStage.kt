package com.salahlock.app.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import kotlin.math.*

private data class V(val x: Float, val y: Float, val z: Float) {
    operator fun minus(b: V) = V(x-b.x,y-b.y,z-b.z)
    fun cross(b: V) = V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x)
    fun dot(b: V) = x*b.x+y*b.y+z*b.z
    fun unit(): V { val n=sqrt(dot(this)).coerceAtLeast(.0001f); return V(x/n,y/n,z/n) }
}
private data class Face(val vertices: List<V>, val color: Color)
private val porcelain=Color(0xFFE9E3D5)
private val jade=Color(0xFF74917C)
private val dark=Color(0xFF234B38)

private class Mesh {
    val faces=mutableListOf<Face>()
    fun box(x:Float,y:Float,z:Float,w:Float,h:Float,d:Float,c:Color) {
        val a=listOf(V(x,y,z),V(x+w,y,z),V(x+w,y+h,z),V(x,y+h,z),V(x,y,z+d),V(x+w,y,z+d),V(x+w,y+h,z+d),V(x,y+h,z+d))
        listOf(listOf(3,2,1,0),listOf(4,5,6,7),listOf(0,1,5,4),listOf(7,6,2,3),listOf(0,4,7,3),listOf(1,2,6,5)).forEach { ids -> faces.add(Face(ids.map { a[it] },c)) }
    }
    fun arch(cx:Float,cy:Float,r:Float,t:Float,z:Float,d:Float,c:Color,legs:Boolean=true) {
        val n=32
        fun v(radius:Float,i:Int,depth:Float):V {
            val a=PI*i/n
            return V(cx+radius*cos(a).toFloat(),cy-radius*sin(a).toFloat(),depth)
        }
        repeat(n) { i ->
            val a=v(r,i,z); val b=v(r,i+1,z); val e=v(r-t,i,z); val f=v(r-t,i+1,z)
            val aa=v(r,i,z+d); val bb=v(r,i+1,z+d); val ee=v(r-t,i,z+d); val ff=v(r-t,i+1,z+d)
            faces.addAll(listOf(Face(listOf(a,b,f,e),c),Face(listOf(aa,ee,ff,bb),c),Face(listOf(a,aa,bb,b),c),Face(listOf(e,f,ff,ee),c)))
        }
        if(legs) { box(cx-r,cy,z,t,105f,d,c); box(cx+r-t,cy,z,t,105f,d,c) }
    }
    fun sphere(x:Float,y:Float,z:Float,r:Float,c:Color) {
        fun v(i:Int,j:Int):V {
            val a=PI*i/10; val b=2*PI*j/16
            return V(x+r*sin(a).toFloat()*cos(b).toFloat(),y+r*cos(a).toFloat(),z+r*sin(a).toFloat()*sin(b).toFloat())
        }
        repeat(10){i->repeat(16){j->faces.add(Face(listOf(v(i,j),v(i+1,j),v(i+1,j+1),v(i,j+1)),c))}}
    }
}
private fun scene(page:Int):List<Face> = Mesh().apply {
    when(page) {
        0,5 -> {
            repeat(3){i->arch(0f,-25f,95f-i*20,12f,-35f+i*28,18f,if(i%2==0) porcelain else jade)}
            box(-110f,80f,-55f,220f,12f,120f,dark)
            if(page==5) box(-38f,-65f,45f,76f,145f,3f,porcelain)
        }
        1 -> {
            arch(0f,35f,105f,3f,0f,5f,jade,false)
            repeat(5){i->val a=PI*i/4; sphere(105*cos(a).toFloat(),35-105*sin(a).toFloat(),0f,13f,if(i==2) porcelain else jade)}
            box(-110f,70f,-30f,220f,10f,60f,dark)
        }
        2 -> {
            arch(0f,-20f,100f,12f,18f,18f,porcelain)
            box(-43f,-85f,-25f,86f,170f,14f,jade)
            box(-38f,-80f,-28f,76f,160f,3f,dark)
            arch(0f,-12f,20f,5f,-34f,4f,porcelain,false)
            box(-25f,-12f,-35f,50f,40f,5f,porcelain)
        }
        3 -> {
            box(-65f,35f,-45f,130f,12f,90f,jade)
            box(-55f,-65f,-22f,110f,100f,44f,porcelain)
            box(-60f,-70f,-28f,120f,110f,6f,dark)
            box(-60f,-70f,22f,120f,110f,6f,dark)
            box(-60f,-70f,-28f,8f,110f,56f,jade)
            box(-39f,-48f,-30f,78f,3f,2f,porcelain)
            box(-39f,15f,-30f,78f,3f,2f,porcelain)
        }
        else -> {
            repeat(48){i->val x=-100f+(i%8)*26; val z=-72f+(i/8)*26; val h=8f+(i*13%25);box(x,30f-h,z,21f,h,21f,if(i%3==0) porcelain else jade)}
            box(-108f,30f,-80f,216f,8f,160f,dark)
        }
    }
}.faces

@Composable
internal fun MeshStage(page:Int, offset:Float, modifier:Modifier) {
    val faces=remember(page){scene(page)}
    Canvas(modifier) {
        val scale=min(size.width,size.height)/285f
        val yaw=.28f+offset*.65f
        val pitch=if(page==4) -.68f else -.14f
        fun transform(v:V):V {
            val x=v.x*cos(yaw)+v.z*sin(yaw)
            val z=-v.x*sin(yaw)+v.z*cos(yaw)
            return V(x,v.y*cos(pitch)-z*sin(pitch),v.y*sin(pitch)+z*cos(pitch))
        }
        fun project(v:V):Offset {
            val p=420f/(420f+v.z)
            return Offset(size.width/2+v.x*p*scale,size.height/2+v.y*p*scale)
        }
        drawOval(Brush.radialGradient(listOf(Color.Black.copy(alpha=.32f),Color.Transparent),Offset(size.width/2,size.height*.84f),size.width*.34f),Offset(size.width*.15f,size.height*.76f),Size(size.width*.7f,size.height*.16f))
        val light=V(-.5f,-.8f,-.65f).unit()
        faces.map { f -> f to f.vertices.map(::transform) }.sortedByDescending { (_,v)->v.map{it.z}.average() }.forEach { (f,v) ->
            val normal=(v[1]-v[0]).cross(v[2]-v[0]).unit()
            val shade=(.42f+.58f*abs(normal.dot(light))).coerceIn(0f,1f)
            val color=Color(f.color.red*shade,f.color.green*shade,f.color.blue*shade,1f)
            val p=Path().apply { val first=project(v[0]);moveTo(first.x,first.y);v.drop(1).forEach { val q=project(it);lineTo(q.x,q.y) };close() }
            drawPath(p,color)
        }
    }
}
