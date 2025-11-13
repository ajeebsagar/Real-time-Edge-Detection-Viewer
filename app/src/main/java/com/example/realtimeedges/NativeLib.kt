package com.example.realtimeedges

import android.graphics.Bitmap

object NativeLib {
	init {
		System.loadLibrary("native-lib")
	}
	external fun processFrameBitmap(input: Bitmap, mode: Int): Bitmap?
}


