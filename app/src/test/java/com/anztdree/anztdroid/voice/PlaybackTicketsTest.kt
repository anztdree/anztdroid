package com.anztdree.anztdroid.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTicketsTest {

    @Test
    fun `新请求使旧请求失效`() {
        val tickets = PlaybackTickets()
        val first = tickets.begin()
        assertTrue(tickets.owns(first))
        val second = tickets.begin()
        assertFalse(tickets.owns(first))
        assertTrue(tickets.owns(second))
    }

    @Test
    fun `写文件完成时旧请求的回调被丢弃`() {
        val tickets = PlaybackTickets()
        val staleWrite = tickets.begin()
        val freshWrite = tickets.begin()
        assertFalse(tickets.owns(staleWrite))
        assertTrue(tickets.owns(freshWrite))
    }

    @Test
    fun `主动停下后旧播放器的回调被丢弃`() {
        val tickets = PlaybackTickets()
        val playing = tickets.begin()
        tickets.invalidate()
        assertFalse(tickets.owns(playing))
        val next = tickets.begin()
        assertTrue(tickets.owns(next))
    }

    @Test
    fun `同一代次内多次回调都算数`() {
        val tickets = PlaybackTickets()
        val ticket = tickets.begin()
        assertTrue(tickets.owns(ticket))
        assertTrue(tickets.owns(ticket))
    }
}
