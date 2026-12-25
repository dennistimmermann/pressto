package com.tmrmn.pressto

// The timing of presses in ms, in one place.
object Timing {
    const val tap=200L     // held longer, a press is no tap
    const val gap=200      // a next press later than this after a release starts anew; the default of a setting
    // Android passes volume buttons on this late, as it waits for the power button first (screenshots): 150 ms, measured 152–169.
    const val lag=170L
    const val long=400L    // held this long, a press is a long one; without lag, as releases come at once
    const val hold=400L    // a held button starts repeating, as Android's keys do
    const val repeat=50L   // and repeats this often
}

// Tells quick double and triple taps and long presses from every other way to press a volume button. Presses are held back until
// it's clear what they are; what the button has no use for is stepped, as often as Android would have. uses: whether a button
// has a double tap (2), triple tap (3) or long press (1). The most taps it can have count at once, so without a triple a double
// needs no wait, and with only a long press a single one neither. Judged by when the buttons moved, not by when Android says so
// (Timing.lag). Without Android classes and without a clock, so it can be tested: wait asks for due() at a time (instead of an
// earlier one), null for none. gap is Timing.gap as set.
class Taps(private val gap:()->Int, private val uses:(key:Int,times:Int)->Boolean, private val wait:(Long?)->Unit, private val step:(key:Int,times:Int)->Unit, private val tapped:(key:Int,times:Int)->Unit) {
    private var key=0
    private var count=0
    private var held=false
    // When the button last moved.
    private var moved=0L
    // No taps any more: presses step at once until a pause of gap.
    private var through=false

    fun down(k:Int, at:Long) {
        if(k!=key || !held && at-moved>gap()) due(at,true)
        key=k
        held=true
        moved=at
        count++
        if(!through) return wait(at+if(count==1 && uses(k,1)) Timing.long else Timing.tap+Timing.lag)

        pass()
        wait(at+Timing.hold)
    }

    // With both buttons down only the last one counts.
    fun up(k:Int, at:Long) {
        if(k!=key || !held) return
        // Long enough, but its release came before due.
        if(!through && count==1 && uses(k,1) && at-moved>=Timing.long) return long()
        if(!through && at-moved>Timing.tap) pass()
        held=false
        moved=at
        if(!through && count>=if(uses(k,3)) 3 else if(uses(k,2)) 2 else 1) return due(at,true)
        wait(at+gap()+Timing.lag)
    }

    // The time asked for has come: a button still down is held, else the presses are over (over: also with it down).
    fun due(now:Long, over:Boolean=false) {
        val k=key
        if(held && !over) {
            if(count==1 && !through && uses(k,1)) return long()

            pass()
            return wait(now+Timing.repeat)
        }
        val taps=if(through) 0 else count
        val released=!held
        reset()
        if(taps>1 && released && uses(k,taps)) tapped(k,taps) else if(taps>0) step(k,taps)
    }

    // Nothing more to wait for, not even the release. After a tap, holding still changes the volume.
    private fun long() {
        val k=key
        reset()
        tapped(k,1)
    }

    // Forgets the presses so far, stepping those still held back.
    fun flush() {
        if(!through && count>0) step(key,count)
        reset()
    }

    // The presses held back, or one more once they are through.
    private fun pass() {
        step(key,if(through) 1 else count)
        through=true
    }

    private fun reset() {
        key=0; count=0; held=false; through=false
        wait(null)
    }
}
