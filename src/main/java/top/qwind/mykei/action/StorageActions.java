package top.qwind.mykei.action;

import com.google.gson.JsonObject;

public interface StorageActions {
    JsonObject list() throws Exception;

    JsonObject read(String storage, int offset, int limit) throws Exception;

    JsonObject take(String storage, int storageSlot, int playerSlot, int count) throws Exception;

    JsonObject put(String storage, int playerSlot, int storageSlot, int count) throws Exception;

    default JsonObject takeAll(String storage) throws Exception {
        throw new UnsupportedOperationException("Bulk storage take is not supported by this backend");
    }

    default JsonObject putAll(String storage, String itemId) throws Exception {
        throw new UnsupportedOperationException("Bulk storage put is not supported by this backend");
    }
}
