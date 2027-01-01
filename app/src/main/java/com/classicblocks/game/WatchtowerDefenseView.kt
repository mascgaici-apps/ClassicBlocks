package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/** First playable, original-art prototype of the classic Watchtower Defense mode. */
class WatchtowerDefenseView(context: Context, private val onExit: () -> Unit) : View(context) {
    private data class Series(val name:String,val color:Int,val damage:Float,val range:Float,val rate:Float,val tier2:List<String>,val tier3A:List<String>,val tier3B:List<String>)
    private data class Tower(val x:Float,val y:Float,val kind:Int,var level:Int=1,var branch:Int=0,var finalBranch:Int=0,var cooldown:Float=0f)
    private data class Enemy(var progress:Float,var hp:Float,val maxHp:Float,val speed:Float,val boss:Boolean,val lane:Int=0,val archetype:Int=0,var x:Float=0f,var y:Float=0f,var poisonTime:Float=0f,var poisonDps:Float=0f,var slowTime:Float=0f,var abilityTimer:Float=0f,var hasteTime:Float=0f)
    private data class Shot(val fromX:Float,val fromY:Float,val toX:Float,val toY:Float,val color:Int,var progress:Float=0f)
    private data class Effect(val x:Float,val y:Float,val color:Int,var life:Float=.28f,val maxLife:Float=.28f)
    private val d=resources.displayMetrics.density
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private val series=listOf(
        Series("众林",Color.rgb(65,177,91),18f,142f,.78f,listOf("翠绿之塔","精魂之塔"),listOf("毒雾之塔","感染之塔"),listOf("地灵之塔","蔓藤之塔")),
        Series("山岭",Color.rgb(166,160,145),30f,112f,1.18f,listOf("碎石之塔","落岩之塔"),listOf("滚石之塔","地震之塔"),listOf("地心之塔","石像之塔")),
        Series("火焰",Color.rgb(242,105,45),25f,158f,.92f,listOf("熔岩之塔","炽焰之塔"),listOf("火雨之塔","燃爆之塔"),listOf("黑焰之塔","巫火之塔")),
        Series("炼金",Color.rgb(65,190,207),14f,180f,.55f,listOf("火炮之塔","弩车之塔"),listOf("轰鸣之塔","激光之塔"),listOf("净焰之塔","电弧之塔")),
        Series("暗影",Color.rgb(155,105,196),11f,150f,.72f,listOf("衰弱之塔","能量之塔"),listOf("瓦解之塔","迷雾之塔"),listOf("精神之塔","心灵之塔"))
    )
    private val chosen=mutableListOf<Int>()
    private val towers=mutableListOf<Tower>()
    private val enemies=mutableListOf<Enemy>()
    private val shots=mutableListOf<Shot>()
    private val effects=mutableListOf<Effect>()
    private var active=0; private var picked:Tower?=null; private var gameStarted=false
    private var gold=1200; private var wave=0; private var spawned=0; private var kills=0; private var lives=20
    private var running=false; private var paused=false; private var spawnTimer=0f; private var over=false; private var won=false
    private var message="选择四种不同塔系"
    private var w=0f; private var h=0f; private var map=RectF(); private var path=listOf<Pair<Float,Float>>(); private var path2=listOf<Pair<Float,Float>>(); private var pathLen=1f; private var pathLen2=1f
    private var last=System.currentTimeMillis()
    private fun dp(v:Float)=v*d
    private fun towerName(t:Tower):String{val z=series[chosen[t.kind]];return when{t.level<4->z.name+"之塔";t.level<7->z.tier2[(t.branch-1).coerceIn(0,1)];t.finalBranch==0->z.tier2[(t.branch-1).coerceIn(0,1)];t.branch==1->z.tier3A[(t.finalBranch-1).coerceIn(0,1)];else->z.tier3B[(t.finalBranch-1).coerceIn(0,1)]}}
    private fun txt(c:Canvas,s:String,x:Float,y:Float,size:Float,col:Int,bold:Boolean=false,align:Paint.Align=Paint.Align.CENTER){
        p.color=col;p.textSize=size;p.textAlign=align;p.typeface=android.graphics.Typeface.create("sans-serif",if(bold)1 else 0);p.style=Paint.Style.FILL;c.drawText(s,x,y,p)
    }
    override fun onDraw(c:Canvas){
        super.onDraw(c);w=width.toFloat();h=height.toFloat();c.drawColor(Color.rgb(16,27,26))
        if(!gameStarted) drawPicker(c) else {
            drawGame(c)
            if(!over&&!won&&!paused){val now=System.currentTimeMillis();val dt=((now-last).coerceIn(0,60)/1000f);last=now;tick(dt);postInvalidateDelayed(33)}
        }
    }
    private fun drawPicker(c:Canvas){
        txt(c,"守望者之塔",w/2,h*.12f,dp(30f),Color.rgb(238,220,170),true)
        txt(c,"单人经典模式 · 选择四种不同塔系",w/2,h*.19f,dp(14f),Color.LTGRAY)
        txt(c,"四系共享初始建造资源：1200",w/2,h*.25f,dp(16f),Color.rgb(245,205,110),true)
        val gap=dp(12f);val cw=(w-gap*3)/2;val ch=min(dp(112f),h*.17f);val sy=h*.31f
        series.forEachIndexed{i,s->val x=gap+(i%2)*(cw+gap);val y=sy+(i/2)*(ch+gap);val r=RectF(x,y,x+cw,y+ch);val yes=i in chosen
            p.color=if(yes)(s.color and 0x00ffffff) or (70 shl 24) else Color.rgb(34,47,44);c.drawRoundRect(r,dp(12f),dp(12f),p)
            p.style=Paint.Style.STROKE;p.strokeWidth=dp(if(yes)3f else 1f);p.color=s.color;c.drawRoundRect(r,dp(12f),dp(12f),p);p.style=Paint.Style.FILL
            p.color=s.color;c.drawCircle(r.centerX(),r.top+ch*.32f,dp(15f),p)
            txt(c,s.name+"之塔",r.centerX(),r.top+ch*.68f,dp(17f),Color.WHITE,true);txt(c,if(yes)"已选择" else "点击选择",r.centerX(),r.bottom-dp(12f),dp(11f),Color.LTGRAY)
        }
        val b=RectF(w*.18f,h*.84f,w*.82f,h*.92f);p.color=if(chosen.size==4)Color.rgb(150,105,45) else Color.DKGRAY;c.drawRoundRect(b,dp(12f),dp(12f),p)
        txt(c,if(chosen.size==4)"开始守塔" else "还需选择 ${4-chosen.size} 种",w/2,b.centerY()+dp(6f),dp(19f),Color.WHITE,true)
        txt(c,"亡魂系列暂不列入：历史资料记载曾因故障下架",w/2,h*.975f,dp(10f),Color.GRAY)
    }
    private fun drawGame(c:Canvas){
        val bottom=h-dp(138f);map=RectF(dp(8f),dp(60f),w-dp(8f),bottom-dp(8f))
        txt(c,"守望者之塔",dp(12f),dp(23f),dp(18f),Color.rgb(235,218,172),true,Paint.Align.LEFT)
        txt(c,"第 ${wave.coerceAtLeast(1)} / 30 波",w/2,dp(23f),dp(16f),Color.WHITE,true)
        txt(c,"资源 $gold  守护值 $lives",w-dp(12f),dp(23f),dp(13f),Color.rgb(245,211,135),false,Paint.Align.RIGHT)
        txt(c,message,w/2,dp(45f),dp(10f),Color.LTGRAY)
        val waveCount=if(wave>0)7+wave*2 else 0
        val progressRatio=if(waveCount>0)(spawned.toFloat()/waveCount).coerceIn(0f,1f) else 0f
        val bar=RectF(dp(12f),dp(52f),w-dp(12f),dp(57f))
        p.color=Color.rgb(48,57,51);c.drawRoundRect(bar,dp(3f),dp(3f),p)
        if(progressRatio>0f){p.color=if(wave>0&&wave%5==0)Color.rgb(235,166,69) else Color.rgb(112,190,121);c.drawRoundRect(RectF(bar.left,bar.top,bar.left+bar.width()*progressRatio,bar.bottom),dp(3f),dp(3f),p)}
        p.color=Color.rgb(39,68,48);c.drawRoundRect(map,dp(10f),dp(10f),p)
        val cell=min(map.width()/9f,map.height()/10f)
        p.color=0x334e7355;p.strokeWidth=dp(1f);p.style=Paint.Style.STROKE
        for(col in 0..9){val gx=map.left+col*cell;c.drawLine(gx,map.top,gx,map.top+cell*10f,p)}
        for(row in 0..10){val gy=map.top+row*cell;c.drawLine(map.left,gy,map.left+cell*9f,gy,p)}
        p.style=Paint.Style.FILL
        path=listOf(map.left+cell*.5f to map.top+cell*.5f,map.left+cell*4.5f to map.top+cell*.5f,map.left+cell*4.5f to map.top+cell*3.5f,map.left+cell*7.5f to map.top+cell*3.5f,map.left+cell*7.5f to map.top+cell*6.5f,map.left+cell*2.5f to map.top+cell*6.5f,map.left+cell*2.5f to map.top+cell*9.5f,map.left+cell*8.5f to map.top+cell*9.5f)
        path2=listOf(map.left+cell*8.5f to map.top+cell*.5f,map.left+cell*5.5f to map.top+cell*.5f,map.left+cell*5.5f to map.top+cell*2.5f,map.left+cell*1.5f to map.top+cell*2.5f,map.left+cell*1.5f to map.top+cell*5.5f,map.left+cell*6.5f to map.top+cell*5.5f,map.left+cell*6.5f to map.top+cell*9.5f,map.left+cell*8.5f to map.top+cell*9.5f)
        fun drawRoute(points:List<Pair<Float,Float>>){val rp=Path();points.forEachIndexed{i,v->if(i==0)rp.moveTo(v.first,v.second)else rp.lineTo(v.first,v.second)};p.color=Color.rgb(113,91,64);p.strokeWidth=cell*.62f;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND;p.style=Paint.Style.STROKE;c.drawPath(rp,p);p.color=Color.rgb(172,145,103);p.strokeWidth=dp(2f);c.drawPath(rp,p);p.style=Paint.Style.FILL}
        drawRoute(path);if(wave>=11)drawRoute(path2)
        pathLen=0f;for(i in 0 until path.size-1)pathLen+=hypot(path[i+1].first-path[i].first,path[i+1].second-path[i].second)
        pathLen2=0f;for(i in 0 until path2.size-1)pathLen2+=hypot(path2[i+1].first-path2[i].first,path2[i+1].second-path2[i].second)
        p.color=Color.rgb(224,197,120);c.drawCircle(path.first().first,path.first().second,cell*.22f,p)
        p.color=Color.rgb(190,70,62);c.drawCircle(path.last().first,path.last().second,cell*.28f,p)
        enemies.forEach{e->
            val pt=point(e.progress,e.lane);e.x=pt.first;e.y=pt.second
            val radius=cell*if(e.boss).29f else .18f
            p.color=if(e.boss)Color.rgb(181,48,43) else when(e.archetype){0->Color.rgb(215,178,105);1->Color.rgb(119,151,169);2->Color.rgb(174,117,72);else->Color.rgb(135,103,155)}
            when(e.archetype){
                1->{c.drawRoundRect(e.x-radius,e.y-radius*.8f,e.x+radius,e.y+radius*.8f,radius*.3f,radius*.3f,p);p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);p.color=Color.LTGRAY;c.drawCircle(e.x,e.y,radius*.85f,p);p.style=Paint.Style.FILL}
                2->{val shape=Path().apply{moveTo(e.x,e.y-radius);lineTo(e.x+radius,e.y+radius*.7f);lineTo(e.x-radius,e.y+radius*.7f);close()};c.drawPath(shape,p)}
                3->{c.drawRect(e.x-radius,e.y-radius,e.x+radius,e.y+radius,p);p.color=Color.rgb(205,178,220);c.drawCircle(e.x,e.y,radius*.35f,p)}
                else->c.drawCircle(e.x,e.y,radius,p)
            }
            if(e.archetype==2&&!e.boss){
                val trail=Path().apply{moveTo(e.x-radius*.65f,e.y);lineTo(e.x-radius*1.9f,e.y-radius*.42f);lineTo(e.x-radius*1.55f,e.y);lineTo(e.x-radius*1.9f,e.y+radius*.42f);close()}
                p.color=Color.rgb(235,151,77);c.drawPath(trail,p)
            }
            if(e.boss){p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);p.color=Color.rgb(255,194,106);c.drawCircle(e.x,e.y,radius*1.25f,p);p.style=Paint.Style.FILL}
            if(e.archetype==3&&!e.boss){
                p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);p.color=Color.rgb(205,153,244);c.drawCircle(e.x,e.y,radius*1.32f,p);p.style=Paint.Style.FILL
                txt(c,"+",e.x,e.y+radius*.34f,dp(12f),Color.WHITE,true)
            }
            if(e.poisonTime>0f||e.slowTime>0f||e.hasteTime>0f){p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);p.color=when{e.poisonTime>0f->Color.rgb(91,220,111);e.slowTime>0f->Color.rgb(177,127,235);else->Color.rgb(255,173,70)};c.drawCircle(e.x,e.y,radius*1.48f,p);p.style=Paint.Style.FILL}
            val barHalf=radius*(if(e.boss)2.05f else 1f)
            val barTop=e.y-radius-dp(if(e.boss)10f else 5f)
            val barBottom=barTop+dp(if(e.boss)4f else 3f)
            p.color=Color.rgb(34,29,29);c.drawRoundRect(e.x-barHalf,barTop,e.x+barHalf,barBottom,dp(2f),dp(2f),p)
            p.color=when{e.boss->Color.rgb(245,181,72);e.archetype==3->Color.rgb(184,119,226);e.archetype==1->Color.rgb(105,190,211);else->Color.rgb(91,190,106)}
            c.drawRoundRect(e.x-barHalf,barTop,e.x-barHalf+barHalf*2f*(e.hp/e.maxHp).coerceIn(0f,1f),barBottom,dp(2f),dp(2f),p)
        }
        towers.forEach{t->val s=series[chosen[t.kind]]
            if(picked===t){
                val range=s.range*d*(1f+(t.level-1)*.12f)*(if(t.branch==2)1.28f else 1f)*(if(t.finalBranch==2)1.16f else 1f)
                c.save();c.clipRect(map)
                p.color=(s.color and 0x00ffffff) or (24 shl 24);p.style=Paint.Style.FILL;c.drawCircle(t.x,t.y,range,p)
                p.color=(s.color and 0x00ffffff) or (190 shl 24);p.style=Paint.Style.STROKE;p.strokeWidth=dp(1.5f);c.drawCircle(t.x,t.y,range,p);p.style=Paint.Style.FILL
                c.restore()
            }
            p.color=(s.color and 0x00ffffff) or (70 shl 24);c.drawCircle(t.x,t.y,cell*.43f,p);p.color=s.color;c.drawCircle(t.x,t.y,cell*.24f,p);p.color=Color.WHITE;c.drawCircle(t.x,t.y,cell*.09f,p)
            if(picked===t){p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);p.color=Color.WHITE;c.drawCircle(t.x,t.y,cell*.48f,p);p.style=Paint.Style.FILL}
            val badgeW=cell*.62f;val badgeH=dp(12f)
            val badge=RectF(t.x-badgeW*.5f,t.y-cell*.58f,t.x+badgeW*.5f,t.y-cell*.58f+badgeH)
            p.color=when{t.level>=7->Color.rgb(119,78,155);t.level>=4->Color.rgb(150,111,45);else->Color.rgb(35,45,42)}
            c.drawRoundRect(badge,dp(4f),dp(4f),p)
            txt(c,"Lv"+t.level,t.x,badge.bottom-dp(3f),dp(8f),Color.WHITE,true)
            txt(c,towerName(t),t.x,t.y+cell*.42f,dp(8f),Color.WHITE,true)}
        shots.forEach{shot->val x=shot.fromX+(shot.toX-shot.fromX)*shot.progress;val y=shot.fromY+(shot.toY-shot.fromY)*shot.progress;p.color=shot.color;p.strokeWidth=dp(2f);c.drawLine(shot.fromX,shot.fromY,x,y,p);p.style=Paint.Style.FILL;c.drawCircle(x,y,dp(4f),p)}
        effects.forEach{fx->val fade=(fx.life/fx.maxLife).coerceIn(0f,1f);p.color=fx.color;p.alpha=(255*fade).toInt();p.style=Paint.Style.STROKE;p.strokeWidth=dp(2f);c.drawCircle(fx.x,fx.y,dp(5f)+(1f-fade)*dp(13f),p);p.style=Paint.Style.FILL;p.alpha=255}
        p.color=Color.rgb(24,34,32);c.drawRect(0f,bottom,w,h,p)
        val gap=dp(6f);val tw=(w-gap*5)/4
        chosen.forEachIndexed{i,si->val r=RectF(gap+i*(tw+gap),bottom+dp(7f),gap+i*(tw+gap)+tw,bottom+dp(47f));p.color=if(i==active)series[si].color else Color.rgb(50,60,55);c.drawRoundRect(r,dp(7f),dp(7f),p);txt(c,series[si].name,r.centerX(),r.centerY()+dp(5f),dp(13f),Color.WHITE,i==active)}
        val selected=picked
        if(selected!=null){
            val s=series[chosen[selected.kind]]
            val branchRange=(if(selected.branch==2)1.28f else 1f)*(if(selected.finalBranch==2)1.16f else 1f)
            val branchDamage=(if(selected.branch==1)1.45f else 1f)*(if(selected.finalBranch==1)1.38f else 1f)
            val branchRate=(if(selected.branch==1)1.18f else if(selected.branch==2).78f else 1f)*(if(selected.finalBranch==2)1.12f else 1f)
            val damage=s.damage*(1f+(selected.level-1)*.72f)*branchDamage
            val range=s.range*(1f+(selected.level-1)*.12f)*branchRange
            val interval=s.rate*(1f-(selected.level-1)*.07f).coerceAtLeast(.65f)/branchRate
            val branchHint=if((selected.level==4&&selected.branch==0)||(selected.level==7&&selected.finalBranch==0))" · 待选分支" else ""
            txt(c,towerName(selected)+" · "+selected.level+"/7级"+branchHint,w*.39f,bottom+dp(60f),dp(10f),Color.WHITE,true)
            txt(c,"原型参数 伤害 "+damage.toInt()+" · 射程 "+range.toInt()+" · 间隔 "+String.format(java.util.Locale.US,"%.2f",interval)+"秒 · 升级 "+(80*selected.level),w*.39f,bottom+dp(75f),dp(8f),Color.LTGRAY)
        }else{
            txt(c,"点空地建塔（100资源）· 点已有塔查看属性与升级",w*.39f,bottom+dp(70f),dp(9f),Color.LTGRAY)
        }
        val pauseBox=RectF(w*.76f,bottom+dp(52f),w-dp(8f),bottom+dp(77f));p.color=Color.rgb(62,76,69);c.drawRoundRect(pauseBox,dp(6f),dp(6f),p);txt(c,if(paused)"继续" else "暂停",pauseBox.centerX(),pauseBox.centerY()+dp(4f),dp(11f),Color.WHITE,true)
        val a=RectF(dp(10f),bottom+dp(82f),w*.48f,bottom+dp(128f));val b=RectF(w*.52f,bottom+dp(82f),w-dp(10f),bottom+dp(128f))
        p.color=Color.rgb(123,86,42);c.drawRoundRect(a,dp(9f),dp(9f),p);c.drawRoundRect(b,dp(9f),dp(9f),p)
        txt(c,"开始下一波",a.centerX(),a.centerY()+dp(5f),dp(14f),Color.WHITE,true)
        if((picked?.level==4 && picked?.branch==0)||(picked?.level==7 && picked?.finalBranch==0)){
            txt(c,if(picked?.level==4)"二级分支 A" else "终极选择 A",b.left+b.width()*.25f,b.centerY()+dp(5f),dp(11f),Color.WHITE,true)
            txt(c,if(picked?.level==4)"二级分支 B" else "终极选择 B",b.left+b.width()*.75f,b.centerY()+dp(5f),dp(11f),Color.WHITE,true)
            p.color=Color.rgb(244,225,184);p.style=Paint.Style.STROKE;p.strokeWidth=dp(1f);c.drawLine(b.centerX(),b.top+dp(5f),b.centerX(),b.bottom-dp(5f),p);p.style=Paint.Style.FILL
        }else txt(c,if(picked!=null)"升级所选塔" else "选择一座塔",b.centerX(),b.centerY()+dp(5f),dp(14f),Color.WHITE,true)
        if(paused&&!over&&!won){p.color=0x99000000.toInt();c.drawRect(0f,0f,w,h,p);txt(c,"游戏暂停",w/2,h*.48f,dp(28f),Color.WHITE,true);txt(c,"点击下方“继续”恢复",w/2,h*.55f,dp(14f),Color.LTGRAY)}
        if(over||won){p.color=0xbb000000.toInt();c.drawRect(0f,0f,w,h,p);txt(c,if(won)"守塔成功" else "守护失败",w/2,h*.43f,dp(34f),Color.rgb(246,213,145),true);txt(c,"击退 $kills 个敌人 · 到达第 $wave 波",w/2,h*.50f,dp(15f),Color.WHITE);txt(c,"点击任意位置返回",w/2,h*.60f,dp(15f),Color.WHITE)}
    }
    private fun point(progress:Float,lane:Int=0):Pair<Float,Float>{val points=if(lane==1)path2 else path;val plen=if(lane==1)pathLen2 else pathLen;var rem=progress.coerceIn(0f,1f)*plen;for(i in 0 until points.size-1){val a=points[i];val b=points[i+1];val len=hypot(b.first-a.first,b.second-a.second);if(rem<=len||i==points.size-2){val f=(rem/len.coerceAtLeast(1f)).coerceIn(0f,1f);return a.first+(b.first-a.first)*f to a.second+(b.second-a.second)*f};rem-=len};return points.last()}
    private fun onRoute(x:Float,y:Float):Boolean{for(i in 0 until path.size-1){val a=path[i];val b=path[i+1];val dx=b.first-a.first;val dy=b.second-a.second;val t=(((x-a.first)*dx+(y-a.second)*dy)/(dx*dx+dy*dy).coerceAtLeast(1f)).coerceIn(0f,1f);if(hypot(x-a.first-t*dx,y-a.second-t*dy)<min(map.width()/9f,map.height()/10f)*.38f)return true};for(i in 0 until path2.size-1){val a=path2[i];val b=path2[i+1];val dx=b.first-a.first;val dy=b.second-a.second;val t=(((x-a.first)*dx+(y-a.second)*dy)/(dx*dx+dy*dy).coerceAtLeast(1f)).coerceIn(0f,1f);if(hypot(x-a.first-t*dx,y-a.second-t*dy)<min(map.width()/9f,map.height()/10f)*.38f)return true};return false}
    private fun tick(dt:Float){
        if(running){spawnTimer-=dt;val count=7+wave*2;if(spawned<count&&spawnTimer<=0f){val boss=wave%5==0&&spawned>=count-(if(wave==30)2 else 1);val hp=(65f+wave*23f)*(if(boss)7f else 1f);val archetype=if(boss)4 else (spawned+wave)%4;val typeHp=when(archetype){1->1.65f;2->.72f;3->1.22f;else->1f};val typeSpeed=when(archetype){0->1f;1->.72f;2->1.38f;3->.9f;else->.62f};val finalHp=hp*typeHp;enemies.add(Enemy(0f,finalHp,finalHp,(.035f+wave*.0012f)*(if(boss).62f else typeSpeed),boss,if(wave>=11)spawned%2 else 0,archetype));spawned++;spawnTimer=if(boss)1.4f else (1.05f-wave*.012f).coerceAtLeast(.35f)}}
        enemies.forEach{e->
            if(e.poisonTime>0f){e.hp-=e.poisonDps*dt;e.poisonTime=(e.poisonTime-dt).coerceAtLeast(0f)}
            if(e.slowTime>0f)e.slowTime=(e.slowTime-dt).coerceAtLeast(0f)
            if(e.hasteTime>0f)e.hasteTime=(e.hasteTime-dt).coerceAtLeast(0f)
            e.abilityTimer-=dt
            if(e.boss&&e.abilityTimer<=0f){
                enemies.filter{it!==e&&!it.boss}.forEach{it.hasteTime=maxOf(it.hasteTime,1.8f)}
                effects.add(Effect(e.x,e.y,Color.rgb(255,173,70),.65f,.65f))
                e.abilityTimer=5.5f
            }else if(e.archetype==2&&e.abilityTimer<=0f){
                e.hasteTime=1.05f
                e.abilityTimer=4.2f
            }
            if(e.archetype==3&&e.hp>0f&&e.hp<e.maxHp)e.hp=(e.hp+e.maxHp*.018f*dt).coerceAtMost(e.maxHp)
            val haste=if(e.hasteTime>0f)1.65f else 1f
            e.progress+=e.speed*dt*(if(e.slowTime>0f).55f else 1f)*haste
        };val poisonedDead=enemies.filter{it.hp<=0f};if(poisonedDead.isNotEmpty()){enemies.removeAll(poisonedDead.toSet());kills+=poisonedDead.size;poisonedDead.forEach{dead->gold+=if(dead.boss)120 else 15}};val escaped=enemies.filter{it.progress>=1f};if(escaped.isNotEmpty()){lives-=escaped.size;enemies.removeAll(escaped.toSet());if(lives<=0){lives=0;over=true}}
        towers.forEach{t->t.cooldown-=dt;if(t.cooldown<=0f){val s=series[chosen[t.kind]];val branchRange=(if(t.branch==2)1.28f else 1f)*(if(t.finalBranch==2)1.16f else 1f);val branchDamage=(if(t.branch==1)1.45f else 1f)*(if(t.finalBranch==1)1.38f else 1f);val branchRate=(if(t.branch==1)1.18f else if(t.branch==2).78f else 1f)*(if(t.finalBranch==2)1.12f else 1f);val range=s.range*d*(1f+(t.level-1)*.12f)*branchRange;val target=enemies.filter{it.hp>0f&&hypot(it.x-t.x,it.y-t.y)<=range}.maxByOrNull{it.progress};if(target!=null){val hit=s.damage*(1f+(t.level-1)*.72f)*branchDamage;target.hp-=hit;val family=chosen[t.kind]
                val branch=t.branch
                val final=t.finalBranch
                when(family){
                    0->{
                        target.poisonTime=if(branch==1)2.2f else if(branch==2)4.2f else 2.6f
                        target.poisonDps=hit*(if(branch==1).52f else if(branch==2).27f else .34f)*(if(final==1)1.28f else 1f)
                    }
                    1,2->{
                        val radius=when{family==1&&branch==1->dp(62f);family==1&&branch==2->dp(88f);family==2&&branch==1->dp(72f);family==2&&branch==2->dp(104f);else->dp(48f)}
                        val splash=when{family==1&&branch==1->.38f;family==1&&branch==2->.20f;family==2&&branch==1->.46f;family==2&&branch==2->.26f;family==1->.22f;else->.34f}
                        enemies.filter{it!==target&&it.hp>0f&&hypot(it.x-target.x,it.y-target.y)<radius}.forEach{
                            it.hp-=hit*splash
                            if(branch==2)it.slowTime=maxOf(it.slowTime,.65f)
                            effects.add(Effect(it.x,it.y,if(family==1)Color.rgb(190,184,166) else Color.rgb(255,139,65),.22f,.22f))
                        }
                    }
                    3->{
                        val chainCount=if(branch==1)3 else if(branch==2)2 else 1
                        val chainDamage=if(final==1).82f else if(final==2).58f else .68f
                        enemies.filter{it!==target&&it.hp>0f&&hypot(it.x-target.x,it.y-target.y)<dp(if(branch==2)118f else 92f)}
                            .sortedBy{hypot(it.x-target.x,it.y-target.y)}.take(chainCount).forEach{
                                it.hp-=hit*chainDamage
                                effects.add(Effect(it.x,it.y,Color.rgb(91,224,239),.30f,.30f))
                                shots.add(Shot(target.x,target.y,it.x,it.y,Color.rgb(91,224,239)))
                            }
                    }
                    4->{
                        target.slowTime=if(branch==1)2.8f else if(branch==2)1.45f else 1.8f
                        if(final==1)target.hp-=hit*.22f
                    }
                }
                shots.add(Shot(t.x,t.y,target.x,target.y,s.color))
                effects.add(Effect(target.x,target.y,Color.rgb(255,226,151)))
                if(family==0)effects.add(Effect(target.x,target.y,Color.rgb(91,220,111),.42f,.42f))
                if(family==4)effects.add(Effect(target.x,target.y,Color.rgb(177,127,235),.42f,.42f));t.cooldown=s.rate*(1f-(t.level-1)*.07f).coerceAtLeast(.65f)/branchRate;if(target.hp<=0f){enemies.remove(target);kills++;gold+=if(target.boss)120 else 15;message="敌人被击退，获得资源"}}}}
        val combatDead=enemies.filter{it.hp<=0f};if(combatDead.isNotEmpty()){enemies.removeAll(combatDead.toSet());kills+=combatDead.size;combatDead.forEach{dead->gold+=if(dead.boss)120 else 15}}
        shots.forEach{it.progress=(it.progress+dt*6.5f).coerceAtMost(1f)};shots.removeAll{it.progress>=1f};effects.forEach{it.life-=dt};effects.removeAll{it.life<=0f};if(running&&spawned>=7+wave*2&&enemies.isEmpty()){running=false;if(wave>=30)won=true else message="第 $wave 波完成，可以开始下一波"}
    }
    private fun startWave(){if(running||over||won||wave>=30)return;wave++;spawned=0;spawnTimer=.3f;running=true;message=if(wave%5==0)"Boss波来袭！" else "敌人正在沿路线进攻"}
    override fun onTouchEvent(e:MotionEvent):Boolean{if(e.action!=MotionEvent.ACTION_UP)return true;val x=e.x;val y=e.y
        if(over||won){onExit();return true}
        if(!gameStarted){val gap=dp(12f);val cw=(w-gap*3)/2;val ch=min(dp(112f),h*.17f);val sy=h*.31f
            series.indices.forEach{i->val r=RectF(gap+(i%2)*(cw+gap),sy+(i/2)*(ch+gap),gap+(i%2)*(cw+gap)+cw,sy+(i/2)*(ch+gap)+ch);if(r.contains(x,y)){if(i in chosen)chosen.remove(i)else if(chosen.size<4)chosen.add(i);invalidate();return true}}
            if(y>h*.82f&&chosen.size==4){gameStarted=true;last=System.currentTimeMillis();message="开始守塔";invalidate();return true};return true}
        val bottom=h-dp(138f);if(y in (bottom+dp(52f))..(bottom+dp(77f)) && x>w*.75f){paused=!paused;last=System.currentTimeMillis();message=if(paused)"游戏已暂停" else "继续守塔";invalidate();return true};if(y in (bottom+dp(7f))..(bottom+dp(47f))){val gap=dp(6f);val tw=(w-gap*5)/4;val i=((x-gap)/(tw+gap)).toInt();if(i in 0..3){active=i;picked=null;message="当前塔系："+series[chosen[i]].name};invalidate();return true}
        if(y>=bottom+dp(82f)){if(x<w*.5f)startWave()else picked?.let{t->
            if(t.level==4 && t.branch==0){t.branch=if(x<w*.76f)1 else 2;message="已选择二级塔："+towerName(t)}
            else if(t.level==7 && t.finalBranch==0){t.finalBranch=if(x<w*.76f)1 else 2;message="终极进阶："+towerName(t)}
            else {val cost=80*t.level;if(t.level<7&&gold>=cost){gold-=cost;t.level++;message="升级进度："+t.level+"/7"}else message=if(t.level>=7)"已达到终极等级" else "资源不足"}
        };invalidate();return true}
        if(map.contains(x,y)){val cell=min(map.width()/9f,map.height()/10f)
            val gx=((x-map.left)/cell).toInt().coerceIn(0,8);val gy=((y-map.top)/cell).toInt().coerceIn(0,9)
            val tx=map.left+(gx+.5f)*cell;val ty=map.top+(gy+.5f)*cell
            val near=towers.minByOrNull{hypot(it.x-tx,it.y-ty)}
            if(near!=null&&hypot(near.x-tx,near.y-ty)<cell*.42f){picked=near;message=towerName(near)+" · 进阶 "+near.level+"/7"}
            else if(!onRoute(tx,ty)&&towers.none{hypot(it.x-tx,it.y-ty)<cell*.65f}){if(gold>=100){gold-=100;towers.add(Tower(tx,ty,active));picked=towers.last();message="建造完成："+series[chosen[active]].name+"之塔"}else message="资源不足，建造需要100"}
            else message=if(onRoute(tx,ty))"不能在怪物道路上建塔" else "这里已经有防御塔";invalidate();return true}
        invalidate();return true
    }
}
