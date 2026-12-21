package top.qwind.mykei.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SidebarMetricsTest {
    @Test
    void formatsBytesForSidebar() {
        assertEquals("0 B", KeiSidebarCollector.formatBytes(0));
        assertEquals("512 B", KeiSidebarCollector.formatBytes(512));
        assertEquals("1.0 KB", KeiSidebarCollector.formatBytes(1024));
        assertEquals("1.5 KB", KeiSidebarCollector.formatBytes(1536));
        assertEquals("2.0 MB", KeiSidebarCollector.formatBytes(2L * 1024 * 1024));
        assertEquals("3.5 GB", KeiSidebarCollector.formatBytes((long) (3.5 * 1024 * 1024 * 1024)));
    }

    @Test
    void convertsAverageTickTimeToTps() {
        assertEquals(20.0, KeiSidebarCollector.tpsFromAverageTickMs(50.0f), 1e-6);
        assertEquals(10.0, KeiSidebarCollector.tpsFromAverageTickMs(100.0f), 1e-6);
        assertEquals(20.0, KeiSidebarCollector.tpsFromAverageTickMs(10.0f), 1e-6);
        assertEquals(20.0, KeiSidebarCollector.tpsFromAverageTickMs(0.0f), 1e-6);
    }
}
