package com.ac.homealone

/** Keep even a quick tap visible to DOS programs that poll the keyboard. */
internal class DosInput {
    private data class Key(val id: Int, val down: Boolean, val character: Int)
    private val pending = ArrayDeque<Key>()
    private val nextFrame = LongArray(512)
    private var frame = 0L

    fun enqueue(id: Int, down: Boolean, character: Int) {
        if (id in nextFrame.indices) pending.addLast(Key(id, down, character))
    }

    val size: Int get() = pending.size

    fun clear() {
        pending.clear()
        nextFrame.fill(0)
    }

    fun advance(send: (Int, Boolean, Int) -> Unit) {
        frame++
        repeat(pending.size) {
            val key = pending.removeFirst()
            if (frame < nextFrame[key.id]) {
                pending.addLast(key)
            } else {
                send(key.id, key.down, key.character)
                nextFrame[key.id] = frame + if (key.down) 3 else 1
            }
        }
    }
}
