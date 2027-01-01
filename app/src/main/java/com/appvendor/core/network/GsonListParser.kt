package com.appvendor.core.network

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken

object GsonListParser {
    val gson = Gson()

    inline fun <reified T> parseList(element: JsonElement?, vararg preferredKeys: String): List<T> {
        if (element == null || element.isJsonNull) return emptyList()
        val listType = object : TypeToken<List<T>>() {}.type
        if (element.isJsonArray) {
            return gson.fromJson(element, listType) ?: emptyList()
        }
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            for (key in preferredKeys) {
                val child = obj.get(key)
                if (child != null && child.isJsonArray) {
                    return gson.fromJson(child, listType) ?: emptyList()
                }
            }
            // Fallback: pick the first JsonArray property if any
            for ((_, value) in obj.entrySet()) {
                if (value != null && value.isJsonArray) {
                    return gson.fromJson(value, listType) ?: emptyList()
                }
            }
        }
        return emptyList()
    }
}
