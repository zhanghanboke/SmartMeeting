package com.wbu.smartmeeting.ui;

import com.wbu.smartmeeting.app.AppContext;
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

/**
 * 「纪要查询」页（会议纪要查询模块）：关键字（≤30 字、≤5 个词、多词 AND）查询当前用户参会的纪要。
 *
 * <p>校验文案来自后端 {@code BusinessException}：「请输入查询关键字」/「关键字不能超过 30 个字符」/「关键字最多 5 个」；
 * 0 条时列表区空状态「未找到包含『xx』的会议纪要，请更换关键字后重试」（不弹错误框）；双击或「查看全文」打开详情。</p>
 */
public final class MinutesQueryView extends BorderPane implements PageView {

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

    private static final String INIT_PLACEHOLDER = "请输入关键字（如：答辩、项目 评审、参会人姓名）后点击「查询」。\n仅检索本人主持或参加的会议纪要。";

    public MinutesQueryView(MainView main) {
        this.main = main;
        setTop(buildTop());
        setCenter(buildTable());
        BorderPane.setMargin(table, new javafx.geometry.Insets(12, 0, 0, 0));
        UiCommon.setPlaceholder(table, INIT_PLACEHOLDER);
    }

    @Override
    public String title() {
        return "纪要查询";
    }

    @Override
    public void onShow() {
        UiCommon.setError(errorLabel, "");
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
                "匹配范围：会议主题 + 纪要正文 + 关键词列（已前置主持人/参会人姓名，输入姓名也能命中）；多个词为 AND（每个词都要命中）；"
                        + "通配符 % _ \\ 按普通字符处理；最多返回 50 条，按时间倒序。"), infoRow);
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

    // ------------------------------------------------------------ 查询 / 清空

    private void doSearch() {
        UiCommon.setError(errorLabel, "");
        final String keyword = keywordField.getText() == null ? "" : keywordField.getText().trim();
        final long userId = SessionContext.get().userId();
        if (userId <= 0) {
            UiCommon.setError(errorLabel, "登录状态已失效，请重新登录");
            return;
        }
        setBusy(true);
        UiCommon.runAsync("纪要查询",
                () -> AppContext.getInstance().getMinutesService().search(userId, keyword),
                list -> {
                    setBusy(false);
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
                    if (err instanceof BusinessException be) {
                        // 「请输入查询关键字」/「关键字不能超过 30 个字符」/「关键字最多 5 个」：不发起查询，列表不变
                        UiCommon.setError(errorLabel, be.getMessage());
                    } else {
                        UiCommon.showError(err);
                    }
                });
    }

    private void doClear() {
        keywordField.clear();
        UiCommon.setError(errorLabel, "");
        lastKeyword = "";
        items.clear();
        countLabel.setText("");
        viewButton.setDisable(true);
        UiCommon.setPlaceholder(table, INIT_PLACEHOLDER);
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
