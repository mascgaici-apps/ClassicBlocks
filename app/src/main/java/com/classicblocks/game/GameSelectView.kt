package com.classicblocks.game
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

class GameSelectView(context: Context, private val onSelect: (String) -> Unit) : View(context) {
 private val p=Paint(Paint.ANTI_ALIAS_FLAG); private val cards=Array(2){RectF()}
 private val fg=Color.rgb(190,190,190); private val dark=Color.rgb(18,18,18)
 override fun onDraw(c:Canvas) {
  super.onDraw(c); c.drawColor(Color.BLACK)
  val w=width.toFloat(); val h=height.toFloat(); val u=minOf(w,h)
  p.color=fg; p.textAlign=Paint.Align.CENTER; p.typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD)
  p.textSize=(u*.075f).coerceIn(25f,42f); c.drawText("掌机游戏",w/2,h*.16f,p)
  p.color=Color.GRAY; p.textSize=(u*.027f).coerceIn(11f,16f); c.drawText("CLASSIC HANDHELD COLLECTION",w/2,h*.205f,p)
  val cw=w*.82f; val ch=minOf(h*.235f,u*.46f); val gap=h*.045f; val top=(h-2*ch-gap)/2
  for(i in 0..1) {
   val r=RectF((w-cw)/2,top+i*(ch+gap),(w+cw)/2,top+i*(ch+gap)+ch); cards[i]=r
   p.color=dark;p.style=Paint.Style.FILL;c.drawRoundRect(r,14f,14f,p)
   p.color=fg;p.style=Paint.Style.STROKE;p.strokeWidth=2f;c.drawRoundRect(r,14f,14f,p);p.style=Paint.Style.FILL
   p.color=fg;p.typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.BOLD)
   p.textSize=minOf(ch*.24f,30f);c.drawText(if(i==0)"俄罗斯方块" else "五子棋",r.centerX(),r.centerY()-ch*.08f,p)
   p.color=Color.GRAY;p.typeface=android.graphics.Typeface.DEFAULT;p.textSize=minOf(ch*.105f,15f)
   c.drawText(if(i==0)"CLASSIC BLOCKS" else "GOMOKU · 15 × 15",r.centerX(),r.centerY()+ch*.22f,p)
  }
  p.color=Color.GRAY;p.textSize=(u*.024f).coerceIn(10f,14f);c.drawText("选择游戏进入",w/2,h*.91f,p)
 }
 override fun onTouchEvent(e:MotionEvent):Boolean {
  if(e.action==MotionEvent.ACTION_UP) cards.forEachIndexed{i,r->if(r.contains(e.x,e.y)){onSelect(if(i==0)"tetris" else "gomoku");return true}}
  return true
 }
}