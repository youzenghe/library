package com.yzh1019.library.producer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LibraryProducerTest {
    @TempDir
    Path tempDir;

    @Test
    void offlineModeWritesOneCompleteBatchWithEndMarker() throws Exception {
        Path output = tempDir.resolve("one-batch.tsv");

        LibraryProducer.main(new String[]{
                "--output=" + output, "--batches=1", "--interval-ms=0", "--seed=1019"
        });

        List<String> lines = Files.readAllLines(output, StandardCharsets.UTF_8);
        assertThat(lines).hasSize(LibraryProducer.BATCH_SIZE + 1);
        assertThat(lines.get(LibraryProducer.BATCH_SIZE)).isEqualTo(LibraryProducer.END_MARKER);
        for (int i = 0; i < LibraryProducer.BATCH_SIZE; i++) {
            assertThat(parse(lines.get(i)).valid()).isTrue();
        }
    }

    @Test
    void offlineModeCanWriteMultipleBatchesAndRejectsInvalidOptions() throws Exception {
        Path output = tempDir.resolve("two-batches.tsv");

        LibraryProducer.main(new String[]{
                "--output=" + output, "--batches=2", "--interval-ms=0", "--seed=2026", "--allow-hour-cross=true"
        });

        List<String> lines = Files.readAllLines(output, StandardCharsets.UTF_8);
        assertThat(lines).hasSize(2 * (LibraryProducer.BATCH_SIZE + 1));
        assertThat(lines.get(LibraryProducer.BATCH_SIZE)).isEqualTo(LibraryProducer.END_MARKER);
        assertThat(lines.get(lines.size() - 1)).isEqualTo(LibraryProducer.END_MARKER);

        assertThatThrownBy(() -> LibraryProducer.main(new String[]{
                "--output=" + tempDir.resolve("invalid.tsv"), "--batches=0"
        })).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LibraryProducer.main(new String[]{
                "--output=" + tempDir.resolve("invalid-cross.tsv"), "--allow-hour-cross=maybe"
        })).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> LibraryProducer.main(new String[]{"--unknown=1"}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static LibraryRecord parse(String line) {
        String[] fields = line.split("\t", -1);
        assertThat(fields).hasSize(7);
        return new LibraryRecord(Integer.parseInt(fields[0]), fields[1], fields[2],
                Integer.parseInt(fields[3]), fields[4], Integer.parseInt(fields[5]), fields[6]);
    }
}
