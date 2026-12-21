package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class MarkdownRendererTest {
    private static String text(MarkdownRenderer.Line line) {
        StringBuilder sb = new StringBuilder();
        for (MarkdownRenderer.StyleSpan span : line.spans()) {
            sb.append(span.text());
        }
        return sb.toString();
    }

    private static MarkdownRenderer.StyleSpan find(List<MarkdownRenderer.StyleSpan> spans, String needle) {
        return spans.stream().filter(s -> s.text().contains(needle)).findFirst().orElseThrow();
    }

    @Test
    void parsesInlineFormatting() {
        List<MarkdownRenderer.Line> lines = MarkdownRenderer.parse("Hello **bold** and *italic* with `code` and ~~gone~~ and [docs](https://example.com)");
        assertEquals(1, lines.size());
        List<MarkdownRenderer.StyleSpan> spans = lines.get(0).spans();
        assertTrue(find(spans, "bold").bold());
        assertTrue(find(spans, "italic").italic());
        assertTrue(find(spans, "code").code());
        assertTrue(find(spans, "gone").strike());
        MarkdownRenderer.StyleSpan link = find(spans, "docs");
        assertTrue(link.underline());
        assertEquals(MarkdownRenderer.COLOR_LINK, link.color());
        assertTrue(text(lines.get(0)).contains("https://example.com"));
    }

    @Test
    void parsesBlocksHeadingsListsQuotesAndCodeFences() {
        String md = """
                # Title
                ## Section
                - first **item**
                2. second item
                > quoted text
                ---
                ```java
                int x = 1;
                ```
                """;
        List<MarkdownRenderer.Line> lines = MarkdownRenderer.parse(md);
        assertEquals("Title", text(lines.get(0)));
        assertTrue(lines.get(0).spans().get(0).bold());
        assertEquals(MarkdownRenderer.COLOR_H1, lines.get(0).spans().get(0).color());
        assertEquals(MarkdownRenderer.COLOR_H2, lines.get(1).spans().get(0).color());
        assertTrue(text(lines.get(2)).startsWith("• "));
        assertTrue(find(lines.get(2).spans(), "item").bold());
        assertTrue(text(lines.get(3)).startsWith("2. "));
        assertTrue(text(lines.get(4)).startsWith("│ "));
        assertTrue(lines.get(4).spans().get(1).italic());
        assertTrue(text(lines.get(5)).length() >= 3);
        assertEquals(MarkdownRenderer.COLOR_MUTED, lines.get(5).spans().get(0).color());
        MarkdownRenderer.Line code = lines.get(6);
        assertTrue(code.spans().get(0).code());
        assertEquals("int x = 1;", text(code));
    }

    @Test
    void preservesPlainTextUnmatchedMarkersAndBlankLines() {
        List<MarkdownRenderer.Line> lines = MarkdownRenderer.parse("plain text\n\nminecraft:iron_ingot and 2*3*4 and *unclosed");
        assertEquals(3, lines.size());
        assertTrue(lines.get(1).blank());
        assertEquals("plain text", text(lines.get(0)));
        assertTrue(text(lines.get(2)).contains("minecraft:iron_ingot"));
        assertTrue(text(lines.get(2)).contains("*unclosed"));
        assertTrue(MarkdownRenderer.parse("").isEmpty());
        assertTrue(MarkdownRenderer.parse(null).isEmpty());
    }
}
