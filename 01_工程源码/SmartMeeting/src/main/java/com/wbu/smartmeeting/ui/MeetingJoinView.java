package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.MeetingMember;
import com.wbu.smartmeeting.model.User;
import com.wbu.smartmeeting.util.Validator;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * 「加入会议」页（会议模块）：输入 9 位数字会议号加入会议（普通用户也可加入）。
 *
 * <p>校验文案严格按 01 §3.4：格式不符「请输入 9 位数字会议号」、不存在「会议号不存在，请检查后重试」、
 * 已结束「该会议已结束，无法加入」。加入成功打开会议室窗口。</p>
 */
public final class MeetingJoinView extends BorderPane implements PageView {

    private final MainView main;
    private final TextField meetingNoField = UiCommon.textField("请输入 9 位数字会议号");
    private final Label errorLabel = UiCommon.errorLabel();
    private final Button joinButton = UiCommon.primaryButton("加入会议");
    private final Button queryButton = UiCommon.secondaryButton("查询会议信息");
    private final Button clearButton = UiCommon.ghostButton("清空");

    private final Label infoTitle = UiCommon.label("", "text-h3");
    private final Label infoStatus = UiCommon.badge("待开始", "gray");
    private final Label infoHost = UiCommon.label("", "text-sub");
    private final Label infoCount = UiCommon.label("", "text-sub");
    private final Label infoTime = UiCommon.label("", "text-sub");
    private final VBox infoCard = UiCommon.cardFlat(infoTitle, new HBox(8, infoStatus, infoHost, infoCount), infoTime);

    public MeetingJoinView(MainView main) {
        this.main = main;
        setCenter(buildRoot());
    }

    @Override
    public String title() {
        return "加入会议";
    }

    @Override
    public void onShow() {
        UiCommon.setError(errorLabel, "");
        meetingNoField.requestFocus();
    }

    // ------------------------------------------------------------ 布局

    private VBox buildRoot() {
        // 会议号输入：仅允许数字、最多 9 位
        meetingNoField.textProperty().addListener((obs, old, cur) -> {
            if (cur == null) {
                return;
            }
            String digits = cur.replaceAll("\\D", "");
            if (digits.length() > 9) {
                digits = digits.substring(0, 9);
            }
            if (!digits.equals(cur)) {
                meetingNoField.setText(digits);
            }
        });
        meetingNoField.setMaxWidth(Double.MAX_VALUE);
        meetingNoField.setOnAction(e -> doJoin());
        meetingNoField.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-pref-height: 46; -fx-min-height: 46;");

        joinButton.setMinWidth(140);
        joinButton.setDefaultButton(true);
        joinButton.setOnAction(e -> doJoin());
        queryButton.setOnAction(e -> doQuery());
        clearButton.setOnAction(e -> {
            meetingNoField.clear();
            UiCommon.setError(errorLabel, "");
            infoCard.setVisible(false);
            infoCard.setManaged(false);
            meetingNoField.requestFocus();
        });

        infoCard.setVisible(false);
        infoCard.setManaged(false);

        VBox formCard = UiCommon.card(
                UiCommon.fieldLabel("会议号（9 位数字）"),
                meetingNoField,
                UiCommon.hint("会议号由会议创建者在创建成功后提供（9 位纯数字，首位非 0）。可先点「查询会议信息」确认会议主题与状态。"),
                errorLabel,
                new HBox(10, joinButton, queryButton, clearButton),
                infoCard);

        VBox tips = UiCommon.card(
                UiCommon.h3("加入会议说明"),
                UiCommon.wrapLabel("· 会议状态为「待开始」「进行中」时可加入；「已结束」的会议不可再加入（可在「我的会议」中查看纪要）。", "text-sub"),
                UiCommon.wrapLabel("· 普通用户（未开通会员）可以加入他人会议；主持人才能开始/结束会议、共享屏幕与触发录制。", "text-sub"),
                UiCommon.wrapLabel("· 同一账号重复加入同一会议不会产生重复的参会记录。", "text-sub"));

        VBox root = new VBox(16, formCard, tips);
        root.setMaxWidth(600);
        root.setAlignment(Pos.TOP_LEFT);
        root.setPadding(new Insets(0));
        return root;
    }

    // ------------------------------------------------------------ 交互

    private void doJoin() {
        UiCommon.setError(errorLabel, "");
        User u = SessionContext.get().getUser();
        if (u == null) {
            UiCommon.setError(errorLabel, "登录状态已失效，请重新登录");
            return;
        }
        String no = Validator.trim(meetingNoField.getText());
        if (!Validator.isMeetingNo(no)) {
            UiCommon.setError(errorLabel, Validator.MSG_MEETING_NO_FORMAT);
            meetingNoField.requestFocus();
            return;
        }
        setBusy(true);
        UiCommon.runAsync("加入会议",
                () -> AppContext.getInstance().getMeetingService().joinByNo(no, u.getIdValue()),
                meeting -> {
                    setBusy(false);
                    meetingNoField.clear();
                    main.openRoom(meeting.getMeetingNo());
                },
                err -> {
                    setBusy(false);
                    // 「请输入 9 位数字会议号」/「会议号不存在，请检查后重试」/「该会议已结束，无法加入」
                    UiCommon.setError(errorLabel, UiCommon.errorText(err));
                });
    }

    private void doQuery() {
        UiCommon.setError(errorLabel, "");
        String no = Validator.trim(meetingNoField.getText());
        if (!Validator.isMeetingNo(no)) {
            UiCommon.setError(errorLabel, Validator.MSG_MEETING_NO_FORMAT);
            meetingNoField.requestFocus();
            return;
        }
        queryButton.setDisable(true);
        UiCommon.runAsync("查询会议信息", () -> {
            Meeting meeting = AppContext.getInstance().getMeetingService().findByNo(no);
            List<MeetingMember> members = AppContext.getInstance().getMeetingService().listMembers(no);
            return new Object[]{meeting, members};
        }, result -> {
            queryButton.setDisable(false);
            Meeting m = (Meeting) result[0];
            @SuppressWarnings("unchecked")
            List<MeetingMember> members = (List<MeetingMember>) result[1];
            showInfo(m, members);
        }, err -> {
            queryButton.setDisable(false);
            infoCard.setVisible(false);
            infoCard.setManaged(false);
            UiCommon.setError(errorLabel, UiCommon.errorText(err));
        });
    }

    private void showInfo(Meeting m, List<MeetingMember> members) {
        MeetingMember host = null;
        for (MeetingMember mm : members) {
            if (mm.isHost()) {
                host = mm;
                break;
            }
        }
        infoTitle.setText(m.getTitle());
        infoStatus.setText(UiCommon.statusLabel(m.getStatus()));
        infoStatus.getStyleClass().removeAll("badge-green", "badge-gray", "badge-amber", "badge-blue", "badge-red");
        infoStatus.getStyleClass().add("badge-" + UiCommon.statusVariant(m.getStatus()));
        infoHost.setText("主持人：" + (host == null ? "—" : host.getMemberName()));
        infoCount.setText("参会人数：" + (members == null ? 0 : members.size()));
        infoTime.setText("开始时间：" + (m.getActualStartTime() == null ? "尚未开始" : UiCommon.formatTime(m.getActualStartTime())));
        infoCard.setVisible(true);
        infoCard.setManaged(true);
    }

    private void setBusy(boolean busy) {
        joinButton.setDisable(busy);
        joinButton.setText(busy ? "加入中…" : "加入会议");
        queryButton.setDisable(busy);
        meetingNoField.setDisable(busy);
    }
}
