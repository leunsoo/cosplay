package kr.llowa.server.common;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** 응답의 일시는 "yyyy-MM-ddTHH:mm:ss"(프론트 목업과 같은 형식)로 통일한다. */
public final class DateTimes {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private DateTimes() {
    }

    public static String format(LocalDateTime t) {
        return t == null ? null : t.format(FORMAT);
    }
}
