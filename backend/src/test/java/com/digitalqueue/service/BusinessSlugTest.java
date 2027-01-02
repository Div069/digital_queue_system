package com.digitalqueue.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BusinessSlugTest {

    @Test
    void makesReadableAddresses() {
        assertThat(BusinessService.slugOf("Café Blue & Co.")).isEqualTo("cafe-blue-co");
        assertThat(BusinessService.slugOf("Asha's Salon")).isEqualTo("ashas-salon");
        assertThat(BusinessService.slugOf("नमस्ते")).isEqualTo("shop");
        assertThat(BusinessService.slugOf("x".repeat(80))).hasSize(48);
    }
}
