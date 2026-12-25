package dev.dran1kkk.wearmath;

import android.content.res.AssetManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

final class Tickets {
    static JSONArray load(AssetManager assets) throws IOException, JSONException {
        StringBuilder data = new StringBuilder();
        try (Reader in = new InputStreamReader(assets.open("tickets.json"), StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            int count;
            while ((count = in.read(buffer)) != -1) data.append(buffer, 0, count);
        }
        JSONArray tickets = new JSONArray(data.toString());
        if (tickets.length() == 0) throw new JSONException("Нет билетов");
        return tickets;
    }

    static int find(JSONArray items, String key, int number) {
        if (items != null) {
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null && item.optInt(key, -1) == number) return i;
            }
        }
        return -1;
    }
}
