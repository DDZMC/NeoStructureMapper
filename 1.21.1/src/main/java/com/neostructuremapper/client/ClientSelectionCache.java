package com.neostructuremapper.client;

import com.neostructuremapper.data.DiagramDataCodec;
import com.neostructuremapper.data.SelectionDatabase;

public final class ClientSelectionCache {
    private static SelectionDatabase database = new SelectionDatabase();

    private ClientSelectionCache() {
    }

    public static SelectionDatabase database() {
        return database;
    }

    public static void update(String json) {
        try {
            database = DiagramDataCodec.databaseFromJson(json);
        } catch (RuntimeException ex) {
            database = new SelectionDatabase();
        }
    }
}
