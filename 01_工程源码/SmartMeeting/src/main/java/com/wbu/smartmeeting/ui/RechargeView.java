package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.MemberType;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.util.FxUtil;

import javafx.animation.PauseTransition;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 「会员充值」页（会议用户会员功能）：当前身份卡 + 三张套餐卡（月 30 天 ¥30.00 / 季度 90 天 ¥68.00 /
 * 年 120 天 ¥198.00）+「立即充值（模拟支付）」→ 模拟收银台（支付宝/微信模拟，二选一）→ 充值成功提示 + 订单表。
 *
 * <p>取消支付不落单、不改数据；天数与金额全部以 {@link MemberType} 为准（年会员原文 120 天）。</p>
 */
public final class RechargeView extends BorderPane implements PageView {

    private final MainView main;

    // 顶部身份卡
    private final Label avatar = MainView.avatarLabel("?", 46, false);
    private final Label nameLabel = UiCommon.label("", "text-h3");
    private final Label typeBadge = UiCommon.badge("普通用户", "gray");
    private final Label expiryLabel = UiCommon.wrapLabel("", "text-sub");
    private final Label startLabel = UiCommon.wrapLabel("", "text-hint");

    // 套餐
    private final ToggleGroup packageGroup = new ToggleGroup();
    private final Map<MemberType, ToggleButton> packageButtons = new EnumMap<>(MemberType.class);
    private MemberType selectedType = MemberType.MONTH;

    private final Button payButton = UiCommon.primaryButton("立即充值（模拟支付）");
    private final Label successLabel = UiCommon.wrapLabel("", "text-ok");

    // 订单
    private final ObservableList<RechargeOrder> orders = FXCollections.observableArrayList();
    private final TableView<RechargeOrder> orderTable = new TableView<>(orders);
    private final Label orderCount = UiCommon.label("", "text-hint");

    public RechargeView(MainView main) {
        this.main = main;
        setCenter(buildRoot());
    }

    @Override
    public String title() {
        return "会员充值";
    }

    @Override
    public void onShow() {
        successLabel.setText("");
        successLabel.setVisible(false);
        successLabel.setManaged(false);
        applyUser(SessionContext.get().getUser());
        refreshUserAsync();
        loadOrdersAsync();
    }

    // ------------------------------------------------------------ 布局

    private VBox buildRoot() {
        buildOrderTable();

        payButton.setMinWidth(190);
        payButton.setOnAction(e -> doPay());
        HBox actionRow = new HBox(14, payButton,
                UiCommon.wrapLabel("模拟支付：点击后弹出「模拟收银台」——订单摘要 → 选择支付方式 → 确认支付 → 处理进度 → 成功回执 / 失败重试（15 分钟倒计时，不接入真实支付接口、不产生真实扣款）。", "text-sub"));
        actionRow.setAlignment(Pos.CENTER_LEFT);

        successLabel.setMaxWidth(Double.MAX_VALUE);
        successLabel.setVisible(false);
        successLabel.setManaged(false);

        HBox pkgRow = new HBox(14,
                buildPackageCard(MemberType.MONTH, "首次开通 / 到期重新起算 30 天；未到期续费自动顺延 30 天"),
                buildPackageCard(MemberType.QUARTER, "90 天有效期；未到期续费在原到期时间上顺延 90 天"),
                buildPackageCard(MemberType.YEAR, "原文规定年会员 120 天（非 365 天）；未到期续费顺延 120 天"));
        for (javafx.scene.Node n : pkgRow.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
        }
        VBox packages = new VBox(10, UiCommon.h3("选择套餐"), pkgRow);
        selectPackage(MemberType.MONTH);

        VBox ordersCard = UiCommon.card(buildOrdersHeader(), orderTable);
        VBox.setVgrow(orderTable, Priority.ALWAYS);
        VBox.setVgrow(ordersCard, Priority.ALWAYS);

        VBox root = new VBox(16, buildIdentityCard(), packages, actionRow, successLabel, ordersCard);
        root.setAlignment(Pos.TOP_LEFT);
        return root;
    }

    private VBox buildIdentityCard() {
        VBox nameBox = new VBox(5, nameLabel, typeBadge);
        HBox left = new HBox(12, avatar, nameBox);
        left.setAlignment(Pos.CENTER_LEFT);
        VBox right = new VBox(3, expiryLabel, startLabel);
        right.setAlignment(Pos.CENTER_RIGHT);
        HBox row = new HBox(12, left, UiCommon.hSpacer(), right);
        row.setAlignment(Pos.CENTER_LEFT);
        return UiCommon.card(row);
    }

    private ToggleButton buildPackageCard(MemberType type, String desc) {
        Label name = UiCommon.label(type.getLabel(), "package-name");
        Label days = UiCommon.label("有效期 " + type.getDays() + " 天", "package-days");
        Label price = UiCommon.label("¥" + type.getAmount().toPlainString(), "package-price");
        Label descLabel = UiCommon.wrapLabel(desc, "package-desc");
        VBox box;
        if (type == MemberType.QUARTER) {
            Label rec = UiCommon.label("推荐", "package-rec");
            HBox head = new HBox(8, name, UiCommon.hSpacer(), rec);
            head.setAlignment(Pos.CENTER_LEFT);
            box = new VBox(6, head, days, price, descLabel);
        } else {
            box = new VBox(6, name, days, price, descLabel);
        }
        box.setAlignment(Pos.TOP_LEFT);

        ToggleButton btn = new ToggleButton();
        btn.setGraphic(box);
        btn.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        btn.getStyleClass().add("package-card");
        btn.setToggleGroup(packageGroup);
        btn.setUserData(type);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(158);
        btn.setAlignment(Pos.TOP_LEFT);
        btn.setFocusTraversable(false);
        btn.setOnAction(e -> {
            if (!btn.isSelected()) {
                btn.setSelected(true);
            }
            selectedType = type;
        });
        packageButtons.put(type, btn);
        return btn;
    }

    private void selectPackage(MemberType type) {
        ToggleButton btn = packageButtons.get(type);
        if (btn != null) {
            btn.setSelected(true);
            selectedType = type;
        }
    }

    private HBox buildOrdersHeader() {
        HBox header = new HBox(10, UiCommon.h3("最近充值记录"), UiCommon.hSpacer(), orderCount);
        header.setAlignment(Pos.CENTER_LEFT);
        return header;
    }

    private TableView<RechargeOrder> buildOrderTable() {
        TableColumn<RechargeOrder, String> noCol = UiCommon.textColumn("订单号", 200, RechargeOrder::getOrderNo);
        TableColumn<RechargeOrder, String> typeCol = UiCommon.textColumn("套餐", 90, RechargeOrder::getMemberTypeName);
        TableColumn<RechargeOrder, String> daysCol = UiCommon.textColumn("天数", 64,
                o -> o.getDurationDays() == null ? "" : o.getDurationDays() + " 天");
        TableColumn<RechargeOrder, String> amountCol = UiCommon.textColumn("金额", 84,
                o -> o.getAmount() == null ? "" : "¥" + o.getAmount().toPlainString());
        TableColumn<RechargeOrder, String> payCol = UiCommon.textColumn("支付方式", 132, RechargeOrder::getPayMethodLabel);
        TableColumn<RechargeOrder, String> timeCol = UiCommon.textColumn("支付时间", 168,
                o -> UiCommon.formatTime(o.getPayTime()));
        TableColumn<RechargeOrder, String> statusCol = UiCommon.textColumn("状态", 76,
                o -> "PAID".equalsIgnoreCase(o.getPayStatus()) ? "已支付" : (o.getPayStatus() == null ? "—" : o.getPayStatus()));
        orderTable.getColumns().addAll(noCol, typeCol, daysCol, amountCol, payCol, statusCol, timeCol);
        orderTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        orderTable.setFixedCellSize(40);
        orderTable.setMinHeight(168);
        UiCommon.setPlaceholder(orderTable, "暂无充值记录。充值成功后，订单将显示在此处（订单号 / 套餐 / 天数 / 金额 / 支付方式 / 支付时间）。");
        return orderTable;
    }

    // ------------------------------------------------------------ 数据刷新

    private void applyUser(User u) {
        if (u == null) {
            return;
        }
        avatar.setText(MainView.initialOf(u.getMemberName()));
        nameLabel.setText(u.getMemberName());
        boolean vip = u.getUserType() == UserType.VIP && u.getMemberEndTime() != null
                && u.getMemberEndTime().isAfter(LocalDateTime.now());
        typeBadge.setText(vip ? "会员用户" : "普通用户");
        typeBadge.getStyleClass().removeAll("badge-green", "badge-gray");
        typeBadge.getStyleClass().add(vip ? "badge-green" : "badge-gray");
        if (u.getMemberEndTime() == null) {
            expiryLabel.setText("会员到期时间：未开通会员");
        } else {
            expiryLabel.setText("会员到期时间：" + UiCommon.formatTime(u.getMemberEndTime())
                    + (vip ? "（" + UiCommon.daysLeftText(u.getMemberEndTime()) + "）" : "（已到期）"));
        }
        startLabel.setText("会员开始时间：" + (u.getMemberStartTime() == null ? "—" : UiCommon.formatTime(u.getMemberStartTime())));
    }

    private void refreshUserAsync() {
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        UiCommon.runAsync("刷新身份信息",
                () -> AppContext.getInstance().getUserService().findById(userId),
                user -> {
                    SessionContext.get().setUser(user);
                    applyUser(user);
                    main.refreshUserHeader();
                },
                err -> expiryLabel.setText("身份信息刷新失败：" + UiCommon.errorText(err)));
    }

    private void loadOrdersAsync() {
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        UiCommon.runAsync("加载充值记录",
                () -> AppContext.getInstance().getRechargeService().listRecentOrders(userId, 20),
                list -> {
                    orders.clear();
                    if (list != null) {
                        orders.setAll(list);
                    }
                    orderCount.setText("最近 " + orders.size() + " 条");
                },
                err -> orderCount.setText("加载失败：" + UiCommon.errorText(err)));
    }

    // ------------------------------------------------------------ 模拟支付

    private void doPay() {
        User u = SessionContext.get().getUser();
        if (u == null) {
            FxUtil.errorAlert("登录状态已失效，请重新登录");
            return;
        }
        final MemberType type = selectedType == null ? MemberType.MONTH : selectedType;
        payButton.setDisable(true);
        payButton.setText("收银台已打开…");
        CashierDialog.Outcome out;
        try {
            out = CashierDialog.open(UiCommon.windowOf(this), type, u,
                    (t, pm) -> AppContext.getInstance().getRechargeService().recharge(u.getIdValue(), t, pm));
        } finally {
            resetPayButton();
        }
        if (out == null) {
            FxUtil.infoAlert("提示", "已取消支付，本次未产生订单");
            return;
        }
        if (!out.paid()) {
            FxUtil.infoAlert("支付未完成", out.message() == null ? "支付未完成，本次未产生订单" : out.message());
            return;
        }
        onRechargeSuccess(out.order(), type);
    }

    private void resetPayButton() {
        payButton.setDisable(false);
        payButton.setText("立即充值（模拟支付）");
    }

    private void onRechargeSuccess(RechargeOrder order, MemberType type) {
        if (order == null) {
            FxUtil.errorAlert("充值失败，请重试");
            return;
        }
        String msg = "充值成功！" + type.getLabel() + " " + type.getDays() + " 天已生效，会员有效期至 "
                + UiCommon.formatTime(order.getAfterEndTime()) + "（订单号 " + order.getOrderNo() + "，状态：已支付）";
        successLabel.setText(msg);
        successLabel.setVisible(true);
        successLabel.setManaged(true);
        refreshUserAsync();
        loadOrdersAsync();
        main.refreshUserHeader();
    }
}
