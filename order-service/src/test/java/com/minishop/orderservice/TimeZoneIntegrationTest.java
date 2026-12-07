package com.minishop.orderservice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TimeZoneIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("테스트 jvm의 기본 시간대는 asia/seoul 이다")
    void systemDefaultZone_testJvm_isAsiaSeoul() {
        ZoneId zoneId = ZoneId.systemDefault();

        assertThat(zoneId).isEqualTo(ZoneId.of("Asia/Seoul"));
    }

    @Test
    @DisplayName("db의 now()와 서버의 localdatatime.now()는 1분 안으로 같다")
    void now_dbAndServer_withinOneMinute() {

        LocalDateTime serverNow = LocalDateTime.now();

        LocalDateTime dbNow = jdbcTemplate.queryForObject("SELECT NOW()", LocalDateTime.class);

        assertThat(dbNow).isCloseTo(serverNow, within(1, ChronoUnit.MINUTES));
    }
}
