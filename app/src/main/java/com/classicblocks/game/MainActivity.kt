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
 }})}
 override fun onBackPressed(){if(currentGame!=null)showSelect()else super.onBackPressed()}
 override fun onPause(){contentRoot()?.let{if(it is TetrisView)it.pauseForLifecycle()};super.onPause()}
 override fun onResume(){super.onResume();contentRoot()?.let{if(it is TetrisView)it.resumeForLifecycle()}}
 private fun contentRoot():View?=(window.decorView.findViewById<View>(android.R.id.content) as? ViewGroup)?.getChildAt(0)
}