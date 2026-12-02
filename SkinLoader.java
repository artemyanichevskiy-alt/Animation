package com.animstudio;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SkinLoader {
    private static int counter = 0;

    private static Identifier register(NativeImage img) {
        return MinecraftClient.getInstance().getTextureManager()
                .registerDynamicTexture("animstudio_skin" + (counter++), new NativeImageBackedTexture(img));
    }

    /** Полный скин 64x64. */
    public static Identifier load(String path) throws IOException {
        try (InputStream in = Files.newInputStream(Path.of(path))) {
            NativeImage img = NativeImage.read(in);
            if (img.getWidth() != 64 || img.getHeight() != 64) {
                img.close();
                throw new IOException("Нужен скин PNG 64x64");
            }
            return register(img);
        }
    }

    /** Скин для головы: остаётся только голова и шапка (верх 64x16), всё остальное стирается. */
    public static Identifier loadHead(String path) throws IOException {
        try (InputStream in = Files.newInputStream(Path.of(path))) {
            NativeImage img = NativeImage.read(in);
            if (img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) {
                img.close();
                throw new IOException("Нужен скин PNG 64x64 (или 64x32)");
            }
            NativeImage out = new NativeImage(64, 64, true); // чистая прозрачная текстура
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 64; x++)
                    out.setColor(x, y, img.getColor(x, y));
            img.close();
            return register(out);
        }
    }

    /** Окно выбора файла. Возвращает путь или null. */
    public static String pick() {
        try (MemoryStack st = MemoryStack.stackPush()) {
            PointerBuffer filters = st.mallocPointer(1);
            filters.put(st.UTF8("*.png")).flip();
            return TinyFileDialogs.tinyfd_openFileDialog("Выбери скин (PNG 64x64)", "", filters, "PNG", false);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Окно выбора файла модели (JSON). Возвращает путь или null. */
    public static String pickJson() {
        try (MemoryStack st = MemoryStack.stackPush()) {
            PointerBuffer filters = st.mallocPointer(1);
            filters.put(st.UTF8("*.json")).flip();
            return TinyFileDialogs.tinyfd_openFileDialog("Выбери модель (JSON)", "", filters, "JSON модель", false);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Окно сохранения модели. Возвращает путь или null. */
    public static String saveJson(String defaultName) {
        try (MemoryStack st = MemoryStack.stackPush()) {
            PointerBuffer filters = st.mallocPointer(1);
            filters.put(st.UTF8("*.json")).flip();
            return TinyFileDialogs.tinyfd_saveFileDialog("Сохранить модель", defaultName + ".json", filters, "JSON модель");
        } catch (Throwable e) {
            return null;
        }
    }
}
