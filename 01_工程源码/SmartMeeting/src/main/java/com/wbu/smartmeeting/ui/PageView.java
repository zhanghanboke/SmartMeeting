package com.wbu.smartmeeting.ui;

/**
 * 主壳（MainView）内容区页面契约：每个导航页实现本接口，可同时是一个 JavaFX 节点。
 */
public interface PageView {

    /** 顶部标题栏显示的页面标题（中文）。 */
    String title();

    /** 切换到本页时调用：刷新页面数据（数据库查询请放后台线程）。 */
    void onShow();
}
