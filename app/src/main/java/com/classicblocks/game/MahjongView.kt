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
private data class MahjongRule(val id:String,val region:String,val name:String,val subtitle:String,val honors:Boolean=true,val flowers:Boolean=false,val blood:Boolean=false,val chi:Boolean=true,val sevenPairs:Boolean=true,val description:String,val sichuanSettlement:Boolean=false,val flowerPigPenalty:Int=16)
private val mahjongRules=listOf(
 MahjongRule("sichuan","四川","四川麻将","血战到底 · 缺一门",false,false,true,false,true,"108张序数牌；定缺一门；可碰、杠；支持七对；血战到底",true,16),
 MahjongRule("chengdu","四川","成都麻将","血战到底 · 本地规则",false,false,true,false,true,"四川常见血战玩法，定缺、七对与刮风下雨计分",true,16),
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
// 1.67: refine traditional monochrome bamboo/character faces and correct human pong claim priority. Build follows version metadata update.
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
 private var turn=0; private var drawn=false; private var selfDrawEligible=false; private var selected=-1
 private var currentDiscard:MTile?=null
 private var missingSuit=0
 private var aiMissingSuits=IntArray(4){Random.nextInt(0,3)}
 private val wonSeats=mutableSetOf<Int>()
 // 碰牌后，玩家下一次正常摸牌才进入即时雨判定窗口。
 private val immediateRainPending=Array(4){mutableSetOf<Int>()}
 private val immediateRainAvailable=Array(4){mutableSetOf<Int>()}
 private val openMelds=Array(4){mutableListOf<List<MTile>>()}
 private var pendingClaimTile:MTile?=null
 private var pendingClaimSeat=-1
 private var pendingRonSeats=mutableListOf<Int>()
 private var pendingAddedKongSeat=-1
 private var pendingAddedKongIndex=-1
 private var pendingAddedKongTile:MTile?=null
 private var message="选择地方麻将"
 private var winner=-1; private var round=0
 private var scores=IntArray(4)
 private var roundDelta=IntArray(4)
 private val settlementLog=mutableListOf<String>()
 private data class MTransfer(val from:Int,val to:Int,val points:Int,val reason:String)
 private val transfers=mutableListOf<MTransfer>()
 private var resultReason="本局结束"
 private var lastDrawWasKong=false
 private var lastDiscardWasKongDraw=false
 private var lastDrawWasLastTile=false
 private var lastDiscardWasLastTile=false
 private fun selfDrawKind():String=when{
  lastDrawWasKong&&lastDrawWasLastTile->"杠上开花海底自摸"
  lastDrawWasKong->"杠上开花"
  lastDrawWasLastTile->"海底自摸"
  else->"自摸"
 }
 private fun discardWinKind():String=when{
  lastDiscardWasKongDraw&&lastDiscardWasLastTile->"杠上炮海底"
  lastDiscardWasKongDraw->"杠上炮"
  lastDiscardWasLastTile->"海底炮"
  else->"点炮"
 }
 private fun addTransfer(from:Int,to:Int,points:Int,reason:String,record:Boolean=true){
  if(from !in 0..3 || to !in 0..3 || from==to || points<=0)return
  scores[from]-=points;scores[to]+=points
  roundDelta[from]-=points;roundDelta[to]+=points
  if(record)transfers.add(MTransfer(from,to,points,reason))
  settlementLog.add("${seatName(from)} → ${seatName(to)}：$points 分（$reason）")
 }
 private fun seatName(seat:Int)=if(seat==0)"你" else "电脑$seat"
 private var lastKongTransfers:List<MTransfer> = emptyList()
 private fun settleKong(seat:Int,kind:String,source:Int=-1){
  val points=when(kind){"暗杠"->2;"明杠"->2;"加杠"->1;else->0}
  if(points==0)return
  val start=transfers.size
  if(source in 0..3 && source!=seat)addTransfer(source,seat,points,kind)
  else for(other in 0..3)if(other!=seat && other !in wonSeats)addTransfer(other,seat,points,kind)
  // Consecutive kongs before the next discard are all included in 呼叫转移.
  lastKongTransfers=lastKongTransfers+transfers.drop(start)
 }
 private fun redirectKongPayments(winners:List<Int>,source:Int){
  if(winners.isEmpty()||source !in 0..3||lastKongTransfers.isEmpty())return
  val winningSeats=winners.distinct()
  // 连续杠先合并成一个总池，再由多家和牌者平分，避免逐笔拆分造成重复补差。
  val originals=lastKongTransfers.mapNotNull{transfer->
   val index=transfers.indexOfLast{it==transfer}
   if(index<0)null else{transfers.removeAt(index);transfer}
  }
  if(originals.isEmpty()){lastKongTransfers=emptyList();return}
  originals.forEach{transfer->
   scores[transfer.to]-=transfer.points
   roundDelta[transfer.to]-=transfer.points
  }
  val total=originals.sumOf{it.points}
  val baseShare=total/winningSeats.size
  val remainder=total%winningSeats.size
  val remaining=originals.map{it.points}.toMutableList()
  winningSeats.forEachIndexed{index,receiver->
   val target=baseShare+(if(index<remainder)1 else 0)
   var need=target
   for(payerIndex in originals.indices){
    if(need<=0)break
    val allocated=minOf(need,remaining[payerIndex])
    if(allocated>0){
     val payer=originals[payerIndex].from
     if(payer==receiver){
      // 赢家本人此前支付的杠分，按其分摊额返还。
      scores[receiver]+=allocated;roundDelta[receiver]+=allocated
      settlementLog.add("杠上炮：${seatName(receiver)}收回本人分摊的杠分 $allocated 分")
     }else{
      scores[receiver]+=allocated;roundDelta[receiver]+=allocated
      transfers.add(MTransfer(payer,receiver,allocated,"杠上炮转移"))
      settlementLog.add("杠上炮：${seatName(payer)} → ${seatName(receiver)}：$allocated 分（杠分转移）")
     }
     remaining[payerIndex]-=allocated
     need-=allocated
    }
   }
   if(target==0){
    // 总杠分不足以让每位赢家分到至少1分时，由点炮方补足。
    addTransfer(source,receiver,1,"杠上炮转移补差")
   }
  }
  lastKongTransfers=emptyList()
 }
 private fun winPoints(seat:Int,source:Int,kind:String):Int{
  if(!rule.sichuanSettlement)return if(kind.contains("杠上")||kind=="抢杠胡")2 else 1
  val winningTile=when{
   kind=="抢杠胡"->pendingAddedKongTile?:pendingClaimTile
   source in 0..3->pendingClaimTile?:currentDiscard
   else->null
  }
  val completed=hands[seat].toMutableList()
  if(winningTile!=null&&completed.count{it.code==winningTile.code}<4)completed.add(winningTile)
  val fan=maxSichuanFanComplete(completed,seat)
  val eventFan=(if(kind.contains("杠上")||kind=="抢杠胡")1 else 0)+(if(kind.contains("海底"))1 else 0)
  val basic=1 shl (fan+eventFan).coerceAtMost(3)
  // Official Sichuan competition scoring adds one base point to every payer on self-draw.
  return basic+if(kind.contains("自摸")||kind=="杠上开花")1 else 0
 }
 private fun settleWin(winners:List<Int>,source:Int,kind:String){
  val unique=winners.distinct().filter{it in 0..3}
  if(kind.contains("杠上炮"))redirectKongPayments(unique,source)
  val payers=(0..3).filter{it !in wonSeats && it !in unique}
  unique.forEach{winnerSeat->
   val points=winPoints(winnerSeat,source,kind)
   if(source in payers && source!=winnerSeat)addTransfer(source,winnerSeat,points,kind)
   else payers.filter{it!=winnerSeat}.forEach{addTransfer(it,winnerSeat,points,kind)}
  }
  resultReason=kind
 }
 private fun settleBloodWinners(winners:List<Int>,source:Int,kind:String){
  val fresh=winners.distinct().filter{it in 0..3 && it !in wonSeats}
  if(fresh.isEmpty())return
  settleWin(fresh,source,kind)
  wonSeats.addAll(fresh)
  resultReason=kind
 }
 private fun finishDraw(reason:String){
  if(rule.sichuanSettlement)settleSichuanDraw()
  winner=-1;page=3;resultReason=reason;message=reason
  lastDrawWasKong=false;lastDiscardWasKongDraw=false;lastDrawWasLastTile=false;lastDiscardWasLastTile=false
 }
 private fun tileCountInPlay(code:Int):Int{
  // Count the live wall too: unseen winning tiles may still be waiting to be drawn.
  var n=wall.count{it.code==code}
  n+=hands.sumOf{hand->hand.count{it.code==code}}
  n+=discards.sumOf{pile->pile.count{it.code==code}}
  n+=openMelds.sumOf{melds->melds.sumOf{meld->meld.count{it.code==code}}}
  return n
 }
 private fun isListening(seat:Int):Boolean{
  if(seat in wonSeats)return false
  if(rule.blood){
   val miss=if(seat==0)missingSuit else aiMissingSuits[seat]
   if(hands[seat].any{it.suit==miss})return false
  }
  for(suit in 0..2)for(value in 1..9){
   val tile=MTile(suit,value)
   if(tileCountInPlay(tile.code)<4 && isWin(hands[seat]+tile,seat))return true
  }
  return false
 }
 private fun maxSichuanFan(hand:List<MTile>,seat:Int):Int{
  // 查大叫 evaluates the best legal completion, not the unfinished 13-tile waiting hand.
  val openCount=openMelds[seat].size
  if(openCount>4)return 0
  val completeSize=3*(4-openCount)+2
  if(hand.size==completeSize)return maxSichuanFanComplete(hand,seat)
  if(hand.size!=completeSize-1)return 0
  var best=0
  for(suit in 0..2)for(value in 1..9){
   val tile=MTile(suit,value)
   if(tileCountInPlay(tile.code)>=4)continue
   val completed=hand+tile
   if(isWin(completed,seat))best=maxOf(best,maxSichuanFanComplete(completed,seat))
  }
  return best
 }
 private fun maxSichuanFanComplete(hand:List<MTile>,seat:Int):Int{
  // Chengdu-style common fan table: base hand pattern + roots; no event bonus in 查大叫.
  val open=openMelds[seat]
  val openCount=open.size
  if(openCount>4||hand.size!=3*(4-openCount)+2)return 0
  val allTiles=hand+open.flatten()
  if(allTiles.isEmpty())return 0
  val counts=IntArray(40);hand.forEach{counts[it.code]++}
  val roots=run{
   val total=IntArray(40)
   allTiles.forEach{total[it.code]++}
   total.count{it==4}
  }
  var best=0
  if(rule.sevenPairs&&openCount==0&&hand.size==14&&counts.sumOf{it/2}==7&&counts.all{it==0||it==2||it==4}){
   val clean=hand.all{it.suit<3}&&hand.map{it.suit}.distinct().size==1
   val pairFan=2+(if(clean)2 else 0)
   best=maxOf(best,pairFan)
  }
  val groups=mutableListOf<List<MTile>>()
  fun score(pair:MTile){
   val melds=open+groups
   val all=hand+open.flatten()
   val pure=all.isNotEmpty()&&all.all{it.suit<3}&&all.map{it.suit}.distinct().size==1
   val allTriplets=melds.all{g->g.size==4||g.all{it.code==g.first().code}}
   val duiDui=allTriplets
   val jiangDui=duiDui&&all.all{it.value in listOf(2,5,8)}
   val base=if(rule.id=="sichuan"){
    // T/TFMJ 01—2024: Qingyise 2 fan and big-pairs 1 fan combine.
    (if(pure)2 else 0)+(if(duiDui)1 else 0)
   }else when{
    jiangDui->3
    pure&&duiDui->3
    pure->2
    duiDui->1
    else->0
   }
   // 带幺九仅保留在成都地方玩法，不计入2024四川竞赛番种。
   val yaoJiu=rule.id!="sichuan"&&(pair.value==1||pair.value==9)&&melds.all{group->
    val values=group.map{it.value}.toSet()
    val triplet=group.all{it.code==group.first().code}&&(group.first().value==1||group.first().value==9)
    val terminalRun=values==setOf(1,2,3)||values==setOf(7,8,9)
    triplet||terminalRun
   }
   // 金钩钓：四组副露后，手中仅留一张单钓将牌。
   val goldHook=openCount==4&&hand.size==2
   best=maxOf(best,base+(if(yaoJiu)2 else 0)+(if(goldHook)1 else 0))
  }
  fun split(needed:Int,pair:MTile?){
   val idx=(1 until counts.size).firstOrNull{counts[it]>0}
   if(idx==null){if(needed==0&&pair!=null)score(pair);return}
   if(needed<=0)return
   val tile=MTile(idx/10,idx%10)
   if(pair==null&&counts[idx]>=2){
    counts[idx]-=2;split(needed,tile);counts[idx]+=2
   }
   // 未声明的四张相同牌不能自动拆成杠；已声明杠由 openMelds 计入。
   if(counts[idx]>=3){
    counts[idx]-=3;groups.add(listOf(tile,tile,tile));split(needed-1,pair);groups.removeAt(groups.lastIndex);counts[idx]+=3
   }
   val suit=idx/10;val value=idx%10
   if(suit<3&&value in 1..7&&counts[idx+1]>0&&counts[idx+2]>0){
    counts[idx]--;counts[idx+1]--;counts[idx+2]--
    groups.add(listOf(tile,MTile(suit,value+1),MTile(suit,value+2)))
    split(needed-1,pair)
    groups.removeAt(groups.lastIndex);counts[idx]++;counts[idx+1]++;counts[idx+2]++
   }
  }
  split(4-openCount,null)
  return (best+roots).coerceAtMost(if(rule.id=="sichuan")3 else 10)
 }
 private fun settleSichuanDraw(){
  val active=(0..3).filter{it !in wonSeats}
  if(active.size<2)return
  val flowerPigs=active.filter{seat->
   val miss=if(seat==0)missingSuit else aiMissingSuits[seat]
   hands[seat].any{it.suit==miss}||openMelds[seat].flatten().any{it.suit==miss}
  }.toSet()
  // In blood-battle play, players who already won are out of the final draw settlement.
  val clean=active.filter{it !in flowerPigs}
  flowerPigs.forEach{payer->clean.forEach{receiver->addTransfer(payer,receiver,rule.flowerPigPenalty,"查花猪")}}
  val ready=active.filter{it !in flowerPigs && isListening(it)}
  val notReady=active.filter{it !in flowerPigs && it !in ready}
  notReady.forEach{payer->ready.forEach{receiver->
   val fan=maxSichuanFan(hands[receiver],receiver)
   val points=1 shl fan.coerceAtMost(10)
   addTransfer(payer,receiver,points,"查大叫（理论最大番：$fan）")
  }}
  val refundTargets=(flowerPigs+notReady).toSet()
  val kongReceipts=transfers.filter{it.reason=="暗杠"||it.reason=="明杠"||it.reason=="加杠"}.filter{it.to in refundTargets}
  kongReceipts.forEach{t->addTransfer(t.to,t.from,t.points,"退还杠分",false)}
  if(flowerPigs.isNotEmpty()||ready.isNotEmpty()||notReady.isNotEmpty()){
   settlementLog.add("查花猪：${flowerPigs.size} 家；听牌：${ready.size} 家；未听：${notReady.size} 家")
  }
 }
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
  // Compact status strip sits immediately above the player hand.
  p.style=Paint.Style.FILL;p.color=Color.rgb(25,25,25);c.drawRoundRect(RectF(w*.12f,h*.625f,w*.88f,h*.665f),6*d,6*d,p)
  p.style=Paint.Style.STROKE;p.strokeWidth=.8f*d;p.color=Color.DKGRAY;c.drawRoundRect(RectF(w*.12f,h*.625f,w*.88f,h*.665f),6*d,6*d,p);p.style=Paint.Style.FILL
  text(c,message,cx,h*.651f,u*.022f,Color.LTGRAY)
  discards.forEachIndexed{seat,list->
   val recent=list.takeLast(8)
   recent.forEachIndexed{i,t->
    val tw=22*d;val th=29*d
    val x=when(seat){0->cx+(i-3.5f)*tw;1->w*.30f+i*tw;2->cx+(i-3.5f)*tw;else->w*.70f-i*tw}
    val y=when(seat){0->h*.56f;1->h*.38f;2->h*.26f;else->h*.38f}
    drawTile(c,t,RectF(x-tw/2,y-th/2,x+tw/2,y+th/2),true)
   }
  }
  val human=hands[0].sortedWith(compareBy<MTile>{it.suit}.thenBy{it.value})
  text(c,"你的手牌  ${human.size}张${if(openMelds[0].isNotEmpty())"  ·  副露 ${openMelds[0].size}组" else ""}",w/2,h*.705f,u*.025f)
  val tileW=min(34*d,(w-12*d)/human.size.coerceAtLeast(1));val tileH=if(w>h)50*d else 56*d
  val total=human.size*tileW;val left=(w-total)/2
  human.forEachIndexed{i,t->
   val lift=if(i==selected)8*d else 0f
   val r=RectF(left+i*tileW,h*.73f-lift,left+(i+1)*tileW-1*d,h*.73f+tileH-lift);tileRects.add(r);drawTile(c,t,r,true)
  }
  if(page==3){
   text(c,when(winner){0->"你胡牌了！"; -1->resultReason; else->"电脑胡牌"},w/2,h*.76f,u*.05f)
   text(c,"本局结算 · $resultReason",w/2,h*.805f,u*.024f,Color.GRAY)
   settlementLog.takeLast(2).forEachIndexed{i,line->text(c,line,w/2,h*(.825f+i*.018f),u*.016f,Color.GRAY)}
   val rowY=h*.87f
   for(seat in 0..3){
    val xx=w*(.13f+seat*.247f)
    text(c,seatName(seat),xx,rowY,u*.021f,Color.LTGRAY)
    val delta=roundDelta[seat]
    text(c,(if(delta>0)"+" else "")+delta,xx,rowY+20*d,u*.025f,if(delta>0)Color.LTGRAY else if(delta<0)Color.GRAY else Color.DKGRAY)
    text(c,"总分 ${scores[seat]}",xx,rowY+38*d,u*.017f,Color.GRAY,Paint.Align.CENTER,false)
   }
   btn(c,"again","再来一局",RectF(w*.27f,h*.925f,w*.73f,h*.925f+36*d))
  }else if(pendingClaimTile!=null && turn==0){
   btn(c,"claimWin","胡",RectF(w*.025f,h*.84f,w*.19f,h*.84f+42*d),canRon(pendingClaimTile!!,0))
   if(pendingRonSeats.isEmpty() && pendingAddedKongTile==null){
    btn(c,"claimKong","杠",RectF(w*.20f,h*.84f,w*.365f,h*.84f+42*d),canKong(pendingClaimTile!!))
    btn(c,"claimPong","碰",RectF(w*.375f,h*.84f,w*.54f,h*.84f+42*d),canPong(pendingClaimTile!!))
    btn(c,"claimChi","吃",RectF(w*.55f,h*.84f,w*.70f,h*.84f+42*d),chiOptions(pendingClaimTile!!).isNotEmpty())
   }else{
    text(c,"有更高优先级的胡牌响应",w*.52f,h*.865f,u*.021f,Color.GRAY)
   }
   btn(c,"passClaim","过",RectF(w*.71f,h*.84f,w*.84f,h*.84f+42*d))
   btn(c,"exitTable","退出",RectF(w*.85f,h*.84f,w*.99f,h*.84f+42*d))
  }else{
   btn(c,"draw","摸牌",RectF(w*.025f,h*.84f,w*.245f,h*.84f+42*d),turn==0&&!drawn)
   btn(c,"discard","出牌",RectF(w*.265f,h*.84f,w*.485f,h*.84f+42*d),turn==0&&drawn&&selected>=0)
   btn(c,"win","自摸",RectF(w*.505f,h*.84f,w*.67f,h*.84f+42*d),turn==0&&drawn&&selfDrawEligible)
   btn(c,"selfKong","杠牌",RectF(w*.68f,h*.84f,w*.82f,h*.84f+42*d),turn==0&&drawn&&selfKongAvailable(0))
   btn(c,"exitTable","退出",RectF(w*.83f,h*.84f,w*.975f,h*.84f+42*d))
  }
 }
 private fun drawTile(c:Canvas,t:MTile,r:RectF,face:Boolean){
  val w=r.width();val h=r.height();val cx=r.centerX();val cy=r.centerY()
  p.style=Paint.Style.FILL
  p.color=if(face)Color.rgb(218,218,210) else Color.rgb(82,82,82)
  c.drawRoundRect(RectF(r.left+1.2f*d,r.top+2*d,r.right+1.2f*d,r.bottom+2*d),4*d,4*d,p)
  c.drawRoundRect(r,4*d,4*d,p)
  p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(.8f*d,w*.025f)
  p.color=if(face)Color.rgb(35,35,35) else Color.rgb(190,190,185)
  c.drawRoundRect(r,4*d,4*d,p)
  val inner=RectF(r.left+w*.09f,r.top+h*.045f,r.right-w*.09f,r.bottom-h*.045f)
  p.strokeWidth=maxOf(.55f*d,w*.014f);p.color=if(face)Color.rgb(105,105,100) else Color.rgb(145,145,140)
  c.drawRoundRect(inner,2.5f*d,2.5f*d,p);p.style=Paint.Style.FILL
  if(!face){
   p.color=Color.rgb(150,150,145);p.strokeWidth=.7f*d
   c.drawLine(cx-w*.22f,cy-h*.20f,cx+w*.22f,cy+h*.20f,p)
   c.drawLine(cx+w*.22f,cy-h*.20f,cx-w*.22f,cy+h*.20f,p)
   c.drawCircle(cx,cy,min(w,h)*.10f,p)
   return
  }
  val ink=Color.rgb(18,18,18)
  when(t.suit){
   0->{
    // Traditional character tile: numeral in the upper field, 萬 in a smaller lower field.
    val nums=listOf("","一","二","三","四","伍","六","七","八","九")
    val numberSize=min(w*.48f,h*.265f)
    val unitSize=min(w*.30f,h*.17f)
    text(c,nums[t.value],cx,r.top+h*.455f,numberSize,ink)
    text(c,"萬",cx,r.top+h*.755f,unitSize,ink)
   }
   1->{
    // Traditional tong suit: each pip is a coin-like concentric ring with a square cash-hole.
    if(t.value==1){
     drawMahjongCoin(c,cx,cy,min(w*.225f,h*.112f),true)
    }else{
     val points=mahjongPipPoints(t.value)
     points.forEach{pt->
      val px=r.left+w*(.14f+pt.first*.72f);val py=r.top+h*(.09f+pt.second*.82f)
      drawMahjongCoin(c,px,py,min(w*.115f,h*.057f),false)
     }
    }
   }
   2->{
    // Traditional bamboo suit: 1 is the bird; 2-9 are countable, outlined bamboo stalks.
    if(t.value==1){
     // One-bamboo bird: clear head, beak, body, wing, tail and legs in monochrome.
     val bx=cx;val by=cy
     p.style=Paint.Style.FILL;p.color=Color.rgb(28,28,28)
     c.drawOval(RectF(bx-w*.17f,by-h*.02f,bx+w*.13f,by+h*.18f),p)
     c.drawCircle(bx-w*.055f,by-h*.105f,w*.075f,p)
     // Neck and pointed beak.
     p.strokeWidth=maxOf(1.1f*d,w*.028f);p.strokeCap=Paint.Cap.ROUND
     c.drawLine(bx-w*.08f,by-h*.045f,bx-w*.015f,by+h*.015f,p)
     c.drawLine(bx-w*.005f,by-h*.105f,bx+w*.11f,by-h*.13f,p)
     // Wing and two tail feathers.
     p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(1.1f*d,w*.026f)
     c.drawOval(RectF(bx-w*.105f,by+h*.015f,bx+w*.07f,by+h*.13f),p)
     c.drawLine(bx+w*.10f,by+h*.07f,bx+w*.27f,by-h*.015f,p)
     c.drawLine(bx+w*.10f,by+h*.11f,bx+w*.28f,by+h*.10f,p)
     // Feet and eye.
     p.style=Paint.Style.STROKE
     c.drawLine(bx-w*.02f,by+h*.16f,bx-w*.07f,by+h*.25f,p)
     c.drawLine(bx+w*.045f,by+h*.16f,bx+w*.08f,by+h*.25f,p)
     p.style=Paint.Style.FILL;p.color=Color.rgb(218,218,210)
     c.drawCircle(bx-w*.075f,by-h*.12f,w*.018f,p)
    }else{
     drawTraditionalBamboo(c,r,t.value)
    }
   }
   else->{
    val chars=listOf("","東","南","西","北","中","發","")
    if(t.value==7){
     p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(1*d,w*.035f);p.color=ink
     c.drawRoundRect(RectF(r.left+w*.22f,r.top+h*.27f,r.right-w*.22f,r.bottom-h*.27f),2*d,2*d,p)
     c.drawRoundRect(RectF(r.left+w*.30f,r.top+h*.35f,r.right-w*.30f,r.bottom-h*.35f),1*d,1*d,p)
     p.style=Paint.Style.FILL
    }else{
     text(c,chars[t.value],cx,cy+h*.12f,min(w*.72f,h*.39f),ink)
     if(t.value==5){
      p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(.7f*d,w*.025f);p.color=ink
      c.drawRect(r.left+w*.27f,r.top+h*.18f,r.right-w*.27f,r.bottom-h*.18f,p);p.style=Paint.Style.FILL
     }
    }
   }
  }
 }
 private fun drawTraditionalBamboo(c:Canvas,r:RectF,value:Int){
  val w=r.width();val h=r.height()
  data class Stalk(val x:Float,val y:Float,val angle:Float=0f,val red:Boolean=false)
  val green=Color.rgb(28,28,28)
  val red=Color.rgb(28,28,28)
  val positions:List<Stalk> = when(value){
   2->listOf(Stalk(.32f,.50f),Stalk(.68f,.50f))
   3->listOf(Stalk(.50f,.22f),Stalk(.27f,.76f),Stalk(.73f,.76f))
   4->listOf(Stalk(.29f,.27f),Stalk(.71f,.27f),Stalk(.29f,.73f),Stalk(.71f,.73f))
   5->listOf(Stalk(.29f,.25f),Stalk(.71f,.25f),Stalk(.50f,.50f,red=true),Stalk(.29f,.75f),Stalk(.71f,.75f))
   6->listOf(Stalk(.29f,.20f),Stalk(.71f,.20f),Stalk(.29f,.50f),Stalk(.71f,.50f),Stalk(.29f,.80f),Stalk(.71f,.80f))
   7->listOf(Stalk(.50f,.17f,red=true),Stalk(.29f,.47f),Stalk(.71f,.47f),Stalk(.29f,.70f),Stalk(.71f,.70f),Stalk(.29f,.88f),Stalk(.71f,.88f))
   // 八条按传统“BMW”竹索纹样绘制：上下两组各由两根外侧竖竹和两根内侧斜竹组成。
   // 上组形成正 M，下组形成倒 M/W；外侧竖竹不能被斜竹替代。
   8->listOf(
    Stalk(.18f,.27f),Stalk(.82f,.27f),
    Stalk(.39f,.30f,45f),Stalk(.61f,.30f,-45f),
    Stalk(.18f,.73f),Stalk(.82f,.73f),
    Stalk(.39f,.70f,-45f),Stalk(.61f,.70f,45f)
   )
   else->listOf(Stalk(.20f,.18f),Stalk(.50f,.18f,red=true),Stalk(.80f,.18f),Stalk(.20f,.50f),Stalk(.50f,.50f,red=true),Stalk(.80f,.50f),Stalk(.20f,.82f),Stalk(.50f,.82f,red=true),Stalk(.80f,.82f))
  }
  // Eight bamboo: two opposed four-stalk zigzags, forming M and inverted-M motifs.
  val bw=min(w*.14f,h*.075f).coerceAtLeast(2.4f)
  val bh=min(h*.205f,w*.31f).coerceAtLeast(7f*d)
  positions.forEach{st->
   val x=r.left+w*st.x;val y=r.top+h*st.y
   c.save();c.rotate(st.angle,x,y)
   val body=RectF(x-bw/2,y-bh/2,x+bw/2,y+bh/2)
   p.style=Paint.Style.FILL;p.color=if(st.red)red else green
   c.drawRoundRect(body,bw*.43f,bw*.43f,p)
   p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(.75f*d,w*.018f);p.color=Color.rgb(28,28,28)
   c.drawRoundRect(body,bw*.43f,bw*.43f,p)
   p.style=Paint.Style.FILL
   // Pale bamboo joints and a narrow central highlight make each stalk legible at small sizes.
   p.color=Color.rgb(218,218,210);p.strokeWidth=maxOf(.8f*d,w*.018f)
   c.drawLine(x-bw*.43f,y-bh*.22f,x+bw*.43f,y-bh*.22f,p)
   c.drawLine(x-bw*.43f,y+bh*.22f,x+bw*.43f,y+bh*.22f,p)
   p.color=Color.rgb(218,218,210)
   p.strokeWidth=maxOf(.55f*d,w*.012f)
   c.drawLine(x-bw*.10f,y-bh*.34f,x-bw*.10f,y+bh*.34f,p)
   c.restore()
  }
 }
 private fun drawMahjongCoin(c:Canvas,x:Float,y:Float,rad:Float,ornate:Boolean){
  // Monochrome coin motif: dark rim, pale ring, inner rim and a square cash-hole.
  p.style=Paint.Style.FILL;p.color=Color.rgb(28,28,28);c.drawCircle(x,y,rad,p)
  p.color=Color.rgb(218,218,210);c.drawCircle(x,y,rad*.82f,p)
  p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(.75f*d,rad*.12f);p.color=Color.rgb(28,28,28)
  c.drawCircle(x,y,rad*.66f,p)
  p.style=Paint.Style.FILL;p.color=Color.rgb(28,28,28)
  val hole=rad*(if(ornate).27f else .24f)
  c.drawRect(x-hole,y-hole,x+hole,y+hole,p)
  p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(.5f*d,rad*.07f);p.color=Color.rgb(218,218,210)
  c.drawRect(x-hole*.55f,y-hole*.55f,x+hole*.55f,y+hole*.55f,p)
  if(ornate){
   p.style=Paint.Style.STROKE;p.strokeWidth=maxOf(.65f*d,rad*.075f);p.color=Color.rgb(28,28,28)
   c.drawCircle(x,y,rad*.94f,p)
   for(i in 0..7){c.save();c.rotate(i*45f,x,y);c.drawLine(x,y-rad*.98f,x,y-rad*.82f,p);c.restore()}
  }
  p.style=Paint.Style.FILL
 }
 private fun mahjongPipPoints(value:Int):List<Pair<Float,Float>>{
  // Traditional Chinese pip positions, normalized to the tile's inner face.
  return when(value){
   2->listOf(.30f to .20f,.70f to .80f)
   3->listOf(.27f to .18f,.50f to .50f,.73f to .82f)
   4->listOf(.28f to .22f,.72f to .22f,.28f to .78f,.72f to .78f)
   5->listOf(.28f to .20f,.72f to .20f,.50f to .50f,.28f to .80f,.72f to .80f)
   6->listOf(.28f to .16f,.72f to .16f,.28f to .50f,.72f to .50f,.28f to .84f,.72f to .84f)
   7->listOf(.25f to .13f,.50f to .25f,.75f to .37f,.28f to .65f,.72f to .65f,.28f to .86f,.72f to .86f)
   8->listOf(.28f to .12f,.72f to .12f,.28f to .37f,.72f to .37f,.28f to .63f,.72f to .63f,.28f to .88f,.72f to .88f)
   else->listOf(.25f to .14f,.50f to .14f,.75f to .14f,.25f to .50f,.50f to .50f,.75f to .50f,.25f to .86f,.50f to .86f,.75f to .86f)
  }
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
  roundDelta=IntArray(4);settlementLog.clear();transfers.clear();lastKongTransfers=emptyList();resultReason="本局结束";lastDrawWasKong=false;lastDiscardWasKongDraw=false;lastDrawWasLastTile=false;lastDiscardWasLastTile=false
  immediateRainPending.forEach{it.clear()};immediateRainAvailable.forEach{it.clear()}
  pendingRonSeats.clear();pendingAddedKongSeat=-1;pendingAddedKongIndex=-1;pendingAddedKongTile=null;wonSeats.clear();selfDrawEligible=false;drawn=false;wall.clear()
  for(s in 0..3){val maxV=if(s==3)7 else 9;if(s<3||rule.honors)for(v in 1..maxV)repeat(4){wall.add(MTile(s,v))}}
  wall.shuffle();hands=Array(4){mutableListOf()};discards=Array(4){mutableListOf()};openMelds.forEach{it.clear()};pendingClaimTile=null;pendingClaimSeat=-1
  repeat(13){for(seat in 0..3)hands[seat].add(wall.removeAt(wall.lastIndex))}
  turn=0;drawn=false;selected=-1;winner=-1;wonSeats.clear();aiMissingSuits=IntArray(4){if(it==0)missingSuit else Random.nextInt(0,3)};if(rule.blood){page=4;message="请选择定缺花色"}else{page=2;message="轮到你摸牌"};invalidate()
 }
 private fun nextActiveSeat(from:Int):Int{for(step in 1..4){val candidate=(from+step)%4;if(candidate !in wonSeats)return candidate};return from}
 private fun drawFor(seat:Int):Boolean{
  if(wall.isEmpty())return false
  hands[seat].add(wall.removeAt(wall.lastIndex))
  lastDrawWasLastTile=wall.isEmpty()
  if(immediateRainPending[seat].isNotEmpty()){
   immediateRainAvailable[seat].addAll(immediateRainPending[seat])
   immediateRainPending[seat].clear()
  }
  return true
 }
 private fun sortHand(seat:Int){hands[seat].sortWith(compareBy<MTile>{it.suit}.thenBy{it.value})}
 private fun isWin(hand:List<MTile>,seat:Int=0):Boolean{
  val requiredSuit=if(seat==0)missingSuit else aiMissingSuits[seat]
  if(rule.blood && hand.any{it.suit==requiredSuit})return false
  val openCount=openMelds[seat].size
  if(hand.size%3!=2 || openCount>4)return false
  val counts=IntArray(40);hand.forEach{counts[it.code]++}
  if(openCount==0 && rule.sevenPairs && hand.size==14 && counts.sumOf{it/2}==7 && counts.all{it==0||it==2||it==4})return true
  fun meld(a:IntArray,needed:Int):Boolean{
   val i=(1 until a.size).firstOrNull{a[it]>0}?:return needed==0
   if(needed<=0)return false
   // 暗杠必须先正式声明并计入副露；未声明的四张相同牌不能直接当作一组面子。
   if(a[i]>=3){a[i]-=3;if(meld(a,needed-1))return true;a[i]+=3}
   val suit=i/10;val v=i%10
   if(suit<3&&v<=7&&a[i+1]>0&&a[i+2]>0){
    a[i]--;a[i+1]--;a[i+2]--
    if(meld(a,needed-1))return true
    a[i]++;a[i+1]++;a[i+2]++
   }
   return false
  }
  for(i in counts.indices)if(counts[i]>=2){
   counts[i]-=2
   if(meld(counts,4-openCount))return true
   counts[i]+=2
  }
  return false
 }
 private fun canClaimSuit(tile:MTile,seat:Int):Boolean{
  if(!rule.blood)return true
  val required=if(seat==0)missingSuit else aiMissingSuits[seat]
  return tile.suit!=required
 }
 private fun canPong(tile:MTile,seat:Int=0):Boolean=canClaimSuit(tile,seat)&&hands[seat].count{it.code==tile.code}>=2
 private fun canKong(tile:MTile,seat:Int=0):Boolean=canClaimSuit(tile,seat)&&hands[seat].count{it.code==tile.code}>=3
 private fun canRon(tile:MTile,seat:Int):Boolean=isWin(hands[seat]+tile,seat)
 private fun selfKongAvailable(seat:Int):Boolean{
  val h=hands[seat]
  return h.groupingBy{it.code}.eachCount().any{(code,count)->count==4&&canClaimSuit(MTile(code/10,code%10),seat)}||
   openMelds[seat].any{meld->meld.size==3&&canClaimSuit(meld.first(),seat)&&h.any{it.code==meld.first().code}}
 }
 private fun chiOptions(tile:MTile):List<List<MTile>>{
  if(!rule.chi||tile.suit>=3||pendingClaimSeat !in 0..3||nextActiveSeat(pendingClaimSeat)!=0)return emptyList()
  val values=hands[0].filter{it.suit==tile.suit}.map{it.value}.toSet()
  val out=mutableListOf<List<MTile>>()
  for(start in (tile.value-2).coerceAtLeast(1)..tile.value.coerceAtMost(7)){
   val pair=(start..start+2).filter{it!=tile.value}
   if(pair.all{it in values})out.add(pair.map{v->MTile(tile.suit,v)})
  }
  return out
 }
 private fun discard(seat:Int,index:Int){
  sortHand(seat);if(index !in hands[seat].indices)return
  val tile=hands[seat][index]
  val requiredSuit=if(seat==0)missingSuit else aiMissingSuits[seat]
  if(rule.blood && hands[seat].any{it.suit==requiredSuit} && tile.suit!=requiredSuit){
   if(seat==0)message="定缺未打完，必须先打缺门牌"
   invalidate();return
  }
  hands[seat].removeAt(index);discards[seat].add(tile);currentDiscard=tile;lastDiscardWasKongDraw=lastDrawWasKong;lastDiscardWasLastTile=lastDrawWasLastTile;lastDrawWasKong=false;lastDrawWasLastTile=false;drawn=false;selfDrawEligible=false
  immediateRainAvailable[seat].clear()
  pendingClaimTile=tile;pendingClaimSeat=seat
  resolveDiscardClaims(seat,tile)
 }
 private fun resolveDiscardClaims(discarder:Int,tile:MTile){
  // Win claims are checked before any lower-priority meld claim.
  val order=(1..3).map{(discarder+it)%4}.filter{it !in wonSeats}
  val ronSeats=order.filter{canRon(tile,it)}
  // 2.05: Only the discard immediately following a kong can trigger 杠上炮 transfer; do not carry an old kong pool across later blood-battle wins.
  if(ronSeats.isEmpty()||!lastDiscardWasKongDraw)lastKongTransfers=emptyList()
  if(ronSeats.isNotEmpty()){
   if(rule.blood){
    pendingRonSeats=ronSeats.filter{it!=0}.toMutableList()
    if(0 in ronSeats){
     turn=0;message="电脑打出 ${tile.label()} · 多家可胡，你可以胡牌或过";invalidate();return
    }
    settleBloodWinners(ronSeats,discarder,discardWinKind());winner=ronSeats.last()
    if(wonSeats.size>=3){page=3;message="血战结束，三家已胡牌";invalidate();return}
    pendingClaimTile=null;pendingClaimSeat=-1;pendingRonSeats.clear()
    turn=nextActiveSeat(discarder);drawn=false;selfDrawEligible=false;message="电脑放铳，血战继续";invalidate()
    postDelayed({if(turn==0)humanDraw() else aiTurn()},400);return
   }
   val ronSeat=ronSeats.first()
   winner=ronSeat;settleWin(listOf(ronSeat),discarder,discardWinKind());page=3;message="电脑${ronSeat}号位胡牌";invalidate();return
  }
  // Exposed kong and pong take precedence over chi; nearest eligible seat wins.
  val meldSeat=order.firstOrNull{canKong(tile,it)||canPong(tile,it)}
  if(meldSeat==0){
   turn=0;message="电脑打出 ${tile.label()} · 你可以杠、碰或过";invalidate();return
  }
  if(meldSeat!=null){
   val kong=canKong(tile,meldSeat)
   val hadConcealedTriplet=hands[meldSeat].count{it.code==tile.code}>=3
   repeat(if(kong)3 else 2){
    val i=hands[meldSeat].indexOfFirst{it.code==tile.code};if(i>=0)hands[meldSeat].removeAt(i)
   }
   if(discards[discarder].isNotEmpty())discards[discarder].removeAt(discards[discarder].lastIndex)
   openMelds[meldSeat].add(if(kong)listOf(tile,tile,tile,tile) else listOf(tile,tile,tile))
   if(!kong&&hadConcealedTriplet)immediateRainPending[meldSeat].add(tile.code)
   pendingClaimTile=null;pendingClaimSeat=-1;turn=meldSeat;drawn=true;selfDrawEligible=kong
   if(kong){settleKong(meldSeat,"明杠",discarder);if(!drawFor(meldSeat)){finishDraw("杠后流局");invalidate();return};lastDrawWasKong=true}
   if(meldSeat==0){
    sortHand(0);selected=hands[0].lastIndex
    message=if(kong)"杠牌成功，已补牌，请打出一张牌" else "碰牌成功，请打出一张牌"
   }else{
    message=if(kong)"电脑杠牌并补牌" else "电脑碰牌"
   }
   invalidate()
   if(meldSeat!=0)postDelayed({aiTurn()},350)
   return
  }
  // Chi is legal only for the next active player, after ron/pong/kong priority.
  val next=nextActiveSeat(discarder)
  if(next==0&&chiOptions(tile).isNotEmpty()){
   turn=0;message="电脑打出 ${tile.label()} · 可吃或过";invalidate();return
  }
  if(next!=0&&next !in wonSeats){
   val choices=aiChiOptions(tile,next)
   if(choices.isNotEmpty()){
    val pair=choices.first()
    pair.forEach{v->val i=hands[next].indexOfFirst{it.code==v.code};if(i>=0)hands[next].removeAt(i)}
    if(discards[discarder].isNotEmpty())discards[discarder].removeAt(discards[discarder].lastIndex)
    openMelds[next].add(listOf(tile)+pair);pendingClaimTile=null;pendingClaimSeat=-1
    turn=next;drawn=true;selfDrawEligible=false;message="电脑吃牌";invalidate();postDelayed({aiTurn()},350);return
   }
  }
  pendingClaimTile=null;pendingClaimSeat=-1;turn=nextActiveSeat(discarder)
  message=if(discarder==0)"你打出 ${tile.label()}" else "电脑打出 ${tile.label()}"
  invalidate();postDelayed({if(turn==0)humanDraw() else aiTurn()},400)
 }
 private fun humanDraw(){
  if(page!=2||turn!=0||pendingClaimTile!=null)return
  if(!drawFor(0)){finishDraw("流局");invalidate();return}
  lastDrawWasKong=false;sortHand(0);drawn=true;selfDrawEligible=true;selected=hands[0].lastIndex;message="摸牌完成，选择一张牌打出";invalidate()
 }
 private fun aiChiOptions(tile:MTile,seat:Int):List<List<MTile>>{
  if(!rule.chi||tile.suit>=3)return emptyList()
  val values=hands[seat].filter{it.suit==tile.suit}.map{it.value}.toSet()
  val out=mutableListOf<List<MTile>>()
  for(start in (tile.value-2).coerceAtLeast(1)..tile.value.coerceAtMost(7)){
   val pair=(start..start+2).filter{it!=tile.value}
   if(pair.all{it in values})out.add(pair.map{v->MTile(tile.suit,v)})
  }
  return out
 }
 private fun settleAddedKong(seat:Int,tile:MTile){
  if(immediateRainAvailable[seat].remove(tile.code)){
   settlementLog.add("即时雨：${seatName(seat)}碰后紧接摸牌加杠，不计加杠分")
  }else settleKong(seat,"加杠")
 }
 private fun completeAddedKong(seat:Int,meldIndex:Int,tile:MTile){
  if(meldIndex !in openMelds[seat].indices){message="加杠状态失效";invalidate();return}
  val i=hands[seat].indexOfFirst{it.code==tile.code}
  if(i>=0)hands[seat].removeAt(i)
  val meld=openMelds[seat][meldIndex]
  openMelds[seat][meldIndex]=listOf(meld[0],meld[1],meld[2],tile)
  settleAddedKong(seat,tile)
  if(!drawFor(seat)){finishDraw("杠后流局");invalidate();return}
  lastDrawWasKong=true;turn=seat;drawn=true;selfDrawEligible=true;sortHand(seat)
  if(seat==0)selected=hands[0].lastIndex
  message=if(seat==0)"加杠成功，已补牌，请打出一张牌" else "电脑加杠并补牌"
  invalidate()
  if(seat!=0)postDelayed({aiTurn()},300)
 }
 private fun aiTurn(){
  if(page!=2||turn==0)return
  if(!drawn){
   if(!drawFor(turn)){finishDraw("流局");invalidate();return}
   drawn=true;selfDrawEligible=true
  }
  val seat=turn;val h=hands[seat];sortHand(seat)
  if(selfDrawEligible&&isWin(h,seat)){
   if(rule.blood){
    settleBloodWinners(listOf(seat),-1,selfDrawKind());message="电脑自摸胡牌"
    if(wonSeats.size>=3){winner=seat;page=3;invalidate();return}
    turn=nextActiveSeat(seat);drawn=false;invalidate()
    postDelayed({if(turn==0)humanDraw() else aiTurn()},450);return
   }
   winner=seat;settleWin(listOf(seat),-1,selfDrawKind());page=3;message="电脑自摸胡牌";invalidate();return
  }
  // A concealed kong is declared from four identical concealed tiles.
  val four=h.groupingBy{it.code}.eachCount().entries.firstOrNull{it.value==4&&canClaimSuit(MTile(it.key/10,it.key%10),seat)}
  if(four!=null){
   val tile=h.first{it.code==four.key}
   repeat(4){val i=h.indexOfFirst{it.code==four.key};if(i>=0)h.removeAt(i)}
   openMelds[seat].add(listOf(tile,tile,tile,tile))
   settleKong(seat,"暗杠");if(!drawFor(seat)){finishDraw("杠后流局");invalidate();return}
   lastDrawWasKong=true;drawn=true;selfDrawEligible=true;sortHand(seat);message="电脑暗杠并补牌";invalidate();postDelayed({aiTurn()},300);return
  }
  // Upgrade an exposed pong to a kong when the fourth tile is drawn.
  val exposedPong=openMelds[seat].indexOfFirst{meld->meld.size==3&&canClaimSuit(meld.first(),seat)&&h.any{it.code==meld.first().code}}
  if(exposedPong>=0){
   val meld=openMelds[seat][exposedPong];val code=meld.first().code
   val tile=h.first{it.code==code}
   val robbers=(1..3).map{(seat+it)%4}.filter{it !in wonSeats&&canRon(tile,it)}
   if(robbers.isNotEmpty()){
    if(0 in robbers){pendingAddedKongSeat=seat;pendingAddedKongIndex=exposedPong;pendingAddedKongTile=tile;pendingRonSeats=robbers.filter{it!=0}.toMutableList();pendingClaimTile=tile;pendingClaimSeat=seat;turn=0;drawn=false;selfDrawEligible=false;message="电脑准备加杠 ${tile.label()} · 你可以抢杠胡或过";invalidate();return}
    if(rule.blood){settleBloodWinners(robbers,seat,"抢杠胡");if(wonSeats.size>=3){winner=robbers.last();page=3;message="抢杠胡，血战结束";invalidate();return}else{turn=nextActiveSeat(seat);drawn=false;selfDrawEligible=false;message="电脑抢杠胡，血战继续";invalidate();postDelayed({if(turn==0)humanDraw() else aiTurn()},400);return}}
    winner=robbers.first();settleWin(listOf(winner),seat,"抢杠胡");page=3;message="电脑抢杠胡";invalidate();return
   }
   h.remove(tile)
   openMelds[seat][exposedPong]=listOf(meld[0],meld[1],meld[2],tile)
   settleAddedKong(seat,tile);if(!drawFor(seat)){finishDraw("杠后流局");invalidate();return}
   lastDrawWasKong=true;drawn=true;selfDrawEligible=true;sortHand(seat);message="电脑加杠并补牌";invalidate();postDelayed({aiTurn()},300);return
  }
  // Evaluate tile efficiency, honor isolation, and basic defensive safety.
  val counts=h.groupingBy{it.code}.eachCount()
  val requiredSuit=aiMissingSuits[seat]
  val mustDiscardMissing=rule.blood && h.any{it.suit==requiredSuit}
  val candidateIndices=h.indices.filter{!mustDiscardMissing || h[it].suit==requiredSuit}
  val scored=candidateIndices.map{idx->
   val t=h[idx]
   val same=counts[t.code]?:1
   var keep=same*4.0
   if(t.suit<3){
    for(offset in listOf(-2,-1,1,2)){
     val value=t.value+offset
     if(value !in 1..9)continue
     val nearby=h.count{it.suit==t.suit&&it.value==value}
     keep+=nearby*(if(kotlin.math.abs(offset)==1)2.8 else 1.25)
    }
    // A suited tile with no nearby support is a weak isolated discard candidate.
    if(same==1&&h.withIndex().none{(otherIndex,other)->otherIndex!=idx&&other.suit==t.suit&&kotlin.math.abs(other.value-t.value)<=2})keep-=1.2
   }else if(same==1){
    // Single honors have no sequence connections; pairs/triplets remain valuable.
    keep-=1.0
   }
   val safeAgainst=(0..3).count{other->other!=seat&&discards[other].any{it.code==t.code}}
   keep-=safeAgainst*0.9
   val noise=when(difficulty){0->Random.nextDouble(0.0,2.2);1->Random.nextDouble(0.0,0.65);else->0.0}
   idx to (keep+noise)
  }
  val discardIndex=scored.minByOrNull{it.second}?.first?:0
  discard(seat,discardIndex)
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
   action=="claimWin"->{val t=pendingClaimTile;val source=pendingClaimSeat;if(t!=null&&turn==0&&canRon(t,0)){if(pendingAddedKongTile!=null){if(rule.blood){settleBloodWinners(pendingRonSeats+0,source,"抢杠胡");pendingRonSeats.clear();pendingClaimTile=null;pendingClaimSeat=-1;pendingAddedKongTile=null;if(wonSeats.size>=3){winner=0;page=3;message="抢杠胡，血战结束"}else{turn=nextActiveSeat(source);drawn=false;selfDrawEligible=false;message="你抢杠胡牌，血战继续";postDelayed({if(turn==0)humanDraw() else aiTurn()},400)}}else{winner=0;settleWin(listOf(0),source,"抢杠胡");page=3;message="抢杠胡牌！";pendingClaimTile=null;pendingClaimSeat=-1;pendingAddedKongTile=null}}else if(rule.blood){settleBloodWinners(pendingRonSeats+0,source,discardWinKind());winner=0;pendingClaimTile=null;pendingClaimSeat=-1;pendingRonSeats.clear();if(wonSeats.size>=3){page=3;message="血战结束，三家已胡牌"}else{turn=if(source in 0..3)nextActiveSeat(source) else nextActiveSeat(0);drawn=false;message="你胡牌了，血战继续";postDelayed({if(turn==0)humanDraw() else aiTurn()},400)}}else{winner=0;settleWin(listOf(0),source,discardWinKind());page=3;message="你胡牌了！";pendingClaimTile=null;pendingClaimSeat=-1}}else message="当前不能胡牌"}
   action=="claimKong"->{val t=pendingClaimTile;val source=pendingClaimSeat;if(t!=null&&turn==0&&canKong(t)){repeat(3){val i=hands[0].indexOfFirst{it.code==t.code};if(i>=0)hands[0].removeAt(i)};if(source in 0..3&&discards[source].isNotEmpty())discards[source].removeAt(discards[source].lastIndex);openMelds[0].add(listOf(t,t,t,t));settleKong(0,"明杠",source);pendingClaimTile=null;pendingClaimSeat=-1;if(!drawFor(0)){finishDraw("杠后流局")}else{lastDrawWasKong=true;drawn=true;selfDrawEligible=true;sortHand(0);selected=hands[0].lastIndex;message="杠牌成功，已补牌，请打出一张牌"}}else message="当前不能杠"}
   action=="claimPong"->{val t=pendingClaimTile;val source=pendingClaimSeat;if(t!=null&&turn==0&&canPong(t)){val hadConcealedTriplet=hands[0].count{it.code==t.code}>=3;repeat(2){val i=hands[0].indexOfFirst{it.code==t.code};if(i>=0)hands[0].removeAt(i)};if(source in 0..3&&discards[source].isNotEmpty())discards[source].removeAt(discards[source].lastIndex);openMelds[0].add(listOf(t,t,t));if(hadConcealedTriplet)immediateRainPending[0].add(t.code);pendingClaimTile=null;pendingClaimSeat=-1;drawn=true;selfDrawEligible=false;sortHand(0);selected=hands[0].lastIndex;message="碰牌成功，请打出一张牌"}else message="当前不能碰"}
   action=="claimChi"->{val t=pendingClaimTile;val source=pendingClaimSeat;val opts=if(t!=null)chiOptions(t) else emptyList();if(t!=null&&opts.isNotEmpty()){val pair=opts.first();pair.forEach{v->val i=hands[0].indexOfFirst{it.code==v.code};if(i>=0)hands[0].removeAt(i)};if(source in 0..3&&discards[source].isNotEmpty())discards[source].removeAt(discards[source].lastIndex);openMelds[0].add(listOf(t)+pair);pendingClaimTile=null;pendingClaimSeat=-1;drawn=true;selfDrawEligible=false;sortHand(0);selected=hands[0].lastIndex;message="吃牌成功，请打出一张牌"}else message="当前不能吃"}
   action=="passClaim"->{val source=pendingClaimSeat;if(pendingAddedKongTile!=null){val kongSeat=pendingAddedKongSeat;val kongIndex=pendingAddedKongIndex;val tile=pendingAddedKongTile!!;if(rule.blood)settleBloodWinners(pendingRonSeats,kongSeat,"抢杠胡");pendingRonSeats.clear();pendingClaimTile=null;pendingClaimSeat=-1;pendingAddedKongSeat=-1;pendingAddedKongIndex=-1;pendingAddedKongTile=null;if(rule.blood&&wonSeats.size>=3){page=3;winner=wonSeats.last();message="抢杠胡后血战结束"}else{completeAddedKong(kongSeat,kongIndex,tile)}}else{if(rule.blood&&pendingRonSeats.isNotEmpty()){settleBloodWinners(pendingRonSeats,source,discardWinKind());winner=pendingRonSeats.last();pendingRonSeats.clear()};lastKongTransfers=emptyList();pendingClaimTile=null;pendingClaimSeat=-1;if(rule.blood&&wonSeats.size>=3){page=3;message="血战结束，三家已胡牌"}else{turn=if(source in 0..3)nextActiveSeat(source) else turn;drawn=false;message="已过牌，血战继续";postDelayed({if(turn==0)humanDraw() else aiTurn()},300)}}}
   action=="selfKong"->{if(turn==0&&drawn&&selfDrawEligible){val h=hands[0];val four=h.groupingBy{it.code}.eachCount().entries.firstOrNull{it.value==4&&canClaimSuit(MTile(it.key/10,it.key%10),0)};if(four!=null){val tile=h.first{it.code==four.key};repeat(4){val i=h.indexOfFirst{it.code==four.key};if(i>=0)h.removeAt(i)};openMelds[0].add(listOf(tile,tile,tile,tile));settleKong(0,"暗杠");if(!drawFor(0)){finishDraw("杠后流局")}else{lastDrawWasKong=true;drawn=true;selfDrawEligible=true;sortHand(0);selected=hands[0].lastIndex;message="暗杠成功，已补牌"}}else{val idx=openMelds[0].indexOfFirst{meld->meld.size==3&&h.any{it.code==meld.first().code}};if(idx>=0){val tile=h.first{it.code==openMelds[0][idx].first().code};val robbers=(1..3).map{it}.filter{it !in wonSeats && canRon(tile,it)};if(robbers.isNotEmpty()){if(rule.blood){settleBloodWinners(robbers,0,"抢杠胡");if(wonSeats.size>=3){winner=robbers.last();page=3;message="抢杠胡，血战结束"}else{turn=nextActiveSeat(0);drawn=false;selfDrawEligible=false;message="电脑抢杠胡，血战继续";postDelayed({if(turn==0)humanDraw() else aiTurn()},400)}}else{winner=robbers.first();settleWin(listOf(winner),0,"抢杠胡");page=3;message="电脑抢杠胡"}}else completeAddedKong(0,idx,tile)}else message="没有可杠的牌"}}else message="当前不能杠牌"}
   action=="draw"->{humanDraw()}
   action=="discard"->{if(turn==0&&drawn&&selected>=0)discard(0,selected)else message="请先摸牌并选择要打出的牌"}
   action=="win"->{if(turn==0&&drawn&&selfDrawEligible&&isWin(hands[0],0)){if(rule.blood){settleBloodWinners(listOf(0),-1,selfDrawKind());message="你自摸胡牌！";if(wonSeats.size>=3){winner=0;page=3}else{turn=nextActiveSeat(0);drawn=false;selfDrawEligible=false;postDelayed({if(turn==0)humanDraw() else aiTurn()},450)}}else{winner=0;settleWin(listOf(0),-1,selfDrawKind());page=3;message="自摸胡牌！"}}else message="当前手牌还不能胡牌"}
   action=="again"->startGame()
  }
  invalidate();performClick();return true
 }
 override fun performClick():Boolean{super.performClick();return true}
}
