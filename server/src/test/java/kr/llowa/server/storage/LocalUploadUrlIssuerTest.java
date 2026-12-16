package kr.llowa.server.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class LocalUploadUrlIssuerTest {

    static final StorageProperties PROPS = new StorageProperties("http://api", "/tmp/x", "secret", Duration.ofMinutes(10));
    static final Instant NOW = Instant.parse("2026-12-16T03:00:00Z");

    @Test
    void 만료_시간이_지나면_서명을_거절한다() {
        var issued = new LocalUploadUrlIssuer(PROPS, Clock.fixed(NOW, ZoneId.of("UTC"))).issue("profile", "a.png");
        URI uri = URI.create(issued.uploadUrl());
        String[] path = uri.getPath().split("/");
        String name = path[path.length - 1];
        long expires = Long.parseLong(uri.getQuery().replaceAll(".*expires=(\\d+).*", "$1"));
        String signature = uri.getQuery().replaceAll(".*signature=([0-9a-f]+).*", "$1");

        var sameTime = new LocalUploadUrlIssuer(PROPS, Clock.fixed(NOW.plusSeconds(599), ZoneId.of("UTC")));
        var later = new LocalUploadUrlIssuer(PROPS, Clock.fixed(NOW.plusSeconds(601), ZoneId.of("UTC")));
        assertThat(sameTime.verify("profile", name, expires, signature)).isTrue();
        assertThat(later.verify("profile", name, expires, signature)).isFalse();
        assertThat(sameTime.verify("profile", name, expires + 3600, signature)).isFalse();
    }
}
