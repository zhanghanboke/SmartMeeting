package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.util.AppLogger;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.FxUtil;
import com.wbu.smartmeeting.util.Validator;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;

/**
 * 「个人中心」页：会员资料（会员名称=登录账号、联系方式可改；用户类型/会员起止/注册时间/最近登录只读）
 * + 修改密码（旧密码 / 新密码 / 确认）+ 最近充值记录。
 */
public final class ProfileView extends BorderPane implements PageView {

    private static final java.util.logging.Logger LOG = AppLogger.getLogger(ProfileView.class);

    private final MainView main;

    private final Label headerAvatar = MainView.avatarLabel("?", 58, false);
    private final Label headerName = UiCommon.label("", "text-h2");
    private final Label headerBadge = UiCommon.badge("普通用户", "gray");
    private final Label headerMeta = UiCommon.wrapLabel("", "text-sub");

    private final TextField nameField = UiCommon.textField("会员名称（4~20 位，字母开头）");
    private final TextField contactField = UiCommon.textField("11 位手机号");
    private final TextField typeField = UiCommon.readonlyField("—");
    private final TextField startField = UiCommon.readonlyField("—");
    private final TextField endField = UiCommon.readonlyField("—");
    private final TextField createField = UiCommon.readonlyField("—");
    private final TextField lastLoginField = UiCommon.readonlyField("—");
    private final Button saveButton = UiCommon.primaryButton("保存资料");
    private final Label profileInfo = UiCommon.wrapLabel("", "text-error");

    private final PasswordInput oldPwd = new PasswordInput("请输入原密码");
    private final PasswordInput newPwd = new PasswordInput("8~20 位，需同时包含字母和数字");
    private final PasswordInput confirmPwd = new PasswordInput("请再次输入新密码");
    private final Button changeButton = UiCommon.primaryButton("修改密码");
    private final Label pwdInfo = UiCommon.wrapLabel("", "text-error");

    private final ObservableList<RechargeOrder> orders = FXCollections.observableArrayList();
    private final TableView<RechargeOrder> orderTable = new TableView<>(orders);

    public ProfileView(MainView main) {
        this.main = main;
        setCenter(buildRoot());
    }

    @Override
    public String title() {
        return "个人中心";
    }

    @Override
    public void onShow() {
        setInfo(profileInfo, "", false);
        setInfo(pwdInfo, "", false);
        applyUser(SessionContext.get().getUser());
        refreshUserAsync();
        loadOrdersAsync();
    }

    // ------------------------------------------------------------ 布局

    private ScrollPane buildRoot() {
        saveButton.setOnAction(e -> doSaveProfile());
        changeButton.setOnAction(e -> doChangePassword());
        VBox header = UiCommon.card(buildHeaderRow(), headerMeta);

        VBox profileCard = UiCommon.card(
                UiCommon.h3("基本资料"),
                fieldRow("会员名称（登录账号）", nameField, "修改后下次登录请使用新会员名称（须唯一）"),
                fieldRow("联系方式", contactField, "11 位手机号"),
                fieldRow("用户类型（只读）", typeField, "由会员充值自动变为会员用户（VIP）"),
                fieldRow("会员开始时间（只读）", startField, null),
                fieldRow("会员结束时间（只读）", endField, null),
                fieldRow("注册时间（只读）", createField, null),
                fieldRow("最近登录（只读）", lastLoginField, null),
                profileInfo,
                new HBox(10, saveButton));
        VBox.setVgrow(profileCard, Priority.ALWAYS);

        VBox pwdCard = UiCommon.card(
                UiCommon.h3("修改密码"),
                UiCommon.hint("修改密码需验证原密码；新密码为 8~20 位，需同时包含字母和数字，不含空格。"),
                fieldRow("原密码", oldPwd, null),
                fieldRow("新密码", newPwd, null),
                fieldRow("确认新密码", confirmPwd, null),
                pwdInfo,
                new HBox(10, changeButton),
                UiCommon.hSpacer(),
                UiCommon.cardFlat(
                        UiCommon.h3("安全提示"),
                        UiCommon.wrapLabel("· 密码使用加盐 SHA-256 哈希存储，不保存明文。", "text-sub"),
                        UiCommon.wrapLabel("· 会员名称即登录账号，请避免使用他人已注册的名称。", "text-sub"),
                        UiCommon.wrapLabel("· 修改密码成功后，当前会话保持登录，下次登录请使用新密码。", "text-sub")));

        HBox cards = new HBox(16, profileCard, pwdCard);
        HBox.setHgrow(profileCard, Priority.ALWAYS);
        HBox.setHgrow(pwdCard, Priority.ALWAYS);
        profileCard.setPrefWidth(430);
        pwdCard.setPrefWidth(430);

        buildOrderTable();
        VBox ordersCard = UiCommon.card(new HBox(10, UiCommon.h3("最近充值记录"), UiCommon.hSpacer(),
                UiCommon.hint("最多显示最近 5 条；完整记录见「会员充值」页")), orderTable);

        VBox root = new VBox(16, header, cards, ordersCard);
        root.setPadding(new Insets(0, 2, 4, 0));

        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-padding: 0;");
        return scroll;
    }

    private HBox buildHeaderRow() {
        VBox nameBox = new VBox(6, new HBox(10, headerName, headerBadge));
        HBox row = new HBox(14, headerAvatar, nameBox);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private VBox fieldRow(String labelText, javafx.scene.Node input, String hintText) {
        VBox box = new VBox(5, UiCommon.fieldLabel(labelText), input);
        if (input instanceof TextField tf) {
            tf.setMaxWidth(Double.MAX_VALUE);
        }
        if (hintText != null && !hintText.isBlank()) {
            box.getChildren().add(UiCommon.label(hintText, "text-hint"));
        }
        return box;
    }

    private void buildOrderTable() {
        TableColumn<RechargeOrder, String> noCol = UiCommon.textColumn("订单号", 200, RechargeOrder::getOrderNo);
        TableColumn<RechargeOrder, String> typeCol = UiCommon.textColumn("套餐", 90, RechargeOrder::getMemberTypeName);
        TableColumn<RechargeOrder, String> amountCol = UiCommon.textColumn("金额", 84,
                o -> o.getAmount() == null ? "" : "¥" + o.getAmount().toPlainString());
        TableColumn<RechargeOrder, String> payCol = UiCommon.textColumn("支付方式", 132, RechargeOrder::getPayMethodLabel);
        TableColumn<RechargeOrder, String> timeCol = UiCommon.textColumn("支付时间", 168, o -> UiCommon.formatTime(o.getPayTime()));
        orderTable.getColumns().addAll(noCol, typeCol, amountCol, payCol, timeCol);
        orderTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        orderTable.setFixedCellSize(40);
        orderTable.setPrefHeight(210);
        orderTable.setMinHeight(160);
        UiCommon.setPlaceholder(orderTable, "暂无充值记录");
    }

    // ------------------------------------------------------------ 数据

    private void applyUser(User u) {
        if (u == null) {
            return;
        }
        boolean vip = u.getUserType() == UserType.VIP && u.getMemberEndTime() != null
                && u.getMemberEndTime().isAfter(LocalDateTime.now());
        headerAvatar.setText(MainView.initialOf(u.getMemberName()));
        headerName.setText(u.getMemberName());
        headerBadge.setText(UiCommon.memberTag(u));
        headerBadge.getStyleClass().removeAll("badge-green", "badge-gray");
        headerBadge.getStyleClass().add(vip ? "badge-green" : "badge-gray");
        headerMeta.setText("联系方式：" + (u.getContact() == null ? "—" : u.getContact())
                + "     注册时间：" + UiCommon.formatTime(u.getCreateTime())
                + "     最近登录：" + UiCommon.formatTime(u.getLastLoginTime()));

        if (!nameField.isFocused()) {
            nameField.setText(u.getMemberName());
        }
        if (!contactField.isFocused()) {
            contactField.setText(u.getContact() == null ? "" : u.getContact());
        }
        typeField.setText(u.getUserType() == UserType.VIP ? "会员用户（VIP）" : "普通用户（NORMAL）");
        startField.setText(u.getMemberStartTime() == null ? "—" : UiCommon.formatTime(u.getMemberStartTime()));
        endField.setText(u.getMemberEndTime() == null ? "—（未开通会员）" : UiCommon.formatTime(u.getMemberEndTime()));
        createField.setText(UiCommon.formatTime(u.getCreateTime()));
        lastLoginField.setText(UiCommon.formatTime(u.getLastLoginTime()));
    }

    private void refreshUserAsync() {
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        UiCommon.runAsync("刷新个人资料",
                () -> AppContext.getInstance().getUserService().findById(userId),
                user -> {
                    SessionContext.get().setUser(user);
                    applyUser(user);
                    main.refreshUserHeader();
                },
                err -> LOG.warning("刷新个人资料失败：" + UiCommon.errorText(err)));
    }

    private void loadOrdersAsync() {
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        UiCommon.runAsync("加载充值记录",
                () -> AppContext.getInstance().getRechargeService().listRecentOrders(userId, 5),
                list -> {
                    orders.clear();
                    if (list != null) {
                        orders.setAll(list);
                    }
                },
                err -> LOG.warning("加载充值记录失败：" + UiCommon.errorText(err)));
    }

    // ------------------------------------------------------------ 保存资料 / 改密码

    private void doSaveProfile() {
        setInfo(profileInfo, "", false);
        User u = SessionContext.get().getUser();
        if (u == null) {
            setInfo(profileInfo, "登录状态已失效，请重新登录", true);
            return;
        }
        String name = Validator.trim(nameField.getText());
        String contact = Validator.trim(contactField.getText());
        saveButton.setDisable(true);
        saveButton.setText("保存中…");
        UiCommon.runAsync("保存个人资料",
                () -> AppContext.getInstance().getUserService().updateProfile(u.getIdValue(), name, contact),
                user -> {
                    saveButton.setDisable(false);
                    saveButton.setText("保存资料");
                    SessionContext.get().setUser(user);
                    SessionContext.get().setPrefillMemberName(user.getMemberName());
                    applyUser(user);
                    main.refreshUserHeader();
                    setInfo(profileInfo, "个人资料已保存（会员名称：" + user.getMemberName() + "，联系方式：" + user.getContact() + "）", false);
                    FxUtil.infoAlert("保存成功", "个人资料已更新");
                },
                err -> {
                    saveButton.setDisable(false);
                    saveButton.setText("保存资料");
                    if (err instanceof BusinessException be) {
                        setInfo(profileInfo, be.getMessage(), true);
                    } else {
                        setInfo(profileInfo, UiCommon.errorText(err), true);
                        UiCommon.showError(err);
                    }
                });
    }

    private void doChangePassword() {
        setInfo(pwdInfo, "", false);
        User u = SessionContext.get().getUser();
        if (u == null) {
            setInfo(pwdInfo, "登录状态已失效，请重新登录", true);
            return;
        }
        String old = oldPwd.getText() == null ? "" : oldPwd.getText();
        String np = newPwd.getText() == null ? "" : newPwd.getText();
        String confirm = confirmPwd.getText() == null ? "" : confirmPwd.getText();
        if (old.isEmpty() || np.isEmpty() || confirm.isEmpty()) {
            setInfo(pwdInfo, "请填写完整的密码信息（原密码 / 新密码 / 确认新密码）", true);
            return;
        }
        if (!np.equals(confirm)) {
            setInfo(pwdInfo, "两次输入的密码不一致", true);
            confirmPwd.requestFocusInput();
            return;
        }
        changeButton.setDisable(true);
        changeButton.setText("提交中…");
        UiCommon.runAsync("修改密码",
                () -> {
                    AppContext.getInstance().getUserService().changePassword(u.getIdValue(), old, np);
                    return Boolean.TRUE;
                },
                ok -> {
                    changeButton.setDisable(false);
                    changeButton.setText("修改密码");
                    oldPwd.clear();
                    newPwd.clear();
                    confirmPwd.clear();
                    setInfo(pwdInfo, "密码修改成功，下次登录请使用新密码。", false);
                    FxUtil.infoAlert("修改成功", "密码修改成功，下次登录请使用新密码");
                },
                err -> {
                    changeButton.setDisable(false);
                    changeButton.setText("修改密码");
                    if (err instanceof BusinessException be) {
                        // 「原密码不正确」/「密码为 8~20 位，需同时包含字母和数字」
                        setInfo(pwdInfo, be.getMessage(), true);
                    } else {
                        setInfo(pwdInfo, UiCommon.errorText(err), true);
                        UiCommon.showError(err);
                    }
                });
    }

    private void setInfo(Label label, String message, boolean error) {
        boolean show = message != null && !message.isBlank();
        label.setText(show ? message : "");
        label.setVisible(show);
        label.setManaged(show);
        label.getStyleClass().removeAll("text-error", "text-ok");
        label.getStyleClass().add(error ? "text-error" : "text-ok");
    }
}
