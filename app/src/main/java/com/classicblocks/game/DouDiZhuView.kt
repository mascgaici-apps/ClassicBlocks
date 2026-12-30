package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

private data class PokerCard(val rank:Int,val suit:Int,val deck:Int) {
    val label:String get() = when(rank){11->"J";12->"Q";13->"K";14->"A";15->"2";16->"小王";17->"大王";else->rank.toString()}
}
private data class PokerPlay(val kind:Int,val count:Int,val high:Int,val cards:List<PokerCard>) {
    fun name():String=when(kind){1->"单张";2->"对子";3->"三张";4->"三带一";5->"三带二";6->"顺子";7->"连对";8->"飞机";9->"炸弹";10->"王炸";else->"牌型"}
}

/** Independent Dou Dizhu module. All rendering and rules are isolated from the other games. */
class DouDiZhuView(context:Context,private val onExit:()->Unit):View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val gray=Color.rgb(190,190,190); private val dark=Color.rgb(20,20,20)
    private val density=resources.displayMetrics.density
    private var deckCount=1; private var hands=Array(3){mutableListOf<PokerCard>()}
    private var bottom=mutableListOf<PokerCard>(); private var selected=mutableSetOf<Int>()
    private var landlord=-1; private var turn=0; private var lastPlay:PokerPlay?=null; private var lastPlayer=-1
    private var passes=0; private var phase=0 // 0 setup, 1 bid, 2 play, 3 over
    private var message="选择牌数，开始游戏"; private var winner=-1; private var score=0
    private var countTrackerEnabled=false; private val playedHistory=mutableListOf<PokerCard>()
    private val buttons=mutableMapOf<String,RectF>(); private val cardRects=mutableListOf<RectF>()
    private var dragAnchor=-1; private var dragLast=-1; private var dragSelecting=false
    private var dragSelectionBefore=mutableSetOf<Int>()
    private var dragAnchorWasSelected=false
    private val ranks= listOf("3","4","5","6","7","8","9","10","J","Q","K","A","2","小王","大王")
    private val suits=listOf("♠","♥","♣","♦")
    private val cardComparator=compareBy<PokerCard>{it.rank}.thenBy{it.suit}.thenBy{it.deck}
    init { isFocusable=true }
    private fun text(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=gray,align:Paint.Align=Paint.Align.CENTER,bold:Boolean=true){
        paint.color=color;paint.textSize=size;paint.textAlign=align;paint.typeface=if(bold) android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD) else android.graphics.Typeface.DEFAULT;c.drawText(s,x,y,paint)
    }
    private fun button(c:Canvas,id:String,label:String,r:RectF,active:Boolean=false){
        buttons[id]=r;paint.style=Paint.Style.FILL;paint.color=if(active) gray else dark;c.drawRoundRect(r,8f*density,8f*density,paint)
        paint.style=Paint.Style.STROKE;paint.strokeWidth=1.5f*density;paint.color=gray;c.drawRoundRect(r,8f*density,8f*density,paint);paint.style=Paint.Style.FILL
        text(c,label,r.centerX(),r.centerY()+6f*density,16f*density,if(active)dark else gray)
    }
    override fun onDraw(c:Canvas){
        super.onDraw(c);c.drawColor(Color.BLACK);buttons.clear();cardRects.clear()
        val w=width.toFloat();val h=height.toFloat();val u=min(w,h);val small=u*.035f
        text(c,"经典斗地主",w/2,h*.075f,u*.065f)
        if(phase==4){
            text(c,"游戏设置",w/2,h*.20f,u*.075f)
            text(c,"记牌器：${if(countTrackerEnabled) "开启" else "关闭"}",w/2,h*.38f,small,gray)
            button(c,"tracker",if(countTrackerEnabled) "关闭记牌器" else "开启记牌器",RectF(w*.25f,h*.46f,w*.75f,h*.46f+48*density),countTrackerEnabled)
            button(c,"settingsBack","返回",RectF(w*.30f,h*.62f,w*.70f,h*.62f+48*density))
            return
        }
        if(phase==0){
            text(c,"浅灰牌桌 · 黑灰扑克牌",w/2,h*.16f,small,Color.GRAY)
            val bw=min(w*.32f,170f*density);val bh=48f*density
            button(c,"deck1","一副牌",RectF(w/2-bw-10*density,h*.38f,w/2-10*density,h*.38f+bh),deckCount==1)
            button(c,"deck2","两副牌",RectF(w/2+10*density,h*.38f,w/2+bw+10*density,h*.38f+bh),deckCount==2)
            text(c,if(deckCount==1)"54 张牌 · 三人玩法" else "108 张牌 · 三人玩法",w/2,h*.55f,small,Color.GRAY)
            button(c,"start","开始发牌",RectF(w*.30f,h*.64f,w*.70f,h*.64f+bh))
            button(c,"settings","游戏设置",RectF(w*.30f,h*.64f+bh+10*density,w*.70f,h*.64f+bh*2+10*density))
            button(c,"exit","返回游戏列表",RectF(w*.30f,h*.64f+bh*2+20*density,w*.70f,h*.64f+bh*3+20*density))
            return
        }
        text(c,"地主：${if(landlord<0)"待定" else seatName(landlord)}    牌数：${deckCount}副",w/2,h*.13f,small,Color.GRAY)
        text(c,"电脑甲  ${hands[1].size}张",w*.18f,h*.23f,small)
        text(c,"电脑乙  ${hands[2].size}张",w*.82f,h*.23f,small)
        drawHiddenHand(c,w*.18f,h*.27f,hands[1].size)
        drawHiddenHand(c,w*.82f,h*.27f,hands[2].size)
        text(c,message,w/2,h*.32f,small,gray)
        if(phase==1){
            button(c,"call","叫地主",RectF(w*.18f,h*.43f,w*.48f,h*.43f+48*density))
            button(c,"pass","不叫",RectF(w*.52f,h*.43f,w*.82f,h*.43f+48*density))
        } else {
            lastPlay?.let{play->
                val aiSeat=lastPlayer==1||lastPlayer==2
                val px=if(lastPlayer==1)w*.18f else if(lastPlayer==2)w*.82f else w/2
                val py=if(aiSeat)h*.43f else h*.47f
                text(c,"${seatName(lastPlayer)}：${play.name()}",px,if(aiSeat)h*.405f else h*.39f,small)
                drawPlayedCards(c,play.cards,px,py,if(aiSeat)w*.32f else w)
            } ?: text(c,"首轮出牌",w/2,h*.43f,small)
            if(countTrackerEnabled && phase==2) drawCardCounter(c,w,h)
            if(phase==2 && turn==0){
                button(c,"play","出牌",RectF(w*.40f,h*.56f,w*.60f,h*.56f+44*density))
                button(c,"hint","提示",RectF(w*.64f,h*.56f,w*.80f,h*.56f+44*density))
                button(c,"passTurn","不要",RectF(w*.20f,h*.56f,w*.36f,h*.56f+44*density))
            }
            if(phase==3){
                text(c,if(winner==landlord)"地主获胜！" else "农民获胜！",w/2,h*.52f,small)
                button(c,"again","再来一局",RectF(w*.30f,h*.60f,w*.70f,h*.60f+46*density))
                button(c,"exit","返回游戏列表",RectF(w*.30f,h*.60f+58*density,w*.70f,h*.60f+104*density))
            }
        }
        drawHand(c,w,h)
    }
    private fun seatName(i:Int)=when(i){0->"你";1->"电脑甲";else->"电脑乙"}
    private fun drawHand(c:Canvas,w:Float,h:Float){
        val hand=hands[0].sortedWith(cardComparator);val areaTop=h*.69f;val areaBottom=h*.985f
        text(c,"你的手牌  ${hand.size} 张",w/2,areaTop-8*density,13*density,Color.GRAY)
        val rows=if(hand.size>20)2 else 1
        val perRow=(hand.size+rows-1)/rows
        val cardW=min(52*density,(w-12*density)*0.28f)
        val cardH=min(if(rows==2)48*density else 76*density,(areaBottom-areaTop-5*density*(rows-1))/rows)
        for(i in hand.indices){
            val row=i/perRow;val col=i%perRow
            val rowCount=min(perRow,hand.size-row*perRow)
            val step=if(rowCount<=1)0f else (w-12*density-cardW)/(rowCount-1).coerceAtLeast(1)
            val total=cardW+(rowCount-1).coerceAtLeast(0)*step;val left=(w-total)/2
            val lift=if(i in selected)8*density else 0f
            val top=areaTop+row*(cardH+8*density)-lift
            val r=RectF(left+col*step,top,left+col*step+cardW,top+cardH);cardRects.add(r)
            paint.color=if(i in selected)gray else Color.rgb(225,225,220);paint.style=Paint.Style.FILL;c.drawRoundRect(r,4*density,4*density,paint)
            paint.color=Color.DKGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=1*density;c.drawRoundRect(r,4*density,4*density,paint);paint.style=Paint.Style.FILL
            val card=hand[i]
            if(card.rank>=16){
                drawJokerCorner(c,r,card.rank,if(rows==2)7.5f*density else 9f*density)
            }else{
                text(c,card.label,r.left+4*density,r.top+15*density,11*density,dark,Paint.Align.LEFT)
                text(c,suits[card.suit],r.left+4*density,r.top+29*density,10*density,dark,Paint.Align.LEFT)
            }
        }
    }
    // Traditional joker index: JOKER is printed vertically in the card corner.
    private fun drawJokerCorner(c:Canvas,r:RectF,rank:Int,size:Float){
        val color=if(rank==16)gray else dark
        val letters="JOKER"
        val line=size*.88f
        for(i in letters.indices){
            text(c,letters[i].toString(),r.left+5*density,r.top+(i+1)*line,size,color,Paint.Align.LEFT)
        }
    }
    private fun drawCardCounter(c:Canvas,w:Float,h:Float){
        val ranksToShow=(3..15).toList()+listOf(16,17)
        val cellW=(w-16*density)/ranksToShow.size
        val y=h*.615f
        text(c,"记牌器 · 未见牌数",w/2,y-8*density,10*density,gray)
        ranksToShow.forEachIndexed{index,rank->
            val total=deckCount*if(rank>=16)1 else 4
            val inHand=hands[0].count{it.rank==rank}
            val played=playedHistory.count{it.rank==rank}
            val remain=(total-inHand-played).coerceAtLeast(0)
            val label=when(rank){11->"J";12->"Q";13->"K";14->"A";15->"2";16->"小";17->"大";else->rank.toString()}
            val x=8*density+cellW*(index+.5f)
            text(c,label,x,y+8*density,9*density,dark)
            text(c,remain.toString(),x,y+20*density,9*density,gray)
        }
    }
    private fun drawHiddenHand(c:Canvas,cx:Float,top:Float,count:Int){
        val shown=min(5,count)
        for(i in 0 until shown){
            val r=RectF(cx-34*density+i*5*density,top+i*2*density,cx-8*density+i*5*density,top+39*density+i*2*density)
            paint.style=Paint.Style.FILL;paint.color=gray;c.drawRoundRect(r,3*density,3*density,paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=1.2f*density;paint.color=dark;c.drawRoundRect(r,3*density,3*density,paint);paint.style=Paint.Style.FILL
            text(c,"♠",r.centerX(),r.centerY()+4*density,12*density,dark)
        }
        text(c,"背面朝上",cx,top+55*density,9*density,gray)
    }
    private fun drawPlayedCards(c:Canvas,cards:List<PokerCard>,cx:Float,cy:Float,w:Float){
        if(cards.isEmpty())return
        val shown=cards.take(12)
        val cardW=min(43*density,(w-20*density)/shown.size)
        val cardH=57*density
        val step=if(shown.size<=1)0f else min(cardW*.78f,(w-20*density-cardW)/(shown.size-1))
        val total=cardW+(shown.size-1)*step
        val left=cx-total/2
        shown.forEachIndexed{index,card->
            val r=RectF(left+index*step,cy-cardH/2,left+index*step+cardW,cy+cardH/2)
            paint.style=Paint.Style.FILL;paint.color=Color.rgb(225,225,220);c.drawRoundRect(r,4*density,4*density,paint)
            paint.style=Paint.Style.STROKE;paint.strokeWidth=1.2f*density;paint.color=dark;c.drawRoundRect(r,4*density,4*density,paint);paint.style=Paint.Style.FILL
            if(card.rank>=16){
                drawJokerCorner(c,r,card.rank,7.5f*density)
            }else{
                text(c,card.label,r.left+3*density,r.top+14*density,10*density,dark,Paint.Align.LEFT)
                text(c,suits[card.suit],r.left+3*density,r.top+27*density,9*density,dark,Paint.Align.LEFT)
            }
        }
        if(cards.size>shown.size)text(c,"另有 ${cards.size-shown.size} 张",cx,cy+cardH/2+13*density,9*density,gray)
    }
    private fun newGame(){
        val deck=mutableListOf<PokerCard>()
        repeat(deckCount){d->for(s in 0..3)for(r in 3..15)deck.add(PokerCard(r,s,d));deck.add(PokerCard(16,0,d));deck.add(PokerCard(17,0,d))}
        deck.shuffle();hands=Array(3){mutableListOf()};bottom.clear()
        val each=(deck.size-3)/3
        for(i in 0 until each*3)hands[i%3].add(deck[i])
        for(i in each*3 until deck.size)bottom.add(deck[i])
        hands.forEach{it.sortWith(cardComparator)};selected.clear();playedHistory.clear();landlord=-1;lastPlay=null;passes=0;turn=0;winner=-1;phase=1;message="轮到你决定是否叫地主";invalidate()
    }
    private fun classify(cards:List<PokerCard>):PokerPlay?{
        if(cards.isEmpty())return null
        val sorted=cards.sortedBy{it.rank};val counts=sorted.groupingBy{it.rank}.eachCount();val keys=counts.keys.sorted();val n=cards.size
        val kind:Int;val high:Int
        when{
            n==1->{kind=1;high=keys.last()}
            n==2&&keys.size==1->{kind=2;high=keys[0]}
            n==2&&keys.toSet()==setOf(16,17)->{kind=10;high=17}
            n==3&&keys.size==1->{kind=3;high=keys[0]}
            n==4&&counts.values.sorted()==listOf(1,3)->{kind=4;high=counts.entries.first{it.value==3}.key}
            n==5&&counts.values.sorted()==listOf(2,3)->{kind=5;high=counts.entries.first{it.value==3}.key}
            n==4&&keys.size==1->{kind=9;high=keys[0]}
            n>=5&&keys.size==n&&keys.first()>=3&&keys.last()<=14&&keys.zipWithNext().all{it.second==it.first+1}->{kind=6;high=keys.last()}
            n>=6&&n%2==0&&keys.size==n/2&&keys.all{counts[it]==2}&&keys.first()>=3&&keys.last()<=14&&keys.zipWithNext().all{it.second==it.first+1}->{kind=7;high=keys.last()}
            n>=6&&n%3==0&&keys.all{counts[it]==3}&&keys.size==n/3&&keys.first()>=3&&keys.last()<=14&&keys.zipWithNext().all{it.second==it.first+1}->{kind=8;high=keys.last()}
            else->return null
        }
        return PokerPlay(kind,n,high,cards)
    }
    private fun beats(candidate:PokerPlay,target:PokerPlay?):Boolean{
        if(target==null)return true
        if(candidate.kind==10)return target.kind!=10
        if(candidate.kind==9)return target.kind !in listOf(9,10)||(candidate.high>target.high)
        return candidate.kind==target.kind&&candidate.count==target.count&&candidate.high>target.high
    }
    private fun chooseAi(hand:List<PokerCard>,target:PokerPlay?):List<PokerCard>?{
        val groups=hand.groupBy{it.rank}.mapValues{it.value.sortedWith(cardComparator)}
        val candidates=mutableListOf<List<PokerCard>>()
        fun add(cards:List<PokerCard>){if(cards.isNotEmpty() && classify(cards)!=null)candidates.add(cards)}
        val ranks=groups.keys.sorted()
        if(target==null){
            ranks.forEach{rank->if(groups[rank]!!.size>=3)add(groups[rank]!!.take(3))}
            ranks.forEach{rank->if(groups[rank]!!.size>=2)add(groups[rank]!!.take(2))}
            val singleRanks=ranks.filter{groups[it]!!.size==1 && it in 3..14}
            for(startIndex in singleRanks.indices)for(endIndex in startIndex+4 until singleRanks.size){
                val seq=singleRanks.subList(startIndex,endIndex+1)
                if(seq.size>=5 && seq.last()-seq.first()+1==seq.size && seq.zipWithNext().all{it.second==it.first+1})
                    add(seq.flatMap{groups[it]!!.take(1)})
            }
            ranks.forEach{rank->add(groups[rank]!!.take(1))}
        }else{
            val need=target.count
            when(target.kind){
                1,2,3 -> ranks.forEach{rank->if(groups[rank]!!.size>=need)add(groups[rank]!!.take(need))}
                4,5 -> ranks.forEach{rank->
                    val triple=groups[rank]!!
                    if(triple.size>=3){
                        val wingNeed=need-3
                        val wings=groups.filterKeys{it!=rank}.values.filter{it.size>=wingNeed}.flatten().take(wingNeed)
                        if(wings.size==wingNeed)add(triple.take(3)+wings)
                    }
                }
                6,7,8 -> {
                    val per=if(target.kind==6)1 else if(target.kind==7)2 else 3
                    val len=need/per
                    for(startIndex in ranks.indices)for(endIndex in startIndex until ranks.size){
                        val seq=ranks.subList(startIndex,endIndex+1)
                        if(seq.size==len && seq.last()<=14 && seq.zipWithNext().all{it.second==it.first+1} && seq.all{groups[it]!!.size>=per})
                            add(seq.flatMap{groups[it]!!.take(per)})
                    }
                }
            }
            ranks.forEach{rank->if(groups[rank]!!.size==4)add(groups[rank]!!.take(4))}
            val little=groups[16]?.firstOrNull();val big=groups[17]?.firstOrNull()
            if(little!=null&&big!=null)add(listOf(little,big))
        }
        fun breakCost(cards:List<PokerCard>):Int{
            var cost=0
            val used=cards.groupingBy{it.rank}.eachCount()
            for((rank,n) in used){
                val total=groups[rank]?.size?:0
                if(n<total)cost+=when(total){2->5;3->12;else->30}
            }
            for((rank,n) in used)if(n==1 && (groups[rank]?.size?:0)==1 && rank in 3..14){
                val available=(3..14).filter{groups.containsKey(it)}
                val belongs=(3..10).any{begin->val run=(begin..begin+4).toList();rank in run && run.all{it in available}}
                if(belongs)cost+=18
            }
            return cost
        }
        val legal=candidates.distinctBy{cards->cards.sortedWith(cardComparator).joinToString("|"){card->"${card.rank}:${card.suit}:${card.deck}"}}
            .mapNotNull{cards->classify(cards)?.let{it to cards}}.filter{beats(it.first,target)}
        if(legal.isEmpty())return null
        return if(target==null){
            legal.minWithOrNull(compareBy<Pair<PokerPlay,List<PokerCard>>>{
                when(it.first.kind){3->0;2->1;6->2;1->3;9->8;10->9;else->4}
            }.thenBy{it.first.high}.thenBy{breakCost(it.second)})?.second
        }else{
            legal.minWithOrNull(compareBy<Pair<PokerPlay,List<PokerCard>>>{
                (if(it.first.kind==9)100 else if(it.first.kind==10)200 else 0)+breakCost(it.second)
            }.thenBy{it.first.high}.thenBy{it.first.count})?.second
        }
    }
    private fun removeCards(player:Int,cards:List<PokerCard>){cards.forEach{hands[player].remove(it)}}
    private fun bid(call:Boolean){
        if(!call){message="你不叫地主，电脑正在决定…";landlord=if(Random.nextBoolean())1 else 2}
        else landlord=0
        hands[landlord].addAll(bottom);hands[landlord].sortWith(cardComparator)
        turn=landlord;phase=2;lastPlay=null;passes=0;message="${seatName(landlord)}成为地主，开始出牌";invalidate()
        if(turn!=0)postDelayed({aiTurn()},650)
    }
    private fun playHuman(){
        val hand=hands[0].sortedWith(cardComparator);val cards=selected.mapNotNull{hand.getOrNull(it)}
        val play=classify(cards)
        if(play==null){message="这组牌型不符合规则";invalidate();return}
        if(!beats(play,lastPlay)){message="这组牌不能压过上家";invalidate();return}
        removeCards(0,cards);playedHistory.addAll(cards);lastPlay=play;lastPlayer=0;selected.clear();passes=0
        if(hands[0].isEmpty()){finish(0);return};turn=1;message="你出了${play.name()}";invalidate();postDelayed({aiTurn()},550)
    }
    private fun passHuman(){if(lastPlay==null||lastPlayer==0){message="当前由你领出，不能不要";invalidate();return};selected.clear();passes++;turn=1;message="你选择不要";invalidate();postDelayed({aiTurn()},500)}
    private fun aiTurn(){
        if(phase!=2||turn==0)return
        val player=turn;val target=if(lastPlayer==player)null else lastPlay
        val choice=chooseAi(hands[player],target)
        if(choice==null){passes++;message="${seatName(player)} 不要"}else{
            val play=classify(choice)!!;removeCards(player,choice);playedHistory.addAll(choice);lastPlay=play;lastPlayer=player;passes=0;message="${seatName(player)} 出了${play.name()}"
            if(hands[player].isEmpty()){finish(player);return}
        }
        if(passes>=2){turn=lastPlayer;lastPlay=null;passes=0;message="${seatName(turn)} 获得新一轮出牌权"}else turn=(player+1)%3
        invalidate();if(turn!=0)postDelayed({aiTurn()},700)
    }
    private fun finish(player:Int){winner=player;phase=3;message="${seatName(player)} 先出完牌";score+=if(player==landlord)2 else 1;invalidate()}
    private fun hitCard(x:Float,y:Float):Int {
        // Cards overlap; prefer the visually topmost/rightmost card instead of the first rectangle.
        for(i in cardRects.indices.reversed()) if(cardRects[i].contains(x,y)) return i
        return -1
    }
    private fun updateDragSelection(index:Int) {
        if(index<0 || dragAnchor<0) return
        val from=min(dragAnchor,index); val to=max(dragAnchor,index)
        // Rebuild from the selection state at ACTION_DOWN on every move.
        // This makes dragging back across cards undo the range selection,
        // instead of leaving every card touched during the gesture selected.
        selected.clear()
        selected.addAll(dragSelectionBefore)
        for(i in from..to) {
            if(dragAnchorWasSelected) selected.remove(i) else selected.add(i)
        }
        dragLast=index
        invalidate()
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        val x=e.x;val y=e.y
        if(e.action==MotionEvent.ACTION_DOWN){
            if(phase==2 && turn==0){
                val hit=hitCard(x,y)
                if(hit>=0){dragAnchor=hit;dragLast=hit;dragSelecting=false;dragSelectionBefore=selected.toMutableSet();dragAnchorWasSelected=hit in selected;return true}
            }
            return true
        }
        if(e.action==MotionEvent.ACTION_MOVE){
            if(dragAnchor>=0 && phase==2 && turn==0){
                val hit=hitCard(x,y)
                if(hit>=0 && hit!=dragLast){dragSelecting=true;updateDragSelection(hit)}
            }
            return true
        }
        if(e.action==MotionEvent.ACTION_CANCEL){selected.clear();selected.addAll(dragSelectionBefore);dragAnchor=-1;dragLast=-1;dragSelecting=false;dragSelectionBefore.clear();invalidate();return true}
        if(e.action!=MotionEvent.ACTION_UP)return true
        if(dragAnchor>=0){
            val hit=hitCard(x,y)
            if(hit>=0 && hit!=dragLast){dragSelecting=true;updateDragSelection(hit)}
            if(!dragSelecting){if(!selected.add(dragAnchor))selected.remove(dragAnchor)}
            dragAnchor=-1;dragLast=-1;dragSelecting=false;invalidate();return true
        }
        if(phase==4){when{buttons["tracker"]?.contains(x,y)==true->countTrackerEnabled=!countTrackerEnabled;buttons["settingsBack"]?.contains(x,y)==true->phase=0};invalidate();return true}
        if(phase==0){when{buttons["deck1"]?.contains(x,y)==true->deckCount=1;buttons["deck2"]?.contains(x,y)==true->deckCount=2;buttons["start"]?.contains(x,y)==true->{newGame();return true};buttons["settings"]?.contains(x,y)==true->{phase=4;invalidate();return true};buttons["exit"]?.contains(x,y)==true->{onExit();return true}};invalidate();return true}
        if(phase==1){when{buttons["call"]?.contains(x,y)==true->bid(true);buttons["pass"]?.contains(x,y)==true->bid(false)};return true}
        if(phase==3){when{buttons["again"]?.contains(x,y)==true->newGame();buttons["exit"]?.contains(x,y)==true->onExit()};return true}
        if(phase==2&&turn==0){
            if(buttons["play"]?.contains(x,y)==true){playHuman();return true}
            if(buttons["passTurn"]?.contains(x,y)==true){passHuman();return true}
            if(buttons["hint"]?.contains(x,y)==true){val sorted=hands[0].sortedWith(cardComparator);val found=chooseAi(sorted,lastPlay);if(found!=null){selected.clear();found.forEach{card->sorted.indexOf(card).takeIf{it>=0}?.let{selected.add(it)}};message="已选出一组可用牌"}else message="没有找到可压制的牌";invalidate();return true}
            val hit=hitCard(x,y);if(hit>=0){if(!selected.add(hit))selected.remove(hit);invalidate();return true}
        }
        return true
    }
}
