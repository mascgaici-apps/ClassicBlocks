package com.classicblocks.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** Chinese chess with legal Xiangqi movement and check validation. */
class XiangqiView(context: Context, private val onBack: () -> Unit) : View(context) {
    private data class Move(val fr:Int,val fc:Int,val tr:Int,val tc:Int)
    private data class Snapshot(val board:Array<CharArray>,val turn:Int,val status:String)
    private val prefs=context.getSharedPreferences("xiangqi",Context.MODE_PRIVATE)
    private val handler=Handler(Looper.getMainLooper())
    private var vsAi=prefs.getBoolean("vs_ai",true)
    private var difficulty=prefs.getInt("difficulty",1).coerceIn(0,2)
    private var aiThinking=false
    private var board=initialBoard()
    private var turn=1
    private var selectedR=-1
    private var selectedC=-1
    private var targets:List<Move> = emptyList()
    private var gameOver=false
    private var settingsOpen=false
    private var status="红方先行"
    private val history=mutableListOf<Snapshot>()
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val density=resources.displayMetrics.density
    private val hits=Array(10){Array(9){RectF()}}
    private val buttons=HashMap<String,RectF>()
    private var cell=0f
    private var left=0f
    private var top=0f
    private var river=0f

    init { isClickable=true; resetGame() }

    private fun initialBoard():Array<CharArray>{
        val b=Array(10){CharArray(9){'.'}}
        "rnbakabnr".forEachIndexed{c,ch->b[0][c]=ch}
        b[2][1]='c';b[2][7]='c'
        for(c in 0..8 step 2)b[3][c]='p'
        for(c in 0..8 step 2)b[6][c]='P'
        b[7][1]='C';b[7][7]='C'
        "RNBAKABNR".forEachIndexed{c,ch->b[9][c]=ch}
        return b
    }
    private fun side(ch:Char)=when{ch=='.'->0;ch.isUpperCase()->1;else->-1}
    private fun inside(r:Int,c:Int)=r in 0..9&&c in 0..8
    private fun palace(s:Int,r:Int,c:Int)=c in 3..5&&(if(s==1)r in 7..9 else r in 0..2)
    private fun copy(src:Array<CharArray> = board)=Array(10){src[it].clone()}
    private fun y(row:Int)=top+row*cell+(if(row>=5)river else 0f)

    private fun resetGame(){
        handler.removeCallbacksAndMessages(null);aiThinking=false;board=initialBoard();turn=1
        selectedR=-1;selectedC=-1;targets=emptyList();gameOver=false;settingsOpen=false;history.clear()
        status=if(vsAi)"人机对战 · 红方先行" else "双人对弈 · 红方先行";invalidate()
    }
    private fun save(){history.add(Snapshot(copy(),turn,status))}
    private fun undo(){
        if(history.isEmpty())return
        val count=if(vsAi&&turn==1&&history.size>=2)2 else 1
        repeat(min(count,history.size)){val s=history.removeAt(history.lastIndex);board=copy(s.board);turn=s.turn;status=s.status}
        handler.removeCallbacksAndMessages(null);aiThinking=false;gameOver=false;selectedR=-1;selectedC=-1;targets=emptyList();invalidate()
    }

    private fun pseudo(s:Int):List<Move>{
        val out=ArrayList<Move>()
        fun add(fr:Int,fc:Int,tr:Int,tc:Int){if(inside(tr,tc)&&side(board[tr][tc])!=s)out.add(Move(fr,fc,tr,tc))}
        for(r in 0..9)for(c in 0..8){
            val ch=board[r][c];if(side(ch)!=s)continue
            when(ch.lowercaseChar()){
                'k'->{
                    for((dr,dc) in listOf(-1 to 0,1 to 0,0 to -1,0 to 1)){
                        val nr=r+dr;val nc=c+dc
                        if(inside(nr,nc)&&palace(s,nr,nc))add(r,c,nr,nc)
                    }
                    val enemy=if(s==1)'k' else 'K'
                    val er=(0..9).firstOrNull{board[it][c]==enemy}
                    if(er!=null){
                        val step=if(er>r)1 else -1;var rr=r+step;var clear=true
                        while(rr!=er){if(board[rr][c]!='.')clear=false;rr+=step}
                        if(clear)add(r,c,er,c)
                    }
                }
                'a'->for((dr,dc) in listOf(-1 to -1,-1 to 1,1 to -1,1 to 1)){
                    val nr=r+dr;val nc=c+dc
                    if(inside(nr,nc)&&palace(s,nr,nc))add(r,c,nr,nc)
                }
                'b'->for((dr,dc) in listOf(-2 to -2,-2 to 2,2 to -2,2 to 2)){
                    val nr=r+dr;val nc=c+dc;val home=if(s==1)nr>=5 else nr<=4
                    if(inside(nr,nc)&&home&&board[r+dr/2][c+dc/2]=='.')add(r,c,nr,nc)
                }
                'n'->{
                    val jumps=listOf(Triple(-2,-1,-1 to 0),Triple(-2,1,-1 to 0),Triple(2,-1,1 to 0),Triple(2,1,1 to 0),Triple(-1,-2,0 to -1),Triple(1,-2,0 to -1),Triple(-1,2,0 to 1),Triple(1,2,0 to 1))
                    for((dr,dc,leg) in jumps){val nr=r+dr;val nc=c+dc;if(inside(nr,nc)&&board[r+leg.first][c+leg.second]=='.')add(r,c,nr,nc)}
                }
                'r','c'->for((dr,dc) in listOf(-1 to 0,1 to 0,0 to -1,0 to 1)){
                    var rr=r+dr;var cc=c+dc;var screens=0
                    while(inside(rr,cc)){
                        val target=board[rr][cc]
                        if(ch.lowercaseChar()=='r'){
                            if(target=='.')add(r,c,rr,cc) else {if(side(target)==-s)add(r,c,rr,cc);break}
                        }else{
                            if(screens==0){if(target=='.')add(r,c,rr,cc)else screens=1}
                            else if(target!='.'){if(side(target)==-s)add(r,c,rr,cc);break}
                        }
                        rr+=dr;cc+=dc
                    }
                }
                'p'->{
                    val f=if(s==1)-1 else 1
                    if(inside(r+f,c))add(r,c,r+f,c)
                    val crossed=if(s==1)r<=4 else r>=5
                    if(crossed){if(c>0)add(r,c,r,c-1);if(c<8)add(r,c,r,c+1)}
                }
            }
        }
        return out
    }
    private fun inCheck(s:Int):Boolean{
        val king=if(s==1)'K' else 'k';var kr=-1;var kc=-1
        for(r in 0..9)for(c in 0..8)if(board[r][c]==king){kr=r;kc=c}
        if(kr<0)return true
        return pseudo(-s).any{it.tr==kr&&it.tc==kc}
    }
    private fun legal(s:Int):List<Move> = pseudo(s).filter{m->
        if(board[m.tr][m.tc].lowercaseChar()=='k')return@filter false
        val moving=board[m.fr][m.fc];val old=board[m.tr][m.tc]
        board[m.tr][m.tc]=moving;board[m.fr][m.fc]='.'
        val safe=!inCheck(s)
        board[m.fr][m.fc]=moving;board[m.tr][m.tc]=old
        safe
    }

    private fun makeMove(m:Move){
        if(gameOver)return
        save()
        val captured=board[m.tr][m.tc];board[m.tr][m.tc]=board[m.fr][m.fc];board[m.fr][m.fc]='.'
        turn=-turn;selectedR=-1;selectedC=-1;targets=emptyList()
        val check=inCheck(turn);val noMoves=legal(turn).isEmpty()
        when{
            noMoves&&check->{gameOver=true;status=if(turn==1)"将死！黑方胜利" else "将死！红方胜利"}
            noMoves->{gameOver=true;status=if(turn==1)"困毙！黑方胜利" else "困毙！红方胜利"}
            captured!='.'->status="吃子成功 · "+if(turn==1)"红方走棋" else "黑方走棋"
            check->status="将军！"+if(turn==1)"红方应将" else "黑方应将"
            else->status=if(turn==1)"红方走棋" else "黑方走棋"
        }
        invalidate()
        if(!gameOver&&vsAi&&turn==-1)scheduleAi()
    }
    private fun value(ch:Char)=when(ch.lowercaseChar()){'k'->10000;'r'->900;'c'->450;'n'->420;'b','a'->200;'p'->100;else->0}
    private fun scheduleAi(){
        if(aiThinking||gameOver||!vsAi||turn!=-1)return
        aiThinking=true;status="电脑思考中…";invalidate()
        handler.postDelayed({aiThinking=false;if(!gameOver&&vsAi&&turn==-1)performAi()},if(difficulty==0)350L else 650L)
    }
    private fun performAi(){
        val moves=legal(-1)
        if(moves.isEmpty()){gameOver=true;status="电脑无棋可走 · 红方胜利";invalidate();return}
        val scored=moves.map{m->
            val moving=board[m.fr][m.fc];val captured=board[m.tr][m.tc]
            val old=captured;board[m.tr][m.tc]=moving;board[m.fr][m.fc]='.'
            val check=inCheck(1)
            board[m.fr][m.fc]=moving;board[m.tr][m.tc]=old
            var score=(if(captured=='.')0 else value(captured)*10-value(moving))+(4-abs(4-m.tc))*3+(if(moving.lowercaseChar()=='p')m.tr*2 else 0)+(if(check)180 else 0)
            if(difficulty==0)score+=Random.nextInt(-220,221) else if(difficulty==1)score+=Random.nextInt(-65,66)
            m to score
        }
        val chosen=when(difficulty){0->scored.random().first;1->scored.sortedByDescending{it.second}.take((scored.size*.45f).toInt().coerceAtLeast(1)).random().first;else->scored.maxByOrNull{it.second}!!.first}
        makeMove(chosen)
    }
    private fun choose(r:Int,c:Int){
        if(gameOver||aiThinking||(vsAi&&turn==-1))return
        val ch=board[r][c]
        if(selectedR<0){if(side(ch)==turn){selectedR=r;selectedC=c;targets=legal(turn).filter{it.fr==r&&it.fc==c}};invalidate();return}
        if(selectedR==r&&selectedC==c){selectedR=-1;selectedC=-1;targets=emptyList();invalidate();return}
        if(side(ch)==turn){selectedR=r;selectedC=c;targets=legal(turn).filter{it.fr==r&&it.fc==c};invalidate();return}
        val m=targets.firstOrNull{it.tr==r&&it.tc==c}
        if(m!=null)makeMove(m)else{selectedR=-1;selectedC=-1;targets=emptyList();status="此步不符合象棋规则";invalidate()}
    }

    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas);canvas.drawColor(Color.rgb(10,10,10))
        val w=width.toFloat();val h=height.toFloat();val landscape=w>h
        paint.style=Paint.Style.FILL;paint.color=Color.rgb(195,195,195);paint.textAlign=Paint.Align.CENTER
        paint.typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD)
        paint.textSize=(min(w,h)*.058f).coerceIn(21f,34f)
        canvas.drawText("中 国 象 棋",if(landscape)w*.42f else w/2,30f*density+paint.textSize,paint)
        paint.color=Color.GRAY;paint.textSize=(min(w,h)*.023f).coerceIn(10f,14f);paint.typeface=android.graphics.Typeface.DEFAULT
        val mode=if(vsAi)"人机 · "+listOf("简单","普通","困难")[difficulty] else "双人对弈"
        canvas.drawText(mode+"  |  "+status,if(landscape)w*.42f else w/2,67f*density,paint)

        val panel=if(landscape)148f*density else 0f
        val avail=w-panel-28f*density;val topReserve=82f*density;val bottom=if(landscape)8f*density else 88f*density
        cell=min(avail/8f,(h-topReserve-bottom)/9.35f).coerceAtLeast(8f*density)
        river=cell*.35f
        val bw=cell*8f;val bh=cell*9f+river
        left=if(landscape)maxOf(12f*density,(avail-bw)/2f)else(w-bw)/2f
        top=topReserve+((h-topReserve-bottom)-bh)/2f
        paint.color=Color.rgb(30,30,30)
        canvas.drawRoundRect(RectF(left-cell*.42f,top-cell*.42f,left+bw+cell*.42f,top+bh+cell*.42f),8f*density,8f*density,paint)
        paint.color=Color.rgb(165,165,165);paint.style=Paint.Style.STROKE;paint.strokeWidth=1.35f*density
        for(c in 0..8){val x=left+c*cell;canvas.drawLine(x,top,x,y(4),paint);canvas.drawLine(x,y(5),x,y(9),paint)}
        for(r in 0..9)canvas.drawLine(left,y(r),left+bw,y(r),paint)
        for(base in listOf(0,7)){
            canvas.drawLine(left+3*cell,y(base),left+5*cell,y(base+2),paint)
            canvas.drawLine(left+5*cell,y(base),left+3*cell,y(base+2),paint)
        }
        paint.style=Paint.Style.FILL;paint.color=Color.rgb(190,190,190)
        paint.textSize=(cell*.34f).coerceAtLeast(10f*density);paint.typeface=android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD)
        canvas.drawText("楚 河                         汉 界",left+bw/2,y(4)+river*.78f,paint)

        val dest=targets.map{it.tr to it.tc}.toSet()
        for(r in 0..9)for(c in 0..8){
            val x=left+c*cell;val yy=y(r);hits[r][c].set(x-cell*.48f,yy-cell*.48f,x+cell*.48f,yy+cell*.48f)
            if(selectedR==r&&selectedC==c){paint.color=0x667A7A7A;canvas.drawCircle(x,yy,cell*.46f,paint)}
            if((r to c) in dest){paint.color=if(board[r][c]=='.')Color.rgb(100,180,125)else Color.rgb(205,105,85);paint.alpha=185;canvas.drawCircle(x,yy,cell*(if(board[r][c]=='.').105f else .43f),paint);paint.alpha=255}
            if(board[r][c]!='.')drawPiece(canvas,x,yy,board[r][c])
        }
        buttons.clear()
        if(landscape){
            val bx=w-panel+8f*density;drawButton(canvas,"undo","悔棋",bx,h*.34f,panel-20f*density,38f*density)
            drawButton(canvas,"new","新局",bx,h*.34f+48f*density,panel-20f*density,38f*density)
            drawButton(canvas,"settings","设置",bx,h*.34f+96f*density,panel-20f*density,38f*density)
            drawButton(canvas,"back","返回",bx,h*.34f+144f*density,panel-20f*density,38f*density)
        }else{
            val ids=listOf("undo" to "悔棋","new" to "新局","settings" to "设置","back" to "返回")
            val gap=7f*density;val bwBtn=(w-32f*density-gap*3)/4f;var x=16f*density;val yy=h-52f*density
            for((id,label) in ids){drawButton(canvas,id,label,x,yy,bwBtn,38f*density);x+=bwBtn+gap}
            paint.color=Color.LTGRAY;paint.textSize=(min(w,h)*.022f).coerceIn(9f,13f);paint.typeface=android.graphics.Typeface.DEFAULT
            canvas.drawText(if(gameOver)"对局结束 · 点击新局再玩" else if(aiThinking)"电脑正在思考…" else "点击棋子，再点击绿色可走位置",w/2,h-62f*density,paint)
        }
        if(settingsOpen)drawSettings(canvas,w,h)
        if(gameOver){paint.color=0x99000000.toInt();canvas.drawRect(0f,0f,w,h,paint);paint.color=Color.LTGRAY;paint.textSize=27f*density;paint.typeface=android.graphics.Typeface.DEFAULT_BOLD;canvas.drawText(status,w/2,h/2,paint);paint.textSize=14f*density;canvas.drawText("点击新局重新开始",w/2,h/2+30f*density,paint)}
    }

    private fun drawPiece(canvas:Canvas,x:Float,y:Float,ch:Char){
        val red=ch.isUpperCase();val radius=cell*.405f
        paint.color=if(red)Color.rgb(205,205,205)else Color.rgb(35,35,35);canvas.drawCircle(x,y,radius,paint)
        paint.color=if(red)Color.rgb(35,35,35)else Color.rgb(200,200,200);paint.style=Paint.Style.STROKE;paint.strokeWidth=1.7f*density
        canvas.drawCircle(x,y,radius,paint);canvas.drawCircle(x,y,radius*.82f,paint);paint.style=Paint.Style.FILL
        paint.color=if(red)Color.rgb(20,20,20)else Color.rgb(225,225,225);paint.typeface=android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD)
        paint.textAlign=Paint.Align.CENTER;paint.textSize=(cell*.48f).coerceAtLeast(10f*density)
        val label=when(ch.lowercaseChar()){'k'->if(red)"帅"else"将";'a'->if(red)"仕"else"士";'b'->if(red)"相"else"象";'n'->"马";'r'->"车";'c'->"炮";'p'->if(red)"兵"else"卒";else->"?"}
        canvas.drawText(label,x,y+paint.textSize*.34f,paint)
    }
    private fun drawButton(canvas:Canvas,id:String,label:String,x:Float,y:Float,w:Float,h:Float){
        val rect=RectF(x,y,x+w,y+h);buttons[id]=rect
        paint.color=Color.rgb(24,24,24);canvas.drawRoundRect(rect,7f*density,7f*density,paint)
        paint.color=Color.rgb(150,150,150);paint.style=Paint.Style.STROKE;paint.strokeWidth=1.2f*density;canvas.drawRoundRect(rect,7f*density,7f*density,paint);paint.style=Paint.Style.FILL
        paint.color=Color.rgb(205,205,205);paint.textSize=14f*density;paint.typeface=android.graphics.Typeface.DEFAULT_BOLD;paint.textAlign=Paint.Align.CENTER
        canvas.drawText(label,rect.centerX(),rect.centerY()+5f*density,paint)
    }
    private fun drawSettings(canvas:Canvas,w:Float,h:Float){
        paint.color=0xE8000000.toInt();canvas.drawRect(0f,0f,w,h,paint)
        val box=RectF(w*.08f,h*.18f,w*.92f,h*.82f);paint.color=Color.rgb(27,27,27);canvas.drawRoundRect(box,12f*density,12f*density,paint)
        paint.color=Color.LTGRAY;paint.textSize=20f*density;paint.typeface=android.graphics.Typeface.DEFAULT_BOLD;canvas.drawText("象棋设置",w/2,box.top+36f*density,paint)
        val labels=listOf(if(vsAi)"对战方式：人机（点击切换）"else"对战方式：双人（点击切换）","难度："+listOf("简单","普通","困难")[difficulty]+"（点击切换）","关闭设置")
        val ids=listOf("toggle_ai","difficulty","close")
        labels.forEachIndexed{i,label->
            val rect=RectF(box.left+18f*density,box.top+52f*density+i*46f*density,box.right-18f*density,box.top+88f*density+i*46f*density);buttons[ids[i]]=rect
            paint.color=Color.rgb(20,20,20);canvas.drawRoundRect(rect,7f*density,7f*density,paint)
            paint.color=Color.LTGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=1f*density;canvas.drawRoundRect(rect,7f*density,7f*density,paint);paint.style=Paint.Style.FILL
            paint.textSize=14f*density;paint.typeface=android.graphics.Typeface.DEFAULT;canvas.drawText(label,rect.centerX(),rect.centerY()+5f*density,paint)
        }
    }
    override fun onTouchEvent(event:MotionEvent):Boolean{
        if(event.action!=MotionEvent.ACTION_UP)return true
        val x=event.x;val yy=event.y
        if(settingsOpen){
            when{
                buttons["toggle_ai"]?.contains(x,yy)==true->{vsAi=!vsAi;prefs.edit().putBoolean("vs_ai",vsAi).apply();resetGame()}
                buttons["difficulty"]?.contains(x,yy)==true->{difficulty=(difficulty+1)%3;prefs.edit().putInt("difficulty",difficulty).apply();invalidate()}
                else->{settingsOpen=false;invalidate()}
            };return true
        }
        if(buttons["undo"]?.contains(x,yy)==true){undo();return true}
        if(buttons["new"]?.contains(x,yy)==true){resetGame();return true}
        if(buttons["settings"]?.contains(x,yy)==true){settingsOpen=true;invalidate();return true}
        if(buttons["back"]?.contains(x,yy)==true){handler.removeCallbacksAndMessages(null);onBack();return true}
        if(gameOver||aiThinking||(vsAi&&turn==-1))return true
        for(r in 0..9)for(c in 0..8)if(hits[r][c].contains(x,yy)){choose(r,c);return true}
        return true
    }
    override fun onDetachedFromWindow(){handler.removeCallbacksAndMessages(null);super.onDetachedFromWindow()}
}
