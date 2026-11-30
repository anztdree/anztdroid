package com.anztdree.anztdroid.core.proactive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactIdentityTest {
    private val pkg = "com.chat"
    private fun id(key: String, title: String, s: ContactIdStrategy) = ContactIdentity.of(pkg, key, title, s)!!.id

    @Test fun defaultLooksAtTheConversationNameOnly() {
        assertEquals(ContactIdStrategy.Title, LearnTuning.CONTACT_ID)
        val ids = (512..521).map { ContactIdentity.of(pkg, "0|com.chat|$it|null|10234", "三年2班家长群(${it - 500}条新消息)")!!.id }
        assertEquals(1, ids.toSet().size)
        assertTrue(ids.first().startsWith("t"))
        assertNotEquals(ids.first(), ContactIdentity.of(pkg, "0|com.chat|512|null|10234", "三年3班家长群")!!.id)
        assertNotEquals(ids.first(), ContactIdentity.of("com.other", "0|com.chat|512|null|10234", "三年2班家长群")!!.id)
    }

    @Test fun aStoredNameGivesTheSameIdentityAsTheLiveTitle() {
        for (title in listOf("三年2班家长群", "三年2班家长群(12条新消息)", "三年2班家长群（99+条新消息）", "  Alice\u0000  Bob  ", "很长的群名".repeat(30), "x".repeat(300) + "(3条新消息)")) {
            val live = ContactIdentity.of(pkg, "k1", title)!!
            val stored = ContactIdentity.conversationName(title)
            assertTrue(title, stored.length <= LearnTuning.CONTACT_NAME_MAX)
            assertEquals(title, live.id, ContactIdentity.ofStored(pkg, stored))
            assertEquals(title, live.id, ContactIdentity.ofStored(pkg, live.name!!))
        }
        assertNull(ContactIdentity.ofStored(pkg, "Alice", ContactIdStrategy.KeyAndTitle))
    }

    @Test fun aTrailingBracketedNumberDoesNotSplitTheConversation() {
        val s = ContactIdStrategy.Title
        val ids = listOf("周末爬山群（1,234）", "周末爬山群（1,236）", "周末爬山群 (987)", "周末爬山群(99+)", "周末爬山群").map { id("k", it, s) }
        assertEquals(1, ids.toSet().size)
        assertEquals("周末爬山群（1,234）", ContactIdentity.displayName("周末爬山群（1,234）"))
        val long = "群".repeat(LearnTuning.CONTACT_NAME_MAX - 4)
        assertEquals(id("k", long, s), id("k", "$long（1,234）", s))
        assertEquals(id("k", long, s), id("k", "$long（1,301）", s))
        val longer = "群".repeat(LearnTuning.CONTACT_NAME_MAX + 10)
        assertEquals(id("k", longer, s), id("k", "$longer（7）", s))
        assertEquals(ids.first(), ContactIdentity.ofStored(pkg, "周末爬山群（1,236）"))
        for (title in listOf("周末爬山群(第3期)", "(3)周末爬山群", "周末爬山群(3)二队")) assertNotEquals(title, ids.first(), id("k", title, s))
        assertNull(ContactIdentity.of(pkg, "k", "(12)", s))
    }

    @Test fun theOldKeyAndTitleIdsAreStillComputedTheSameWay() {
        val old = ContactIdStrategy.KeyAndTitle
        assertEquals("b" + NoticeDedup.idOf("contact\u0000com.chat\u0000k1\n" + TopicPool.normalize("三年2班家长群")), id("k1", "三年2班家长群(2条新消息)", old))
        assertNotEquals(id("k1", "三年2班家长群", old), id("k1", "三年2班家长群(99+条新消息)", old))
        assertNotEquals(id("k1", "Alice", old), id("k2", "Alice", old))
    }

    @Test fun keyStrategyIgnoresTheTitle() {
        val s = ContactIdStrategy.Key
        assertEquals(id("k1", "Alice", s), id("k1", "Alice 🌸", s))
        assertEquals("Alice 🌸", ContactIdentity.of(pkg, "k1", "Alice 🌸", s)!!.name)
        assertNotEquals(id("k1", "妈妈", s), id("k2", "妈妈", s))
        assertNull(ContactIdentity.of(pkg, "k1", "  ", s)!!.name)
    }

    @Test fun titleStrategyIgnoresTheKey() {
        val s = ContactIdStrategy.Title
        assertEquals(id("k1", "Alice", s), id("k2", "ａｌｉｃｅ ", s))
        assertNotEquals(id("k1", "Alice", s), id("k1", "Bob", s))
        assertNull(ContactIdentity.of(pkg, "k1", " ", s))
    }

    @Test fun keyAndTitleNeedsBoth() {
        val s = ContactIdStrategy.KeyAndTitle
        assertEquals(id("k1", "Alice", s), id("k1", "Alice", s))
        assertNotEquals(id("k1", "Alice", s), id("k1", "Bob", s))
        assertNotEquals(id("k1", "Alice", s), id("k2", "Alice", s))
        assertNull(ContactIdentity.of(pkg, "k1", "", s))
    }

    @Test fun idsAreHashesPrefixedByStrategyAndScopedToTheApp() {
        val ids = ContactIdStrategy.entries.map { id("k1", "Alice", it) }
        assertEquals(3, ids.toSet().size)
        ids.forEach { assertFalse(it.contains("Alice") || it.contains("k1")) }
        assertTrue(ids[0].startsWith("k") && ids[1].startsWith("t") && ids[2].startsWith("b"))
        assertNotEquals(id("k1", "Alice", ContactIdStrategy.Title), ContactIdentity.of("com.other", "k1", "Alice", ContactIdStrategy.Title)!!.id)
    }

    @Test fun displayNameIsCleanedCappedAndFiltered() {
        assertEquals("Alice Bob", ContactIdentity.displayName(" Alice\u0000‮  Bob "))
        assertEquals(LearnTuning.CONTACT_NAME_MAX, ContactIdentity.displayName("x".repeat(100))!!.length)
        assertNull(ContactIdentity.displayName(" "))
        assertNull(ContactIdentity.displayName("验证码 482913"))
        assertNull(ContactIdentity.displayName("登录码 4829"))
    }

    @Test fun displayNameIsNotAPhoneNumberAnOrderNumberOrAUrl() {
        assertNull(ContactIdentity.displayName("13812345678"))
        assertNull(ContactIdentity.displayName("+86 138-1234-5678".replace("-", "")))
        assertNull(ContactIdentity.displayName("１３８１２３４５６７８")) // 全角数字也一样
        assertNull(ContactIdentity.displayName("订单 2026111012345 已发货"))
        assertNull(ContactIdentity.displayName("领券 example.com/x"))
        assertNull(ContactIdentity.displayName("https://t.cn/abc"))
        assertEquals("10086", ContactIdentity.displayName("10086"))
        assertEquals("三年2班家长群", ContactIdentity.displayName("三年2班家长群"))
        assertEquals("Node.js 交流", ContactIdentity.displayName("Node.js 交流"))
        val id = ContactIdentity.of(pkg, "k1", "13812345678", ContactIdStrategy.KeyAndTitle)!!
        assertNull(id.name)
    }

    @Test fun unreadCountSuffixIsNotPartOfTheIdentityOrTheName() {
        val s = ContactIdStrategy.KeyAndTitle
        val base = ContactIdentity.of(pkg, "k1", "三年2班家长群", s)!!
        for (title in listOf("三年2班家长群(2条新消息)", "三年2班家长群 (12条新消息)", "三年2班家长群（3条新消息）", "三年2班家长群(99条以上新消息)")) {
            val v = ContactIdentity.of(pkg, "k1", title, s)!!
            assertEquals(title, base.id, v.id)
            assertEquals(title, "三年2班家长群", v.name)
        }
        for (title in listOf("三年2班家长群(99+条新消息)", "三年2班家长群（99+ 条新消息）")) {
            assertEquals(title, id("k1", "三年2班家长群", ContactIdStrategy.Title), id("k7", title, ContactIdStrategy.Title))
            assertEquals(title, "三年2班家长群", ContactIdentity.displayName(title))
        }
        assertEquals(id("k9", "Alice", ContactIdStrategy.Title), id("k1", "Alice(5条新消息)", ContactIdStrategy.Title))
        for (title in listOf("项目群(2)", "(2条新消息)通知", "读书会(第3期)", "3条新消息")) {
            assertNotEquals(title, base.id, ContactIdentity.of(pkg, "k1", title, s)!!.id)
            assertEquals(title, ContactIdentity.displayName(title))
        }
        assertNull(ContactIdentity.displayName("(2条新消息)"))
        assertNull(ContactIdentity.of(pkg, "k1", "(2条新消息)", s))
    }
}
