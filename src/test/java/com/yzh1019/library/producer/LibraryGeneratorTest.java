package com.yzh1019.library.producer;

import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.assertj.core.api.Assertions.assertThat;

class LibraryGeneratorTest {
    @Test void producesValidSevenColumnRecordsWithStableBookIdentity() {
        var generator = new LibraryGenerator(1019);
        var identities = new HashMap<String, String>();
        for (int i = 0; i < 250; i++) {
            var record = generator.next();
            assertThat(record.valid()).isTrue();
            assertThat(record.toTsv().split("\t", -1)).hasSize(7);
            String identity = record.bookName() + "/" + record.category() + "/" + record.stockQty();
            String old = identities.putIfAbsent(record.bookId(), identity);
            if (old != null) assertThat(identity).isEqualTo(old);
        }
    }

    @Test void rejectsOutOfRangeFieldsAndEmbeddedSeparators() {
        assertThat(new LibraryRecord(0,"B1","Book",1,"Science",0,"A").valid()).isFalse();
        assertThat(new LibraryRecord(2001,"B1","Book",1,"Science",0,"A").valid()).isFalse();
        assertThat(new LibraryRecord(1,"B1","Book",-1,"Science",0,"A").valid()).isFalse();
        assertThat(new LibraryRecord(1,"B1","Book",1,"Science",25,"A").valid()).isFalse();
        assertThat(new LibraryRecord(1,"B1","Book",1,"Science",0,"X").valid()).isFalse();
        assertThat(new LibraryRecord(1,"B1","Book\tName",1,"Science",0,"A").valid()).isFalse();
    }
}
