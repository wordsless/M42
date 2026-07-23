package com.github.wordsless.galaxy.core.engine;

import com.github.wordsless.galaxy.core.state.State;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * StateMachine — 泛型状态机，支持状态注册与链式执行。
 *
 * <p>以 {@link State} 子类为 Key 注册活动函数，类型安全、IDE 可追溯。
 * {@link #next(Class, Map)} 执行后自动将结果以状态类名（首字母小写）存入 args。
 */
public class StateMachine {

    private final Map<Class<? extends State>, Function<Map<String, ?>, ?>> registerActivitySpace;

    public StateMachine() {
        this.registerActivitySpace = new ConcurrentHashMap<>();
    }

    /**
     * 注册状态对应的活动函数。
     *
     * @param state    状态类（Key）
     * @param activity 活动函数，接收参数映射，返回任意结果
     * @param <T>      返回类型
     */
    public <T> void register(final Class<? extends State> state, final Function<Map<String, ?>, T> activity) {
        registerActivitySpace.put(state, activity);
    }

    /**
     * 注销状态。
     */
    public void unregister(final Class<? extends State> state) {
        registerActivitySpace.remove(state);
    }

    /**
     * 获取指定状态的活动函数。
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<Function<Map<String, ?>, T>> getActivity(final Class<? extends State> state) {
        return Optional.ofNullable((Function<Map<String, ?>, T>) registerActivitySpace.get(state));
    }

    /**
     * 执行指定状态的活动函数，返回结果并自动存入 args。
     *
     * <p>结果以状态类名（首字母小写，如 {@code rawQueryRewriteState}）为 key 存入 args。
     *
     * @param state 状态类
     * @param args  传递给活动的参数映射
     * @param <T>   返回类型
     * @return 活动执行结果
     * @throws IllegalStateException 如果状态未注册
     */
    @SuppressWarnings("unchecked")
    public <T> T next(final Class<? extends State> state, final Map<String, Object> args) {
        var activity = registerActivitySpace.get(state);
        if (activity == null) {
            throw new IllegalStateException("No activity registered for state: " + state.getSimpleName());
        }
        T result = (T) activity.apply(args);
        if (result != null) {
            String key = Character.toLowerCase(state.getSimpleName().charAt(0))
                         + state.getSimpleName().substring(1);
            args.put(key, result);
        }
        return result;
    }
}
