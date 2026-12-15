package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.model.RechargeOrder;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.MemberType;
import com.wbu.smartmeeting.util.BusinessException;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.function.BiFunction;

/**
 * 「模拟收银台」——在**不接入真实支付 API、不产生真实扣款**的前提下，尽量贴近真实在线支付体验的流程状态机：
 *
 * <pre>
 *   【选支付方式】订单摘要 + 支付方式卡片（支付宝（模拟）/ 微信支付（模拟））+ 15:00 支付倒计时
 *        │ 确认支付
 *        ▼
 *   【支付处理中】步骤进度（1/3 创建订单并锁定会员账户 → 2/3 请求支付渠道 → 3/3 等待支付结果确认）+ 进度环（不可关闭）
 *        │ 后台调用 RechargeService.recharge 单事务落单/更新会员
 *        ├─ 成功 ──▶ 【支付成功】回执：订单号 / 模拟交易流水号 / 支付方式 / 实付金额 / 支付时间 / 会员套餐 / 会员有效期至 / 支付状态
 *        └─ 失败/超时 ──▶ 【支付失败 / 支付超时】原因 + [重新支付] / [关闭]（未扣款、无会员变更）
 *   选单阶段点「取消」或窗口关闭 ──▶ 取消（不落单）；处理中禁止关闭；倒计时归零 ──▶ 支付超时状态（未创建订单）
 * </pre>
 *
 * <p>真正的下单/改会员仍走 {@code RechargeService.recharge}（单事务、FOR UPDATE、20 位订单号），收银台只负责
 * 「选择 → 处理 → 回执」的流程与状态反馈；模拟交易流水号由订单号派生（ALI/WXP + 18 位），仅用于展示。</p>
 */
public final class CashierDialog {

    /** 收银台返回：paid=true 时带真实 RechargeOrder / 模拟交易流水号；取消返回 null；失败返回 paid=false + message。 */
    public record Outcome(boolean paid, RechargeOrder order, String tradeNo, String message) {
    }

    /** 支付倒计时（秒）：15 分钟，模拟真实收银台「订单超时」。 */
    private static final int PAY_TIMEOUT_SECONDS = 15 * 60;

    private CashierDialog() {
    }

    /**
     * 以模态窗口打开模拟收银台并等待用户完成/取消。
     *
     * @param owner 父窗口（可为 null）
     * @param type  已选套餐
     * @param user  当前用户（显示原会员到期时间）
     * @param pay   真正支付动作：(套餐, 支付方式) → 订单（后台线程调用）
     * @return 支付结果（取消时为 null）
     */
    public static Outcome open(Window owner, MemberType type, User user,
                               BiFunction<MemberType, String, RechargeOrder> pay) {
        Session session = new Session(owner, type, user, pay);
        return session.run();
    }

    // ============================================================ 会话（一次收银台流程）

    private static final class Session {
        enum State { CHOOSE, PROCESSING, SUCCESS, FAILED }

        private final Window owner;
        private final MemberType type;
        private final User user;
        private final BiFunction<MemberType, String, RechargeOrder> pay;

        private final Stage stage = new Stage();
        private final StackPane root = new StackPane();
        private final ToggleGroup payGroup = new ToggleGroup();
        private final Label countdownLabel = UiCommon.label("", "cashier-countdown");
        /** 答辩演示用：正常流程 / 模拟支付失败 / 模拟支付超时（仅演示异常状态，不落单不扣款）。 */
        private final ComboBox<String> demoBox = new ComboBox<>();
        private static final String DEMO_NORMAL = "正常支付（默认）";
        private static final String DEMO_FAIL = "演示：模拟支付失败";
        private static final String DEMO_TIMEOUT = "演示：模拟支付超时";

        private String payMethod = "ALIPAY_SIM";
        private int remainSec = PAY_TIMEOUT_SECONDS;
        private Timeline countdown;
        private State state = State.CHOOSE;
        private Outcome outcome;

        Session(Window owner, MemberType type, User user, BiFunction<MemberType, String, RechargeOrder> pay) {
            this.owner = owner;
            this.type = type;
            this.user = user;
            this.pay = pay;
        }

        Outcome run() {
            root.getStyleClass().add("cashier-root");
            root.setPadding(new Insets(22, 26, 20, 26));
            root.setAlignment(Pos.TOP_CENTER);
            Scene scene = new Scene(root, 560, 660);
            UiCommon.applyStyles(scene);
            stage.setTitle("模拟收银台");
            if (owner != null) {
                stage.initOwner(owner);
            }
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setResizable(false);
            Brand.applyIcon(stage);
            stage.setScene(scene);
            stage.setOnCloseRequest(e -> {
                if (state == State.PROCESSING) {
                    // 真实收银台在支付请求处理中一般不允许直接关闭，避免状态不明
                    e.consume();
                    return;
                }
                outcome = null;
                stopTimer();
                stage.close();
            });
            showChoosePane(true);
            stage.showAndWait();
            stopTimer();
            return outcome;
        }

        // -------------------------------------------------------- 状态：选支付方式

        private void showChoosePane(boolean startTimer) {
            state = State.CHOOSE;
            if (startTimer) {
                remainSec = PAY_TIMEOUT_SECONDS;
                startTimer();
            }
            updateCountdownLabel();

            Label title = UiCommon.h2("模拟收银台");
            Label merchant = UiCommon.label("武商院智会 · 会员服务中心", "text-hint");
            HBox header = new HBox(8, title, UiCommon.hSpacer(), countdownLabel);
            header.setAlignment(Pos.CENTER_LEFT);

            // 订单摘要
            VBox bill = UiCommon.cardFlat(
                    payRow("商        品", type.getLabel() + "（" + type.getDays() + " 天）"),
                    payRow("会员到期", user == null || user.getMemberEndTime() == null
                            ? "未开通（支付成功后立即生效）"
                            : UiCommon.formatTime(user.getMemberEndTime()) + "（未到期，支付后顺延 " + type.getDays() + " 天）"),
                    new Region(),
                    amountRow());

            // 支付方式卡片
            payGroup.getToggles().clear();
            alipayBtn = buildPayCard("ALIPAY_SIM", "支付宝（模拟）", "推荐 · 即时到账", "支");
            wechatBtn = buildPayCard("WECHAT_SIM", "微信支付（模拟）", "常用 · 即时到账", "微");
            alipayBtn.setSelected(true);
            payMethod = "ALIPAY_SIM";
            HBox payCards = new HBox(12, alipayBtn, wechatBtn);
            payCards.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(alipayBtn, Priority.ALWAYS);
            HBox.setHgrow(wechatBtn, Priority.ALWAYS);

            // 演示分支选择（答辩演示用：正常 / 模拟失败 / 模拟超时）
            if (demoBox.getItems().isEmpty()) {
                demoBox.getItems().setAll(DEMO_NORMAL, DEMO_FAIL, DEMO_TIMEOUT);
                demoBox.getStyleClass().add("cashier-demo");
                demoBox.setMinWidth(190);
                demoBox.setPrefWidth(190);
                demoBox.setMaxWidth(190);
            }
            demoBox.setValue(DEMO_NORMAL);
            Label demoKey = UiCommon.label("演示分支", "kv-key");
            demoKey.setMinWidth(56);
            HBox demoRow = new HBox(8, demoKey, demoBox);
            demoRow.setAlignment(Pos.CENTER_LEFT);
            Label demoHint = UiCommon.wrapLabel("答辩演示用：选择后本次支付走对应异常分支（不落单、不扣款，可点「重新支付」回到正常流程）", "text-hint");
            demoHint.setMaxWidth(Double.MAX_VALUE);

            Label hint = UiCommon.wrapLabel("本收银台为模拟支付（不接入真实支付宝 / 微信），不会产生真实扣款；"
                    + "确认支付后将依次展示「支付处理中 → 支付结果回执」。支付有效时间 15:00，超时订单自动失效。", "text-hint");
            hint.setMaxWidth(Double.MAX_VALUE);

            Button cancel = UiCommon.secondaryButton("取消");
            cancel.setMinWidth(96);
            cancel.setOnAction(e -> {
                outcome = null;
                stopTimer();
                stage.close();
            });
            Button confirm = UiCommon.primaryButton("确认支付");
            confirm.setMinWidth(130);
            confirm.setDefaultButton(true);
            confirm.setGraphic(Icons.icon("lock", 14, "#FFFFFF"));
            confirm.setGraphicTextGap(7);
            confirm.setOnAction(e -> startPay(demoBox.getValue()));
            HBox buttons = new HBox(10, UiCommon.hSpacer(), cancel, confirm);
            buttons.setAlignment(Pos.CENTER_RIGHT);

            VBox pane = new VBox(12, header, bill,
                    UiCommon.h3("选择支付方式"), payCards, hint, demoRow, demoHint, buttons);
            pane.setAlignment(Pos.TOP_LEFT);
            root.getChildren().setAll(pane);
        }

        private ToggleButton alipayBtn;
        private ToggleButton wechatBtn;

        private HBox amountRow() {
            Label key = UiCommon.label("应付金额", "kv-key");
            key.setMinWidth(88);
            Label amount = UiCommon.label("¥" + type.getAmount().toPlainString(), "cashier-amount");
            HBox row = new HBox(8, key, UiCommon.hSpacer(), amount);
            row.setAlignment(Pos.CENTER_LEFT);
            return row;
        }

        private HBox payRow(String key, String value) {
            Label k = UiCommon.label(key, "kv-key");
            k.setMinWidth(88);
            Label v = UiCommon.wrapLabel(value, "kv-val");
            v.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(v, Priority.ALWAYS);
            HBox row = new HBox(8, k, v);
            row.setAlignment(Pos.CENTER_LEFT);
            return row;
        }

        private ToggleButton buildPayCard(String method, String name, String desc, String glyph) {
            Label icon = UiCommon.label(glyph, "pay-ico", "ALIPAY_SIM".equals(method) ? "pay-ico-alipay" : "pay-ico-wechat");
            Label nameL = UiCommon.label(name, "pay-name");
            Label descL = UiCommon.label(desc, "pay-desc");
            VBox text = new VBox(1, nameL, descL);
            HBox box = new HBox(10, icon, text);
            box.setAlignment(Pos.CENTER_LEFT);

            ToggleButton btn = new ToggleButton();
            btn.setGraphic(box);
            btn.setUserData(method);
            btn.setToggleGroup(payGroup);
            btn.getStyleClass().add("pay-card");
            btn.setMaxWidth(Double.MAX_VALUE);
            btn.setPrefHeight(72);
            btn.setAlignment(Pos.CENTER_LEFT);
            btn.setFocusTraversable(false);
            btn.setOnAction(e -> {
                if (!btn.isSelected()) {
                    btn.setSelected(true); // 单选：不允许取消已选项
                }
                payMethod = method;
            });
            return btn;
        }

        // -------------------------------------------------------- 倒计时（15:00）

        private void startTimer() {
            stopTimer();
            countdown = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
                if (state != State.CHOOSE) {
                    return;
                }
                remainSec--;
                if (remainSec <= 0) {
                    remainSec = 0;
                    stopTimer();
                    showFailedPane("支付超时：本次收银台 15 分钟内未完成支付，订单未创建、未产生任何扣款，请重新发起。", true);
                } else {
                    updateCountdownLabel();
                }
            }));
            countdown.setCycleCount(Timeline.INDEFINITE);
            countdown.play();
        }

        private void stopTimer() {
            if (countdown != null) {
                countdown.stop();
                countdown = null;
            }
        }

        private void updateCountdownLabel() {
            int mm = Math.max(0, remainSec) / 60;
            int ss = Math.max(0, remainSec) % 60;
            countdownLabel.setText(String.format("支付剩余 %02d:%02d", mm, ss));
        }

        // -------------------------------------------------------- 状态：支付处理中

        private void startPay(String demoMode) {
            if (state != State.CHOOSE) {
                return;
            }
            state = State.PROCESSING;
            final String demo = demoMode == null ? DEMO_NORMAL : demoMode;
            stopTimer();

            ProgressIndicator spinner = new ProgressIndicator();
            spinner.setPrefSize(48, 48);
            spinner.setMinSize(48, 48);
            spinner.setMaxSize(48, 48);
            spinner.getStyleClass().add("cashier-spinner");

            Label title = UiCommon.h2("支付处理中");
            Label sub = UiCommon.wrapLabel("正在向 " + payMethodLabel(payMethod) + " 发起模拟支付请求，请稍候（请勿关闭窗口）…", "text-sub");
            sub.setMaxWidth(Double.MAX_VALUE);
            VBox subBox = new VBox(4, title, sub);
            HBox.setHgrow(subBox, Priority.ALWAYS);
            Label stepLabel = UiCommon.label("第 1/3 步 · 正在创建订单并锁定会员账户…", "cashier-step-label");
            stepLabel.setWrapText(true);

            VBox steps = new VBox(8,
                    stepRow("1", "创建订单（锁定会员账户，生成 20 位订单号）"),
                    stepRow("2", "跳转至 " + payMethodLabel(payMethod) + " 收银台并确认付款"),
                    stepRow("3", "等待支付渠道返回结果并写入订单 / 会员有效期"));
            steps.getStyleClass().add("cashier-steps");

            VBox card = UiCommon.cardFlat(
                    new HBox(14, spinner, subBox),
                    new Region(),
                    steps,
                    stepLabel);
            ((HBox) card.getChildren().get(0)).setAlignment(Pos.CENTER_LEFT);

            Label hint = UiCommon.wrapLabel("模拟支付：此阶段不会真实扣款，但会按真实流程依次完成「下单 → 请求支付 → 确认结果」。", "text-hint");
            hint.setMaxWidth(Double.MAX_VALUE);

            VBox pane = new VBox(18, card, hint);
            pane.setAlignment(Pos.TOP_LEFT);
            root.getChildren().setAll(pane);

            // 步骤文案推进 → 发起真实充值事务（后台线程）
            Timeline tl = new Timeline(
                    new KeyFrame(Duration.ZERO, e -> stepLabel.setText("第 1/3 步 · 正在创建订单并锁定会员账户…")),
                    new KeyFrame(Duration.millis(450), e -> {
                        stepLabel.setText("第 2/3 步 · 正在请求 " + payMethodLabel(payMethod) + " 完成付款…");
                    }),
                    new KeyFrame(Duration.millis(900), e -> stepLabel.setText("第 3/3 步 · 等待支付结果确认（请勿关闭窗口）…")),
                    new KeyFrame(Duration.millis(1450), e -> callPay(payMethod, demo)));
            tl.play();
        }

        private Node stepRow(String no, String text) {
            Label num = UiCommon.label(no, "cashier-step-no");
            Label body = UiCommon.wrapLabel(text, "cashier-step-text");
            body.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(body, Priority.ALWAYS);
            HBox row = new HBox(9, num, body);
            row.setAlignment(Pos.CENTER_LEFT);
            return row;
        }

        private void callPay(String method, String demoMode) {
            // 答辩演示异常分支：处理进度走完后直接进入「支付失败 / 支付超时」，不调用充值事务、不落单不扣款
            if (DEMO_FAIL.equals(demoMode)) {
                Platform.runLater(() -> {
                    if (stage.isShowing()) {
                        showFailedPane("支付失败：支付渠道返回失败（演示：余额不足），本次未扣款、未产生订单。", false);
                    }
                });
                return;
            }
            if (DEMO_TIMEOUT.equals(demoMode)) {
                Platform.runLater(() -> {
                    if (stage.isShowing()) {
                        showFailedPane("支付超时：支付渠道在 15 分钟内未返回支付结果（演示：模拟超时），本次未扣款、未产生订单。", true);
                    }
                });
                return;
            }
            final MemberType t = type;
            Thread worker = new Thread(() -> {
                try {
                    RechargeOrder order = pay.apply(t, method);
                    String tradeNo = tradeNoOf(method, order == null ? "" : order.getOrderNo());
                    Platform.runLater(() -> {
                        if (!stage.isShowing()) {
                            return;
                        }
                        if (order == null) {
                            showFailedPane("支付失败：未生成订单（系统繁忙），本次未产生扣款，请重试。", false);
                            return;
                        }
                        outcome = new Outcome(true, order, tradeNo, "支付成功");
                        showSuccessPane(order, tradeNo);
                    });
                } catch (Throwable ex) {
                    String msg = ex instanceof BusinessException
                            ? ex.getMessage()
                            : (ex.getMessage() == null || ex.getMessage().isBlank() ? ex.toString() : ex.getMessage());
                    Platform.runLater(() -> {
                        if (!stage.isShowing()) {
                            return;
                        }
                        showFailedPane("支付失败：" + msg + "。本次未产生扣款与会员变更。", false);
                    });
                }
            }, "cashier-pay");
            worker.setDaemon(true);
            worker.start();
        }

        // -------------------------------------------------------- 状态：成功回执

        private void showSuccessPane(RechargeOrder order, String tradeNo) {
            state = State.SUCCESS;
            stopTimer();

            StackPane badge = new StackPane(UiCommon.label("✓", "cashier-ok-glyph"));
            badge.getStyleClass().add("cashier-ok-icon");
            badge.setMinSize(62, 62);
            badge.setPrefSize(62, 62);
            badge.setMaxSize(62, 62);
            Label title = UiCommon.label("支付成功", "cashier-title");
            Label sub = UiCommon.label("会员已即时生效 · 模拟支付未产生真实扣款", "text-sub");
            VBox head = new VBox(8, badge, title, sub);
            head.setAlignment(Pos.CENTER);

            VBox receipt = UiCommon.cardFlat(
                    payRow("订  单  号", order.getOrderNo()),
                    payRow("交易流水号", tradeNo + "（模拟）"),
                    payRow("支付方式", order.getPayMethodLabel()),
                    payRow("实付金额", "¥" + (order.getAmount() == null ? type.getAmount().toPlainString() : order.getAmount().toPlainString())),
                    payRow("支付时间", UiCommon.formatTime(order.getPayTime())),
                    payRow("会员套餐", order.getMemberTypeName() + " · " + order.getDurationDays() + " 天"),
                    payRow("会员有效期至", UiCommon.formatTime(order.getAfterEndTime())),
                    payRow("支付状态", "已支付（PAID）· 即时到账"));

            Label hint = UiCommon.wrapLabel("以上为模拟支付回执：订单与会员有效期已写入数据库，可在本页「最近充值记录」查看。", "text-hint");
            hint.setMaxWidth(Double.MAX_VALUE);

            Button done = UiCommon.primaryButton("完成");
            done.setMinWidth(130);
            done.setDefaultButton(true);
            done.setOnAction(e -> {
                stage.close();
            });
            HBox buttons = new HBox(10, UiCommon.hSpacer(), done);
            buttons.setAlignment(Pos.CENTER_RIGHT);

            VBox pane = new VBox(14, head, receipt, hint, buttons);
            pane.setAlignment(Pos.TOP_LEFT);
            root.getChildren().setAll(pane);
        }

        // -------------------------------------------------------- 状态：失败 / 超时

        private void showFailedPane(String message, boolean timeout) {
            state = State.FAILED;
            stopTimer();
            outcome = new Outcome(false, null, null, message);

            StackPane badge = new StackPane(UiCommon.label("!", "cashier-fail-glyph"));
            badge.getStyleClass().add("cashier-fail-icon");
            badge.setMinSize(58, 58);
            badge.setPrefSize(58, 58);
            badge.setMaxSize(58, 58);
            Label title = UiCommon.label(timeout ? "支付超时" : "支付失败", "cashier-title");
            Label sub = UiCommon.wrapLabel(message == null ? "支付未完成" : message, "text-sub");
            sub.setMaxWidth(480);
            sub.setWrapText(true);
            VBox head = new VBox(8, badge, title, sub);
            head.setAlignment(Pos.CENTER);

            Label hint = UiCommon.wrapLabel("本次操作未创建订单、未扣款、未变更会员有效期；可点击「重新支付」再次发起模拟支付。", "text-hint");
            hint.setMaxWidth(Double.MAX_VALUE);

            Button close = UiCommon.secondaryButton("关闭");
            close.setMinWidth(96);
            close.setOnAction(e -> stage.close());
            Button retry = UiCommon.primaryButton("重新支付");
            retry.setMinWidth(120);
            retry.setDefaultButton(true);
            retry.setOnAction(e -> {
                outcome = null;
                showChoosePane(true);
            });
            HBox buttons = new HBox(10, UiCommon.hSpacer(), close, retry);
            buttons.setAlignment(Pos.CENTER_RIGHT);

            VBox pane = new VBox(16, head, hint, buttons);
            pane.setAlignment(Pos.TOP_LEFT);
            root.getChildren().setAll(pane);
        }

        // -------------------------------------------------------- 小工具

        private static String payMethodLabel(String method) {
            return "WECHAT_SIM".equals(method) ? "微信支付（模拟）" : "支付宝（模拟）";
        }

        /** 模拟交易流水号：ALI/WXP + 订单号后 18 位（共 21 位，仅展示用）。 */
        private static String tradeNoOf(String method, String orderNo) {
            String digits = orderNo == null ? "" : orderNo;
            if (digits.startsWith("SM")) {
                digits = digits.substring(2);
            }
            return ("WECHAT_SIM".equals(method) ? "WXP" : "ALI") + digits;
        }
    }
}
