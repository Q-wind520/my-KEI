package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class StorageProvidersTest {
    @Test
    void defaultRegistryHasExpectedProviderOrder() {
        PlayerStorageRegistry registry = PlayerStorageRegistry.defaults();
        assertEquals(List.of("curios", "sophisticatedbackpacks", "toolbelt", "item_handler"),
                registry.providerIds());
        assertEquals(4, registry.providers().size());
    }

    @Test
    void optionalProvidersReportUnavailableWhenModsAreAbsent() {
        assertFalse(new CuriosStorageProvider().available());
        assertFalse(new SophisticatedBackpacksStorageProvider().available());
        assertFalse(new ToolBeltStorageProvider().available());
        assertTrue(new GenericItemHandlerStorageProvider().available());
        assertEquals("curios", new CuriosStorageProvider().id());
        assertEquals("sophisticatedbackpacks", new SophisticatedBackpacksStorageProvider().id());
        assertEquals("toolbelt", new ToolBeltStorageProvider().id());
        assertEquals("item_handler", new GenericItemHandlerStorageProvider().id());
    }
}
