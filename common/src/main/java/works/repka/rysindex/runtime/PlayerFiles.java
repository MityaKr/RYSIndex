package works.repka.rysindex.runtime;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import works.repka.rysindex.RYSIndex;

/**
 * Запись файлов игрока (закладки, цели, рецепты по умолчанию, станции, настройки): сначала во временный файл рядом и на
 * диск, потом перенос на место. Выключение питания посреди записи оставляет прежний файл целым.
 */
final class PlayerFiles {
    private PlayerFiles() {}

    static void write(Path file, Gson gson, Object value) throws IOException {
        byte[] bytes = gson.toJson(value).getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        // сбой здесь (кончилось место) уходит наверх: рабочий файл не тронут
        try (FileChannel out = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer buf = ByteBuffer.wrap(bytes);
            while (buf.hasRemaining()) out.write(buf);
            out.force(true);
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // файл держит другая программа (антивирус, облако): перенос не дали, пишем на место
            Files.write(file, bytes);
        }
    }

    /** Файл не прочитался: откладывается рядом с хвостом {@code .broken}, чтобы следующая запись его не стёрла. */
    static void setAside(Path file) {
        try {
            Path to = file.resolveSibling(file.getFileName() + ".broken");
            Files.move(file, to, StandardCopyOption.REPLACE_EXISTING);
            RYSIndex.LOG.warn("The unreadable file is kept as {}", to.getFileName());
        } catch (IOException e) {
            RYSIndex.LOG.warn("Could not set the unreadable file aside: {}", e.toString());
        }
    }
}
