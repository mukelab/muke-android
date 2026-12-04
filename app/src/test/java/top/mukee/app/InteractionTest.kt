package top.mukee.app

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class InteractionTest {
    @Test fun bookmarksKeepPostAndArticleIdsSeparateAndToggleWithoutDuplicates() {
        val post=payload("id" to JsonPrimitive(7),"content" to JsonPrimitive("动态"))
        val article=payload("id" to JsonPrimitive(7),"title" to JsonPrimitive("文章"))
        val saved=updateBookmarks(updateBookmarks(emptyList(),post,"post"),article,"article")
        assertEquals(2,saved.size)
        assertEquals("article",saved.first()["bookmark_kind"].text())
        val remaining=updateBookmarks(saved,post,"post")
        assertEquals(1,remaining.size)
        assertEquals("文章",remaining.single()["title"].text())
        assertTrue(updateBookmarks(remaining,article,"article").isEmpty())
    }
    @Test fun shareLinksUseTheWebsiteRoutesAndPreserveServerSubpath() {
        val item=payload("id" to JsonPrimitive(42))
        assertEquals("https://example.com/blog/?post=42",contentUrl("https://example.com/blog",item,"post"))
        assertEquals("https://example.com/blog/article/42/",contentUrl("https://example.com/blog",item,"article"))
    }
    @Test fun timelineTimeHandlesBoundariesAndServerClockSkew() {
        val now=Instant.parse("2026-12-02T12:00:00Z")
        assertEquals("刚刚",relativeTime("2026-12-02T12:01:00Z",now))
        assertEquals("刚刚",relativeTime("2026-12-02T11:59:01Z",now))
        assertEquals("1分钟",relativeTime("2026-12-02T11:59:00Z",now))
        assertEquals("1小时",relativeTime("2026-12-02T11:00:00Z",now))
        assertEquals("1天",relativeTime("2026-12-01T12:00:00Z",now))
        assertEquals("invalid",relativeTime("invalid",now))
    }
}
