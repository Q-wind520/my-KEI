package top.qwind.mykei.action;

import com.google.gson.JsonObject;

public interface ChatActions {
    JsonObject send(String message) throws Exception;
}
