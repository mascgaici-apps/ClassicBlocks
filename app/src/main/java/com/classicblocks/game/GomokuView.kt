package com.classicblocks.game
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class GomokuView(context:Context, private val onHome:()->Unit):View(context) {
 private val n=15
 private val board=Array(n){IntArray(n)}
 private data class Move(val r:Int,val c:Int,val player:Int)
 private val moves=ArrayList<Move>()
 private val p=Paint(Paint.ANTI_ALIAS_FLAG)
 private val layoutPrefs=context.getSharedPreferences("gomoku_layout",Context.MODE_PRIVATE)
 private var layoutProfile="inner"
 private var layoutEditing=false
 private var layoutDragTarget=0
 private var layoutDragOffsetX=0f; private var layoutDragOffsetY=0f
 private var layoutPinchTarget=0
 private var layoutPinchDistance=0f; private var layoutPinchScale=1f
 private var layoutDone=RectF(); private var actionGroup=RectF(); private var layoutEditRect=RectF()
 private val fg=Color.rgb(190,190,190); private val dark=Color.rgb(18,18,18)
 private var player=1; private var winner=0; private var settings=false; private var isDraw=false
 private var mode=1 // 0 local two-player, 1 human vs computer (default)
 private var difficulty=1 // 0 easy, 1 normal, 2 hard
 private var boardRect=RectF(); private var undo=RectF(); private var fresh=RectF(); private var menu=RectF()
 private var home=RectF(); private var restart=RectF(); private var close=RectF()
 private var modeRect=RectF(); private var difficultyRect=RectF()
 private var last:Move?=null; private var winningLine:List<Pair<Int,Int>> = emptyList()

 override fun onDraw(c:Canvas) {
  super.onDraw(c); c.drawColor(Color.BLACK)
  val w=width.toFloat();val h=height.toFloat();val u=minOf(w,h);val cover=w/h in .78f..1.22f
  p.color=fg;p.textAlign=Paint.Align.CENTER;p.typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD)
  p.textSize=(u*.055f).coerceIn(18f,30f);c.drawText("五 子 棋",w/2,h*.065f,p)
  layoutProfile=if(cover)"cover" else "inner"
  val baseSide=if(cover) minOf(w*.60f,h*.68f) else minOf(w*.88f,h*.49f)
  val boardScale=layoutPrefs.getFloat("${layoutProfile}_board_scale",1f).coerceIn(.68f,1.28f)
  val side=(baseSide*boardScale).coerceAtMost(minOf(w*.88f,h*.78f))
  val defaultBoardX=if(cover).33f else .5f
  val defaultBoardY=if(cover).53f else .395f
  val boardCx=layoutPrefs.getFloat("${layoutProfile}_board_x",defaultBoardX)*w
  val boardCy=layoutPrefs.getFloat("${layoutProfile}_board_y",defaultBoardY)*h
  val left=(boardCx-side/2f).coerceIn(0f,(w-side).coerceAtLeast(0f))
  val top=(boardCy-side/2f).coerceIn(h*.16f,(h*.88f-side).coerceAtLeast(h*.16f))
  boardRect=RectF(left,top,left+side,top+side)
  drawBoard(c,side)
  val statusY=if(cover)h*.105f else boardRect.bottom+u*.055f
  p.color=fg;p.textSize=(u*.033f).coerceIn(12f,18f)
  val status=when {
   winner==1->"黑棋胜利";winner==2->"白棋胜利";isDraw->"平局"
   mode==1->if(player==1)"轮到你（黑棋）" else "电脑思考中（白棋）"
   else->if(player==1)"黑棋回合" else "白棋回合"
  }
  c.drawText(status,if(cover)w*.34f else w/2,statusY,p)
  p.color=Color.GRAY;p.textSize=(u*.024f).coerceIn(10f,14f)
  c.drawText("已落子 "+moves.size+" 手  ·  "+if(mode==1)"人机 "+listOf("简单","普通","困难")[difficulty] else "双人对弈",if(cover)w*.34f else w/2,statusY+u*.035f,p)
  if(cover){
   val scale=layoutPrefs.getFloat("${layoutProfile}_actions_scale",1f).coerceIn(.65f,1.5f)
   val cx=layoutPrefs.getFloat("${layoutProfile}_actions_x",.82f)*w
   val cy=layoutPrefs.getFloat("${layoutProfile}_actions_y",.53f)*h
   val bw=w*.235f*scale;val bh=(u*.105f).coerceIn(36f,54f)*scale;val gap=u*.045f*scale
   undo=RectF(cx-bw/2,cy-bh-gap-bh/2,cx+bw/2,cy-gap-bh/2)
   fresh=RectF(cx-bw/2,cy-bh/2,cx+bw/2,cy+bh/2)
   menu=RectF(cx-bw/2,cy+bh/2+gap,cx+bw/2,cy+bh*1.5f+gap)
   actionGroup=RectF(cx-bw/2,cy-bh-gap-bh/2,cx+bw/2,cy+bh*1.5f+gap)
  }else{
   val y=minOf(h*.88f,boardRect.bottom+u*.13f)
   val bw=w*.25f;val bh=(u*.105f).coerceIn(36f,54f);val gap=w*.035f
   undo=RectF(w/2-1.5f*bw-gap,y,w/2-.5f*bw-gap,y+bh)
   fresh=RectF(w/2-.5f*bw,y,w/2+.5f*bw,y+bh)
   menu=RectF(w/2+.5f*bw+gap,y,w/2+1.5f*bw+gap,y+bh)
  }
  button(c,undo,"悔棋",moves.isNotEmpty());button(c,fresh,"新局",true);button(c,menu,"设置",true)
  if(settings) drawSettings(c,w,h,u)
  if(layoutEditing){
   p.color=fg;p.style=Paint.Style.STROKE;p.strokeWidth=2f
   c.drawRoundRect(boardRect,5f,5f,p);if(cover)c.drawRoundRect(actionGroup,8f,8f,p)
   p.style=Paint.Style.FILL
   layoutDone=RectF(w*.73f,h*.025f,w*.96f,h*.09f);button(c,layoutDone,"完成",true)
   p.textAlign=Paint.Align.CENTER;p.textSize=(u*.027f).coerceIn(11f,15f);p.color=fg
   c.drawText("拖动棋盘/操作区；双指捏合缩放",w*.5f,h*.13f,p)
  }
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
   drawStone(c,x,y,radius,board[r][col])
  }
  if(winningLine.size>=5){
   val first=winningLine.first();val end=winningLine.last()
   p.color=Color.rgb(155,155,155);p.style=Paint.Style.STROKE;p.strokeWidth=step*.10f
   c.drawLine(boardRect.left+inset+first.second*step,boardRect.top+inset+first.first*step,boardRect.left+inset+end.second*step,boardRect.top+inset+end.first*step,p)
   p.style=Paint.Style.FILL
  }
  last?.let{val x=boardRect.left+inset+it.c*step;val y=boardRect.top+inset+it.r*step
   p.color=if(it.player==1)Color.WHITE else Color.BLACK;p.style=Paint.Style.STROKE;p.strokeWidth=2f
   c.drawRect(x-step*.13f,y-step*.13f,x+step*.13f,y+step*.13f,p);p.style=Paint.Style.FILL}
 }

 // 双方棋子均采用双层外环、内环和中心点，避免黑棋融入深色棋盘。
 private fun drawStone(c:Canvas,x:Float,y:Float,r:Float,who:Int){
  if(who==1){
   p.style=Paint.Style.FILL;p.color=Color.rgb(105,105,105);c.drawCircle(x,y+r*.08f,r,p)
   p.color=Color.rgb(12,12,12);c.drawCircle(x,y,r*.91f,p)
   p.color=Color.rgb(42,42,42);c.drawCircle(x,y-r*.015f,r*.70f,p)
   p.style=Paint.Style.STROKE;p.strokeWidth=max(1f,r*.075f);p.color=Color.rgb(185,185,185);c.drawCircle(x,y,r*.78f,p)
   p.style=Paint.Style.FILL;p.color=Color.rgb(8,8,8);c.drawCircle(x,y,r*.43f,p)
   p.color=Color.rgb(145,145,145);c.drawCircle(x-r*.22f,y-r*.24f,r*.075f,p)
  }else{
   p.style=Paint.Style.FILL;p.color=Color.rgb(75,75,75);c.drawCircle(x,y+r*.08f,r,p)
   p.color=Color.rgb(245,245,245);c.drawCircle(x,y,r*.91f,p)
   p.style=Paint.Style.STROKE;p.strokeWidth=max(1f,r*.075f);p.color=Color.rgb(85,85,85);c.drawCircle(x,y,r*.78f,p)
   p.style=Paint.Style.FILL;p.color=Color.rgb(218,218,218);c.drawCircle(x,y,r*.64f,p)
   p.style=Paint.Style.STROKE;p.strokeWidth=max(1f,r*.045f);p.color=Color.rgb(125,125,125);c.drawCircle(x,y,r*.43f,p)
   p.style=Paint.Style.FILL;p.color=Color.rgb(95,95,95);c.drawCircle(x-r*.20f,y-r*.22f,r*.065f,p)
  }
  p.style=Paint.Style.FILL
 }

 private fun button(c:Canvas,r:RectF,label:String,enabled:Boolean){
  p.color=if(enabled)dark else Color.rgb(10,10,10);p.style=Paint.Style.FILL;c.drawRoundRect(r,9f,9f,p)
  p.color=if(enabled)fg else Color.DKGRAY;p.style=Paint.Style.STROKE;p.strokeWidth=1.5f;c.drawRoundRect(r,9f,9f,p)
  p.style=Paint.Style.FILL;p.textAlign=Paint.Align.CENTER;p.textSize=(minOf(width,height)*.032f).coerceIn(12f,17f)
  c.drawText(label,r.centerX(),r.centerY()+p.textSize*.34f,p)
 }

 private fun drawSettings(c:Canvas,w:Float,h:Float,u:Float){
  val panel=RectF(w*.07f,h*.22f,w*.93f,h*.78f)
  p.color=Color.BLACK;p.style=Paint.Style.FILL;c.drawRoundRect(panel,14f,14f,p)
  p.color=fg;p.style=Paint.Style.STROKE;p.strokeWidth=2f;c.drawRoundRect(panel,14f,14f,p);p.style=Paint.Style.FILL
  p.textAlign=Paint.Align.CENTER;p.textSize=(u*.05f).coerceIn(18f,26f);c.drawText("五子棋设置",w/2,panel.top+panel.height()*.13f,p)
  p.textSize=(u*.029f).coerceIn(12f,16f);c.drawText("对弈模式",w/2,panel.top+panel.height()*.25f,p)
  val rowY=panel.top+panel.height()*.29f;val bw=panel.width()*.39f;val bh=panel.height()*.105f;val gap=panel.width()*.06f
  val start=w/2-(bw+gap/2)
  val labels=listOf("人机对战","双人对弈")
  for(i in 0..1){val rr=RectF(start+i*(bw+gap),rowY,start+i*(bw+gap)+bw,rowY+bh);button(c,rr,labels[i],true);if(mode==1-i){p.color=Color.WHITE;p.style=Paint.Style.STROKE;p.strokeWidth=3f;c.drawRoundRect(rr,9f,9f,p);p.style=Paint.Style.FILL}}
  modeRect=RectF(start,rowY,start+2*bw+gap,rowY+bh)
  val diffY=panel.top+panel.height()*.51f
  p.textSize=(u*.028f).coerceIn(11f,15f);c.drawText("电脑难度",w/2,diffY,p)
  val dw=panel.width()*.22f;val dy=diffY+u*.025f;val dh=bh;val dg=panel.width()*.025f
  val ds=w/2-(1.5f*dw+dg)
  for(i in 0..2){val rr=RectF(ds+i*(dw+dg),dy,ds+i*(dw+dg)+dw,dy+dh);button(c,rr,listOf("简单","普通","困难")[i],mode==1);if(difficulty==i&&mode==1){p.color=Color.WHITE;p.style=Paint.Style.STROKE;p.strokeWidth=3f;c.drawRoundRect(rr,9f,9f,p);p.style=Paint.Style.FILL}}
  difficultyRect=RectF(ds,dy,ds+3*dw+2*dg,dy+dh)
  val infoY=panel.top+panel.height()*.78f
  p.textSize=(u*.024f).coerceIn(10f,13f)
  c.drawText(if(mode==1)"你执黑棋先手，电脑执白棋" else "黑棋先手，双方轮流落子",w/2,infoY,p)
  val by=panel.top+panel.height()*.84f;val cbw=panel.width()*.27f;val cg=panel.width()*.025f
  home=RectF(panel.left+panel.width()*.06f,by,panel.left+panel.width()*.06f+cbw,by+bh)
  restart=RectF(home.right+cg,by,home.right+cg+cbw,by+bh)
  layoutEditRect=RectF(restart.right+cg,by,restart.right+cg+cbw,by+bh)
  close=RectF(w*.75f,panel.top+5f,w*.89f,panel.top+panel.height()*.12f)
  button(c,home,"返回选游戏",true);button(c,restart,"重新开始",true);button(c,layoutEditRect,"布局调整",true);button(c,close,"关闭",true)
 }

 private fun place(r:Int,col:Int,who:Int=player){
  if(winner!=0||isDraw||board[r][col]!=0)return
  val m=Move(r,col,who);board[r][col]=who;moves.add(m);last=m
  winningLine=findWinningLine(r,col,who)
  if(winningLine.size>=5)winner=who
  else if(moves.size==n*n)isDraw=true
  else player=3-who
  invalidate()
  if(mode==1&&winner==0&&!isDraw&&who==1){postDelayed({if(mode==1&&winner==0&&!isDraw)computerMove()},220)}
 }

 private fun computerMove(){
  val move=chooseComputerMove()?:return
  place(move.first,move.second,2)
 }

 private fun chooseComputerMove():Pair<Int,Int>?{
  val candidates=ArrayList<Triple<Int,Int,Int>>()
  for(r in 0 until n)for(col in 0 until n)if(board[r][col]==0){
   var near=false
   for(y in max(0,r-2)..minOf(n-1,r+2))for(x in max(0,col-2)..minOf(n-1,col+2))if(board[y][x]!=0)near=true
   if(moves.isEmpty()&&(r!=n/2||col!=n/2))continue
   if(near||moves.isEmpty()){
    val attack=scorePoint(r,col,2);val defend=scorePoint(r,col,1)
    val score=when(difficulty){0->attack+defend/3;1->attack+defend*4/5;else->attack+defend}
    candidates.add(Triple(r,col,score))
   }
  }
  if(candidates.isEmpty())return n/2 to n/2
  val sorted=candidates.sortedByDescending{it.third}
  val chosen=if(difficulty==0)sorted.take(minOf(5,sorted.size)).random()
   else if(difficulty==1)sorted.take(minOf(3,sorted.size)).first()
   else sorted.first()
  return chosen.first to chosen.second
 }

 private fun scorePoint(r:Int,col:Int,who:Int):Int{
  val dirs=arrayOf(0 to 1,1 to 0,1 to 1,1 to -1);var total=0
  for((dr,dc) in dirs){
   var count=1;var open=0
   for(sign in intArrayOf(-1,1)){
    var y=r+dr*sign;var x=col+dc*sign
    while(y in 0 until n&&x in 0 until n&&board[y][x]==who){count++;y+=dr*sign;x+=dc*sign}
    if(y in 0 until n&&x in 0 until n&&board[y][x]==0)open++
   }
   total+=when(count){5->100000;4->if(open==2)18000 else if(open==1)4500 else 0;3->if(open==2)1200 else if(open==1)180 else 0;2->if(open==2)90 else if(open==1)18 else 0;else->2}
  }
  return total
 }

 private fun findWinningLine(r:Int,col:Int,who:Int):List<Pair<Int,Int>>{
  val dirs=arrayOf(0 to 1,1 to 0,1 to 1,1 to -1)
  for((dr,dc) in dirs){
   val line=ArrayList<Pair<Int,Int>>();var y=r-dr;var x=col-dc
   while(y in 0 until n&&x in 0 until n&&board[y][x]==who){line.add(y to x);y-=dr;x-=dc}
   line.reverse();line.add(r to col);y=r+dr;x=col+dc
   while(y in 0 until n&&x in 0 until n&&board[y][x]==who){line.add(y to x);y+=dr;x+=dc}
   if(line.size>=5)return line
  }
  return emptyList()
 }
 private fun undoMove(){
  if(moves.isEmpty())return
  val count=if(mode==1&&moves.last().player==2&&moves.size>=2)2 else 1
  repeat(minOf(count,moves.size)){val m=moves.removeAt(moves.lastIndex);board[m.r][m.c]=0}
  player=1;winner=0;isDraw=false;winningLine=emptyList();last=moves.lastOrNull()
  if(mode==0&&last!=null)player=3-last!!.player
  invalidate()
 }
 private fun newGame(){for(row in board)row.fill(0);moves.clear();player=1;winner=0;isDraw=false;last=null;winningLine=emptyList();settings=false;invalidate()}

 override fun onTouchEvent(e:MotionEvent):Boolean{
  if(layoutEditing){
   when(e.actionMasked){
    MotionEvent.ACTION_DOWN->{
     layoutDragTarget=when{boardRect.contains(e.x,e.y)->1;layoutProfile=="cover"&&actionGroup.contains(e.x,e.y)->2;layoutDone.contains(e.x,e.y)->3;else->0}
     if(layoutDragTarget==1){layoutDragOffsetX=e.x-boardRect.centerX();layoutDragOffsetY=e.y-boardRect.centerY()}
     if(layoutDragTarget==2){layoutDragOffsetX=e.x-actionGroup.centerX();layoutDragOffsetY=e.y-actionGroup.centerY()}
     return true
    }
    MotionEvent.ACTION_POINTER_DOWN->{
     if(layoutDragTarget in 1..2&&e.pointerCount>=2){
      val dx=e.getX(0)-e.getX(1);val dy=e.getY(0)-e.getY(1)
      layoutPinchDistance=kotlin.math.sqrt(dx*dx+dy*dy).coerceAtLeast(1f);layoutPinchTarget=layoutDragTarget
      layoutPinchScale=layoutPrefs.getFloat("${layoutProfile}_"+if(layoutPinchTarget==1)"board_scale" else "actions_scale",1f)
      layoutDragTarget=0
     };return true
    }
    MotionEvent.ACTION_MOVE->{
     if(layoutPinchTarget!=0&&e.pointerCount>=2){
      val dx=e.getX(0)-e.getX(1);val dy=e.getY(0)-e.getY(1)
      val scale=(layoutPinchScale*kotlin.math.sqrt(dx*dx+dy*dy)/layoutPinchDistance).coerceIn(.65f,1.5f)
      val key=if(layoutPinchTarget==1)"board_scale" else "actions_scale"
      layoutPrefs.edit().putFloat("${layoutProfile}_"+key,scale).apply();invalidate()
     }else if(layoutDragTarget==1||layoutDragTarget==2){
      val x=((e.x-layoutDragOffsetX)/width.coerceAtLeast(1)).coerceIn(.08f,.92f)
      val y=((e.y-layoutDragOffsetY)/height.coerceAtLeast(1)).coerceIn(.20f,.82f)
      val suffix=if(layoutDragTarget==1)"board" else "actions"
      layoutPrefs.edit().putFloat("${layoutProfile}_"+suffix+"_x",x).putFloat("${layoutProfile}_"+suffix+"_y",y).apply();invalidate()
     };return true
    }
    MotionEvent.ACTION_POINTER_UP->{layoutPinchTarget=0;return true}
    MotionEvent.ACTION_UP->{
     if(layoutDragTarget==3||layoutDone.contains(e.x,e.y)){layoutEditing=false}
     layoutDragTarget=0;layoutPinchTarget=0;invalidate();return true
    }
    MotionEvent.ACTION_CANCEL->{layoutDragTarget=0;layoutPinchTarget=0;return true}
   };return true
  }
  if(e.action!=MotionEvent.ACTION_UP)return true
  if(settings){
   when{
    close.contains(e.x,e.y)->{settings=false;invalidate()}
    layoutEditRect.contains(e.x,e.y)->{settings=false;layoutEditing=true;invalidate()}
    home.contains(e.x,e.y)->onHome()
    restart.contains(e.x,e.y)->newGame()
    else->{
     val panelTop=height*.22f;val panelH=height*.56f
     val rowY=panelTop+panelH*.29f;val bw=width*.86f*.39f;val gap=width*.86f*.06f;val start=width/2f-(bw+gap/2f)
     if(e.y in rowY..(rowY+panelH*.105f)&&e.x in start..(start+2*bw+gap)){
      val idx=if(e.x<start+bw+gap/2f)0 else 1
      mode=if(idx==0)1 else 0;newGame()
     }else{
      val diffY=panelTop+panelH*.51f;val dw=width*.86f*.22f;val dg=width*.86f*.025f;val ds=width/2f-(1.5f*dw+dg);val dy=diffY+minOf(width,height)*.025f
      if(mode==1&&e.y in dy..(dy+panelH*.105f)&&e.x in ds..(ds+3*dw+2*dg)){
       difficulty=((e.x-ds)/(dw+dg)).toInt().coerceIn(0,2);invalidate()
      }
     }
    }
   };return true
  }
  when{
   undo.contains(e.x,e.y)->undoMove()
   fresh.contains(e.x,e.y)->newGame()
   menu.contains(e.x,e.y)->{settings=true;invalidate()}
   boardRect.contains(e.x,e.y)->{
    if(mode==1&&player==2)return true
    val step=boardRect.width()/(n-1)
    val col=((e.x-boardRect.left-step*.5f)/step).roundToInt().coerceIn(0,n-1)
    val row=((e.y-boardRect.top-step*.5f)/step).roundToInt().coerceIn(0,n-1)
    place(row,col)
   }
  }
  return true
 }
}
