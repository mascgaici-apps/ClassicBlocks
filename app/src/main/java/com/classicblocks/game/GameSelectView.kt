package com.classicblocks.game
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
class GameSelectView(context:Context,private val onSelect:(String)->Unit):View(context){
 private val p=Paint(Paint.ANTI_ALIAS_FLAG)
 private val options=listOf("俄罗斯方块","五子棋","贪食蛇","2048","军棋","象棋")
 private val ids=listOf("tetris","gomoku","snake","2048","army","xiangqi")
 private val keys=Array(options.size){RectF()}
 private val fg=Color.rgb(190,190,190);private val dark=Color.rgb(18,18,18);private val d=resources.displayMetrics.density
 override fun onDraw(c:Canvas){
  super.onDraw(c);c.drawColor(Color.BLACK);val w=width.toFloat();val h=height.toFloat();val u=minOf(w,h)
  p.color=fg;p.textAlign=Paint.Align.CENTER;p.typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD);p.textSize=(u*.075f).coerceIn(25f,42f)
  c.drawText("掌机游戏",w/2,h*.17f,p);p.color=Color.GRAY;p.textSize=(u*.027f).coerceIn(11f,16f);c.drawText("CLASSIC HANDHELD COLLECTION",w/2,h*.215f,p)
  p.typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.BOLD);p.textSize=(u*.052f).coerceIn(20f,30f)
  val gap=if(h>w)9f*d else 5f*d;val rowH=minOf(46f*d,(h*.61f-gap*5f)/6f).coerceAtLeast(28f*d);val total=6*rowH+5*gap;val top=(h-total)/2f+u*.045f
  for(i in options.indices){val tw=p.measureText(options[i]);val rw=tw+34f*d;val r=RectF((w-rw)/2f,top+i*(rowH+gap),(w+rw)/2f,top+i*(rowH+gap)+rowH);keys[i]=r
   p.color=dark;p.style=Paint.Style.FILL;c.drawRoundRect(r,8f*d,8f*d,p);p.color=fg;p.style=Paint.Style.STROKE;p.strokeWidth=1.5f*d;c.drawRoundRect(r,8f*d,8f*d,p);p.style=Paint.Style.FILL
   p.color=fg;p.textSize=(u*.052f).coerceIn(18f,28f);c.drawText(options[i],w/2,r.centerY()+p.textSize*.34f,p)}
  p.color=Color.GRAY;p.textSize=(u*.024f).coerceIn(10f,14f);p.typeface=android.graphics.Typeface.DEFAULT;c.drawText("选择游戏进入",w/2,h*.94f,p)
 }
 override fun onTouchEvent(e:MotionEvent):Boolean{if(e.action==MotionEvent.ACTION_UP)keys.forEachIndexed{i,r->if(r.contains(e.x,e.y)){onSelect(ids[i]);return true}};return true}
}
