package com.classicblocks.game
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.roundToInt

class GomokuView(context:Context, private val onHome:()->Unit):View(context) {
 private val n=15; private val board=Array(n){IntArray(n)}
 private data class Move(val r:Int,val c:Int,val player:Int)
 private val moves=ArrayList<Move>(); private val p=Paint(Paint.ANTI_ALIAS_FLAG)
 private val fg=Color.rgb(175,175,175); private val dark=Color.rgb(18,18,18)
 private var player=1; private var winner=0; private var settings=false; private var isDraw=false
 private var boardRect=RectF(); private var undo=RectF(); private var fresh=RectF(); private var menu=RectF()
 private var home=RectF(); private var restart=RectF(); private var close=RectF(); private var last:Move?=null; private var winningLine:List<Pair<Int,Int>> = emptyList()
 override fun onDraw(c:Canvas) {
  super.onDraw(c); c.drawColor(Color.BLACK)
  val w=width.toFloat();val h=height.toFloat();val u=minOf(w,h);val cover=w/h in .78f..1.22f
  p.color=fg;p.textAlign=Paint.Align.CENTER;p.typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD)
  p.textSize=(u*.055f).coerceIn(18f,30f);c.drawText("五 子 棋",w/2,h*.065f,p)
  val side=if(cover) minOf(w*.72f,h*.58f) else minOf(w*.88f,h*.49f)
  val top=if(cover) h*.12f else h*.15f;val left=(w-side)/2;boardRect=RectF(left,top,left+side,top+side)
  drawBoard(c,side)
  val statusY=boardRect.bottom+u*.055f
  p.color=fg;p.textSize=(u*.033f).coerceIn(12f,18f)
  c.drawText(when{winner==1->"黑棋胜利";winner==2->"白棋胜利";isDraw->"平局";player==1->"黑棋回合";else->"白棋回合"},w/2,statusY,p)
  p.color=Color.GRAY;p.textSize=(u*.024f).coerceIn(10f,14f);c.drawText("已落子 "+moves.size+" 手",w/2,statusY+u*.035f,p)
  val y=if(cover)h*.83f else minOf(h*.88f,boardRect.bottom+u*.13f);val bw=w*.25f;val bh=(u*.105f).coerceIn(36f,54f);val gap=w*.035f
  undo=RectF(w/2-1.5f*bw-gap,y,w/2-.5f*bw-gap,y+bh)
  fresh=RectF(w/2-.5f*bw,y,w/2+.5f*bw,y+bh)
  menu=RectF(w/2+.5f*bw+gap,y,w/2+1.5f*bw+gap,y+bh)
  button(c,undo,"悔棋",moves.isNotEmpty());button(c,fresh,"新局",true);button(c,menu,"设置",true)
  if(settings) drawSettings(c,w,h,u)
 }
 private fun drawBoard(c:Canvas,side:Float) {
  p.color=Color.rgb(28,28,28);p.style=Paint.Style.FILL;c.drawRoundRect(boardRect,5f,5f,p)
  val step=side/(n-1);val inset=step*.5f
  p.color=fg;p.style=Paint.Style.STROKE;p.strokeWidth=1.25f
  for(i in 0 until n){val x=boardRect.left+inset+i*step;val y=boardRect.top+inset+i*step
   c.drawLine(x,boardRect.top+inset,x,boardRect.bottom-inset,p);c.drawLine(boardRect.left+inset,y,boardRect.right-inset,y,p)}
  p.style=Paint.Style.FILL
  for(r in listOf(3,7,11))for(col in listOf(3,7,11))c.drawCircle(boardRect.left+inset+col*step,boardRect.top+inset+r*step,step*.09f,p)
  val radius=step*.43f
  for(r in 0 until n)for(col in 0 until n)if(board[r][col]!=0){
   val x=boardRect.left+inset+col*step;val y=boardRect.top+inset+r*step
   p.color=if(board[r][col]==1)Color.BLACK else Color.WHITE;p.style=Paint.Style.FILL;c.drawCircle(x,y,radius,p)
   p.color=if(board[r][col]==1)Color.LTGRAY else Color.DKGRAY;p.style=Paint.Style.STROKE;p.strokeWidth=1.2f;c.drawCircle(x,y,radius,p);p.style=Paint.Style.FILL
  }
  if(winningLine.size>=5){
   val first=winningLine.first();val end=winningLine.last()
   p.color=Color.rgb(150,150,150);p.style=Paint.Style.STROKE;p.strokeWidth=step*.13f
   c.drawLine(boardRect.left+inset+first.second*step,boardRect.top+inset+first.first*step,boardRect.left+inset+end.second*step,boardRect.top+inset+end.first*step,p)
   p.style=Paint.Style.FILL
  }
  last?.let{val x=boardRect.left+inset+it.c*step;val y=boardRect.top+inset+it.r*step
   p.color=if(it.player==1)Color.WHITE else Color.BLACK;p.style=Paint.Style.STROKE;p.strokeWidth=2f;c.drawRect(x-step*.13f,y-step*.13f,x+step*.13f,y+step*.13f,p);p.style=Paint.Style.FILL}
 }
 private fun button(c:Canvas,r:RectF,label:String,enabled:Boolean){
  p.color=if(enabled)dark else Color.rgb(10,10,10);p.style=Paint.Style.FILL;c.drawRoundRect(r,9f,9f,p)
  p.color=if(enabled)fg else Color.DKGRAY;p.style=Paint.Style.STROKE;p.strokeWidth=1.5f;c.drawRoundRect(r,9f,9f,p)
  p.style=Paint.Style.FILL;p.textAlign=Paint.Align.CENTER;p.textSize=(minOf(width,height)*.032f).coerceIn(12f,17f)
  c.drawText(label,r.centerX(),r.centerY()+p.textSize*.34f,p)
 }
 private fun drawSettings(c:Canvas,w:Float,h:Float,u:Float){
  val panel=RectF(w*.08f,h*.31f,w*.92f,h*.70f)
  p.color=Color.BLACK;p.style=Paint.Style.FILL;c.drawRoundRect(panel,14f,14f,p)
  p.color=fg;p.style=Paint.Style.STROKE;p.strokeWidth=2f;c.drawRoundRect(panel,14f,14f,p);p.style=Paint.Style.FILL
  p.textAlign=Paint.Align.CENTER;p.textSize=(u*.05f).coerceIn(18f,26f);c.drawText("五子棋设置",w/2,panel.top+panel.height()*.22f,p)
  p.textSize=(u*.028f).coerceIn(11f,15f);c.drawText("双人轮流落子 · 标准 15 × 15 棋盘 · 黑棋先手 · 五子连珠获胜",w/2,panel.top+panel.height()*.42f,p)
  val bw=panel.width()*.36f;val bh=panel.height()*.19f;val y=panel.top+panel.height()*.62f
  home=RectF(w/2-bw-8f,y,w/2-8f,y+bh);restart=RectF(w/2+8f,y,w/2+bw+8f,y+bh)
  close=RectF(w*.75f,panel.top+8f,w*.88f,panel.top+panel.height()*.16f)
  button(c,home,"返回选游戏",true);button(c,restart,"重新开始",true);button(c,close,"关闭",true)
 }
 private fun place(r:Int,col:Int){
  if(winner!=0||isDraw||board[r][col]!=0)return
  val m=Move(r,col,player);board[r][col]=player;moves.add(m);last=m
  winningLine=findWinningLine(r,col,player)
  if(winningLine.size>=5)winner=player else if(moves.size==n*n)isDraw=true else player=3-player
  invalidate()
 }
 private fun findWinningLine(r:Int,col:Int,who:Int):List<Pair<Int,Int>>{
  val dirs=arrayOf(0 to 1,1 to 0,1 to 1,1 to -1)
  for((dr,dc) in dirs){
   val line=ArrayList<Pair<Int,Int>>()
   var y=r-dr;var x=col-dc
   while(y in 0 until n&&x in 0 until n&&board[y][x]==who){line.add(y to x);y-=dr;x-=dc}
   line.reverse();line.add(r to col)
   y=r+dr;x=col+dc
   while(y in 0 until n&&x in 0 until n&&board[y][x]==who){line.add(y to x);y+=dr;x+=dc}
   if(line.size>=5)return line
  }
  return emptyList()
 }
 private fun undoMove(){
  if(moves.isEmpty())return
  val m=moves.removeAt(moves.lastIndex);board[m.r][m.c]=0;player=m.player;winner=0;isDraw=false;winningLine=emptyList();last=moves.lastOrNull();invalidate()
 }
 private fun newGame(){for(row in board)row.fill(0);moves.clear();player=1;winner=0;isDraw=false;last=null;winningLine=emptyList();settings=false;invalidate()}
 override fun onTouchEvent(e:MotionEvent):Boolean{
  if(e.action!=MotionEvent.ACTION_UP)return true
  if(settings){when{home.contains(e.x,e.y)->onHome();restart.contains(e.x,e.y)->newGame();close.contains(e.x,e.y)->{settings=false;invalidate()}};return true}
  when{undo.contains(e.x,e.y)->undoMove();fresh.contains(e.x,e.y)->newGame();menu.contains(e.x,e.y)->{settings=true;invalidate()}
   boardRect.contains(e.x,e.y)->{val step=boardRect.width()/(n-1);val col=((e.x-boardRect.left-step*.5f)/step).roundToInt().coerceIn(0,n-1);val row=((e.y-boardRect.top-step*.5f)/step).roundToInt().coerceIn(0,n-1);place(row,col)}}
  return true
 }
}