package com.example.miniconsole.diner;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Перевод текста Мяу OS. Весь интерфейс написан по-русски прямо в коде и обёрнут в {@code Tr.t("...")}: при русском языке
 * Minecraft строка возвращается как есть (быстрая ветка), при любом другом — ищется в словаре
 * {@code assets/pcbuildsim/ostr/en.json} (ключ — русский текст, значение — английский). Нет перевода — остаётся русский.
 * Язык берётся у клиента Minecraft; на выделенном сервере (нет клиентских классов) всегда русский.
 * Статические таблицы (массивы названий) переводятся один раз при загрузке класса, поэтому после смены языка нужен перезапуск игры.
 */
public final class Tr {
    private Tr() {
    }

    private static volatile Map<String, String> dict;
    private static String lastSel;
    private static boolean english;
    /** Для проверок: принудительный язык (null — по Minecraft). */
    public static Boolean forceEnglish;

    public static String t(String ru) {
        if (ru == null || !isEnglish()) {
            return ru;
        }
        String v = dictionary().get(ru);
        return v != null ? v : ru;
    }

    public static boolean isEnglish() {
        if (forceEnglish != null) {
            return forceEnglish;
        }
        String sel = selected();
        if (sel != lastSel) {
            lastSel = sel;
            english = sel != null && !sel.toLowerCase(java.util.Locale.ROOT).startsWith("ru");
        }
        return english;
    }

    private static String selected() {
        try {
            return ClientLang.selected();
        } catch (Throwable e) {
            return "ru_ru";
        }
    }

    private static Map<String, String> dictionary() {
        Map<String, String> d = dict;
        if (d == null) {
            d = load();
            dict = d;
        }
        return d;
    }

    private static Map<String, String> load() {
        try (InputStream in = Tr.class.getResourceAsStream("/assets/miniconsole/ostr/en.json")) {
            if (in != null) {
                Map<String, String> m = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<HashMap<String, String>>() {
                }.getType());
                if (m != null) {
                    return m;
                }
            }
        } catch (Exception ignored) {
        }
        return new HashMap<>();
    }

    /** Клиентский язык вынесен во вложенный класс: на сервере он не загружается. */
    private static final class ClientLang {
        static String selected() {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            return mc == null || mc.getLanguageManager() == null ? null : mc.getLanguageManager().getSelected();
        }
    }
}
