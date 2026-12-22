package top.qwind.mykei.action;

import com.google.gson.JsonObject;

public interface InventoryActions {
    JsonObject select(int slot) throws Exception;

    JsonObject move(int fromSlot, int toSlot, int count) throws Exception;
}
