package com.newsaggregator.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Controller for the reusable empty state.
 *
 * <p>The dashboard uses it for "no matches" and "no stories"; bookmarks will use it later. The
 * component only renders what it is told — the caller owns the wording and the action.</p>
 */
public final class EmptyStateController {

    @FXML private VBox root;
    @FXML private Label titleLabel;
    @FXML private Label bodyLabel;
    @FXML private Button actionButton;

    private Runnable action;

    /**
     * @param title      short headline
     * @param body       one or two sentences of guidance
     * @param actionText button label, or {@code null} to hide the button
     * @param action     what the button does; may be {@code null} when there is no button
     */
    public void configure(String title, String body, String actionText, Runnable action) {
        titleLabel.setText(title);
        bodyLabel.setText(body);
        this.action = action;

        boolean hasAction = actionText != null && !actionText.isBlank() && action != null;
        actionButton.setText(hasAction ? actionText : "");
        actionButton.setVisible(hasAction);
        actionButton.setManaged(hasAction);
    }

    @FXML
    private void onAction() {
        if (action != null) {
            action.run();
        }
    }
}
