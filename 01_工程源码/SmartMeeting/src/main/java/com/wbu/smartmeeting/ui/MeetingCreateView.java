package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.model.enums.UserType;
import com.wbu.smartmeeting.util.BusinessException;
import com.wbu.smartmeeting.util.ErrorCode;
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

/**
 * 「创建会议」页（会议模块）：显示当前会员状态 → 输入会议主题（1~50 字符）→ 创建。
 *
 * <p>非有效会员点击创建 → 弹「该功能仅会员可用，是否前往充值？」（[去充值] / [取消]），不写库；
 * 成功后弹窗显示 9 位会议号（可复制）与 [进入会议室] / [返回列表]。</p>
 */
public final class MeetingCreateView extends BorderPane implements PageView {

    private final MainView main;
    private final Label avatar = MainView.avatarLabel("?", 44, false);
    private final Label nameLabel = UiCommon.label("", "text-h3");
    private final Label typeBadge = UiCommon.badge("普通用户", "gray");
    private final Label statusDetail = UiCommon.wrapLabel("", "text-sub");
    private final TextField titleField = UiCommon.textField("请输入 1~50 个字符的会议主题");
    private final Label counter = UiCommon.label("0 / 50", "text-hint");
    private final Label errorLabel = UiCommon.errorLabel();
    private final Button createButton = UiCommon.primaryButton("创建会议");

    public MeetingCreateView(MainView main) {
        this.main = main;
        setCenter(buildRoot());
    }

    @Override
    public String title() {
        return "创建会议";
    }

    @Override
    public void onShow() {
        refreshStatus();
        updateCounter();
        titleField.requestFocus();
    }

    // ------------------------------------------------------------ 布局

    private VBox buildRoot() {
        // 当前会员状态条
        VBox info = new VBox(6, nameLabel, typeBadge);
        info.setAlignment(Pos.CENTER_LEFT);
        HBox top = new HBox(12, avatar, info, UiCommon.hSpacer(), UiCommon.label("会员状态", "text-hint"));
        top.setAlignment(Pos.CENTER_LEFT);
        VBox statusCard = UiCommon.card(top, statusDetail);
        statusCard.setMaxWidth(760);

        // 表单
        HBox labelRow = new HBox(8, UiCommon.fieldLabel("会议主题"), UiCommon.hSpacer(), counter);
        labelRow.setAlignment(Pos.CENTER_LEFT);
        titleField.setMaxWidth(Double.MAX_VALUE);
        titleField.textProperty().addListener((obs, old, cur) -> updateCounter());
        titleField.setOnAction(e -> doCreate());

        createButton.setMinWidth(140);
        createButton.setDefaultButton(true);
        createButton.setOnAction(e -> doCreate());
        Button resetButton = UiCommon.secondaryButton("清空");
        resetButton.setOnAction(e -> {
            titleField.clear();
            UiCommon.setError(errorLabel, "");
            updateCounter();
            titleField.requestFocus();
        });

        VBox form = new VBox(8,
                UiCommon.h2("新建会议"),
                UiCommon.sub("会议创建后状态为「待开始」，生成 9 位数字会议号并可分享给参会人。"),
                UiCommon.hSpacer(),
                labelRow,
                titleField,
                UiCommon.hint("主题去首尾空格后 1~50 个字符；创建成功后会议号不可修改。"),
                errorLabel,
                new HBox(10, createButton, resetButton));
        form.setPadding(new Insets(8, 0, 0, 0));

        VBox rules = UiCommon.card(
                UiCommon.h3("说明"),
                UiCommon.wrapLabel("· 仅「有效会员」可创建会议（普通用户请先前往「会员充值」开通）；普通用户可直接加入他人会议。", "text-sub"),
                UiCommon.wrapLabel("· 创建成功后进入会议室，主持人点击「开始会议」后自动开始屏幕/音视频录制（FFmpeg），结束会议时保存 MP4。", "text-sub"),
                UiCommon.wrapLabel("· 会议结束后自动调用本地 Whisper 转写生成会议纪要（minutes/meeting_{会议号}.txt）并入库，可在「纪要查询」按关键字检索。", "text-sub"),
                UiCommon.wrapLabel("· 设备（摄像头/麦克风/屏幕共享）开关在会议室页面底部设置；开始会议前需至少开启摄像头或屏幕共享。", "text-sub"));

        VBox root = new VBox(16, statusCard, form, rules);
        root.setMaxWidth(860);
        root.setAlignment(Pos.TOP_LEFT);
        return root;
    }

    private void updateCounter() {
        int len = titleField.getText() == null ? 0 : titleField.getText().length();
        counter.setText(len + " / " + Validator.TITLE_MAX_LENGTH);
        counter.getStyleClass().removeAll("text-hint", "text-error");
        counter.getStyleClass().add(len > Validator.TITLE_MAX_LENGTH ? "text-error" : "text-hint");
    }

    // ------------------------------------------------------------ 会员状态

    private void refreshStatus() {
        applyUser(SessionContext.get().getUser());
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        UiCommon.runAsync("刷新会员状态",
                () -> AppContext.getInstance().getUserService().findById(userId),
                user -> {
                    SessionContext.get().setUser(user);
                    applyUser(user);
                    main.refreshUserHeader();
                },
                err -> {
                    // 刷新失败不打断创建操作，提示在状态条上
                    statusDetail.setText("会员状态刷新失败：" + UiCommon.errorText(err));
                });
    }

    private void applyUser(User u) {
        if (u == null) {
            return;
        }
        nameLabel.setText(u.getMemberName());
        avatar.setText(MainView.initialOf(u.getMemberName()));
        boolean vip = u.getUserType() == UserType.VIP && u.getMemberEndTime() != null
                && u.getMemberEndTime().isAfter(java.time.LocalDateTime.now());
        typeBadge.setText(vip ? "有效会员" : "普通用户");
        typeBadge.getStyleClass().removeAll("badge-green", "badge-gray");
        typeBadge.getStyleClass().add(vip ? "badge-green" : "badge-gray");
        statusDetail.setText(vip
                ? "会员有效期至 " + UiCommon.formatTime(u.getMemberEndTime()) + "（" + UiCommon.daysLeftText(u.getMemberEndTime())
                + "），可创建会议。"
                : (u.getMemberEndTime() != null
                ? "会员已于 " + UiCommon.formatTime(u.getMemberEndTime()) + " 到期，续费后可创建会议。"
                : "普通用户（可加入会议，创建会议需开通会员）。"));
    }

    // ------------------------------------------------------------ 创建

    private void doCreate() {
        UiCommon.setError(errorLabel, "");
        User u = SessionContext.get().getUser();
        if (u == null) {
            UiCommon.setError(errorLabel, "登录状态已失效，请重新登录");
            return;
        }
        String title = Validator.trim(titleField.getText());
        if (!SessionContext.get().isVipNow()) {
            promptRecharge();
            return;
        }
        if (title.isEmpty() || title.length() > Validator.TITLE_MAX_LENGTH) {
            UiCommon.setError(errorLabel, Validator.MSG_TITLE);
            return;
        }
        setBusy(true);
        UiCommon.runAsync("创建会议",
                () -> AppContext.getInstance().getMeetingService().createMeeting(title, u.getIdValue()),
                meeting -> {
                    setBusy(false);
                    handleCreated(meeting);
                },
                err -> {
                    setBusy(false);
                    if (err instanceof BusinessException be && be.is(ErrorCode.MEMBER_REQUIRED)) {
                        // 后端判定非有效会员（如会员刚过期）：同样引导去充值，不写库
                        SessionContext.get().setUser(u);
                        promptRecharge();
                        return;
                    }
                    if (err instanceof BusinessException be) {
                        UiCommon.setError(errorLabel, be.getMessage());
                        return;
                    }
                    UiCommon.showError(err);
                });
    }

    /** 非会员拦截：固定文案 + [去充值] / [取消]。 */
    private void promptRecharge() {
        VBox content = new VBox(10,
                UiCommon.h2("该功能仅会员可用"),
                UiCommon.wrapLabel("该功能仅会员可用，是否前往充值？", "text-value"),
                UiCommon.hint("普通用户可加入会议；创建会议、开始/结束会议与录制需开通会员。"
                        + "套餐：月会员 30 天 ¥30.00 / 季度会员 90 天 ¥68.00 / 年会员 120 天 ¥198.00（模拟支付）。"));
        String choice = UiCommon.showModalDialog(UiCommon.windowOf(this), "会员权限提示", content, 470,
                "去充值|btn-primary", "取消|btn-secondary");
        if ("去充值".equals(choice)) {
            main.navigate(MainView.PAGE_RECHARGE);
        }
    }

    private void handleCreated(Meeting meeting) {
        if (meeting == null || meeting.getMeetingNo() == null) {
            UiCommon.setError(errorLabel, "会议创建失败，请重试");
            return;
        }
        titleField.clear();
        updateCounter();

        Label noLabel = UiCommon.label(meeting.getMeetingNo(), "meeting-no-big");
        Button copyButton = UiCommon.secondaryButton("复制会议号");
        copyButton.setMinWidth(110);
        copyButton.setOnAction(e -> {
            if (UiCommon.copyText(meeting.getMeetingNo())) {
                copyButton.setText("已复制");
            } else {
                copyButton.setText("复制失败");
            }
        });
        HBox noRow = new HBox(14, noLabel, copyButton);
        noRow.setAlignment(Pos.CENTER_LEFT);

        Label noKey = UiCommon.label("会议号", "kv-key");
        noKey.setMinWidth(86);
        HBox noLine = new HBox(8, noKey, noRow);
        noLine.setAlignment(Pos.CENTER_LEFT);

        VBox infoCard = UiCommon.cardFlat(
                UiCommon.kvRow("会议主题", meeting.getTitle()),
                UiCommon.kvRow("会议状态", "待开始（SCHEDULED）"),
                noLine,
                UiCommon.kvRow("主 持 人", SessionContext.get().memberName()));

        VBox content = new VBox(12,
                UiCommon.h2("会议创建成功"),
                UiCommon.wrapLabel("请将 9 位会议号告知参会人：参会人登录后在「加入会议」输入会议号即可加入。", "text-sub"),
                infoCard,
                UiCommon.hint("进入会议室后，点击底部「开始会议」会自动开始录制；结束后自动生成会议纪要。"));

        String choice = UiCommon.showModalDialog(UiCommon.windowOf(this), "会议创建成功", content, 500,
                "进入会议室|btn-primary", "返回列表|btn-secondary");
        if ("进入会议室".equals(choice)) {
            main.openRoom(meeting.getMeetingNo());
        } else {
            main.navigate(MainView.PAGE_MEETINGS);
        }
    }

    private void setBusy(boolean busy) {
        createButton.setDisable(busy);
        createButton.setText(busy ? "创建中…" : "创建会议");
        titleField.setDisable(busy);
    }
}
