package com.tmrmn.skippy

import org.junit.Assert.assertEquals
import org.junit.Test

class TapsTest {
    private val up=1
    private val down=2
    private var now=0L
    private var due:Long?=null
    private var gap=200
    private var triple=true
    private val log=mutableListOf<String>()
    private val taps:Taps=Taps({ gap },{ triple },{ due=it },{ k,n -> repeat(n) { log+=if(k==up) "+" else "-" } },{ k,n -> log+=(if(k==up) "UP" else "DOWN")+if(n==3) "3" else "" })

    // Buttons as they move, and Android passing them on: presses 160 ms late, releases at once but never before their press.
    private var moved=0L
    private fun run(to:Long) {
        while(true) { val t=due?.takeIf { it<=to } ?: break; now=maxOf(now,t); due=null; taps.due(now) }
        now=maxOf(now,to)
    }
    private fun press(k:Int=up, held:Long=80, pause:Long=100) {
        run(moved+160)
        taps.down(k,moved)
        moved+=held
        run(maxOf(now,moved))
        taps.up(k,moved)
        moved+=pause
    }
    private fun expect(text:String) { run(moved+1000); assertEquals(text,log.joinToString("")); assertEquals(null,due) }

    @Test fun single() { press(); assertEquals(0,log.size); expect("+") }
    @Test fun double() { press(); press(); assertEquals(0,log.size); expect("UP") }
    @Test fun doubleDown() { press(down); press(down); expect("DOWN") }
    @Test fun slowestDouble() { press(held=200,pause=200); press(held=200); expect("UP") }
    @Test fun triple() { press(); press(); press(); assertEquals("UP3",log.joinToString("")); assertEquals(null,due); expect("UP3") }
    @Test fun quadruple() { repeat(4) { press() }; expect("UP3+") }
    @Test fun twoDoubles() { press(); press(pause=210); press(); press(); expect("UPUP") }
    @Test fun slowPresses() { press(pause=210); press(); expect("++") }
    @Test fun longPresses() { press(held=210); press(held=210); expect("++") }
    // The second press is held too long.
    @Test fun tapThenHold() { press(); press(held=210); expect("++") }
    // Steps at 370, 420, 470 and 520 ms.
    @Test fun hold() { press(held=530); expect("++++") }
    // The third press is held: all three step at 370 ms, one more at 420 ms.
    @Test fun tripleHeld() { press(); press(); press(held=460); expect("++++") }
    @Test fun otherButton() { press(); press(down); expect("+-") }
    @Test fun doubleThenOther() { press(); press(); press(down); expect("UP-") }
    @Test fun bothHeld() { taps.down(up,0); taps.down(down,50); taps.up(up,100); taps.up(down,150); moved=150; expect("+-") }
    @Test fun widerGap() { gap=300; press(pause=290); press(pause=310); press(); expect("UP+") }
    @Test fun atOnce() { triple=false; press(); press(); assertEquals("UP",log.joinToString("")); assertEquals(null,due); press(); expect("UP+") }
    @Test fun atOnceTwice() { triple=false; repeat(4) { press() }; expect("UPUP") }
    @Test fun atOnceOthers() { triple=false; press(); press(held=210); expect("++") }
    @Test fun flushed() { press(); press(); taps.flush(); expect("++") }
}
