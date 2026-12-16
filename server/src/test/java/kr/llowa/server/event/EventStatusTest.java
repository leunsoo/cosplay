package kr.llowa.server.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EventStatusTest {

    private final LocalDate start = LocalDate.of(2026, 12, 20);
    private final LocalDate end = LocalDate.of(2026, 12, 21);

    @Test
    void 시작일_전이면_예정() {
        assertThat(EventStatus.of(start, end, start.minusDays(1))).isEqualTo(EventStatus.UPCOMING);
    }

    @Test
    void 시작일과_종료일_당일은_진행중() {
        assertThat(EventStatus.of(start, end, start)).isEqualTo(EventStatus.ONGOING);
        assertThat(EventStatus.of(start, end, end)).isEqualTo(EventStatus.ONGOING);
    }

    @Test
    void 종료일_다음날부터_종료() {
        assertThat(EventStatus.of(start, end, end.plusDays(1))).isEqualTo(EventStatus.CLOSED);
    }
}
