package com.animstudio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.math.Box;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Хранилище 3D-моделей: меню моделей (config/animstudio/models/*.json) и произвольные файлы. */
public final class ModelStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, Model> CACHE = new HashMap<>();
    private static final Model NONE = new Model();

    public static class Model {
        public String name;
        public List<StudioObject> parts = new ArrayList<>();
        private transient Box b;

        public Box bounds() {
            if (b == null) b = ModelStore.bounds(parts);
            return b;
        }
    }

    // ---------- имена и папка ----------
    /** Безопасное имя файла: буквы, цифры, _ - пробел. Иначе null. */
    public static String safeName(String raw) {
        if (raw == null) return null;
        StringBuilder sb = new StringBuilder();
        for (char c : raw.trim().toCharArray()) {
            sb.append(Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == ' ' ? c : '_');
        }
        String s = sb.toString().trim();
        if (s.length() > 48) s = s.substring(0, 48).trim();
        return s.isEmpty() ? null : s;
    }

    private static Path dir() throws IOException {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("animstudio").resolve("models");
        Files.createDirectories(d);
        return d;
    }

    public static List<String> list() {
        try (Stream<Path> s = Files.list(dir())) {
            return s.map(p -> p.getFileName().toString())
                    .filter(f -> f.endsWith(".json"))
                    .map(f -> f.substring(0, f.length() - 5))
                    .filter(n -> n.equals(safeName(n)))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    // ---------- геометрия ----------
    public static Box bounds(List<StudioObject> parts) {
        Box r = null;
        for (StudioObject o : parts) {
            Box b = o.box();
            r = r == null ? b : new Box(Math.min(r.minX, b.minX), Math.min(r.minY, b.minY), Math.min(r.minZ, b.minZ),
                    Math.max(r.maxX, b.maxX), Math.max(r.maxY, b.maxY), Math.max(r.maxZ, b.maxZ));
        }
        return r;
    }

    /** Копия частей, сдвинутая так, чтобы начало координат модели было в центре её низа. */
    public static Model snapshot(String name, List<StudioObject> src) {
        Model tmp = new Model();
        tmp.name = name;
        tmp.parts = new ArrayList<>(src);
        Model copy = GSON.fromJson(GSON.toJson(tmp), Model.class);
        Box b = bounds(copy.parts);
        if (b != null) {
            float cx = (float) ((b.minX + b.maxX) / 2), cz = (float) ((b.minZ + b.maxZ) / 2), y = (float) b.minY;
            for (StudioObject o : copy.parts) { o.t[0] -= cx; o.t[1] -= y; o.t[2] -= cz; }
        }
        return copy;
    }

    // ---------- запись ----------
    public static void saveToMenu(String name, List<StudioObject> parts) throws IOException {
        Files.writeString(dir().resolve(name + ".json"), GSON.toJson(snapshot(name, parts)));
        CACHE.remove(name);
    }

    public static void saveToFile(Path file, String name, List<StudioObject> parts) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(file, GSON.toJson(snapshot(name, parts)));
    }

    public static void delete(String name) {
        try { Files.deleteIfExists(dir().resolve(name + ".json")); } catch (Exception ignored) {}
        CACHE.remove(name);
    }

    // ---------- чтение ----------
    public static Model readFile(Path file) throws IOException {
        Model m = GSON.fromJson(Files.readString(file), Model.class);
        if (m == null || m.parts == null) throw new IOException("Это не файл модели");
        // чистим кривые и вложенные модели (защита от зацикливания)
        m.parts.removeIf(o -> o == null || o.t == null || o.t.length < 9 || o.isModel());
        for (StudioObject o : m.parts) {
            if (o.type == null) o.type = "block";
            if (o.track == null) o.track = new Track(9);
        }
        if (m.parts.isEmpty()) throw new IOException("В модели нет частей");
        return m;
    }

    /** Свежая копия из меню (для редактора). */
    public static Model readMenu(String name) throws IOException {
        if (!name.equals(safeName(name))) throw new IOException("Недопустимое имя: " + name);
        return readFile(dir().resolve(name + ".json"));
    }

    /** Модель из кэша (для сцены анимации и рендера). null, если её нет. */
    public static Model get(String name) {
        if (name == null || name.isEmpty()) return null;
        Model m = CACHE.get(name);
        if (m == null) {
            try {
                m = readMenu(name);
                for (StudioObject o : m.parts) Studio.restoreSkin(o);
            } catch (Exception e) {
                m = NONE;
            }
            CACHE.put(name, m);
        }
        return m == NONE ? null : m;
    }
}
