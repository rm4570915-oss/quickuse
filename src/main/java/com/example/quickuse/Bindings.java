package com.example.quickuse;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Все назначения: клавиша -> предмет. Хранятся в config/quickuse-binds.txt. */
public final class Bindings {
    private static final Path FILE =
            FabricLoader.getInstance().getConfigDir().resolve("quickuse-binds.txt");
    private static final Map<String, Binding> MAP = new LinkedHashMap<>();

    private Bindings() {
    }

    public static Binding get(String key) {
        return MAP.get(key);
    }

    /** Клавиша, назначенная на этот предмет, или null. */
    public static String keyFor(ItemStack stack) {
        for (Map.Entry<String, Binding> entry : MAP.entrySet()) {
            if (entry.getValue().matches(stack)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static void put(String key, ItemStack stack, Binding.Mode mode) {
        MAP.values().removeIf(binding -> binding.matches(stack));
        MAP.put(key, Binding.of(stack, mode));
        save();
    }

    public static void remove(ItemStack stack) {
        MAP.values().removeIf(binding -> binding.matches(stack));
        save();
    }

    public static void load() {
        try {
            if (!Files.exists(FILE)) {
                return;
            }
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", 4);
                if (p.length == 4) {
                    MAP.put(p[0], new Binding(p[2], p[3], Binding.Mode.valueOf(p[1])));
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("[quickuse] Не удалось прочитать настройки: " + e);
        }
    }

    private static void save() {
        List<String> lines = new ArrayList<>();
        MAP.forEach((key, b) ->
                lines.add(key + "\t" + b.mode() + "\t" + b.itemId() + "\t" + b.name()));
        try {
            Files.write(FILE, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[quickuse] Не удалось сохранить настройки: " + e);
        }
    }
}
