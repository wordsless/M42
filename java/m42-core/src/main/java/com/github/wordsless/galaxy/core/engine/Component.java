package com.github.wordsless.galaxy.core.engine;

import jakarta.annotation.PostConstruct;

public abstract class Component {

    protected StateMachine sm;

    public void setSm(StateMachine sm) { this.sm = sm; }

    public abstract void init();

    @PostConstruct
    private void afterPropertiesSet() {
        if (sm == null) {
            sm = new StateMachine();
        }
        init();
    }
}
