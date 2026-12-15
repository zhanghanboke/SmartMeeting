package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.dto.RegisterRequest;
import com.wbu.smartmeeting.util.FxUtil;
import com.wbu.smartmeeting.util.Validator;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;

/**
 * 注册页（模块 1 会议注册模块）：会员名称 / 密码 / 确认密码 / 联系方式 + 三个只读展示字段
 * （用户类型固定「普通用户」、会员开始时间「—」、会员结束时间「—」、创建时间当前时间）。
 *
 * <p>入库由 {@code UserService.register} 完成：user_type=NORMAL、两个会员时间为 NULL、create_time=服务端当前时间。</p>
 */
public final class RegisterView extends BorderPane {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TextField nameField = UiCommon.textField("4~20 位，字母开头，仅字母/数字/下划线");
    private final PasswordInput pwdInput = new PasswordInput("8~20 位，需同时包含字母和数字");
    private final PasswordInput confirmInput = new PasswordInput("请再次输入密码");
    private final TextField contactField = UiCommon.textField("请输入 11 位手机号");
    private final TextField userTypeField = UiCommon.readonlyField("普通用户");
    private final TextField startField = UiCommon.readonlyField("—");
    private final TextField endField = UiCommon.readonlyField("—");
    private final TextField createTimeField = UiCommon.readonlyField(LocalDateTime.now().format(FMT));

    private final Label errorLabel = UiCommon.errorLabel();
    private final Button registerButton = UiCommon.primaryButton("注 册");
    private final Button resetButton = UiCommon.secondaryButton("重 置");
    private final Button backButton = UiCommon.linkButton("← 返回登录");

    private Runnable onBack = () -> {
    };
    private Consumer<String> onRegistered = name -> {
    };

    public RegisterView() {
        getStyleClass().add("register-root");
        setTop(buildHeader());
        setCenter(buildBody());
        setBottom(buildFooter());
    }

    // ------------------------------------------------------------ 回调

    public void setOnBack(Runnable onBack) {
        this.onBack = onBack == null ? () -> {
        } : onBack;
    }

    /** 注册成功回调：入参为已注册的会员名称（回登录页时回填）。 */
    public void setOnRegistered(Consumer<String> onRegistered) {
        this.onRegistered = onRegistered == null ? n -> {
        } : onRegistered;
    }

    // ------------------------------------------------------------ 布局

    private HBox buildHeader() {
        backButton.setOnAction(e -> onBack.run());
        Label title = UiCommon.h1("注册会员账号");
        Label sub = UiCommon.sub("注册即获得普通用户账号（可加入会议）；创建会议需开通会员。会员起止时间由充值产生。");
        VBox box = new VBox(6, title, sub);
        HBox header = new HBox(16, backButton, box);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(16, 40, 6, 30));
        return header;
    }

    private HBox buildBody() {
        nameField.setMaxWidth(Double.MAX_VALUE);
        pwdInput.setMaxWidth(Double.MAX_VALUE);
        confirmInput.setMaxWidth(Double.MAX_VALUE);
        contactField.setMaxWidth(Double.MAX_VALUE);

        VBox form = new VBox(8,
                fieldRow("会员名称 *", nameField, "4~20 位，字母开头，仅含字母、数字、下划线；会员名称即登录账号"),
                fieldRow("密码 *", pwdInput, "8~20 位，需同时包含字母和数字，不含空格"),
                fieldRow("确认密码 *", confirmInput, "需与上方密码一致"),
                fieldRow("联系方式 *", contactField, "11 位手机号，用于会员联系（不唯一）"),
                errorLabel);
        form.setMaxWidth(470);
        HBox.setHgrow(form, Priority.ALWAYS);

        // 右侧：注册字段只读展示（任务书 6 字段中的后 4 项）
        VBox readonly = UiCommon.card(
                UiCommon.h3("注册信息预览（只读）"),
                fieldRow("用户类型", userTypeField, null),
                fieldRow("会员开始时间", startField, "注册时为「—」，由充值成功时写入"),
                fieldRow("会员结束时间", endField, "注册时为「—」，由充值成功时写入"),
                fieldRow("创建时间", createTimeField, "服务端当前时间，提交时写入数据库"),
                UiCommon.hint("说明：注册页不提供「用户类型 / 套餐」选择控件——用户类型固定写 NORMAL，会员身份只能通过「会员充值 → 模拟支付」获得。"));
        readonly.setPrefWidth(348);
        readonly.setMinWidth(330);

        HBox body = new HBox(26, form, readonly);
        body.setAlignment(Pos.TOP_LEFT);
        body.setPadding(new Insets(4, 40, 4, 30));
        return body;
    }

    private HBox buildFooter() {
        registerButton.setMinWidth(130);
        registerButton.setDefaultButton(true);
        registerButton.setOnAction(e -> doRegister());
        resetButton.setMinWidth(96);
        resetButton.setOnAction(e -> resetForm());
        HBox footer = new HBox(12, registerButton, resetButton);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setPadding(new Insets(4, 40, 16, 30));
        return footer;
    }

    private VBox fieldRow(String labelText, javafx.scene.Node input, String hintText) {
        VBox box = new VBox(4, UiCommon.fieldLabel(labelText), input);
        if (hintText != null && !hintText.isBlank()) {
            box.getChildren().add(UiCommon.label(hintText, "text-hint"));
        }
        return box;
    }

    // ------------------------------------------------------------ 交互

    private void resetForm() {
        nameField.clear();
        pwdInput.clear();
        confirmInput.clear();
        contactField.clear();
        createTimeField.setText(LocalDateTime.now().format(FMT));
        UiCommon.setError(errorLabel, "");
        nameField.requestFocus();
    }

    private void doRegister() {
        UiCommon.setError(errorLabel, "");
        String name = Validator.trim(nameField.getText());
        String raw = pwdInput.getText() == null ? "" : pwdInput.getText();
        String confirm = confirmInput.getText() == null ? "" : confirmInput.getText();
        String contact = Validator.trim(contactField.getText());
        RegisterRequest req = new RegisterRequest(name, raw, confirm, contact);

        setBusy(true);
        UiCommon.runAsync("注册", () -> AppContext.getInstance().getUserService().register(req),
                user -> {
                    setBusy(false);
                    handleRegistered(user);
                },
                err -> {
                    setBusy(false);
                    // 校验/重名/数据库异常的固定文案均为 BusinessException.getMessage()
                    UiCommon.setError(errorLabel, UiCommon.errorText(err));
                });
    }

    private void handleRegistered(User user) {
        String name = user == null ? Validator.trim(nameField.getText()) : user.getMemberName();
        createTimeField.setText(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .format(user != null && user.getCreateTime() != null ? user.getCreateTime() : LocalDateTime.now()));
        FxUtil.infoAlert("注册成功", "注册成功，请使用会员名称登录");
        resetForm();
        onRegistered.accept(name);
    }

    private void setBusy(boolean busy) {
        registerButton.setDisable(busy);
        registerButton.setText(busy ? "注册中…" : "注 册");
        resetButton.setDisable(busy);
        nameField.setDisable(busy);
        pwdInput.setDisable(busy);
        confirmInput.setDisable(busy);
        contactField.setDisable(busy);
    }
}
