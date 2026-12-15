package com.wbu.smartmeeting.ui;

import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;

/**
 * 密码输入组件：掩码输入 + 「显示密码」切换（两套输入共用同一文本，切换时同步）。
 */
public final class PasswordInput extends HBox {

    private final PasswordField hidden = new PasswordField();
    private final TextField shown = new TextField();
    private final CheckBox toggle = new CheckBox("显示密码");

    public PasswordInput(String prompt) {
        super(8);
        setAlignment(Pos.CENTER_LEFT);

        hidden.setPromptText(prompt);
        shown.setPromptText(prompt);
        hidden.setMaxWidth(Double.MAX_VALUE);
        shown.setMaxWidth(Double.MAX_VALUE);
        shown.setVisible(false);
        shown.setManaged(false);

        StackPane holder = new StackPane(hidden, shown);
        holder.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(holder, Priority.ALWAYS);

        toggle.setFocusTraversable(false);
        toggle.selectedProperty().addListener((obs, old, show) -> {
            if (show) {
                shown.setText(hidden.getText());
                shown.setVisible(true);
                shown.setManaged(true);
                hidden.setVisible(false);
                hidden.setManaged(false);
            } else {
                hidden.setText(shown.getText());
                hidden.setVisible(true);
                hidden.setManaged(true);
                shown.setVisible(false);
                shown.setManaged(false);
            }
        });

        getChildren().addAll(holder, toggle);
    }

    /** 当前输入的密码（任一模式下）。 */
    public String getText() {
        return toggle.isSelected() ? shown.getText() : hidden.getText();
    }

    public void setText(String text) {
        String v = text == null ? "" : text;
        hidden.setText(v);
        shown.setText(v);
    }

    public void clear() {
        setText("");
        toggle.setSelected(false);
    }

    /** 供错误提示后聚焦输入框。 */
    public void requestFocusInput() {
        if (toggle.isSelected()) {
            shown.requestFocus();
        } else {
            hidden.requestFocus();
        }
    }

    /** 回车提交回调（掩码框与明文框都生效）。 */
    public void setOnSubmit(Runnable action) {
        if (action == null) {
            return;
        }
        hidden.setOnAction(e -> action.run());
        shown.setOnAction(e -> action.run());
    }
}
