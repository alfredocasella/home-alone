package com.ac.homealone

internal object DosNative {
    init {
        System.loadLibrary("home_dos")
    }

    external fun open(path: String, directory: String): Boolean
    external fun step(): Boolean
    external fun close()
    external fun fps(): Double
    external fun sampleRate(): Int
    external fun aspect(): Float
    external fun frameSize(): Int
    external fun copyFrame(output: IntArray)
    external fun copyAudio(output: ShortArray): Int
    external fun key(id: Int, down: Boolean, character: Int)
    external fun releaseKeys()
}
