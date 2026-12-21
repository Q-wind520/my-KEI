package top.qwind.mykei.web;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class WebSearchParserTest {
    private static final String HTML = """
            <html><body><ol id="b_results">
            <li class="b_algo"><h2><a href="https://example.com/iron" target="_blank">Iron &amp; Steel <strong>Guide</strong></a></h2>
              <div class="b_caption"><p class="b_lineclamp2">Learn about <b>iron</b> in Minecraft &lt;1.20&gt;.</p></div></li>
            <li class="b_algo extra"><h2><a href="https://example.com/diamond">Diamond &quot;Ore&quot;</a></h2>
              <p>Diamonds are   shiny.</p></li>
            <li class="b_algo"><h2><a href="https://example.com/empty"></a></h2></li>
            </ol></body></html>
            """;

    @Test
    void parsesBingResultsAndDecodesHtml() {
        List<SearchResult> results = WebSearchParser.parse(HTML, 5);
        assertEquals(2, results.size());
        SearchResult first = results.get(0);
        assertEquals("Iron & Steel Guide", first.title());
        assertEquals("https://example.com/iron", first.url());
        assertEquals("Learn about iron in Minecraft <1.20>.", first.snippet());
        SearchResult second = results.get(1);
        assertEquals("Diamond \"Ore\"", second.title());
        assertEquals("https://example.com/diamond", second.url());
        assertEquals("Diamonds are shiny.", second.snippet());
    }

    @Test
    void parsesBingRssAndDecodesCdata() {
        String rss = """
                <?xml version="1.0" encoding="utf-8" ?><rss version="2.0"><channel>
                <item><title>Monifactory &amp; Guide</title><link>https://example.com/a?b=1&amp;c=2</link>
                  <description><![CDATA[<b>Early</b> game guide]]></description></item>
                <item><title>Second</title><link>https://example.com/second</link></item>
                </channel></rss>
                """;
        List<SearchResult> results = WebSearchParser.parseAny(rss, 5);
        assertEquals(2, results.size());
        assertEquals("Monifactory & Guide", results.get(0).title());
        assertEquals("https://example.com/a?b=1&c=2", results.get(0).url());
        assertEquals("Early game guide", results.get(0).snippet());
        assertEquals("Second", results.get(1).title());
        assertEquals("", results.get(1).snippet());
        assertEquals(1, WebSearchParser.parseRss(rss, 1).size());
        assertTrue(WebSearchParser.parseRss(rss, 0).isEmpty());
        assertTrue(WebSearchParser.parseRss("", 5).isEmpty());
    }

    @Test
    void respectsLimitAndHandlesEmptyInput() {
        assertEquals(1, WebSearchParser.parse(HTML, 1).size());
        assertTrue(WebSearchParser.parse(HTML, 0).isEmpty());
        assertTrue(WebSearchParser.parse("", 5).isEmpty());
        assertTrue(WebSearchParser.parse(null, 5).isEmpty());
        assertTrue(WebSearchParser.parse("<html>no results here</html>", 5).isEmpty());
    }
}
