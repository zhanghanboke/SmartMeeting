package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.model.Meeting;
import com.wbu.smartmeeting.model.enums.MeetingStatus;
import com.wbu.smartmeeting.model.enums.RecordingStatus;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;

/**
 * 「我的会议」页（主界面默认页）：我主持的 + 我参加的会议列表。
 *
 * <p>列：会议主题 / 会议号 / 状态徽标 / 我的角色 / 开始时间 / 时长或录制状态；双击或「进入会议室」打开会议室。
 * 已结束（ENDED）的会议进入只读会议室页查看纪要状态/全文。</p>
 */
public final class MyMeetingsView extends BorderPane implements PageView {

    private final MainView main;
    private final ObservableList<Meeting> items = FXCollections.observableArrayList();
    private final TableView<Meeting> table = new TableView<>(items);
    private final Label countLabel = UiCommon.label("共 0 场会议", "text-sub");
    private final Button enterButton = UiCommon.secondaryButton("进入会议室");
    private final Button refreshButton = UiCommon.ghostButton("刷新");

    public MyMeetingsView(MainView main) {
        this.main = main;
        getStyleClass().add("meetings-page");
        setTop(buildToolbar());
        setCenter(buildTable());
        BorderPane.setMargin(table, new Insets(14, 0, 0, 0));
    }

    @Override
    public String title() {
        return "我的会议";
    }

    @Override
    public void onShow() {
        refreshAsync();
    }

    // ------------------------------------------------------------ 工具栏

    private HBox buildToolbar() {
        Button createButton = UiCommon.primaryButton("新建会议");
        createButton.setOnAction(e -> main.navigate(MainView.PAGE_CREATE));
        Button joinButton = UiCommon.secondaryButton("加入会议");
        joinButton.setOnAction(e -> main.navigate(MainView.PAGE_JOIN));

        refreshButton.setOnAction(e -> refreshAsync());
        enterButton.setDisable(true);
        enterButton.setOnAction(e -> openSelected());

        HBox bar = new HBox(10, createButton, joinButton, refreshButton, UiCommon.hSpacer(), countLabel, enterButton);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    // ------------------------------------------------------------ 表格

    private TableView<Meeting> buildTable() {
        TableColumn<Meeting, String> titleCol = UiCommon.textColumn("会议主题", 240, Meeting::getTitle);
        TableColumn<Meeting, String> noCol = UiCommon.textColumn("会议号", 110, Meeting::getMeetingNo);

        TableColumn<Meeting, Meeting> statusCol = new TableColumn<>("状态");
        statusCol.setPrefWidth(100);
        statusCol.setSortable(false);
        statusCol.setReorderable(false);
        statusCol.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(cd.getValue()));
        statusCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Meeting m, boolean empty) {
                super.updateItem(m, empty);
                setText(null);
                setGraphic(empty || m == null ? null : UiCommon.meetingStatusBadge(m.getStatus()));
            }
        });

        long me = SessionContext.get().userId();
        TableColumn<Meeting, String> roleCol = UiCommon.textColumn("我的角色", 96,
                m -> m.getHostUserId() != null && m.getHostUserId() == me ? "主持人" : "参会者");
        TableColumn<Meeting, String> startCol = UiCommon.textColumn("开始时间", 168,
                m -> m.getActualStartTime() != null ? UiCommon.formatTime(m.getActualStartTime()) : "—");
        TableColumn<Meeting, String> tailCol = UiCommon.textColumn("时长 / 录制", 176, this::tailText);

        table.getColumns().addAll(titleCol, noCol, statusCol, roleCol, startCol, tailCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(44);
        UiCommon.setPlaceholder(table, "暂无会议。点击「新建会议」创建会议，或「加入会议」输入 9 位会议号加入他人会议。");

        table.getSelectionModel().selectedItemProperty().addListener((obs, old, cur) -> enterButton.setDisable(cur == null));
        table.setRowFactory(tv -> {
            TableRow<Meeting> row = new TableRow<>();
            row.setOnMouseClicked((MouseEvent e) -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openMeeting(row.getItem());
                }
            });
            return row;
        });
        return table;
    }

    /** 第六列：有 durationSec 显示时长，否则显示录制状态。 */
    private String tailText(Meeting m) {
        if (m == null) {
            return "";
        }
        if (m.getDurationSec() != null) {
            return "时长 " + UiCommon.formatDuration(m.getDurationSec());
        }
        RecordingStatus rs = m.getRecordingStatus();
        if (rs == null) {
            return "—";
        }
        return switch (rs) {
            case RECORDING -> "● 录制中";
            case SAVED -> "录制已保存";
            case FAILED -> "录制失败";
            case NONE -> m.getStatus() == MeetingStatus.SCHEDULED ? "尚未开始" : "无录制";
        };
    }

    // ------------------------------------------------------------ 数据与交互

    /** 后台刷新会议列表（不卡 UI）。 */
    public void refreshAsync() {
        long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        refreshButton.setDisable(true);
        UiCommon.runAsync("加载会议列表",
                () -> AppContext.getInstance().getMeetingService().listByUser(userId),
                list -> {
                    refreshButton.setDisable(false);
                    Meeting selected = table.getSelectionModel().getSelectedItem();
                    items.clear();
                    if (list != null) {
                        items.setAll(list);
                    }
                    countLabel.setText("共 " + items.size() + " 场会议");
                    if (selected != null) {
                        for (Meeting m : items) {
                            if (m.getMeetingNo().equals(selected.getMeetingNo())) {
                                table.getSelectionModel().select(m);
                                break;
                            }
                        }
                    }
                },
                err -> {
                    refreshButton.setDisable(false);
                    countLabel.setText("加载失败：" + UiCommon.errorText(err));
                });
    }

    private void openSelected() {
        Meeting m = table.getSelectionModel().getSelectedItem();
        if (m != null) {
            openMeeting(m);
        }
    }

    private void openMeeting(Meeting m) {
        if (m == null || m.getMeetingNo() == null) {
            return;
        }
        // ENDED 的会议由会议室页以只读模式打开：展示已结束状态与纪要状态/全文
        main.openRoom(m.getMeetingNo());
    }
}
