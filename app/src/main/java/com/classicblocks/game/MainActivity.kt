package com.classicblocks.game
import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
class MainActivity:Activity(){
 private var currentGame:String?=null
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);window.statusBarColor=android.graphics.Color.BLACK;window.navigationBarColor=android.graphics.Color.BLACK;showSelect()}
 private fun showSelect(){currentGame=null;setContentView(GameSelectView(this){game->when(game){
  "tetris"->{currentGame="tetris";setContentView(TetrisView(this))}
  "gomoku"->{currentGame="gomoku";setContentView(GomokuView(this){showSelect()})}
  "snake"->{currentGame="snake";setContentView(SnakeView(this){showSelect()})}
  "2048"->{currentGame="2048";setContentView(Game2048View(this){showSelect()})}
  "army"->{currentGame="army";setContentView(ArmyChessView(this){showSelect()})}
  "xiangqi"->{currentGame="xiangqi";setContentView(XiangqiView(this){showSelect()})}
  "blockpuzzle"->{currentGame="blockpuzzle";setContentView(BlockPuzzleModeView(this,{mode->when(mode){"classic"->setContentView(BlockPuzzleView(this,"classic","hard"){showSelect()});"level"->setContentView(BlockPuzzleLevelView(this){showSelect()});else->setContentView(BlockPuzzleView(this,mode,"hard"){showSelect()})}},{showSelect()}))}
  "platformer"->{currentGame="platformer";setContentView(PlatformAdventureView(this){showSelect()})}
  "doudizhu"->{currentGame="doudizhu";setContentView(DouDiZhuView(this){showSelect()})}
  "mahjong"->{currentGame="mahjong";setContentView(MahjongView(this){showSelect()})}
  "watchtower"->{currentGame="watchtower";setContentView(WatchtowerDefenseView(this){showSelect()})}
 }})}
 override fun onBackPressed(){if(currentGame!=null)showSelect()else super.onBackPressed()}
 override fun onPause(){contentRoot()?.let{when(it){is TetrisView->it.pauseForLifecycle();is SnakeView->it.pauseForLifecycle()}};super.onPause()}
 override fun onResume(){super.onResume();contentRoot()?.let{when(it){is TetrisView->it.resumeForLifecycle();is SnakeView->it.resumeForLifecycle()}}}
 private fun contentRoot():View?=(window.decorView.findViewById<View>(android.R.id.content) as? ViewGroup)?.getChildAt(0)
}