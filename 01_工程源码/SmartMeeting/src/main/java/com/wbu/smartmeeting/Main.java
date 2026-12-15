package com.wbu.smartmeeting;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 程序启动入口（普通类，不继承 Application）。
 *
 * <p>职责：只做一件事——把 JavaFX 入口类 {@code com.wbu.smartmeeting.app.SmartMeetingApp} 交给
 * {@code Application.launch(...)}。之所以用反射取类而不是直接引用：
 * 后端（util/dao/service/whisper）可以脱离 UI 独立编译与回归测试；
 * 界面层落盘后无需改动本类即可被拉起。</p>
 *
 * <p>启动方式：
 * <ul>
 *   <li>{@code mvn javafx:run}</li>
 *   <li>{@code java -cp "target/classes;lib/*" com.wbu.smartmeeting.Main}</li>
 * </ul>
 */
public final class Main {

    private static final Logger LOG = Logger.getLogger(Main.class.getName());

    /** JavaFX 应用类（由前端工程师实现，后端不直接编译依赖）。 */
    private static final String APP_CLASS = "com.wbu.smartmeeting.app.SmartMeetingApp";

    private Main() {
    }

    public static void main(String[] args) {
        // 先确保日志与数据目录就绪（AppLogger 首次加载会读取 logging.properties 并建 logs/）
        try {
            com.wbu.smartmeeting.util.AppLogger.getLogger(Main.class);
            com.wbu.smartmeeting.util.FileUtil.initDirs();
        } catch (Throwable t) {
            System.err.println("[SmartMeeting] 初始化日志/目录失败：" + t);
        }

        Class<?> appClass;
        try {
            appClass = Class.forName(APP_CLASS);
        } catch (ClassNotFoundException e) {
            System.err.println("[SmartMeeting] 未找到界面入口类 " + APP_CLASS + "，请确认前端模块已编译进 classpath。");
            LOG.log(Level.SEVERE, "未找到界面入口类：" + APP_CLASS, e);
            return;
        }

        if (!javafx.application.Application.class.isAssignableFrom(appClass)) {
            System.err.println("[SmartMeeting] " + APP_CLASS + " 不是 javafx.application.Application 的子类，无法启动界面。");
            return;
        }

        @SuppressWarnings("unchecked")
        Class<? extends javafx.application.Application> typed =
                (Class<? extends javafx.application.Application>) appClass;
        javafx.application.Application.launch(typed, args);
    }
}
