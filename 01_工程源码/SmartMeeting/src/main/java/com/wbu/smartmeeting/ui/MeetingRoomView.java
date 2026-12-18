package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.media.client.MemberView;
import com.wbu.smartmeeting.model.enums.MeetingStatus;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.List;
import java.util.function.Consumer;

/**
 * 会议室页（View，只搭控件；逻辑全部在 {@link MeetingRoomController}）。
 *
 * <p>布局：左＝屏幕共享主画面 960×540（自适应缩放，深色占位「等待屏幕共享…」）+ 右下角摄像头小窗 240×135；
 * 右＝会议信息 / 参会人列表（姓名 + 角色 + 屏/摄/麦 ●）/ 纪要状态条；底＝开始会议 / 结束会议 /
 * 共享屏幕、摄像头、麦克风复选框 / ● 录制中 00:00:12 / 重新生成纪要 / 离开会议室。</p>
 */
public final class MeetingRoomView extends BorderPane {

    private final MainView main;
    private final String meetingNo;

    // 画面
    private final ImageView screenView = new ImageView();
    private final ImageView cameraView = new ImageView();
    private final Label screenPlaceholder = UiCommon.label("等待屏幕共享…", "video-placeholder");
    private final Label cameraPlaceholder = UiCommon.label("摄像头未开启", "cam-placeholder");
    private final StackPane videoStage = new StackPane();
    private final StackPane camStage = new StackPane();

    // 顶栏
    private final Label titleLabel = UiCommon.label("加载中…", "text-h2");
    private final Label statusBadge = UiCommon.badge("待开始", "amber");
    private final Label hintLabel = UiCommon.wrapLabel("", "room-hint");
    /** 会议倒计时（动态效果：剩余时间倒计时，<=5 分钟高亮）。 */
    private final Label countdownLabel = UiCommon.label("", "countdown-chip");

    // 本机设备选择（摄像头 / 麦克风 下拉 + 刷新）
    private final ComboBox<String> cameraBox = new ComboBox<>();
    private final ComboBox<String> micBox = new ComboBox<>();
    private final Button refreshDevicesButton = UiCommon.secondaryButton("刷新");
    private boolean updatingDevices;
    /** 会议时长选择（分钟，仅主持人在待开始状态可调；开始后用其作为倒计时总时长）。 */
    private final ComboBox<Integer> durationBox = new ComboBox<>();
    private boolean updatingDuration;
    private Consumer<Integer> onDurationChanged = m -> {
    };
    private Consumer<String> onCameraDeviceChanged = s -> {
    };
    private Consumer<String> onMicDeviceChanged = s -> {
    };
    private Runnable onRefreshDevices = () -> {
    };

    // 右侧
    private final Label meetingNoLabel = UiCommon.label("", "meeting-no-big");
    private final Button copyNoButton = UiCommon.secondaryButton("复制");
    private final Label titleValue = UiCommon.wrapLabel("—", "kv-val");
    private final Label hostValue = UiCommon.label("—", "kv-val");
    private final Label roleValue = UiCommon.label("—", "kv-val");
    private final ObservableList<MemberView> members = FXCollections.observableArrayList();
    private final ListView<MemberView> memberList = new ListView<>(members);
    private final Label membersTitle = UiCommon.label("参会人（0）", "room-panel-title");

    private final Label minutesBanner = UiCommon.wrapLabel("", "minutes-banner", "minutes-info");
    private final Button openMinutesButton = UiCommon.secondaryButton("查看纪要");
    private final Button regenerateButton = UiCommon.secondaryButton("重新生成纪要");

    // 底部
    private final Button startButton = UiCommon.primaryButton("开始会议");
    private final Button endButton = UiCommon.dangerButton("结束会议");
    private final CheckBox screenCheck = new CheckBox("共享屏幕");
    private final CheckBox cameraCheck = new CheckBox("摄像头");
    private final CheckBox micCheck = new CheckBox("麦克风");
    private final Label recordLabel = UiCommon.label("● 录制中 00:00:00", "recording-label");
    private final Button leaveButton = UiCommon.secondaryButton("离开会议室");
    private final Label roleHintLabel = UiCommon.wrapLabel("", "room-hint");

    private MeetingRoomController controller;
    private Stage stage;
    private boolean isHost;
    private MeetingStatus status = MeetingStatus.SCHEDULED;
    private boolean busy;
    private boolean updatingChecks;

    public MeetingRoomView(MainView main, String meetingNo) {
        this.main = main;
        this.meetingNo = meetingNo == null ? "" : meetingNo;
        getStyleClass().add("room-root");
        startButton.setGraphic(Icons.icon("play", 13, "#FFFFFF"));
        endButton.setGraphic(Icons.icon("stop", 11, "#FFFFFF"));
        leaveButton.setGraphic(Icons.icon("logout", 13, "#475569"));
        startButton.setGraphicTextGap(7);
        endButton.setGraphicTextGap(7);
        leaveButton.setGraphicTextGap(7);
        countdownLabel.setVisible(false);
        countdownLabel.setManaged(false);
        meetingNoLabel.setText(this.meetingNo);
        setTop(buildTop());
        setCenter(buildCenter());
        setBottom(buildBottom());
        refreshControls();
    }

    /** 由 MainView 在窗口创建后调用：建控制器、接事件、启动会话。 */
    public void start(Stage stage) {
        this.stage = stage;
        this.controller = new MeetingRoomController(this, main, meetingNo);
        wireActions();
        stage.setOnCloseRequest(e -> controller.handleCloseRequest(e));
        controller.start();
    }

    // ------------------------------------------------------------ 布局：顶栏

    private HBox buildTop() {
        hintLabel.setMaxWidth(560);
        hintLabel.setAlignment(Pos.CENTER_RIGHT);
        HBox bar = new HBox(12, titleLabel, statusBadge, countdownLabel, UiCommon.hSpacer(), hintLabel);
        bar.getStyleClass().add("room-topbar");
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // ------------------------------------------------------------ 布局：中部

    private HBox buildCenter() {
        // 主画面 + 摄像头小窗
        screenView.setPreserveRatio(true);
        screenView.setSmooth(true);
        screenView.fitWidthProperty().bind(videoStage.widthProperty().subtract(2));
        screenView.fitHeightProperty().bind(videoStage.heightProperty().subtract(2));
        screenPlaceholder.setMouseTransparent(true);

        cameraView.setFitWidth(238);
        cameraView.setFitHeight(133);
        cameraView.setPreserveRatio(true);
        cameraView.setSmooth(true);
        camStage.getChildren().setAll(cameraView, cameraPlaceholder);
        camStage.getStyleClass().add("cam-stage");
        camStage.setMinSize(240, 135);
        camStage.setPrefSize(240, 135);
        camStage.setMaxSize(240, 135);

        videoStage.getChildren().setAll(screenView, screenPlaceholder, camStage);
        videoStage.getStyleClass().add("video-stage");
        videoStage.setMinSize(520, 300);
        StackPane.setAlignment(camStage, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(camStage, new Insets(0, 16, 16, 0));
        HBox.setHgrow(videoStage, Priority.ALWAYS);

        HBox center = new HBox(12, videoStage, buildSidePanel());
        center.setPadding(new Insets(12, 12, 10, 12));
        return center;
    }

    private VBox buildSidePanel() {
        // 会议信息
        copyNoButton.setMinWidth(70);
        copyNoButton.setOnAction(e -> {
            if (UiCommon.copyText(meetingNo)) {
                copyNoButton.setText("已复制");
            } else {
                copyNoButton.setText("复制失败");
            }
        });
        HBox noRow = new HBox(8, meetingNoLabel, UiCommon.hSpacer(), copyNoButton);
        noRow.setAlignment(Pos.CENTER_LEFT);

        Label noKey = UiCommon.label("会议号", "kv-key");
        Label titleKey = UiCommon.label("会议主题", "kv-key");
        Label hostKey = UiCommon.label("主 持 人", "kv-key");
        Label roleKey = UiCommon.label("我的身份", "kv-key");
        durationBox.getStyleClass().add("duration-combo");
        durationBox.setPrefWidth(104);
        durationBox.setPromptText("时长");
        durationBox.setOnAction(e -> {
            if (!updatingDuration && durationBox.getValue() != null) {
                onDurationChanged.accept(durationBox.getValue());
            }
        });
        Label durKey = UiCommon.label("会议时长", "kv-key");
        durKey.setMinWidth(48);
        HBox durRow = new HBox(8, durKey, UiCommon.hSpacer(), durationBox, UiCommon.label("分钟", "kv-key"));
        durRow.setAlignment(Pos.CENTER_LEFT);

        VBox infoPanel = new VBox(6,
                noRow,
                new HBox(8, titleKey, titleValue),
                new HBox(8, hostKey, hostValue),
                new HBox(8, roleKey, roleValue),
                durRow);
        infoPanel.getStyleClass().add("room-panel");
        titleValue.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titleValue, Priority.ALWAYS);
        HBox row1 = (HBox) infoPanel.getChildren().get(1);
        HBox.setHgrow(titleValue, Priority.ALWAYS);
        row1.setAlignment(Pos.TOP_LEFT);

        // 参会人
        memberList.setItems(members);
        memberList.getStyleClass().add("member-list");
        memberList.setFocusTraversable(false);
        memberList.setPlaceholder(UiCommon.label("暂无参会人", "text-sub"));
        memberList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(MemberView m, boolean empty) {
                super.updateItem(m, empty);
                setText(null);
                setGraphic(empty || m == null ? null : buildMemberCell(m));
            }
        });
        VBox.setVgrow(memberList, Priority.ALWAYS);
        VBox memberPanel = new VBox(8, membersTitle, memberList);
        memberPanel.getStyleClass().add("room-panel");
        VBox.setVgrow(memberPanel, Priority.ALWAYS);

        // 纪要
        minutesBanner.setMaxWidth(Double.MAX_VALUE);
        minutesBanner.setVisible(false);
        minutesBanner.setManaged(false);
        openMinutesButton.setVisible(false);
        openMinutesButton.setManaged(false);
        regenerateButton.setDisable(true);
        HBox minutesButtons = new HBox(8, openMinutesButton, regenerateButton);
        minutesButtons.setAlignment(Pos.CENTER_LEFT);
        VBox minutesPanel = new VBox(8, UiCommon.label("会议纪要", "room-panel-title"), minutesBanner, minutesButtons);
        minutesPanel.getStyleClass().add("room-panel");

        // 本机设备选择：摄像头 / 麦克风 下拉 + 刷新（配合底部胶囊开关手动启停）
        refreshDevicesButton.getStyleClass().add("device-refresh");
        refreshDevicesButton.setOnAction(e -> onRefreshDevices.run());
        cameraBox.getStyleClass().add("device-combo");
        micBox.getStyleClass().add("device-combo");
        cameraBox.setMaxWidth(Double.MAX_VALUE);
        micBox.setMaxWidth(Double.MAX_VALUE);
        cameraBox.setPromptText("未检测到摄像头");
        micBox.setPromptText("未检测到麦克风");
        cameraBox.setOnAction(e -> {
            if (!updatingDevices && cameraBox.getValue() != null) {
                onCameraDeviceChanged.accept(cameraBox.getValue());
            }
        });
        micBox.setOnAction(e -> {
            if (!updatingDevices && micBox.getValue() != null) {
                onMicDeviceChanged.accept(micBox.getValue());
            }
        });
        HBox devHead = new HBox(8, UiCommon.label("本机设备", "room-panel-title"), UiCommon.hSpacer(), refreshDevicesButton);
        devHead.setAlignment(Pos.CENTER_LEFT);
        VBox devicePanel = new VBox(8, devHead,
                deviceRow("摄像头", cameraBox), deviceRow("麦克风", micBox),
                UiCommon.wrapLabel("底部胶囊手动开关，此处可切换具体设备。", "text-hint"));
        devicePanel.getStyleClass().add("room-panel");

        VBox side = new VBox(10, infoPanel, devicePanel, memberPanel, minutesPanel);
        side.setPrefWidth(306);
        side.setMinWidth(306);
        side.setMaxWidth(306);
        return side;
    }

    /** 参会人一行：姓名（主持人标） + 角色 + 屏/摄/麦 三个小圆点（绿=开）。 */
    private HBox buildMemberCell(MemberView m) {
        Label name = UiCommon.label(m.memberName() == null ? "?" : m.memberName(), "member-name");
        Label role = UiCommon.label(m.host() ? "主持人" : "参会者", "member-role");
        VBox nameBox = new VBox(1, name, role);

        Label dotScreen = dot(m.screen(), "屏幕共享");
        Label dotCamera = dot(m.camera(), "摄像头");
        Label dotMic = dot(m.mic(), "麦克风");
        HBox dots = new HBox(5, dotScreen, dotCamera, dotMic);
        dots.setAlignment(Pos.CENTER_RIGHT);

        HBox cell = new HBox(8, nameBox, UiCommon.hSpacer(), dots);
        cell.getStyleClass().add("member-cell");
        cell.setAlignment(Pos.CENTER_LEFT);
        return cell;
    }

    private Label dot(boolean on, String tip) {
        Label d = UiCommon.label("●", on ? "dot-on" : "dot-off");
        d.setTooltip(new Tooltip(tip + (on ? "：已开启" : "：未开启")));
        return d;
    }

    private HBox deviceRow(String label, ComboBox<String> box) {
        Label key = UiCommon.label(label, "kv-key");
        key.setMinWidth(48);
        HBox.setHgrow(box, Priority.ALWAYS);
        HBox row = new HBox(8, key, box);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    // ------------------------------------------------------------ 布局：底栏

    private VBox buildBottom() {
        startButton.setMinWidth(110);
        endButton.setMinWidth(110);
        leaveButton.setMinWidth(110);
        screenCheck.setTooltip(new Tooltip("共享屏幕（仅主持人可开启）"));
        cameraCheck.setTooltip(new Tooltip("本地摄像头采集（开启后发送给其他参会人）"));
        micCheck.setTooltip(new Tooltip("本地麦克风采集（16kHz PCM，开启后发送给其他参会人）"));

        recordLabel.setVisible(false);
        recordLabel.setManaged(false);

        HBox row = new HBox(10, startButton, endButton, sep(), screenCheck, cameraCheck, micCheck,
                UiCommon.hSpacer(), recordLabel, leaveButton);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("room-bottombar");

        roleHintLabel.setMaxWidth(Double.MAX_VALUE);
        roleHintLabel.setPadding(new Insets(0, 18, 8, 18));
        roleHintLabel.setStyle("-fx-background-color: transparent;");
        roleHintLabel.setVisible(false);
        roleHintLabel.setManaged(false);

        VBox wrap = new VBox(0, row, roleHintLabel);
        wrap.getStyleClass().add("room-bottom-wrap");
        return wrap;
    }

    private Region sep() {
        Region r = new Region();
        r.setMinWidth(1);
        r.setPrefWidth(1);
        r.setMaxWidth(1);
        r.setMinHeight(22);
        r.setPrefHeight(22);
        r.setMaxHeight(22);
        r.setStyle("-fx-background-color: #E3E9F2;");
        return r;
    }

    // ------------------------------------------------------------ 事件接线（控制器提供动作） 

    private void wireActions() {
        startButton.setOnAction(e -> {
            if (controller != null) {
                controller.onStart();
            }
        });
        endButton.setOnAction(e -> {
            if (controller != null) {
                controller.onEnd();
            }
        });
        regenerateButton.setOnAction(e -> {
            if (controller != null) {
                controller.onRegenerate();
            }
        });
        leaveButton.setOnAction(e -> {
            if (controller != null) {
                controller.onLeave();
            }
        });
        openMinutesButton.setOnAction(e -> {
            if (main != null) {
                main.openMinutesDetail(meetingNo, null);
            }
        });
        screenCheck.setOnAction(e -> onCheckChanged());
        cameraCheck.setOnAction(e -> onCheckChanged());
        micCheck.setOnAction(e -> onCheckChanged());
    }

    private void onCheckChanged() {
        if (updatingChecks || controller == null) {
            return;
        }
        controller.onToggleMedia(screenCheck.isSelected(), cameraCheck.isSelected(), micCheck.isSelected());
    }

    // ------------------------------------------------------------ 控制器调用的更新方法

    public void setMeetingTitle(String title) {
        String t = title == null || title.isBlank() ? "（未命名会议）" : title;
        titleLabel.setText(t);
        titleValue.setText(t);
    }

    public void setHostName(String hostName) {
        hostValue.setText(hostName == null || hostName.isBlank() ? "—" : hostName);
    }

    /** 角色切换：主持人/参会者 → 角色文案、提示、工具提示、按钮可用性。 */
    public void setRole(boolean host) {
        this.isHost = host;
        roleValue.setText(host ? "主持人（会议创建者）" : "参会者");
        startButton.setTooltip(new Tooltip(host ? "开始会议（状态变为进行中并自动开始录制）" : "仅会议主持人可执行该操作"));
        endButton.setTooltip(new Tooltip(host ? "结束会议并保存录制文件（自动触发纪要生成）" : "仅会议主持人可执行该操作"));
        screenCheck.setTooltip(new Tooltip(host ? "共享屏幕（仅主持人可开启，共享主持人桌面）" : "仅主持人可共享屏幕"));
        if (host) {
            roleHintLabel.setText("");
            roleHintLabel.setVisible(false);
            roleHintLabel.setManaged(false);
        } else {
            roleHintLabel.setText("参会者视图：开始会议 / 结束会议 仅会议主持人可执行（「仅会议主持人可执行该操作」）；屏幕共享仅主持人可开启（「仅主持人可共享屏幕」）。");
            roleHintLabel.setVisible(true);
            roleHintLabel.setManaged(true);
        }
        refreshControls();
    }

    /** 设置状态徽标并刷新控件可用性。 */
    public void setStatus(MeetingStatus newStatus) {
        this.status = newStatus == null ? MeetingStatus.SCHEDULED : newStatus;
        statusBadge.setText(this.status.getLabel());
        statusBadge.getStyleClass().removeAll("badge-green", "badge-gray", "badge-blue", "badge-red", "badge-amber");
        statusBadge.getStyleClass().add("badge-" + UiCommon.statusVariant(this.status));
        refreshControls();
    }

    public MeetingStatus currentStatus() {
        return status;
    }

    public boolean isHost() {
        return isHost;
    }

    public boolean isScreenChecked() {
        return screenCheck.isSelected();
    }

    public boolean isCameraChecked() {
        return cameraCheck.isSelected();
    }

    public boolean isMicChecked() {
        return micCheck.isSelected();
    }

    /** 忙碌态（开始/结束会议、离开等后台操作期间禁用全部控件）。 */
    public void setBusy(boolean busy) {
        this.busy = busy;
        refreshControls();
    }

    public void setEndButtonText(String text) {
        endButton.setText(text == null ? "结束会议" : text);
    }

    public void setStartButtonText(String text) {
        startButton.setText(text == null ? "开始会议" : text);
    }

    private void refreshControls() {
        boolean ended = status == MeetingStatus.ENDED;
        startButton.setDisable(busy || !isHost || status != MeetingStatus.SCHEDULED);
        endButton.setDisable(busy || !isHost || status != MeetingStatus.ONGOING);
        screenCheck.setDisable(busy || ended || !isHost);
        cameraCheck.setDisable(busy || ended);
        micCheck.setDisable(busy || ended);
        leaveButton.setDisable(busy);
        // 本机设备选择：会议结束后锁定；无候选时禁用
        boolean lock = busy || ended;
        cameraBox.setDisable(lock || cameraBox.getItems().isEmpty());
        micBox.setDisable(lock || micBox.getItems().isEmpty());
        refreshDevicesButton.setDisable(lock);
        // 会议时长：仅主持人 & 待开始（SCHEDULED）时可调
        durationBox.setDisable(busy || ended || !isHost || status != MeetingStatus.SCHEDULED || durationBox.getItems().isEmpty());
    }

    // ------------------------------------------------------------ 画面 / 成员 / 录制 / 纪要

    public void setScreenImage(Image image) {
        screenView.setImage(image);
        boolean has = image != null;
        screenPlaceholder.setVisible(!has);
        screenPlaceholder.setManaged(!has);
    }

    public void setCameraImage(Image image) {
        cameraView.setImage(image);
        boolean has = image != null;
        cameraPlaceholder.setVisible(!has);
        cameraPlaceholder.setManaged(!has);
    }

    /** 清空两路画面并恢复占位文案。 */
    public void clearVideo() {
        screenView.setImage(null);
        cameraView.setImage(null);
    }

    public void setScreenPlaceholder(String text) {
        screenPlaceholder.setText(text == null ? "" : text);
        boolean show = screenView.getImage() == null && !screenPlaceholder.getText().isBlank();
        screenPlaceholder.setVisible(show);
        screenPlaceholder.setManaged(show);
    }

    public void setCameraPlaceholder(String text) {
        cameraPlaceholder.setText(text == null ? "" : text);
        boolean show = cameraView.getImage() == null && !cameraPlaceholder.getText().isBlank();
        cameraPlaceholder.setVisible(show);
        cameraPlaceholder.setManaged(show);
    }

    public void setMembers(List<MemberView> list) {
        members.setAll(list == null ? List.of() : list);
        membersTitle.setText("参会人（" + members.size() + "）");
    }

    /** 刷新本机设备候选（摄像头/麦克风下拉）与当前选中项（不触发切换回调）。 */
    public void setDeviceChoices(List<String> cameras, String currentCamera, List<String> mics, String currentMic) {
        updatingDevices = true;
        try {
            List<String> cams = cameras == null ? List.of() : cameras;
            List<String> ms = mics == null ? List.of() : mics;
            cameraBox.getItems().setAll(cams);
            if (currentCamera != null && cams.contains(currentCamera)) {
                cameraBox.setValue(currentCamera);
            } else if (currentCamera != null) {
                cameraBox.setValue(null);
            }
            micBox.getItems().setAll(ms);
            if (currentMic != null && ms.contains(currentMic)) {
                micBox.setValue(currentMic);
            } else if (currentMic != null) {
                micBox.setValue(null);
            }
        } finally {
            updatingDevices = false;
        }
        refreshControls();
    }

    /** 会议时长候选（分钟）与当前值；仅主持人待开始可调，开始/结束/非主持人自动禁用。 */
    public void setDurationOptions(List<Integer> options, int currentMinutes) {
        updatingDuration = true;
        try {
            durationBox.getItems().setAll(options == null ? List.of() : options);
            if (durationBox.getItems().contains(currentMinutes)) {
                durationBox.setValue(currentMinutes);
            }
        } finally {
            updatingDuration = false;
        }
        refreshControls();
    }

    public void setOnDurationChanged(Consumer<Integer> handler) {
        this.onDurationChanged = handler == null ? m -> {
        } : handler;
    }

    public void setOnCameraDeviceChanged(Consumer<String> handler) {
        this.onCameraDeviceChanged = handler == null ? s -> {
        } : handler;
    }

    public void setOnMicDeviceChanged(Consumer<String> handler) {
        this.onMicDeviceChanged = handler == null ? s -> {
        } : handler;
    }

    public void setOnRefreshDevices(Runnable handler) {
        this.onRefreshDevices = handler == null ? () -> {
        } : handler;
    }

    /** 会议倒计时（JavaFX 动态效果）：visible=false 隐藏；warn=true 显示警示色（剩余 <=5 分钟 / 已超时）。 */
    public void setCountdown(boolean visible, String text, boolean warn) {
        countdownLabel.setVisible(visible);
        countdownLabel.setManaged(visible);
        if (visible) {
            countdownLabel.setText(text == null ? "" : text);
            countdownLabel.getStyleClass().removeAll("countdown-chip", "countdown-warn");
            countdownLabel.getStyleClass().add(warn ? "countdown-warn" : "countdown-chip");
        }
    }

    /** 本地设备开关回显（不触发 onAction）。 */
    public void setLocalMedia(boolean screen, boolean camera, boolean mic) {
        updatingChecks = true;
        try {
            screenCheck.setSelected(screen);
            cameraCheck.setSelected(camera);
            micCheck.setSelected(mic);
        } finally {
            updatingChecks = false;
        }
    }

    /** 录制计时：仅 ONGOING 显示「● 录制中 00:00:12」。 */
    public void setRecording(boolean visible, String elapsed) {
        recordLabel.setVisible(visible);
        recordLabel.setManaged(visible);
        if (visible) {
            recordLabel.setText("● 录制中 " + (elapsed == null ? "00:00:00" : elapsed));
        }
    }

    /** 纪要状态条：level ∈ pending / ok / fail / info。 */
    public void setMinutesBanner(String text, String level) {
        boolean show = text != null && !text.isBlank();
        minutesBanner.setText(show ? text : "");
        minutesBanner.setVisible(show);
        minutesBanner.setManaged(show);
        minutesBanner.getStyleClass().removeAll("minutes-pending", "minutes-ok", "minutes-fail", "minutes-info");
        minutesBanner.getStyleClass().add("minutes-" + (level == null ? "info" : level));
    }

    public void setRegenerateEnabled(boolean enabled) {
        regenerateButton.setDisable(!enabled);
    }

    /**
     * 纪要按钮文案：默认「重新生成纪要」；异常恢复后「t_minutes 无行但录制有效」时改为「生成纪要」。
     */
    public void setRegenerateButtonText(String text) {
        regenerateButton.setText(text == null || text.isBlank() ? "重新生成纪要" : text);
    }

    public void setOpenMinutesVisible(boolean visible) {
        openMinutesButton.setVisible(visible);
        openMinutesButton.setManaged(visible);
    }

    /** 顶栏提示（连接/设备/结束信息）；danger=true 显示为红色。 */
    public void setHint(String text, boolean danger) {
        String t = text == null ? "" : text;
        hintLabel.setText(t);
        hintLabel.getStyleClass().removeAll("room-hint", "room-hint-danger");
        hintLabel.getStyleClass().add(danger ? "room-hint-danger" : "room-hint");
    }

    /** 已结束会议：只读态（清画面、禁用控件、占位提示）。 */
    public void setReadOnlyEnded() {
        setStatus(MeetingStatus.ENDED);
        clearVideo();
        screenPlaceholder.setText("会议已结束");
        cameraPlaceholder.setText("会议已结束");
        screenPlaceholder.setVisible(true);
        screenPlaceholder.setManaged(true);
        cameraPlaceholder.setVisible(true);
        cameraPlaceholder.setManaged(true);
        setLocalMedia(false, false, false);
        setRecording(false, null);
        setCountdown(false, null, false);
        refreshControls();
    }

    /** 关闭会议室窗口（由控制器在资源释放后调用）。 */
    public void closeWindow() {
        if (stage != null) {
            stage.close();
        }
    }
}
