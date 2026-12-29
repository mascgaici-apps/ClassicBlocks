package com.classicblocks.game

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager

class MainActivity : Activity() {
    private lateinit var gameView: TetrisView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        gameView = TetrisView(this)
        setContentView(gameView)
    }
    override fun onPause() { gameView.pauseForLifecycle(); super.onPause() }
    override fun onResume() { super.onResume(); gameView.resumeForLifecycle() }
}
