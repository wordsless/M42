package com.github.wordsless.galaxy.core.engine;

import com.github.wordsless.galaxy.core.entity.Context;
import com.github.wordsless.galaxy.core.entity.Query;
import com.github.wordsless.galaxy.core.state.State;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StateMachineTest {

    static final class StateA extends State {}
    static final class StateB extends State {}
    static final class StateC extends State {}

    private StateMachine sm;

    @BeforeEach
    void setUp() {
        sm = new StateMachine();
    }

    @Test
    void shouldRegisterAndExecute() {
        sm.register(StateA.class, args -> "resultA");

        String result = sm.next(StateA.class, new HashMap<>());

        assertThat(result).isEqualTo("resultA");
    }

    @Test
    void shouldThrowWhenStateNotRegistered() {
        assertThatThrownBy(() -> sm.next(StateA.class, new HashMap<>()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("StateA");
    }

    @Test
    void shouldAutoStoreResultByClassName() {
        sm.register(StateA.class, args -> "hello");

        Map<String, Object> ctx = new HashMap<>();
        sm.next(StateA.class, ctx);

        assertThat(ctx).containsEntry("stateA", "hello");
    }

    @Test
    void shouldExecuteChain() {
        sm.register(StateA.class, args -> {
            Query q = (Query) args.get("rawQuery");
            Context c = new Context();
            c.setRawQuery(q);
            c.setRewrittenQuery(q);
            return c;
        });
        sm.register(StateB.class, args -> {
            Context ctx = (Context) args.get("context");
            return ctx != null ? "answer:" + ctx.getRawQuery().getText() : "no-context";
        });

        Map<String, Object> ctx = new HashMap<>();
        ctx.put("rawQuery", new Query("test query"));

        Context context = sm.next(StateA.class, ctx);
        ctx.put("context", context);

        String answer = sm.next(StateB.class, ctx);

        assertThat(answer).isEqualTo("answer:test query");
    }

    @Test
    void shouldHandleNullResult() {
        sm.register(StateA.class, args -> "value");
        sm.register(StateB.class, args -> null);

        Map<String, Object> ctx = new HashMap<>();
        String result = sm.next(StateB.class, ctx);

        assertThat(result).isNull();
        assertThat(ctx).doesNotContainKey("stateB");
    }

    @Test
    void shouldGetActivity() {
        Function<Map<String, ?>, String> fn = args -> "ok";
        sm.register(StateA.class, fn);

        Optional<Function<Map<String, ?>, String>> found = sm.getActivity(StateA.class);

        assertThat(found).isPresent();
        assertThat(found.get().apply(new HashMap<>())).isEqualTo("ok");
    }

    @Test
    void shouldReturnEmptyForUnregisteredActivity() {
        Optional<Function<Map<String, ?>, String>> found = sm.getActivity(StateA.class);

        assertThat(found).isEmpty();
    }

    @Test
    void shouldUnregister() {
        sm.register(StateA.class, args -> "value");
        sm.unregister(StateA.class);

        assertThatThrownBy(() -> sm.next(StateA.class, new HashMap<>()))
                .isInstanceOf(IllegalStateException.class);
    }
}
