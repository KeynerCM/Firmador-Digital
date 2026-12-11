package io.github.keynercm.firmador.ui.view;

import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Tarjeta numerada de un paso del flujo; el número cambia a una marca cuando el paso está listo.
 */
final class StepCard extends VBox {

  StepCard(int number, String title, ObservableBooleanValue done, Node... content) {
    super(10);
    getStyleClass().add("step-card");

    Label numberLabel = new Label(String.valueOf(number));
    numberLabel.getStyleClass().add("step-number-text");
    Node check = Icons.icon(Icons.CHECK, 14, "icon-on-accent");
    StackPane badge = new StackPane(numberLabel, check);
    badge.getStyleClass().add("step-number");
    badge.setMinSize(26, 26);
    badge.setMaxSize(26, 26);

    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("step-title");
    HBox header = new HBox(10, badge, titleLabel);
    header.setAlignment(Pos.CENTER_LEFT);

    getChildren().add(header);
    getChildren().addAll(content);

    Runnable update =
        () -> {
          boolean isDone = done.get();
          numberLabel.setVisible(!isDone);
          check.setVisible(isDone);
          badge.getStyleClass().removeAll("step-done");
          if (isDone) {
            badge.getStyleClass().add("step-done");
          }
        };
    done.addListener((observable, previous, next) -> update.run());
    update.run();
  }
}
