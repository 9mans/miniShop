package com.minishop.paymentservice;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class CiFailureCheckTest {

    @Test
    @DisplayName("CI 실패 확인용: 1 + 1이 3이라고 검증하여 일부러 실패함")
    void add_onePlusOne_failsOnPurpose() {
        //when
        int result = 1 + 1;

        // then
        assertThat(result).isEqualTo(3);
    }
}
