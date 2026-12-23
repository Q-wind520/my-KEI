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

    private static String cellText(List<MarkdownRenderer.StyleSpan> spans) {
        StringBuilder sb = new StringBuilder();
        for (MarkdownRenderer.StyleSpan span : spans) {
            sb.append(span.text());
        }
        return sb.toString();
    }

    private static MarkdownRenderer.StyleSpan find(List<MarkdownRenderer.StyleSpan> spans, String needle) {
        return spans.stream().filter(s -> s.text().contains(needle)).findFirst().orElseThrow();
    }

    @Test
    void parsesInlineFormatting() {
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse("Hello **bold** and *italic* with `code` and ~~gone~~ and [docs](https://example.com)");
        assertEquals(1, blocks.size());
        MarkdownRenderer.Line line = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(0));
        List<MarkdownRenderer.StyleSpan> spans = line.spans();
        assertTrue(find(spans, "bold").bold());
        assertTrue(find(spans, "italic").italic());
        assertTrue(find(spans, "code").code());
        assertTrue(find(spans, "gone").strike());
        MarkdownRenderer.StyleSpan link = find(spans, "docs");
        assertTrue(link.underline());
        assertEquals(MarkdownRenderer.COLOR_LINK, link.color());
        assertTrue(text(line).contains("https://example.com"));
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
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse(md);
        assertEquals(7, blocks.size());
        MarkdownRenderer.Line h1 = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(0));
        MarkdownRenderer.Line h2 = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(1));
        MarkdownRenderer.Line bullet = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(2));
        MarkdownRenderer.Line ordered = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(3));
        MarkdownRenderer.Line quote = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(4));
        MarkdownRenderer.Line rule = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(5));
        assertEquals("Title", text(h1));
        assertTrue(h1.spans().get(0).bold());
        assertEquals(MarkdownRenderer.COLOR_H1, h1.spans().get(0).color());
        assertEquals(MarkdownRenderer.COLOR_H2, h2.spans().get(0).color());
        assertTrue(text(bullet).startsWith("• "));
        assertTrue(find(bullet.spans(), "item").bold());
        assertTrue(text(ordered).startsWith("2. "));
        assertTrue(text(quote).startsWith("│ "));
        assertTrue(quote.spans().get(1).italic());
        assertTrue(text(rule).length() >= 3);
        assertEquals(MarkdownRenderer.COLOR_MUTED, rule.spans().get(0).color());
        MarkdownRenderer.CodeBlock code = assertInstanceOf(MarkdownRenderer.CodeBlock.class, blocks.get(6));
        assertEquals("java", code.language());
        assertEquals("int x = 1;", code.code());
    }

    @Test
    void parsesFencedCodeBlockAsSingleRawBlock() {
        String md = "before\n\n```python\nprint('hi')\n  if True:\n\n    pass\n```\nafter";
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse(md);
        assertEquals(4, blocks.size());
        assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(0));
        assertTrue(((MarkdownRenderer.Line) blocks.get(1)).blank());
        MarkdownRenderer.CodeBlock code = assertInstanceOf(MarkdownRenderer.CodeBlock.class, blocks.get(2));
        assertEquals("python", code.language());
        assertEquals("print('hi')\n  if True:\n\n    pass", code.code());
        MarkdownRenderer.Line after = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(3));
        assertEquals("after", text(after));
    }

    @Test
    void handlesEmptyAndUnclosedCodeFences() {
        List<MarkdownRenderer.Block> empty = MarkdownRenderer.parse("```\n```");
        assertEquals(1, empty.size());
        MarkdownRenderer.CodeBlock emptyCode = assertInstanceOf(MarkdownRenderer.CodeBlock.class, empty.get(0));
        assertEquals("", emptyCode.language());
        assertEquals("", emptyCode.code());

        List<MarkdownRenderer.Block> unclosed = MarkdownRenderer.parse("```json\n{\"a\": 1}\nsecond");
        assertEquals(1, unclosed.size());
        MarkdownRenderer.CodeBlock unclosedCode = assertInstanceOf(MarkdownRenderer.CodeBlock.class, unclosed.get(0));
        assertEquals("json", unclosedCode.language());
        assertEquals("{\"a\": 1}\nsecond", unclosedCode.code());

        List<MarkdownRenderer.Block> escapedFence = MarkdownRenderer.parse("```\n```not-a-closing-fence?");
        MarkdownRenderer.CodeBlock escaped = assertInstanceOf(MarkdownRenderer.CodeBlock.class, escapedFence.get(0));
        assertEquals("```not-a-closing-fence?", escaped.code());
    }

    @Test
    void preservesPlainTextUnmatchedMarkersAndBlankLines() {
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse("plain text\n\nminecraft:iron_ingot and 2*3*4 and *unclosed");
        assertEquals(3, blocks.size());
        assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(0));
        assertTrue(((MarkdownRenderer.Line) blocks.get(1)).blank());
        MarkdownRenderer.Line last = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(2));
        assertTrue(text(last).contains("minecraft:iron_ingot"));
        assertTrue(text(last).contains("*unclosed"));
        assertTrue(MarkdownRenderer.parse("").isEmpty());
        assertTrue(MarkdownRenderer.parse(null).isEmpty());
    }

    @Test
    void parsesPipeTablesWithAlignmentAndInlineFormatting() {
        String md = """
                | 区域 | 内容 | 数量 |
                |:---|---:|:---:|
                | **王座厅** | `金块`台基 | 3 |
                | 红毯 | 10 块 |
                """;
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse(md);
        assertEquals(1, blocks.size());
        MarkdownRenderer.Table table = assertInstanceOf(MarkdownRenderer.Table.class, blocks.get(0));
        assertEquals(3, table.headers().size());
        assertEquals("区域", cellText(table.headers().get(0)));
        assertEquals(List.of(MarkdownRenderer.Alignment.LEFT, MarkdownRenderer.Alignment.RIGHT,
                MarkdownRenderer.Alignment.CENTER), table.alignments());
        assertEquals(2, table.rows().size());
        assertEquals(3, table.rows().get(1).size());
        assertEquals("", cellText(table.rows().get(1).get(2)));
        assertTrue(find(table.rows().get(0).get(0), "王座厅").bold());
        assertTrue(find(table.rows().get(0).get(1), "金块").code());
    }

    @Test
    void tablesStopAtBlankOrNonPipeLinesAndHandleEscapedPipes() {
        String md = """
                before

                | A \\| B | C |
                | --- | --- |
                | 1 | 2 |

                after
                a | b
                plain""";
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse(md);
        assertEquals(7, blocks.size());
        MarkdownRenderer.Table table = assertInstanceOf(MarkdownRenderer.Table.class, blocks.get(2));
        assertEquals("A | B", cellText(table.headers().get(0)));
        assertEquals(1, table.rows().size());
        assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(4));
        MarkdownRenderer.Line pipeParagraph = assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(5));
        assertTrue(text(pipeParagraph).contains("a | b"));
    }

    @Test
    void tablesStopAtOtherBlocksOrAnotherTable() {
        String md = """
                | A | B |
                |---|---|
                | 1 | 2 |
                ## H | 3
                > quote | 4
                - item | 5
                | C | D |
                |---|---|
                | 3 | 4 |""";
        List<MarkdownRenderer.Block> blocks = MarkdownRenderer.parse(md);
        assertEquals(5, blocks.size());
        assertInstanceOf(MarkdownRenderer.Table.class, blocks.get(0));
        assertEquals("H | 3", text(assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(1))));
        assertTrue(text(assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(2))).startsWith("│ "));
        assertTrue(text(assertInstanceOf(MarkdownRenderer.Line.class, blocks.get(3))).startsWith("• "));
        MarkdownRenderer.Table second = assertInstanceOf(MarkdownRenderer.Table.class, blocks.get(4));
        assertEquals("C", cellText(second.headers().get(0)));
    }

    @Test
    void handlesBackslashAndPipeEscapingInTableRows() {
        MarkdownRenderer.Table twoBackslashes = assertInstanceOf(MarkdownRenderer.Table.class,
                MarkdownRenderer.parse("| A \\\\| B | C |\n| --- | --- | --- |\n| 1 | 2 | 3 |").get(0));
        assertEquals(3, twoBackslashes.headers().size());
        assertEquals("A \\", cellText(twoBackslashes.headers().get(0)));
        assertEquals("B", cellText(twoBackslashes.headers().get(1)));

        MarkdownRenderer.Table oneBackslash = assertInstanceOf(MarkdownRenderer.Table.class,
                MarkdownRenderer.parse("| A \\| B | C |\n| --- | --- |\n| 1 | 2 |").get(0));
        assertEquals(2, oneBackslash.headers().size());
        assertEquals("A | B", cellText(oneBackslash.headers().get(0)));
        assertEquals("C", cellText(oneBackslash.headers().get(1)));

        MarkdownRenderer.Table trailing = assertInstanceOf(MarkdownRenderer.Table.class,
                MarkdownRenderer.parse("| A | B \\|\n| --- | --- |").get(0));
        assertEquals("B |", cellText(trailing.headers().get(1)));

        MarkdownRenderer.Table trailingEscapedBackslash = assertInstanceOf(MarkdownRenderer.Table.class,
                MarkdownRenderer.parse("| A | B \\\\|\n| --- | --- |\n| 1 | 2 |").get(0));
        assertEquals(2, trailingEscapedBackslash.headers().size());
        assertEquals("B \\", cellText(trailingEscapedBackslash.headers().get(1)));
    }
}
