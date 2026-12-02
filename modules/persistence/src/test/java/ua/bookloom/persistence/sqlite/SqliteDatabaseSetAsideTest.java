package ua.bookloom.persistence.sqlite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import org.jdbi.v3.core.Handle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ua.bookloom.api.Result;

/** A file that does not fit this build is set aside beside itself, never read, and a fresh one opens. */
class SqliteDatabaseSetAsideTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-20T10:15:30Z"), ZoneOffset.UTC);

    @TempDir
    Path dir;

    private SqliteDatabase open() {
        final Result<SqliteDatabase> opened = SqliteDatabase.open(dir.resolve("bookloom.db"), CLOCK);
        assertThat(opened.isOk()).isTrue();
        return Objects.requireNonNull(opened.data());
    }

    private static List<String> tables(final Handle h) {
        return h.createQuery("select name from sqlite_master where type = 'table' order by name")
                .mapTo(String.class)
                .list();
    }

    @Test
    void open_databaseWithOldShapes_isRenamedAside() {
        try (SqliteDatabase first = open()) {
            first.write("mark", h -> h.execute("update meta set value = 'old' where key = 'record_shapes'"));
        }
        open().close();
        assertThat(dir.resolve("bookloom.db.old-20261020-101530")).exists();
    }

    @Test
    void setAside_fileWithSidecars_movesTheSidecarsWithIt() throws IOException {
        Files.writeString(dir.resolve("bookloom.db"), "main bytes");
        Files.writeString(dir.resolve("bookloom.db-wal"), "wal bytes");
        Files.writeString(dir.resolve("bookloom.db-shm"), "shm bytes");

        SqliteDatabase.setAside(dir.resolve("bookloom.db"), CLOCK);

        assertThat(dir.resolve("bookloom.db.old-20261020-101530")).hasContent("main bytes");
        assertThat(dir.resolve("bookloom.db.old-20261020-101530-wal")).hasContent("wal bytes");
        assertThat(dir.resolve("bookloom.db.old-20261020-101530-shm")).hasContent("shm bytes");
        assertThat(dir.resolve("bookloom.db-wal")).doesNotExist();
        assertThat(dir.resolve("bookloom.db-shm")).doesNotExist();
    }

    @Test
    void open_otherSchemaVersion_renamesFileAsideAndCreatesFresh() {
        try (SqliteDatabase first = open()) {
            first.write("mark", h -> {
                h.execute("pragma user_version = 99");
                return Boolean.TRUE;
            });
        }
        try (SqliteDatabase second = open()) {
            assertThat(dir.resolve("bookloom.db.old-20261020-101530")).exists();
            assertThat(second.read("tables", SqliteDatabaseSetAsideTest::tables).data())
                    .contains("segments");
        }
    }

    // IF a newer build's file were set aside without a word, THEN the person would find an empty BookLoom and no
    // reason.
    @Test
    void open_newerSchemaVersion_setsItAsideAndNamesTheFileItWasMovedTo() {
        try (SqliteDatabase first = open()) {
            first.write("mark", h -> h.execute("pragma user_version = " + (SqliteDatabase.SCHEMA_VERSION + 1)));
        }
        try (SqliteDatabase second = open()) {
            assertThat(second.setAside()).hasValue(dir.resolve("bookloom.db.old-20261020-101530"));
        }
    }

    @Test
    void open_fittingFile_setsNothingAside() {
        open().close();
        try (SqliteDatabase second = open()) {
            assertThat(second.setAside()).isEmpty();
        }
    }
}
