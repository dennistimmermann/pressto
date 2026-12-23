package com.tmrmn.skippy

// The timing of presses in ms, in one place.
object Timing {
    const val tap=200L     // held longer, a press is no tap
    const val gap=200L     // a next press later than this after a release starts anew
    const val hold=250L    // from a hold's first volume step to its second, about Android's own pause
    const val repeat=50L   // between the steps after that, as Android repeats a held key
}

// Tells a quick double tap from every other way to press a volume button. Presses are held back until it's clear what they
// are: two quick taps are a double, everything else is stepped, as often as Android would have. Without Android classes and
// without a clock, so it can be tested: wait asks for due() after some ms (instead of an earlier wait), null for none.
class Taps(private val wait:(Long?)->Unit, private val step:(key:Int,times:Int)->Unit, private val double:(key:Int)->Unit) {
    private var key=0
    private var count=0
    private var held=false
    // No double any more: presses step at once until a pause of Timing.gap.
    private var through=false

    fun down(k:Int) {
        if(k!=key) flush()
        key=k
        held=true
        count++
        if(!through && count<3) return wait(Timing.tap)

        step(k,if(through) 1 else count)
        through=true
        wait(Timing.hold)
    }

    // With both buttons down only the last one counts.
    fun up(k:Int) {
        if(k!=key || !held) return
        held=false
        wait(Timing.gap)
    }

    fun due() {
        if(held) {
            step(key,if(through) 1 else count)
            wait(if(through) Timing.repeat else Timing.hold)
            through=true
        }
        else if(!through && count==2) key.let { reset(); double(it) }
        else flush()
    }

    // Ends the presses so far, stepping those still held back.
    fun flush() {
        val (k,n) = key to if(through) 0 else count
        reset()
        if(n>0) step(k,n)
    }

    private fun reset() {
        key=0; count=0; held=false; through=false
        wait(null)
    }
}
