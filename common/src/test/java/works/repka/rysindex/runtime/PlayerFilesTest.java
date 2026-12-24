package works.repka.rysindex.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSerializer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Файлы игрока: сорванная запись не портит прежний файл, непрочитанный откладывается. */
class PlayerFilesTest {
    @TempDir
    Path dir;

    @Test
    void failedWriteKeepsThePreviousFile() throws IOException {
        Path file = dir.resolve("rysindex/board.json");
        PlayerFiles.write(file, new Gson(), List.of("железо"));
        assertEquals("[\"железо\"]", Files.readString(file));
        PlayerFiles.write(file, new Gson(), List.of("a", "b"));
        assertEquals("[\"a\",\"b\"]", Files.readString(file));
        assertFalse(Files.exists(dir.resolve("rysindex/board.json.tmp")), "временный файл перенесён");
        Gson failing = new GsonBuilder().registerTypeAdapter(StringBuilder.class, (JsonSerializer<StringBuilder>) (v, t, c) -> {
            throw new IllegalStateException("half way");
        }).create();
        assertThrows(IllegalStateException.class, () -> PlayerFiles.write(file, failing, List.of("c", new StringBuilder("d"))));
        assertEquals("[\"a\",\"b\"]", Files.readString(file), "прежний файл цел");
    }

    @Test
    void failedTemporaryFileKeepsThePreviousFile() throws IOException {
        Path file = dir.resolve("board.json");
        PlayerFiles.write(file, new Gson(), List.of("a"));
        // на месте временного файла папка: записать его нельзя, как при полном диске
        Files.createDirectory(dir.resolve("board.json.tmp"));
        assertThrows(IOException.class, () -> PlayerFiles.write(file, new Gson(), List.of("b")));
        assertEquals("[\"a\"]", Files.readString(file), "рабочий файл не тронут");
    }

    @Test
    void unreadableFileIsSetAside() throws IOException {
        Path file = dir.resolve("bookmarks.json");
        Files.writeString(file, "{\"folders\":[{");
        PlayerFiles.setAside(file);
        PlayerFiles.write(file, new Gson(), List.of());
        assertEquals("{\"folders\":[{", Files.readString(dir.resolve("bookmarks.json.broken")));
        assertTrue(Files.exists(file));
    }
}
