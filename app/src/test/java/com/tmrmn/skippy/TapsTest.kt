package com.tmrmn.skippy

import org.junit.Assert.assertEquals
import org.junit.Test

class TapsTest {
    private val up=1
    private val down=2
    private var now=0L
    private var at:Long?=null
    private val log=mutableListOf<String>()
    private val taps:Taps=Taps({ ms -> at=ms?.let { now+it } },{ k,n -> repeat(n) { log+=if(k==up) "+" else "-" } },{ k -> log+=if(k==up) "UP" else "DOWN" })

    private fun pass(ms:Long) {
        val end=now+ms
        while(true) { val t=at?.takeIf { it<=end } ?: break; now=t; at=null; taps.due() }
        now=end
    }
    private fun press(k:Int=up, held:Long=80, pause:Long=100) { taps.down(k); pass(held); taps.up(k); pass(pause) }
    private fun expect(text:String) { pass(1000); assertEquals(text,log.joinToString("")); assertEquals(null,at) }

    @Test fun single() { press(); assertEquals(0,log.size); expect("+") }
    @Test fun double() { press(); press(); expect("UP") }
    @Test fun doubleDown() { press(down); press(down); expect("DOWN") }
    @Test fun triple() { press(); press(); press(); expect("+++") }
    @Test fun quadruple() { repeat(4) { press() }; expect("++++") }
    @Test fun twoDoubles() { press(); press(pause=300); press(); press(); expect("UPUP") }
    @Test fun slowPresses() { press(pause=300); press(); expect("++") }
    // Steps at 200, 450, 500, 550 and 600 ms.
    @Test fun hold() { press(held=620); expect("+++++") }
    @Test fun longPressTwice() { press(held=250); press(held=240); expect("++") }
    // Held past the tap limit, the second press is no tap.
    @Test fun tapThenHold() { press(); press(held=250); expect("++") }
    @Test fun tripleHeld() { press(); press(); press(held=320); expect("+++++") }
    @Test fun otherButton() { press(); press(down); expect("+-") }
    @Test fun bothHeld() { taps.down(up); pass(50); taps.down(down); pass(50); taps.up(up); pass(150); taps.up(down); expect("+-") }
    @Test fun flushed() { press(); press(); taps.flush(); expect("++") }
}
