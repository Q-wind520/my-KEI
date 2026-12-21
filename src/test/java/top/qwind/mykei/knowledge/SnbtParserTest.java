package top.qwind.mykei.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SnbtParserTest {
    @Test
    @SuppressWarnings("unchecked")
    void parsesCompoundsListsAndLenientSeparators() {
        String snbt = """
                {
                  filename: "genesis"
                  order_index: 0
                  size: 1.5d
                  count: 12b
                  enabled: true
                  title: "Hello \\"world\\""
                  description: [
                    "line one"
                    ""
                    "line two"
                  ]
                  nested: { id: "abc", values: [1, 2, 3] }
                }
                """;
        Object parsed = SnbtParser.parse(snbt);
        assertTrue(parsed instanceof Map);
        Map<String, Object> root = (Map<String, Object>) parsed;
        assertEquals("genesis", root.get("filename"));
        assertEquals(0L, root.get("order_index"));
        assertEquals(1.5d, ((Number) root.get("size")).doubleValue(), 1e-9);
        assertEquals(12L, ((Number) root.get("count")).longValue());
        assertEquals(Boolean.TRUE, root.get("enabled"));
        assertEquals("Hello \"world\"", root.get("title"));
        assertEquals(List.of("line one", "", "line two"), root.get("description"));
        Map<String, Object> nested = (Map<String, Object>) root.get("nested");
        assertEquals("abc", nested.get("id"));
        assertEquals(List.of(1L, 2L, 3L), nested.get("values"));
    }

    @Test
    void parsesListsAndScalars() {
        assertEquals(List.of("a", "b"), SnbtParser.parse("[\"a\" \"b\"]"));
        assertEquals(Boolean.FALSE, SnbtParser.parse("false"));
        assertEquals(3L, SnbtParser.parse("3"));
        assertThrows(IllegalArgumentException.class, () -> SnbtParser.parse("{ broken: "));
        assertThrows(IllegalArgumentException.class, () -> SnbtParser.parse(""));
    }
}
