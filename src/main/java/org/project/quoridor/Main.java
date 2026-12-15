package org.project.quoridor;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import org.project.quoridor.ui.BoardView;
import org.project.quoridor.ui.GameController;

public class Main extends Application {

    @Override
    public void start(Stage primaryStage) {
        // TODO: Instantiate BoardView and GameController
        // TODO: Build sidebar controls (Mode selector, AI difficulty, Wall orientation toggle, Undo/Redo, Save/Load, Reset)
        // TODO: Display turn indicator, remaining walls per player, and game status messages
        BoardView boardView = new BoardView();
        GameController controller = new GameController(boardView);

        BorderPane root = new BorderPane();
        root.setCenter(boardView);

        primaryStage.setTitle("Quoridor");
        primaryStage.setScene(new Scene(root, 900, 700));
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}