package com.wbu.smartmeeting.app;

import com.wbu.smartmeeting.event.MeetingChangedEvent;
import com.wbu.smartmeeting.event.MinutesFailedEvent;
import com.wbu.smartmeeting.event.MinutesReadyEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AppEventBus 单元测试：无 JavaFX 环境下订阅/发布不抛异常、按类型精确分发、单个订阅者异常不影响其他订阅者。
 */
class AppEventBusTest {

    @AfterEach
    void cleanup() {
        AppEventBus.getInstance().clear();
    }

    @Test
    @DisplayName("无 JavaFX 环境：publish 同步分发到订阅者，不抛异常")
    void publishWithoutFx() {
        List<String> received = new ArrayList<>();
        AppEventBus bus = AppEventBus.getInstance();
        bus.subscribe(MinutesReadyEvent.class, e -> received.add(e.meetingNo()));

        assertDoesNotThrow(() -> bus.publish(new MinutesReadyEvent("482930175")));
        assertEquals(List.of("482930175"), received);
    }

    @Test
    @DisplayName("按事件类型精确分发：只通知订阅了该类型的订阅者")
    void dispatchByType() {
        List<String> ready = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        List<String> changed = new ArrayList<>();
        AppEventBus bus = AppEventBus.getInstance();
        bus.subscribe(MinutesReadyEvent.class, e -> ready.add(e.meetingNo()));
        bus.subscribe(MinutesFailedEvent.class, e -> failed.add(e.meetingNo() + "|" + e.errorMsg()));
        bus.subscribe(MeetingChangedEvent.class, e -> changed.add(e.meetingNo() + "|" + e.action()));

        bus.publish(new MinutesReadyEvent("111111111"));
        bus.publish(new MinutesFailedEvent("222222222", "录制文件不可用，无法转写"));
        bus.publish(new MeetingChangedEvent("333333333", MeetingChangedEvent.END));

        assertEquals(List.of("111111111"), ready);
        assertEquals(List.of("222222222|录制文件不可用，无法转写"), failed);
        assertEquals(List.of("333333333|END"), changed);
    }

    @Test
    @DisplayName("订阅者抛异常：其他订阅者仍收到事件")
    void subscriberFailureIsolated() {
        List<String> received = new ArrayList<>();
        AppEventBus bus = AppEventBus.getInstance();
        bus.subscribe(MinutesReadyEvent.class, e -> {
            throw new IllegalStateException("模拟订阅者异常");
        });
        bus.subscribe(MinutesReadyEvent.class, e -> received.add(e.meetingNo()));

        assertDoesNotThrow(() -> bus.publish(new MinutesReadyEvent("482930175")));
        assertEquals(List.of("482930175"), received);
    }

    @Test
    @DisplayName("unsubscribe 生效；clear 清空全部订阅；空事件安全忽略")
    void unsubscribeAndClear() {
        AtomicInteger counter = new AtomicInteger();
        AppEventBus bus = AppEventBus.getInstance();
        java.util.function.Consumer<MinutesReadyEvent> consumer = e -> counter.incrementAndGet();
        bus.subscribe(MinutesReadyEvent.class, consumer);
        bus.publish(new MinutesReadyEvent("482930175"));
        bus.unsubscribe(MinutesReadyEvent.class, consumer);
        bus.publish(new MinutesReadyEvent("482930175"));
        assertEquals(1, counter.get());

        bus.subscribe(MinutesReadyEvent.class, consumer);
        bus.clear();
        bus.publish(new MinutesReadyEvent("482930175"));
        assertEquals(1, counter.get());
        assertDoesNotThrow(() -> bus.publish(null));
    }

    @Test
    @DisplayName("后台线程发布：订阅者最终收到事件（无 JavaFX 时同步分发）")
    void publishFromOtherThread() throws Exception {
        List<String> received = new CopyOnWriteArrayList<>();
        CountDownLatch latch = new CountDownLatch(1);
        AppEventBus bus = AppEventBus.getInstance();
        bus.subscribe(MinutesReadyEvent.class, e -> {
            received.add(e.meetingNo());
            latch.countDown();
        });
        Thread t = new Thread(() -> bus.publish(new MinutesReadyEvent("987654321")), "publisher-thread");
        t.start();
        assertTrue(latch.await(3, TimeUnit.SECONDS), "订阅者应在 3 秒内收到事件");
        assertEquals(List.of("987654321"), received);
    }
}
