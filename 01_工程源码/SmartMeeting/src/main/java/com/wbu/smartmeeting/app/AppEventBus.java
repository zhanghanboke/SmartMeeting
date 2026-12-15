package com.wbu.smartmeeting.app;

import com.wbu.smartmeeting.util.AppLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 进程内事件总线（观察者模式，单例）。
 *
 * <p>用法：
 * <pre>
 *   AppEventBus bus = AppEventBus.getInstance();
 *   bus.subscribe(MinutesReadyEvent.class, e -> refresh(e.meetingNo()));
 *   bus.publish(new MinutesReadyEvent(meetingNo));
 * </pre>
 *
 * <p>线程约定：{@link #publish(Object)} 若 JavaFX 工具包已启动则切到 JavaFX 应用线程分发（界面订阅者可安全改控件），
 * 否则同步分发；<b>任何情况下都不因“没有 JavaFX”抛异常</b>（单元测试、后台线程、启动早期均可用）。
 * 单个订阅者抛异常只记日志，不影响其他订阅者。</p>
 */
public final class AppEventBus {

    private static final Logger LOG = AppLogger.getLogger(AppEventBus.class);

    private static final AppEventBus INSTANCE = new AppEventBus();

    /** 事件类型 -> 订阅者列表（CopyOnWrite：分发时允许订阅/退订）。 */
    private final Map<Class<?>, List<Consumer<Object>>> listeners = new ConcurrentHashMap<>();

    private AppEventBus() {
    }

    public static AppEventBus getInstance() {
        return INSTANCE;
    }

    /** 订阅某类事件（精确类型匹配，不做父类广播）。 */
    @SuppressWarnings("unchecked")
    public <E> void subscribe(Class<E> type, Consumer<E> consumer) {
        if (type == null || consumer == null) {
            return;
        }
        List<Consumer<Object>> list = listeners.computeIfAbsent(type, k -> new CopyOnWriteArrayList<>());
        list.add((Consumer<Object>) consumer);
    }

    /** 退订。 */
    public <E> void unsubscribe(Class<E> type, Consumer<E> consumer) {
        if (type == null || consumer == null) {
            return;
        }
        List<Consumer<Object>> list = listeners.get(type);
        if (list != null) {
            list.remove(consumer);
        }
    }

    /**
     * 发布事件：JavaFX 已启动 -> {@code Platform.runLater} 分发；否则同步分发。绝不抛异常。
     */
    public <E> void publish(E event) {
        if (event == null) {
            return;
        }
        Runnable dispatch = () -> dispatch(event);
        try {
            if (!javafx.application.Platform.isFxApplicationThread()) {
                javafx.application.Platform.runLater(dispatch);
                return;
            }
            dispatch.run();
        } catch (Throwable noFx) {
            // JavaFX 未初始化（或非 FX 线程且工具包未启动）：兜底同步分发
            dispatch.run();
        }
    }

    /** 同步分发（已在 JavaFX 线程或非 FX 环境使用）。 */
    private <E> void dispatch(E event) {
        List<Consumer<Object>> list = listeners.get(event.getClass());
        if (list == null || list.isEmpty()) {
            return;
        }
        for (Consumer<Object> consumer : new ArrayList<>(list)) {
            try {
                consumer.accept(event);
            } catch (Throwable t) {
                LOG.log(Level.WARNING, "事件订阅者处理失败：" + event.getClass().getSimpleName() + " -> " + t.getMessage(), t);
            }
        }
    }

    /** 清空全部订阅（测试用）。 */
    public void clear() {
        listeners.clear();
    }
}
