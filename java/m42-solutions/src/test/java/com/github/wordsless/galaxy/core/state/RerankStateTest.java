package com.github.wordsless.galaxy.core.state;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RerankStateTest {

    @Test
    @DisplayName("RerankState should be instantiable")
    void shouldBeInstantiable() {
        RerankState state = new RerankState();
        assertThat(state).isNotNull();
    }
}
