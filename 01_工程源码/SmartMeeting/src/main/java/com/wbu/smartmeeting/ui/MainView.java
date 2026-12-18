package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.AppEventBus;
import com.wbu.smartmeeting.event.MeetingChangedEvent;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.FxUtil;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 主界面壳：左侧导航（Logo + 当前用户卡片 + 6 个导航项 + 退出登录）+ 顶部标题栏（页面标题 + 会员状态 pill + 用户）
 * + 中部 {@code StackPane} 路由区。
 *
 * <p>路由：{@link #navigate(String)} 切换子页面并调用其 {@code onShow()} 刷新；
 * 同时提供打开会议室窗口 {@link #openRoom(String)} 与纪要详情窗口 {@link #openMinutesDetail(String)}。</p>
 */
public final class MainView extends BorderPane {

    private static final Logger LOG = AppLogger.getLogger(MainView.class);

    public static final String PAGE_MEETINGS = "meetings";
    public static final String PAGE_CREATE = "create";
    public static final String PAGE_JOIN = "join";
    public static final String PAGE_RECHARGE = "recharge";
    public static final String PAGE_MINUTES = "minutes";
    public static final String PAGE_PROFILE = "profile";

    private final ViewNavigator navigator;

    private final Map<String, ToggleButton> navButtons = new LinkedHashMap<>();
    private final Map<String, PageView> pages = new LinkedHashMap<>();
    // M3(b)：按会议号去重会议室 / 纪要详情窗口（同一账号重复打开只前置已有窗口，避免双窗口串帧/抢设备）
    private final Map<String, Stage> roomStages = new java.util.HashMap<>();
    private final Map<String, Stage> minutesStages = new java.util.HashMap<>();
    private final ToggleGroup navGroup = new ToggleGroup();

    private final Label pageTitle = UiCommon.label("我的会议", "page-title");
    private final Label pill = UiCommon.label("普通用户", "pill", "pill-normal");
    private final Label topUserName = UiCommon.label("", "text-sub");
    private final Label avatarLabel = avatarLabel("?", 36, false);
    private final Label topAvatar = avatarLabel("?", 30, true);
    private final Label sideName = UiCommon.label("", "text-h3");
    private final Label sideTag = UiCommon.badge("普通用户", "gray");
    private final Label noticeText = UiCommon.wrapLabel("", "notice-text");
    private final HBox noticeBar = new HBox(noticeText);

    private final StackPane content = new StackPane();

    private MyMeetingsView meetingsView;
    private MeetingCreateView createView;
    private MeetingJoinView joinView;
    private RechargeView rechargeView;
    private MinutesQueryView queryView;
    private ProfileView profileView;

    private String currentKey;
    private final Consumer<MeetingChangedEvent> meetingChangedHandler = this::onMeetingChanged;

    public MainView(ViewNavigator navigator) {
        this.navigator = navigator;
        getStyleClass().add("main-root");

        setLeft(buildSidebar());
        setTop(buildTop());
        setCenter(buildContent());

        // 子页面（构造期只建控件，不查库；onShow 时才刷新）
        meetingsView = new MyMeetingsView(this);
        createView = new MeetingCreateView(this);
        joinView = new MeetingJoinView(this);
        rechargeView = new RechargeView(this);
        queryView = new MinutesQueryView(this);
        profileView = new ProfileView(this);

        pages.put(PAGE_MEETINGS, meetingsView);
        pages.put(PAGE_CREATE, createView);
        pages.put(PAGE_JOIN, joinView);
        pages.put(PAGE_RECHARGE, rechargeView);
        pages.put(PAGE_MINUTES, queryView);
        pages.put(PAGE_PROFILE, profileView);

        AppEventBus.getInstance().subscribe(MeetingChangedEvent.class, meetingChangedHandler);
        refreshUserHeader();
    }

    // ------------------------------------------------------------ 生命周期

    /** 主界面首次显示（登录成功后调用一次）。 */
    public void onShown() {
        navigate(PAGE_MEETINGS);
        if (SessionContext.get().isExpiredAtLogin() && !SessionContext.get().getLoginMessage().isBlank()) {
            showNotice(SessionContext.get().getLoginMessage());
            FxUtil.infoAlert("会员提醒", SessionContext.get().getLoginMessage());
        }
    }

    /** 退出登录 / 切换账号前释放订阅。 */
    public void dispose() {
        try {
            AppEventBus.getInstance().unsubscribe(MeetingChangedEvent.class, meetingChangedHandler);
        } catch (RuntimeException e) {
            LOG.log(Level.FINE, "退订事件失败：" + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------ 侧栏

    private VBox buildSidebar() {
        StackPane mark = new StackPane(Brand.logo(34));
        mark.getStyleClass().add("sidebar-logo");
        mark.setMinSize(42, 42);
        mark.setPrefSize(42, 42);
        mark.setMaxSize(42, 42);
        VBox brandBox = new VBox(1, UiCommon.label(Brand.NAME_ZH, "sidebar-title"),
                UiCommon.label("WBU MEET · 智能会议", "sidebar-sub"));
        HBox brandRow = new HBox(11, mark, brandBox);
        brandRow.setAlignment(Pos.CENTER_LEFT);

        VBox userInfo = new VBox(4, sideName, sideTag);
        userInfo.setAlignment(Pos.CENTER_LEFT);
        HBox userCard = new HBox(10, avatarLabel, userInfo);
        userCard.getStyleClass().add("user-card");
        userCard.setAlignment(Pos.CENTER_LEFT);

        VBox nav = new VBox(5,
                navButton(PAGE_MEETINGS, "我的会议", "calendar"),
                navButton(PAGE_CREATE, "创建会议", "plus"),
                navButton(PAGE_JOIN, "加入会议", "login"),
                navButton(PAGE_RECHARGE, "会员充值", "wallet"),
                navButton(PAGE_MINUTES, "纪要查询", "search"),
                navButton(PAGE_PROFILE, "个人中心", "person"));

        Button logout = UiCommon.button("退出登录", "logout-button");
        logout.setGraphic(Icons.iconCss("logout", 15, "logout-icon"));
        logout.setGraphicTextGap(8);
        logout.setMaxWidth(Double.MAX_VALUE);
        logout.setFocusTraversable(false);
        logout.setOnAction(e -> {
            if (FxUtil.confirmAlert("退出登录", "确定要退出登录吗？")) {
                navigator.logout();
            }
        });

        VBox side = new VBox(14, brandRow, userCard, nav, UiCommon.vSpacer(), logout);
        side.getStyleClass().add("sidebar");
        side.setPrefWidth(232);
        side.setMinWidth(232);
        VBox.setMargin(nav, new Insets(6, 0, 0, 0));
        return side;
    }

    private ToggleButton navButton(String key, String text, String icon) {
        ToggleButton b = new ToggleButton(text);
        b.setGraphic(Icons.iconCss(icon, 17, "nav-icon"));
        b.setGraphicTextGap(11);
        b.getStyleClass().add("nav-item");
        b.setToggleGroup(navGroup);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setFocusTraversable(false);
        b.setUserData(key);
        b.setOnAction(e -> {
            if (!b.isSelected()) {
                b.setSelected(true);
            }
            if (!key.equals(currentKey)) {
                navigate(key);
            }
        });
        navButtons.put(key, b);
        return b;
    }

    // ------------------------------------------------------------ 顶栏

    private VBox buildTop() {
        HBox bar = new HBox(12, pageTitle, UiCommon.hSpacer(), pill, topAvatar, topUserName);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("topbar");

        noticeBar.getStyleClass().add("notice-bar");
        noticeBar.setAlignment(Pos.CENTER_LEFT);
        noticeBar.setVisible(false);
        noticeBar.setManaged(false);
        VBox.setMargin(noticeBar, new Insets(10, 24, 0, 24));
        HBox.setHgrow(noticeText, Priority.ALWAYS);
        noticeText.setMaxWidth(Double.MAX_VALUE);

        VBox top = new VBox(bar, noticeBar);
        return top;
    }

    private StackPane buildContent() {
        content.getStyleClass().add("content-area");
        content.setAlignment(Pos.TOP_LEFT);
        return content;
    }

    /** 顶部横幅提示（会员到期降级等）。 */
    public void showNotice(String message) {
        if (message == null || message.isBlank()) {
            noticeBar.setVisible(false);
            noticeBar.setManaged(false);
            return;
        }
        noticeText.setText(message);
        noticeBar.setVisible(true);
        noticeBar.setManaged(true);
    }

    // ------------------------------------------------------------ 路由

    /** 切换页面（title / 内容 / 导航选中态 / 顶部用户信息 / 页面刷新）。 */
    public void navigate(String key) {
        PageView page = pages.get(key);
        if (page == null || !(page instanceof Node node)) {
            return;
        }
        currentKey = key;
        ToggleButton btn = navButtons.get(key);
        if (btn != null && !btn.isSelected()) {
            btn.setSelected(true);
        }
        pageTitle.setText(page.title());
        content.getChildren().setAll(node);
        // 页面切换轻盈淡入（现代化过渡）
        node.setOpacity(0);
        javafx.animation.FadeTransition ft = new javafx.animation.FadeTransition(javafx.util.Duration.millis(200), node);
        ft.setFromValue(0);
        ft.setToValue(1);
        ft.play();
        refreshUserHeader();
        refreshUserAsync();
        try {
            page.onShow();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "页面刷新失败：" + key + " -> " + e.getMessage(), e);
            FxUtil.errorAlert(UiCommon.errorText(e));
        }
    }

    /** 当前页面 key。 */
    public String currentKey() {
        return currentKey;
    }

    /** 刷新侧栏/顶栏的用户与会员身份显示（充值、改资料后调用）。 */
    public void refreshUserHeader() {
        User u = SessionContext.get().getUser();
        if (u == null) {
            return;
        }
        String name = u.getMemberName() == null ? "" : u.getMemberName();
        sideName.setText(name);
        topUserName.setText(name);
        avatarLabel.setText(initialOf(name));
        topAvatar.setText(initialOf(name));

        String tag = UiCommon.memberTag(u);
        boolean vip = SessionContext.get().isVipNow();
        sideTag.setText(tag);
        sideTag.getStyleClass().removeAll("badge-green", "badge-gray", "badge-blue", "badge-amber", "badge-red");
        sideTag.getStyleClass().add(vip ? "badge-green" : "badge-gray");

        pill.setText(tag);
        pill.getStyleClass().removeAll("pill-vip", "pill-normal");
        pill.getStyleClass().add(vip ? "pill-vip" : "pill-normal");
    }

    /** 后台按主键重新拉取当前用户（会员到期/充值后的最新状态），失败静默。 */
    private void refreshUserAsync() {
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        UiCommon.runAsync("刷新用户信息",
                () -> AppContext.getInstance().getUserService().findById(userId),
                user -> {
                    SessionContext.get().setUser(user);
                    refreshUserHeader();
                },
                err -> LOG.fine("刷新用户信息失败：" + UiCommon.errorText(err)));
    }

    private void onMeetingChanged(MeetingChangedEvent event) {
        if (event == null) {
            return;
        }
        if (PAGE_MEETINGS.equals(currentKey)) {
            meetingsView.refreshAsync();
        }
    }

    /** 会议室关闭后静默刷新「我的会议」列表（仅当该页正在显示）。 */
    public void refreshMeetingsQuietly() {
        if (PAGE_MEETINGS.equals(currentKey) && meetingsView != null) {
            meetingsView.refreshAsync();
        }
    }

    // ------------------------------------------------------------ 窗口级入口

    /** 打开会议室窗口（1280×800；已结束会议由控制器以只读态展示纪要状态/全文）。 */
    public void openRoom(String meetingNo) {
        if (meetingNo == null || meetingNo.isBlank()) {
            return;
        }
        Stage exist = roomStages.get(meetingNo);
        if (exist != null && exist.isShowing()) {
            if (exist.isIconified()) {
                exist.setIconified(false);
            }
            exist.toFront();
            exist.requestFocus();
            return;
        }
        try {
            MeetingRoomView view = new MeetingRoomView(this, meetingNo);
            Stage stage = new Stage();
            Brand.applyIcon(stage);
            Window owner = UiCommon.windowOf(this);
            if (owner != null) {
                stage.initOwner(owner);
            }
            stage.setTitle("会议室 · " + meetingNo);
            Scene scene = new Scene(view, 1280, 800);
            UiCommon.applyStyles(scene);
            stage.setScene(scene);
            stage.setMinWidth(1120);
            stage.setMinHeight(720);
            roomStages.put(meetingNo, stage);
            stage.setOnHidden(e -> roomStages.remove(meetingNo));
            view.start(stage);
            stage.show();
        } catch (RuntimeException e) {
            roomStages.remove(meetingNo);
            LOG.log(Level.WARNING, "打开会议室失败：" + e.getMessage(), e);
            FxUtil.errorAlert("打开会议室失败：" + UiCommon.errorText(e));
        }
    }

    /** 打开纪要详情窗口（只读文本 + 打开文件所在目录 + 主持人可重新生成）。 */
    public void openMinutesDetail(String meetingNo, String keyword) {
        if (meetingNo == null || meetingNo.isBlank()) {
            return;
        }
        Stage exist = minutesStages.get(meetingNo);
        if (exist != null && exist.isShowing()) {
            if (exist.isIconified()) {
                exist.setIconified(false);
            }
            exist.toFront();
            exist.requestFocus();
            return;
        }
        try {
            MinutesDetailView view = new MinutesDetailView(this, meetingNo, keyword);
            Stage stage = new Stage();
            Brand.applyIcon(stage);
            Window owner = UiCommon.windowOf(this);
            if (owner != null) {
                stage.initOwner(owner);
            }
            stage.setTitle("会议纪要 · " + meetingNo);
            Scene scene = new Scene(view, 1000, 760);
            UiCommon.applyStyles(scene);
            stage.setScene(scene);
            stage.setMinWidth(880);
            stage.setMinHeight(640);
            minutesStages.put(meetingNo, stage);
            stage.setOnHidden(e -> minutesStages.remove(meetingNo));
            view.start(stage);
            stage.show();
        } catch (RuntimeException e) {
            minutesStages.remove(meetingNo);
            LOG.log(Level.WARNING, "打开纪要详情失败：" + e.getMessage(), e);
            FxUtil.errorAlert("打开会议纪要失败：" + UiCommon.errorText(e));
        }
    }

    // ------------------------------------------------------------ 小工具

    /** 圆形头像 Label（首字符）；内联设置尺寸，样式来自 CSS 的 .avatar / .avatar-soft。 */
    public static Label avatarLabel(String name, double size, boolean soft) {
        Label l = UiCommon.label(initialOf(name), soft ? "avatar-soft" : "avatar");
        l.setStyle("-fx-font-size: " + Math.round(size * 0.42) + "px;"
                + "-fx-min-width: " + size + "; -fx-min-height: " + size + ";"
                + "-fx-pref-width: " + size + "; -fx-pref-height: " + size + ";"
                + "-fx-max-width: " + size + "; -fx-max-height: " + size + ";");
        return l;
    }

    public static String initialOf(String name) {
        if (name == null || name.isBlank()) {
            return "?";
        }
        return name.trim().substring(0, 1).toUpperCase();
    }
}
