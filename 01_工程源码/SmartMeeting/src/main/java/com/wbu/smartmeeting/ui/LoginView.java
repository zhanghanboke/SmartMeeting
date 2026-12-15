package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.MediaServerBootstrap;
import com.wbu.smartmeeting.model.dto.LoginResult;
import com.wbu.smartmeeting.util.Validator;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * 登录页（模块 2 登录模块）：会员名称 + 密码登录；底部显示数据库与媒体服务状态。
 *
 * <p>成功：{@link SessionContext#applyLoginResult(LoginResult)} 保存用户，再由 {@link ViewNavigator} 打开主界面。</p>
 */
public final class LoginView extends BorderPane {

    private final TextField nameField = UiCommon.textField("请输入会员名称（4~20 位，字母开头）");
    private final PasswordInput passwordInput = new PasswordInput("请输入密码（8~20 位，含字母和数字）");
    private final Label errorLabel = UiCommon.errorLabel();
    private final Button loginButton = UiCommon.primaryButton("登 录");
    private final Label dbDot = UiCommon.label("●", "status-dot-bad");
    private final Label dbText = UiCommon.label("数据库：检测中…", "status-text");
    private final Label mediaDot = UiCommon.label("●", "status-dot-ok");
    private final Label mediaText = UiCommon.label("媒体服务：检测中…", "status-text");

    private Consumer<LoginResult> onLoginSuccess = r -> {
    };
    private String prefillName = "";

    public LoginView(boolean initialDbOk) {
        getStyleClass().add("login-root");
        setLeft(buildBrandPane());
        // 现代化版式：深色极光渐变背景 + 左侧品牌 + 右侧悬浮白色玻璃卡片表单
        StackPane formWrap = new StackPane(buildFormPane());
        formWrap.getStyleClass().add("form-wrap");
        formWrap.setPadding(new Insets(26, 46, 26, 22));
        setCenter(formWrap);
        setBottom(buildStatusBar());

        // 初始状态（AppContext.init() 的结果），随后异步再探一次保证准确
        updateDbStatus(initialDbOk);
        String media = "未启动";
        try {
            media = MediaServerBootstrap.current().describe();
        } catch (RuntimeException ignored) {
            // 媒体模块未就绪时不影响登录
        }
        mediaText.setText("媒体服务：" + media);
        refreshDbStatusAsync();
    }

    // ------------------------------------------------------------ 左侧品牌区

    private VBox buildBrandPane() {
        StackPane mark = new StackPane(Brand.logo(46));
        mark.getStyleClass().add("brand-logo-badge");
        mark.setMinSize(56, 56);
        mark.setPrefSize(56, 56);
        mark.setMaxSize(56, 56);

        Label brand = UiCommon.label(Brand.NAME_ZH, "brand-title");
        VBox titleBox = new VBox(1, brand, UiCommon.label(Brand.TAGLINE, "brand-desc"));
        HBox logoRow = new HBox(13, mark, titleBox);
        logoRow.setAlignment(Pos.CENTER_LEFT);

        Label hero = UiCommon.wrapLabel("开会、录制、转写、检索\n一站式智能会议台", "brand-sub");
        Label desc1 = UiCommon.wrapLabel("· 音视频采集与屏幕共享（FFmpeg）", "brand-desc");
        Label desc2 = UiCommon.wrapLabel("· 会议自动录制并保存 MP4", "brand-desc");
        Label desc3 = UiCommon.wrapLabel("· 本地 Whisper 转写生成会议纪要", "brand-desc");
        Label desc4 = UiCommon.wrapLabel("· 按关键字检索纪要全文", "brand-desc");

        VBox chips = new VBox(8,
                UiCommon.label("JavaFX 21 · MySQL 9 · FFmpeg · Whisper", "brand-chip"),
                UiCommon.label("会员制 · 模拟支付 · 数据本机持久化", "brand-chip"));
        chips.setAlignment(Pos.CENTER_LEFT);

        Region spacer = UiCommon.vSpacer();
        Label foot = UiCommon.wrapLabel("武汉商学院《面向对象程序设计》期末综合实训\n24 软件工程（1）班", "brand-foot");

        Label eyebrow = UiCommon.label("WUHAN BUSINESS UNIVERSITY  ·  SMART MEETING", "brand-eyebrow");
        VBox pane = new VBox(12, logoRow, eyebrow, hero, desc1, desc2, desc3, desc4, chips, spacer, foot);
        pane.getStyleClass().add("brand-pane");
        pane.setPrefWidth(486);
        pane.setMinWidth(486);
        pane.setPadding(new Insets(40, 34, 28, 54));
        // 现代排版：校徽+品牌 → 英文眉题 → 大标题 → 卖点 → 技术徽章 → 校名落款
        VBox.setMargin(eyebrow, new Insets(24, 0, -8, 0));
        VBox.setMargin(hero, new Insets(4, 0, 6, 0));
        VBox.setMargin(chips, new Insets(10, 0, 0, 0));
        return pane;
    }

    // ------------------------------------------------------------ 中间表单区

    private VBox buildFormPane() {
        Label title = UiCommon.h1("欢迎回来");
        Label sub = UiCommon.sub("请使用会员名称登录智能会议系统");

        VBox nameBox = new VBox(6, UiCommon.fieldLabel("会员名称（登录账号）"), nameField);
        VBox pwdBox = new VBox(6, UiCommon.fieldLabel("密码"), passwordInput);

        nameField.setMaxWidth(Double.MAX_VALUE);
        passwordInput.setMaxWidth(Double.MAX_VALUE);

        loginButton.setMaxWidth(Double.MAX_VALUE);
        loginButton.setDefaultButton(true);
        loginButton.setGraphic(Icons.icon("login", 15, "#FFFFFF"));
        loginButton.setGraphicTextGap(8);
        loginButton.setOnAction(e -> doLogin());
        nameField.setOnAction(e -> passwordInput.requestFocusInput());
        passwordInput.setOnSubmit(this::doLogin);

        Label noAccount = UiCommon.sub("还没有账号？");
        Button goRegister = UiCommon.linkButton("立即注册");
        goRegister.setOnAction(e -> {
            if (onGoRegister != null) {
                onGoRegister.run();
            }
        });
        HBox registerRow = new HBox(2, noAccount, goRegister);
        registerRow.setAlignment(Pos.CENTER_LEFT);

        Label tip = UiCommon.wrapLabel("提示：注册即获得普通用户账号，可加入会议；创建会议需先开通会员（会员充值 → 模拟支付）。", "text-hint");

        VBox form = new VBox(10, title, sub, new Region(), nameBox, pwdBox, errorLabel, loginButton, registerRow, tip);
        form.getStyleClass().add("form-pane");
        form.setPadding(new Insets(32, 42, 30, 42));
        form.setAlignment(Pos.CENTER_LEFT);
        VBox.setMargin(sub, new Insets(-6, 0, 10, 0));
        form.setMaxWidth(560);
        return form;
    }

    // ------------------------------------------------------------ 底部状态条

    private HBox buildStatusBar() {
        HBox bar = new HBox(6, dbDot, dbText, UiCommon.label("·", "status-text"), mediaDot, mediaText);
        bar.getStyleClass().add("status-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // ------------------------------------------------------------ 对外回调

    private Runnable onGoRegister = () -> {
    };

    public void setOnGoRegister(Runnable onGoRegister) {
        this.onGoRegister = onGoRegister == null ? () -> {
        } : onGoRegister;
    }

    public void setOnLoginSuccess(Consumer<LoginResult> onLoginSuccess) {
        this.onLoginSuccess = onLoginSuccess == null ? r -> {
        } : onLoginSuccess;
    }

    /** 预填会员名称（注册成功返回 / 退出登录回填）。 */
    public void setPrefillMemberName(String name) {
        this.prefillName = name == null ? "" : name;
        nameField.setText(this.prefillName);
        Platform.runLater(() -> {
            if (this.prefillName.isBlank()) {
                nameField.requestFocus();
            } else {
                passwordInput.requestFocusInput();
            }
        });
    }

    // ------------------------------------------------------------ 登录逻辑

    private void doLogin() {
        UiCommon.setError(errorLabel, "");
        String name = Validator.trim(nameField.getText());
        String pwd = passwordInput.getText() == null ? "" : passwordInput.getText();
        if (name.isEmpty() || pwd.isEmpty()) {
            UiCommon.setError(errorLabel, Validator.MSG_LOGIN_EMPTY);
            (name.isEmpty() ? nameField : passwordInput).requestFocus();
            return;
        }
        setBusy(true);
        UiCommon.runAsync("登录", () -> AppContext.getInstance().getUserService().login(name, pwd),
                result -> {
                    setBusy(false);
                    if (result == null || result.user() == null) {
                        UiCommon.setError(errorLabel, "登录失败，请稍后重试");
                        return;
                    }
                    SessionContext.get().applyLoginResult(result);
                    onLoginSuccess.accept(result);
                },
                err -> {
                    setBusy(false);
                    // 账号不存在与密码错误统一文案「账号或密码错误」；数据库异常给可读提示
                    UiCommon.setError(errorLabel, UiCommon.errorText(err));
                    passwordInput.requestFocusInput();
                });
    }

    private void setBusy(boolean busy) {
        loginButton.setDisable(busy);
        loginButton.setText(busy ? "登录中…" : "登 录");
        nameField.setDisable(busy);
        passwordInput.setDisable(busy);
    }

    // ------------------------------------------------------------ 底部状态刷新

    /** 更新数据库连通状态（绿色=已连接，红色=未连接）。 */
    public void updateDbStatus(boolean ok) {
        dbDot.getStyleClass().removeAll("status-dot-ok", "status-dot-bad");
        dbDot.getStyleClass().add(ok ? "status-dot-ok" : "status-dot-bad");
        dbText.setText(ok ? "数据库：已连接" : "数据库：未连接");
    }

    private void refreshDbStatusAsync() {
        UiCommon.runAsync("数据库状态探测", () -> AppContext.getInstance().pingDatabase(),
                this::updateDbStatus, err -> updateDbStatus(false));
    }
}
