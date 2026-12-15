package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.MediaServerBootstrap;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.util.AppLogger;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.logging.Logger;

/**
 * 窗口级导航器（登录窗 ↔ 注册窗 ↔ 主界面）：持有唯一 {@link Stage} 与 {@link Scene}，只换根节点。
 *
 * <p>登录成功 → 关闭登录视图打开 {@link MainView}（1220×780，最小 1080×680）；
 * 退出登录 → 销毁主界面订阅并回登录页（回填会员名称）。</p>
 */
public final class ViewNavigator {

    private static final Logger LOG = AppLogger.getLogger(ViewNavigator.class);
    private static final ViewNavigator INSTANCE = new ViewNavigator();

    private static final double LOGIN_W = 1180;
    private static final double LOGIN_H = 730;
    private static final double REG_W = 1020;
    private static final double REG_H = 700;
    private static final double MAIN_W = 1220;
    private static final double MAIN_H = 780;

    private Stage stage;
    private Scene scene;
    private MainView mainView;
    private boolean initialDbOk = true;
    private MediaServerBootstrap.Info mediaInfo;

    private ViewNavigator() {
    }

    public static ViewNavigator get() {
        return INSTANCE;
    }

    /** 启动（SmartMeetingApp.start 调用一次）：建 Scene、挂样式表、显示登录页。 */
    public void start(Stage primaryStage, boolean dbOk, MediaServerBootstrap.Info info) {
        this.stage = primaryStage;
        Brand.applyIcon(primaryStage);
        this.initialDbOk = dbOk;
        this.mediaInfo = info;
        LoginView login = buildLogin(SessionContext.get().getPrefillMemberName());
        this.scene = new Scene(login, LOGIN_W, LOGIN_H);
        UiCommon.applyStyles(scene);
        stage.setScene(scene);
        stage.setTitle(Brand.TITLE);
        stage.setMinWidth(840);
        stage.setMinHeight(560);
        stage.setWidth(LOGIN_W);
        stage.setHeight(LOGIN_H);
        stage.centerOnScreen();
        stage.show();
    }

    /** 当前主窗口（弹窗 owner 备用）。 */
    public Stage stage() {
        return stage;
    }

    // ------------------------------------------------------------ 登录 / 注册

    private LoginView buildLogin(String prefillName) {
        LoginView view = new LoginView(initialDbOk);
        view.setOnGoRegister(this::showRegister);
        view.setOnLoginSuccess(this::showMain);
        if (prefillName != null && !prefillName.isBlank()) {
            view.setPrefillMemberName(prefillName);
        }
        return view;
    }

    /** 打开登录页（可回填会员名称）。 */
    public void showLogin(String prefillMemberName) {
        if (mainView != null) {
            mainView.dispose();
            mainView = null;
        }
        LoginView view = buildLogin(prefillMemberName);
        swapRoot(view, LOGIN_W, LOGIN_H, 840, 560);
        stage.setTitle(Brand.TITLE);
    }

    /** 打开注册页。 */
    public void showRegister() {
        RegisterView view = new RegisterView();
        view.setOnBack(() -> showLogin(SessionContext.get().getPrefillMemberName()));
        view.setOnRegistered(name -> {
            SessionContext.get().setPrefillMemberName(name);
            showLogin(name);
        });
        swapRoot(view, REG_W, REG_H, 900, 600);
        stage.setTitle(Brand.TITLE + " · 注册");
    }

    // ------------------------------------------------------------ 主界面

    /** 登录成功：打开主界面（会话已在 LoginView 写入 SessionContext）。 */
    public void showMain(LoginResult result) {
        if (mainView != null) {
            mainView.dispose();
        }
        mainView = new MainView(this);
        swapRoot(mainView, MAIN_W, MAIN_H, 1080, 680);
        stage.setTitle(Brand.TITLE + " · " + SessionContext.get().memberName());
        mainView.onShown();
        if (result != null && result.expired()) {
            LOG.info("会员到期降级登录：" + result.user());
        }
    }

    /** 退出登录：释放主界面资源、清会话，回登录页并回填会员名称。 */
    public void logout() {
        if (mainView != null) {
            mainView.dispose();
            mainView = null;
        }
        SessionContext.get().clear();
        showLogin(SessionContext.get().getPrefillMemberName());
    }

    // ------------------------------------------------------------ 内部工具

    private void swapRoot(Parent root, double w, double h, double minW, double minH) {
        if (scene == null) {
            return;
        }
        scene.setRoot(root);
        stage.setMinWidth(minW);
        stage.setMinHeight(minH);
        stage.setWidth(w);
        stage.setHeight(h);
    }

    /** 媒体服务启动信息（登录页/会议室显示用）。 */
    public MediaServerBootstrap.Info mediaInfo() {
        return mediaInfo;
    }
}
