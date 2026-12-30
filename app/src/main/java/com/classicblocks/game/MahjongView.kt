package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.random.Random

private data class MTile(val suit:Int,val value:Int) {
    fun label():String = when(suit){0->listOf("一","二","三","四","五","六","七","八","九")[value-1]+"万";1->listOf("一","二","三","四","五","六","七","八","九")[value-1]+"筒";2->listOf("一","二","三","四","五","六","七","八","九")[value-1]+"条";else->listOf("东","南","西","北","中","发","白")[value-1]}
    val code:Int get()=suit*10+value
}
private data class MahjongRule(val id:String,val region:String,val name:String,val subtitle:String,val honors:Boolean=true,val flowers:Boolean=false,val blood:Boolean=false,val chi:Boolean=true,val sevenPairs:Boolean=true,val description:String)
private val mahjongRules=listOf(
 MahjongRule("sichuan","四川","四川麻将","血战到底 · 缺一门",false,false,true,false,false,"108张序数牌；定缺一门；可碰、杠；血战到底"),
 MahjongRule("chengdu","四川","成都麻将","血战到底 · 本地规则",false,false,true,false,false,"四川常见血战玩法，定缺、刮风下雨计分"),
 MahjongRule("guangdong","广东","广东麻将","推倒胡 · 鸡平胡",true,false,false,true,true,"保留字牌；可吃碰杠；以推倒胡和鸡平胡为基础"),
 MahjongRule("guangzhou","广东","广州麻将","鸡平胡",true,false,false,true,true,"广州常见鸡平胡规则配置"),
 MahjongRule("changsha","湖南","长沙麻将","红中麻将",true,false,false,false,true,"红中玩法配置；红中作为特殊牌"),
 MahjongRule("wuhan","湖北","武汉麻将","开口翻",true,false,false,false,false,"武汉开口翻规则配置"),
 MahjongRule("shanghai","上海","上海麻将","清混碰 · 花牌",true,true,false,true,true,"带花牌的上海地方玩法配置"),
 MahjongRule("nanjing","江苏","南京麻将","花牌玩法",true,true,false,true,true,"花牌与地方番型配置"),
 MahjongRule("suzhou","江苏","苏州麻将","地方推倒胡",true,false,false,true,true,"苏州地方规则配置"),
 MahjongRule("hangzhou","浙江","杭州麻将","财神玩法",true,false,false,true,true,"财神牌玩法配置"),
 MahjongRule("ningbo","浙江","宁波麻将","地方麻将",true,false,false,true,true,"宁波地方规则配置"),
 MahjongRule("dongbei","东北","东北麻将","推倒胡",true,false,false,true,true,"东北常见推倒胡规则配置"),
 MahjongRule("beijing","北京","北京麻将","推倒胡",true,false,false,true,true,"北京地方规则配置"),
 MahjongRule("tianjin","天津","天津麻将","混儿玩法",true,false,false,true,true,"天津混儿牌规则配置"),
 MahjongRule("fujian","福建","福建麻将","地方玩法",true,false,false,true,true,"福建地方规则配置"),
 MahjongRule("xiamen","福建","厦门麻将","地方玩法",true,false,false,true,true,"厦门地方规则配置"),
 MahjongRule("yunnan","云南","云南麻将","地方玩法",true,false,false,true,true,"云南地方规则配置"),
 MahjongRule("guizhou","贵州","贵州麻将","地方玩法",true,false,false,true,true,"贵州地方规则配置"),
 MahjongRule("chongqing","重庆","重庆麻将","血战玩法",false,false,true,false,false,"重庆常见血战玩法配置")
)

// Regional Mahjong module entry point; wired into the main game selector.
class MahjongView(context:Context, private val onExit:()->Unit):View(context) {
 private val p=Paint(Paint.ANTI_ALIAS_FLAG)
 private val d=resources.displayMetrics.density
 private val buttons=mutableMapOf<String,RectF>()
 private var page=0 // 0 regions, 1 variants, 2 table, 3 result, 4 missing suit
 private var region="四川"; private var rule=mahjongRules[0]
 private var regionScroll=0; private var difficulty=1
 private var downY=0f
 private val regions=mahjongRules.map{it.region}.distinct()
 private var wall=mutableListOf<MTile>()
 private var hands=Array(4){mutableListOf<MTile>()}
 private var discards=Array(4){mutableListOf<MTile>()}
 private var turn=0; private var drawn=false; private var selected=-1
 private var currentDiscard:MTile?=null
 private var missingSuit=0
 private var aiMissingSuits=IntArray(4){Random.nextInt(0,3)}
 private val wonSeats=mutableSetOf<Int>()
 private var message="选择地方麻将"
 private var winner=-1; private var round=0
 private val tileRects=mutableListOf<RectF>()
 private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=Color.LTGRAY,align:Paint.Align=Paint.Align.CENTER,bold:Boolean=true){
  p.color=color;p.textSize=size;p.textAlign=align;p.typeface=android.graphics.Typeface.create("sans-serif",if(bold)android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL);c.drawText(s,x,y,p)
 }
 private fun btn(c:Canvas,id:String,label:String,r:RectF,active:Boolean=false){
  buttons[id]=r;p.style=Paint.Style.FILL;p.color=if(active)Color.LTGRAY else Color.rgb(28,28,28);c.drawRoundRect(r,8*d,8*d,p)
  p.style=Paint.Style.STROKE;p.strokeWidth=1.3f*d;p.color=Color.LTGRAY;c.drawRoundRect(r,8*d,8*d,p);p.style=Paint.Style.FILL
  text(c,label,r.centerX(),r.centerY()+5*d,14*d,if(active)Color.BLACK else Color.LTGRAY)
 }
 override fun onDraw(c:Canvas){
  super.onDraw(c);c.drawColor(Color.BLACK);buttons.clear();tileRects.clear()
  val w=width.toFloat();val h=height.toFloat();val u=min(w,h)
  when(page){
   0->drawRegions(c,w,h,u)
   1->drawVariants(c,w,h,u)
   2,3->drawTable(c,w,h,u)
   4->drawMissingSuit(c,w,h,u)
  }
 }
 private fun drawRegions(c:Canvas,w:Float,h:Float,u:Float){
  text(c,"中国地方麻将",w/2,h*.105f,u*.075f)
  text(c,"选择地区 · 再选择城市与具体玩法",w/2,h*.16f,u*.029f,Color.GRAY)
  val cols=if(w>h)4 else 2;val gap=8*d;val left=14*d;val top=h*.23f;val cellW=(w-left*2-gap*(cols-1))/cols;val cellH=48*d
  regions.forEachIndexed{i,r->
   val row=i/cols-regionScroll;val col=i%cols
   val rect=RectF(left+col*(cellW+gap),top+row*(cellH+gap),left+col*(cellW+gap)+cellW,top+row*(cellH+gap)+cellH)
   if(rect.top>=top && rect.bottom<h*.87f)btn(c,"region:$r",r,rect,r==region)
  }
  btn(c,"exit","返回游戏列表",RectF(w*.25f,h*.91f,w*.75f,h*.91f+42*d))
 }
 private fun drawVariants(c:Canvas,w:Float,h:Float,u:Float){
  text(c,"$region · 选择玩法",w/2,h*.11f,u*.065f)
  text(c,"不同城市可能有多个流派，玩法以规则说明为准",w/2,h*.17f,u*.026f,Color.GRAY)
  val list=mahjongRules.filter{it.region==region}
  val bh=66*d;val gap=10*d;val total=list.size*(bh+gap)-gap;val top=(h-total)/2
  list.forEachIndexed{i,r->
   val y=top+i*(bh+gap)
   if(y>h*.20f && y+bh<h*.86f){
    val rect=RectF(w*.08f,y,w*.92f,y+bh);btn(c,"rule:${r.id}","",rect,r.id==rule.id)
    text(c,r.name,w*.25f,y+25*d,16*d,if(r.id==rule.id)Color.BLACK else Color.LTGRAY,Paint.Align.LEFT)
    text(c,r.subtitle,w*.25f,y+48*d,11*d,if(r.id==rule.id)Color.DKGRAY else Color.GRAY,Paint.Align.LEFT)
   }
  }
  btn(c,"backRegions","返回地区",RectF(w*.08f,h*.90f,w*.44f,h*.90f+42*d))
  btn(c,"difficulty","人机：${listOf("简单","普通","困难")[difficulty]}",RectF(w*.56f,h*.90f,w*.92f,h*.90f+42*d))
 }
 private fun drawMissingSuit(c:Canvas,w:Float,h:Float,u:Float){
  text(c,"四川麻将 · 定缺",w/2,h*.20f,u*.075f)
  text(c,"选择本局要打缺的一门花色",w/2,h*.30f,u*.032f,Color.GRAY)
  val names=listOf("万子","筒子","条子")
  names.forEachIndexed{i,n->
   val top=h*.40f+i*h*.13f
   btn(c,"missing:$i",n,RectF(w*.18f,top,w*.82f,top+52*d),missingSuit==i)
  }
  text(c,"定缺后，必须优先打出所选花色，直到手中没有该花色。",w/2,h*.84f,u*.023f,Color.GRAY)
 }
 private fun drawTable(c:Canvas,w:Float,h:Float,u:Float){
  text(c,rule.name,w/2,h*.055f,u*.05f)
  text(c,"剩余牌：${wall.size}    ${if(rule.blood)"血战到底" else "四人麻将"}",w/2,h*.095f,u*.025f,Color.GRAY)
  text(c,"电脑乙  ${hands[2].size}张",w/2,h*.16f,u*.027f)
  drawBacks(c,w/2,h*.19f,hands[2].size, true)
  text(c,"电脑甲  ${hands[1].size}张",w*.13f,h*.47f,u*.026f)
  drawBacks(c,w*.13f,h*.52f,hands[1].size,false)
  text(c,"电脑丙  ${hands[3].size}张",w*.87f,h*.47f,u*.026f)
  drawBacks(c,w*.87f,h*.52f,hands[3].size,false)
  // Central discard area
  val cx=w/2;val cy=h*.42f
  p.color=Color.rgb(22,22,22);p.style=Paint.Style.STROKE;p.strokeWidth=1.2f*d;c.drawRoundRect(RectF(w*.27f,h*.25f,w*.73f,h*.59f),10*d,10*d,p);p.style=Paint.Style.FILL
  text(c,message,cx,h*.31f,u*.025f,Color.LTGRAY)
  discards.forEachIndexed{seat,list->
   val recent=list.takeLast(8)
   recent.forEachIndexed{i,t->
    val tw=22*d;val th=29*d
    val x=when(seat){0->cx+(i-3.5f)*tw;1->w*.30f+i*tw;2->cx+(i-3.5f)*tw;else->w*.70f-i*tw}
    val y=when(seat){0->h*.56f;1->h*.38f;2->h*.26f;else->h*.38f}
    drawTile(c,t,RectF(x-tw/2,y-th/2,x+tw/2,y+th/2),false)
   }
  }
  val human=hands[0].sortedWith(compareBy<MTile>{it.suit}.thenBy{it.value})
  text(c,"你的手牌  ${human.size}张",w/2,h*.70f,u*.027f)
  val tileW=min(34*d,(w-12*d)/human.size.coerceAtLeast(1));val tileH=if(w>h)50*d else 56*d
  val total=human.size*tileW;val left=(w-total)/2
  human.forEachIndexed{i,t->
   val lift=if(i==selected)8*d else 0f
   val r=RectF(left+i*tileW,h*.73f-lift,left+(i+1)*tileW-1*d,h*.73f+tileH-lift);tileRects.add(r);drawTile(c,t,r,true)
  }
  if(page==3){
   text(c,when(winner){0->"你胡牌了！"; -1->"流局"; else->"电脑胡牌"},w/2,h*.84f,u*.05f)
   btn(c,"again","再来一局",RectF(w*.27f,h*.88f,w*.73f,h*.88f+42*d))
  }else{
   btn(c,"draw","摸牌",RectF(w*.025f,h*.84f,w*.245f,h*.84f+42*d),turn==0&&!drawn)
   btn(c,"discard","出牌",RectF(w*.265f,h*.84f,w*.485f,h*.84f+42*d),turn==0&&drawn&&selected>=0)
   btn(c,"win","自摸",RectF(w*.505f,h*.84f,w*.725f,h*.84f+42*d),turn==0&&drawn)
   btn(c,"exitTable","退出",RectF(w*.745f,h*.84f,w*.975f,h*.84f+42*d))
  }
 }
 private fun drawTile(c:Canvas,t:MTile,r:RectF,face:Boolean){
  p.style=Paint.Style.FILL;p.color=if(face)Color.rgb(215,215,207) else Color.rgb(95,95,95);c.drawRoundRect(r,3*d,3*d,p)
  p.style=Paint.Style.STROKE;p.strokeWidth=1*d;p.color=Color.DKGRAY;c.drawRoundRect(r,3*d,3*d,p);p.style=Paint.Style.FILL
  if(face)text(c,t.label(),r.centerX(),r.centerY()+4*d,min(12*d,r.width()*.42f),if(t.suit==3&&t.value==5)Color.rgb(150,30,30) else Color.BLACK)
  else{text(c,"◆",r.centerX(),r.centerY()+4*d,10*d,Color.LTGRAY)}
 }
 private fun drawBacks(c:Canvas,x:Float,y:Float,n:Int,horizontal:Boolean){
  val count=min(n,9)
  repeat(count){i->
   val rw=if(horizontal)22*d else 17*d;val rh=if(horizontal)31*d else 27*d
   val dx=if(horizontal)(i-(count-1)/2f)*rw*.75f else 0f
   val dy=if(horizontal)0f else (i-(count-1)/2f)*rh*.65f
   p.color=Color.LTGRAY;p.style=Paint.Style.FILL;c.drawRoundRect(RectF(x+dx-rw/2,y+dy-rh/2,x+dx+rw/2,y+dy+rh/2),3*d,3*d,p)
   p.color=Color.DKGRAY;p.style=Paint.Style.STROKE;c.drawRoundRect(RectF(x+dx-rw/2,y+dy-rh/2,x+dx+rw/2,y+dy+rh/2),3*d,3*d,p);p.style=Paint.Style.FILL
  }
 }
 private fun startGame(){
  wall.clear()
  for(s in 0..3){val maxV=if(s==3)7 else 9;if(s<3||rule.honors)for(v in 1..maxV)repeat(4){wall.add(MTile(s,v))}}
  wall.shuffle();hands=Array(4){mutableListOf()};discards=Array(4){mutableListOf()}
  repeat(13){for(seat in 0..3)hands[seat].add(wall.removeAt(wall.lastIndex))}
  turn=0;drawn=false;selected=-1;winner=-1;wonSeats.clear();aiMissingSuits=IntArray(4){if(it==0)missingSuit else Random.nextInt(0,3)};if(rule.blood){page=4;message="请选择定缺花色"}else{page=2;message="轮到你摸牌"};invalidate()
 }
 private fun nextActiveSeat(from:Int):Int{for(step in 1..4){val candidate=(from+step)%4;if(candidate !in wonSeats)return candidate};return from}
 private fun drawFor(seat:Int):Boolean{
  if(wall.isEmpty())return false
  hands[seat].add(wall.removeAt(wall.lastIndex));return true
 }
 private fun sortHand(seat:Int){hands[seat].sortWith(compareBy<MTile>{it.suit}.thenBy{it.value})}
 private fun isWin(hand:List<MTile>,seat:Int=0):Boolean{
  val requiredSuit=if(seat==0)missingSuit else aiMissingSuits[seat]
  if(rule.blood && hand.any{it.suit==requiredSuit})return false
  if(hand.size%3!=2)return false
  val counts=IntArray(40);hand.forEach{counts[it.code]++}
  if(rule.sevenPairs&&hand.size==14&&counts.sumOf{it/2}==7&&counts.all{it==0||it==2||it==4})return true
  fun meld(a:IntArray):Boolean{
   val i=(1 until a.size).firstOrNull{a[it]>0}?:return true
   if(a[i]>=3){a[i]-=3;if(meld(a))return true;a[i]+=3}
   val suit=i/10;val v=i%10
   if(suit<3&&v<=7&&a[i+1]>0&&a[i+2]>0){a[i]--;a[i+1]--;a[i+2]--;if(meld(a))return true;a[i]++;a[i+1]++;a[i+2]++}
   return false
  }
  for(i in counts.indices)if(counts[i]>=2){counts[i]-=2;if(meld(counts))return true;counts[i]+=2}
  return false
 }
 private fun discard(seat:Int,index:Int){
  sortHand(seat);if(index !in hands[seat].indices)return
  val tile=hands[seat].removeAt(index)
  val requiredSuit=if(seat==0)missingSuit else aiMissingSuits[seat]
  if(rule.blood && hands[seat].any{it.suit==requiredSuit} && tile.suit!=requiredSuit){if(seat==0)message="定缺未打完，必须先打缺门牌";invalidate();return}
  discards[seat].add(tile);currentDiscard=tile
  turn=nextActiveSeat(seat);drawn=false
  if(seat==0){message="你打出 ${tile.label()}";invalidate();postDelayed({aiTurn()},450)}else{message="电脑打出 ${tile.label()}";invalidate();postDelayed({if(turn==0)humanDraw() else aiTurn()},400)}
 }
 private fun humanDraw(){
  if(page!=2||turn!=0)return
  if(!drawFor(0)){page=3;winner=-1;message="流局";invalidate();return}
  sortHand(0);drawn=true;selected=hands[0].lastIndex;message="摸牌完成，选择一张牌打出";invalidate()
 }
 private fun aiTurn(){
  if(page!=2||turn==0)return
  if(!drawFor(turn)){page=3;winner=-1;message="流局";invalidate();return}
  val h=hands[turn];sortHand(turn)
  if(isWin(h,turn)){if(rule.blood){wonSeats.add(turn);message="电脑自摸胡牌";if(wonSeats.size>=3){winner=turn;page=3;invalidate();return};turn=nextActiveSeat(turn);invalidate();postDelayed({if(turn==0)humanDraw() else aiTurn()},450);return};winner=turn;page=3;message="电脑自摸胡牌";invalidate();return}
  // AI keeps pairs and sequences when possible; difficulty changes discard randomness.
  val counts=h.groupingBy{it.code}.eachCount()
  val requiredSuit=aiMissingSuits[turn]
  val mustDiscardMissing=rule.blood && h.any{it.suit==requiredSuit}
  val candidateIndices=h.indices.filter{!mustDiscardMissing || h[it].suit==requiredSuit}
  val scored=candidateIndices.map{idx->
   val t=h[idx];val same=counts[t.code]?:1
   val neighbor=if(t.suit<3)(listOf(t.value-2,t.value-1,t.value+1,t.value+2).filter{it in 1..9}.count{v->h.any{it.suit==t.suit&&it.value==v}})else 0
   idx to (same*3+neighbor*2+Random.nextInt(0,if(difficulty==0)3 else if(difficulty==1)2 else 1))
  }
  val discardIndex=scored.minByOrNull{it.second}?.first?:0
  discard(turn,discardIndex)
 }
 override fun onTouchEvent(e:MotionEvent):Boolean{
  if(e.actionMasked==MotionEvent.ACTION_DOWN){downY=e.y;return true}
  if(e.actionMasked==MotionEvent.ACTION_MOVE)return true
  if(e.actionMasked!=MotionEvent.ACTION_UP)return true
  val x=e.x;val y=e.y
  if(page==0 && kotlin.math.abs(y-downY)>24*d){
   val cols=if(width>height)4 else 2
   val rows=(regions.size+cols-1)/cols
   val visibleRows=((height*.64f)/(56*d)).toInt().coerceAtLeast(1)
   regionScroll=(regionScroll+(if(y<downY)2 else -2)).coerceIn(0,(rows-visibleRows).coerceAtLeast(0))
   invalidate();return true
  }
  if(page==2){
   val hit=tileRects.indexOfFirst{it.contains(x,y)}
   if(hit>=0){selected=hit;invalidate();performClick();return true}
  }
  val action=buttons.entries.firstOrNull{it.value.contains(x,y)}?.key?:return true
  when{
   action.startsWith("region:")-> {region=action.substringAfter(":");page=1;rule=mahjongRules.first{it.region==region}}
   action.startsWith("rule:")-> {rule=mahjongRules.first{it.id==action.substringAfter(":")};startGame()}
   action.startsWith("missing:")-> {missingSuit=action.substringAfter(":").toInt();page=2;message="已定缺，请摸牌"}
   action=="difficulty"->{difficulty=(difficulty+1)%3}
   action=="backRegions"->page=0
   action=="exit"||action=="exitTable"->onExit()
   action=="draw"->{if(turn==0&&!drawn){if(wall.isEmpty()){page=3;winner=-1;message="流局"}else humanDraw()}else message="现在不能摸牌"}
   action=="discard"->{if(turn==0&&drawn&&selected>=0)discard(0,selected)else message="请先摸牌并选择要打出的牌"}
   action=="win"->{if(turn==0&&drawn&&isWin(hands[0],0)){if(rule.blood){wonSeats.add(0);message="你自摸胡牌！";if(wonSeats.size>=3){winner=0;page=3}else{turn=nextActiveSeat(0);drawn=false;postDelayed({if(turn==0)humanDraw() else aiTurn()},450)}}else{winner=0;page=3;message="自摸胡牌！"}}else message="当前手牌还不能胡牌"}
   action=="again"->startGame()
  }
  invalidate();performClick();return true
 }
 override fun performClick():Boolean{super.performClick();return true}
}
