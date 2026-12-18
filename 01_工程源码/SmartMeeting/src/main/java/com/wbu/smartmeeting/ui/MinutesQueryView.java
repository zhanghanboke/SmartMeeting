package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
import com.wbu.smartmeeting.app.AppEventBus;
import com.wbu.smartmeeting.event.MinutesReadyEvent;
import com.wbu.smartmeeting.model.Minutes;
import com.wbu.smartmeeting.util.BusinessException;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

/**
 * 「纪要查询」页（会议纪要查询模块）：关键字（≤30 字、≤5 个词、多词 AND）查询当前用户参会的纪要。
 *
 * <p>默认视图（2026-12-18 体验补强）：进入页面 / 点「清空」/ 收到 {@code MinutesReadyEvent}（且当前处于默认视图）时，
 * 自动加载「最近纪要」——本人可查看的 DONE 纪要，按时间倒序最多 {@value #RECENT_LIMIT} 条，不再是一片空白；
 * 在会议室刚结束会议后回到本页即可看到新纪要（生成中 PENDING 不显示，生成完成自动刷新）。</p>
 *
 * <p>输入关键字后点「查询」或回车：校验文案来自后端 {@code BusinessException}：「请输入查询关键字」/「关键字不能超过 30 个字符」/「关键字最多 5 个」，
 * 校验不通过时列表保持不变（仍为原关键字结果或最近纪要）；0 条时列表区空状态「未找到包含『xx』的会议纪要，请更换关键字后重试」（不弹错误框）；
 * 双击或「查看全文」打开详情。</p>
 */
public final class MinutesQueryView extends BorderPane implements PageView {

    /** 默认视图（最近纪要）条数上限。 */
    private static final int RECENT_LIMIT = 20;

    private final MainView main;
    private final TextField keywordField = UiCommon.textField("输入一个或多个关键字，用空格分隔（最多 5 个词，总长 ≤ 30 字）");
    private final Label errorLabel = UiCommon.errorLabel();
    private final Button searchButton = UiCommon.primaryButton("查 询");
    private final Button clearButton = UiCommon.secondaryButton("清 空");
    private final Button viewButton = UiCommon.secondaryButton("查看全文");
    private final Label countLabel = UiCommon.label("", "text-sub");
    private final ObservableList<Minutes> items = FXCollections.observableArrayList();
    private final TableView<Minutes> table = new TableView<>(items);

    private String lastKeyword = "";
    /** 当前列表是默认的「最近纪要」视图（true）还是关键字查询结果（false）。 */
    private boolean recentMode = true;
    /** 加载序号：只接受最新一次加载/查询的回调，避免慢请求覆盖新结果。 */
    private int loadSeq = 0;

    /** 新纪要生成完成：仅当页面仍停留在默认视图时刷新「最近纪要」（不打断用户正在查看的查询结果）；页面已销毁（无 Scene）则忽略。 */
    private final Consumer<MinutesReadyEvent> readyHandler = e -> {
        if (recentMode && getScene() != null) {
            loadRecent();
        }
    };

    private static final String INIT_PLACEHOLDER = "请输入关键字（如：答辩、项目 评审、参会人姓名）后点击「查询」。\n仅检索本人主持或参加的会议纪要。";
    private static final String EMPTY_PLACEHOLDER = "还没有可查看的会议纪要：会议结束且录制保存成功后会自动生成（约几秒），生成完成会出现在这里。";

    public MinutesQueryView(MainView main) {
        this.main = main;
        setTop(buildTop());
        setCenter(buildTable());
        BorderPane.setMargin(table, new javafx.geometry.Insets(12, 0, 0, 0));
        UiCommon.setPlaceholder(table, EMPTY_PLACEHOLDER);
        AppEventBus.getInstance().subscribe(MinutesReadyEvent.class, readyHandler);
    }

    @Override
    public String title() {
        return "纪要查询";
    }

    @Override
    public void onShow() {
        UiCommon.setError(errorLabel, "");
        loadRecent();
        keywordField.requestFocus();
    }

    // ------------------------------------------------------------ 布局

    private VBox buildTop() {
        keywordField.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(keywordField, Priority.ALWAYS);
        keywordField.setOnAction(e -> doSearch());
        searchButton.setMinWidth(96);
        searchButton.setOnAction(e -> doSearch());
        clearButton.setMinWidth(96);
        clearButton.setOnAction(e -> doClear());
        HBox searchRow = new HBox(10, keywordField, searchButton, clearButton);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        viewButton.setDisable(true);
        viewButton.setOnAction(e -> openSelected());
        HBox infoRow = new HBox(10, countLabel, UiCommon.hSpacer(), viewButton);
        infoRow.setAlignment(Pos.CENTER_LEFT);

        return new VBox(8, searchRow, errorLabel, UiCommon.hint(
                "未输入关键字时默认显示您可查看的最近 " + RECENT_LIMIT + " 条纪要（会议结束后自动生成，完成后自动出现在列表）；"
                        + "输入关键字后点「查询」或回车：匹配会议主题 + 纪要正文 + 关键词列（已前置主持人/参会人姓名，输入姓名也能命中）；多个词为 AND（每个词都要命中）；"
                        + "通配符 % _ \\ 按普通字符处理；最多返回 50 条，按时间倒序；「清空」回到最近纪要。"), infoRow);
    }

    private TableView<Minutes> buildTable() {
        TableColumn<Minutes, String> titleCol = UiCommon.textColumn("会议主题", 200, Minutes::getTitle);
        TableColumn<Minutes, String> noCol = UiCommon.textColumn("会议号", 100, Minutes::getMeetingNo);
        TableColumn<Minutes, String> timeCol = UiCommon.textColumn("会议时间", 156, m -> UiCommon.formatTime(m.getCreateTime()));
        TableColumn<Minutes, String> kwCol = UiCommon.textColumn("关键词", 180, Minutes::getKeywords);
        TableColumn<Minutes, String> snippetCol = UiCommon.textColumn("摘要片段", 340,
                m -> UiCommon.snippet(m.getContent(), lastKeyword, 20));

        TableColumn<Minutes, Minutes> statusCol = new TableColumn<>("状态");
        statusCol.setPrefWidth(88);
        statusCol.setSortable(false);
        statusCol.setReorderable(false);
        statusCol.setCellValueFactory(cd -> new ReadOnlyObjectWrapper<>(cd.getValue()));
        statusCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Minutes m, boolean empty) {
                super.updateItem(m, empty);
                setText(null);
                if (empty || m == null) {
                    setGraphic(null);
                    return;
                }
                String variant = m.isDone() ? "green" : (m.isFailed() ? "red" : "blue");
                setGraphic(UiCommon.badge(m.getStatus() == null ? "—" : m.getStatus().getLabel(), variant));
            }
        });

        table.getColumns().addAll(titleCol, noCol, timeCol, kwCol, snippetCol, statusCol);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setFixedCellSize(46);
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, cur) -> viewButton.setDisable(cur == null));
        table.setRowFactory(tv -> {
            TableRow<Minutes> row = new TableRow<>();
            row.setOnMouseClicked((MouseEvent e) -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openDetail(row.getItem());
                }
            });
            return row;
        });
        return table;
    }

    // ------------------------------------------------------------ 默认视图：最近纪要

    /**
     * 加载「最近纪要」（本人可查看的 DONE 纪要，按时间倒序最多 {@value #RECENT_LIMIT} 条）。
     * 不锁定输入框/按钮：加载期间用户可直接输入关键字发起查询，序号校验保证旧回调不会覆盖新结果。
     */
    private void loadRecent() {
        final long userId = SessionContext.get().userId();
        if (userId <= 0) {
            return;
        }
        final int seq = ++loadSeq;
        recentMode = true;
        lastKeyword = "";
        countLabel.setText("正在加载最近纪要…");
        UiCommon.runAsync("最近纪要",
                () -> AppContext.getInstance().getMinutesService().listRecent(userId, RECENT_LIMIT),
                list -> {
                    if (seq != loadSeq) {
                        return;
                    }
                    items.setAll(list == null ? List.of() : list);
                    countLabel.setText(items.isEmpty() ? "暂无纪要" : "最近 " + items.size() + " 条（未输入关键字）");
                    UiCommon.setPlaceholder(table, items.isEmpty() ? EMPTY_PLACEHOLDER : INIT_PLACEHOLDER);
                    viewButton.setDisable(table.getSelectionModel().getSelectedItem() == null);
                },
                err -> {
                    if (seq != loadSeq) {
                        return;
                    }
                    countLabel.setText("");
                    UiCommon.setError(errorLabel, "加载最近纪要失败：" + UiCommon.errorText(err));
                });
    }

    // ------------------------------------------------------------ 查询 / 清空

    private void doSearch() {
        UiCommon.setError(errorLabel, "");
        final String keyword = keywordField.getText() == null ? "" : keywordField.getText().trim();
        final long userId = SessionContext.get().userId();
        if (userId <= 0) {
            UiCommon.setError(errorLabel, "登录状态已失效，请重新登录");
            return;
        }
        final int seq = ++loadSeq;
        final boolean prevRecentMode = recentMode;
        recentMode = false; // 查询期间不因 MinutesReadyEvent 刷新最近列表，避免打断本次查询
        setBusy(true);
        UiCommon.runAsync("纪要查询",
                () -> AppContext.getInstance().getMinutesService().search(userId, keyword),
                list -> {
                    setBusy(false);
                    if (seq != loadSeq) {
                        return;
                    }
                    recentMode = false;
                    lastKeyword = keyword;
                    items.clear();
                    List<Minutes> result = list == null ? List.of() : list;
                    items.setAll(result);
                    countLabel.setText("共 " + items.size() + " 条");
                    if (items.isEmpty()) {
                        UiCommon.setPlaceholder(table, "未找到包含『" + keyword + "』的会议纪要，请更换关键字后重试");
                    } else {
                        UiCommon.setPlaceholder(table, INIT_PLACEHOLDER);
                    }
                    viewButton.setDisable(table.getSelectionModel().getSelectedItem() == null);
                },
                err -> {
                    setBusy(false);
                    if (seq != loadSeq) {
                        return;
                    }
                    // 校验失败（「请输入查询关键字」/「关键字不能超过 30 个字符」/「关键字最多 5 个」）或查询失败：列表保持不变
                    recentMode = prevRecentMode;
                    if (err instanceof BusinessException be) {
                        UiCommon.setError(errorLabel, be.getMessage());
                    } else {
                        UiCommon.showError(err);
                    }
                });
    }

    private void doClear() {
        keywordField.clear();
        UiCommon.setError(errorLabel, "");
        viewButton.setDisable(true);
        loadRecent();
        keywordField.requestFocus();
    }

    private void setBusy(boolean busy) {
        searchButton.setDisable(busy);
        searchButton.setText(busy ? "查询中…" : "查 询");
        clearButton.setDisable(busy);
        keywordField.setDisable(busy);
    }

    // ------------------------------------------------------------ 查看全文

    private void openSelected() {
        Minutes m = table.getSelectionModel().getSelectedItem();
        if (m != null) {
            openDetail(m);
        }
    }

    private void openDetail(Minutes m) {
        if (m == null || m.getMeetingNo() == null) {
            return;
        }
        main.openMinutesDetail(m.getMeetingNo(), lastKeyword);
    }
}
