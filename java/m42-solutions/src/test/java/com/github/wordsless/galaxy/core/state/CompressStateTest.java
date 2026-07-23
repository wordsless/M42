package com.github.wordsless.galaxy.core.state;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CompressStateTest {

    @Test
    @DisplayName("CompressState should be instantiable")
    void shouldBeInstantiable() {
        CompressState state = new CompressState();
        assertThat(state).isNotNull();
    }
}
