package org.project.quoridor;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.project.quoridor.ai.BoardEvaluator;
import org.project.quoridor.ai.EasyAI;
import org.project.quoridor.ai.HardAI;
import org.project.quoridor.ai.MediumAI;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.GameMode;
import org.project.quoridor.model.Player;
import org.project.quoridor.ui.BoardView;
import org.project.quoridor.ui.GameController;

import java.io.File;
import java.util.List;

/**
 * Application window: the board in the centre and a sidebar HUD on the right.
 *
 * <p>The sidebar has three parts: live game info (turn, walls left, status message), the controls
 * used while playing (move/wall mode, orientation, undo/redo, save/load) and the setup for the next
 * game (mode, AI level, board size, walls per player). Setup changes only take effect when the
 * player presses "New Game / Reset", so a game in progress is never altered by accident.
 */
public class Main extends Application {

    private static final String MODE_HVH = "Human vs Human";
    private static final String MODE_HVC = "Human vs Computer";

    private static final String AI_EASY_RANDOM = "Easy - Random";
    private static final String AI_EASY_GREEDY = "Easy - Greedy";
    private static final String AI_MEDIUM = "Medium";
    private static final String AI_HARD = "Hard";

    /** Medium AI search depth (project requirement: at least 3). */
    private static final int MEDIUM_DEPTH = 3;

    private static final List<Integer> BOARD_SIZES = List.of(5, 7, 9);

    private static final String CARD_STYLE =
            "-fx-background-color: #f4f6f8; -fx-background-radius: 10; -fx-border-radius: 10; "
                    + "-fx-border-width: 2; -fx-border-color: transparent; -fx-padding: 8 12 8 12;";
    private static final String SECTION_TITLE_STYLE =
            "-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #7b8794;";

    private BoardView boardView;
    private GameController controller;

    // Setup controls
    private ComboBox<String> modeBox;
    private ComboBox<String> aiBox;
    private ComboBox<String> sizeBox;
    private Spinner<Integer> wallsSpinner;
    private Button newGameButton;

    // Play controls
    private ToggleButton pawnModeButton;
    private ToggleButton wallModeButton;
    private ToggleButton horizontalButton;
    private ToggleButton verticalButton;
    private Button undoButton;
    private Button redoButton;
    private Button saveButton;
    private Button loadButton;

    // HUD
    private Label turnLabel;
    private Label statusLabel;
    private final PlayerCard[] cards = new PlayerCard[2];

    // Names of the two sides in the game that is currently on screen.
    private String[] playerNames = {"Player 1", "Player 2"};

    @Override
    public void start(Stage primaryStage) {
        boardView = new BoardView();
        controller = new GameController(boardView);

        BorderPane root = new BorderPane();
        root.setCenter(boardView);
        root.setRight(buildSidebar(primaryStage));
        root.setStyle("-fx-background-color: #ffffff;");
        BorderPane.setMargin(boardView, new Insets(8));

        Scene scene = new Scene(root, 1000, 720);
        installKeyboardShortcuts(scene);

        // Controller callbacks drive the live HUD. They may arrive from a worker thread, so hop to FX.
        controller.setOnBoardUpdated(() -> runOnFx(this::refreshHud));
        controller.setOnStatusMessage(msg -> runOnFx(() -> statusLabel.setText(msg)));
        boardView.setOnWallSettingsChanged(this::syncWallToggles);

        primaryStage.setTitle("Quoridor");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(820);
        primaryStage.setMinHeight(640);
        primaryStage.show();

        // Start with a Human vs Human game so the board is never empty.
        startGameFromSettings();
    }

    // ------------------------------------------------------------------------------------------
    // Sidebar construction
    // ------------------------------------------------------------------------------------------

    private BorderPane buildSidebar(Stage stage) {
        VBox box = new VBox(9);
        box.setPadding(new Insets(12, 14, 8, 14));
        box.setPrefWidth(300);

        Label title = new Label("QUORIDOR");
        title.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #2d3a4b;");

        turnLabel = new Label("-");
        turnLabel.setWrapText(true);
        turnLabel.setMaxWidth(Double.MAX_VALUE);
        turnLabel.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");

        statusLabel = new Label("Welcome! Press New Game to start.");
        statusLabel.setWrapText(true);
        statusLabel.setMinHeight(34);
        statusLabel.setMaxWidth(Double.MAX_VALUE);
        statusLabel.setStyle("-fx-text-fill: #4a5568; -fx-font-size: 13px;");

        cards[0] = new PlayerCard(BoardView.PLAYER0_COLOR);
        cards[1] = new PlayerCard(BoardView.PLAYER1_COLOR);

        box.getChildren().addAll(
                title,
                turnLabel,
                cards[0].root, cards[1].root,
                statusLabel,
                new Separator(),
                sectionTitle("PLAY"),
                buildPlayControls(stage),
                new Separator(),
                sectionTitle("NEW GAME SETTINGS"),
                buildSetupControls()
        );

        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e1e5ea; -fx-border-width: 0 0 0 1;");

        // The reset button lives outside the scroll area so it is always reachable, even in a short window.
        VBox footer = new VBox(newGameButton);
        footer.setPadding(new Insets(10, 14, 12, 14));
        footer.setStyle("-fx-background-color: #ffffff; -fx-border-color: #e1e5ea; -fx-border-width: 1 0 0 1;");

        BorderPane sidebar = new BorderPane();
        sidebar.setCenter(scroll);
        sidebar.setBottom(footer);
        sidebar.setPrefWidth(322);
        sidebar.setMinWidth(322);
        sidebar.setMaxWidth(322);
        return sidebar;
    }

    private VBox buildPlayControls(Stage stage) {
        // Move pawn / place wall
        ToggleGroup actionGroup = new ToggleGroup();
        pawnModeButton = toggle("Move Pawn", actionGroup, "Click a highlighted square to move (W toggles mode)");
        wallModeButton = toggle("Place Wall", actionGroup, "Click a groove intersection to place a wall (W)");
        pawnModeButton.setSelected(true);
        keepOneSelected(actionGroup, pawnModeButton);
        actionGroup.selectedToggleProperty().addListener((obs, old, now) ->
                boardView.setWallMode(now == wallModeButton));

        // Wall orientation
        ToggleGroup orientationGroup = new ToggleGroup();
        horizontalButton = toggle("Horizontal", orientationGroup, "Wall lies left-right (R or right-click rotates)");
        verticalButton = toggle("Vertical", orientationGroup, "Wall lies up-down (R or right-click rotates)");
        horizontalButton.setSelected(true);
        keepOneSelected(orientationGroup, horizontalButton);
        orientationGroup.selectedToggleProperty().addListener((obs, old, now) ->
                boardView.setHorizontalWall(now == horizontalButton));

        // Undo / redo
        undoButton = button("Undo", "Take back the last move (Ctrl+Z)");
        redoButton = button("Redo", "Replay an undone move (Ctrl+Y)");
        undoButton.setOnAction(e -> controller.undo());
        redoButton.setOnAction(e -> controller.redo());

        // Save / load
        saveButton = button("Save Game", "Save the current game to a file");
        loadButton = button("Load Game", "Load a previously saved game");
        saveButton.setOnAction(e -> saveGame(stage));
        loadButton.setOnAction(e -> loadGame(stage));

        VBox box = new VBox(8,
                equalRow(pawnModeButton, wallModeButton),
                equalRow(horizontalButton, verticalButton),
                equalRow(undoButton, redoButton),
                equalRow(saveButton, loadButton));

        Label hint = new Label("W: pawn/wall   R or right-click: rotate   Esc: pawn mode");
        hint.setWrapText(true);
        hint.setStyle("-fx-text-fill: #7b8794; -fx-font-size: 11px;");
        box.getChildren().add(hint);

        horizontalButton.setDisable(true);
        verticalButton.setDisable(true);
        wallModeButton.selectedProperty().addListener((obs, was, is) -> {
            horizontalButton.setDisable(!is);
            verticalButton.setDisable(!is);
        });
        return box;
    }

    private GridPane buildSetupControls() {
        modeBox = new ComboBox<>();
        modeBox.getItems().addAll(MODE_HVH, MODE_HVC);
        modeBox.getSelectionModel().select(MODE_HVH);

        aiBox = new ComboBox<>();
        aiBox.getItems().addAll(AI_EASY_RANDOM, AI_EASY_GREEDY, AI_MEDIUM, AI_HARD);
        aiBox.getSelectionModel().select(AI_MEDIUM);
        aiBox.disableProperty().bind(modeBox.valueProperty().isNotEqualTo(MODE_HVC));

        sizeBox = new ComboBox<>();
        for (int size : BOARD_SIZES) sizeBox.getItems().add(size + " x " + size);
        sizeBox.getSelectionModel().select(BoardState.DEFAULT_BOARD_SIZE + " x " + BoardState.DEFAULT_BOARD_SIZE);

        wallsSpinner = new Spinner<>(0, 20, BoardState.DEFAULT_INITIAL_WALLS);
        wallsSpinner.setEditable(true);
        // Commit typed numbers when the field loses focus so the value is never silently ignored.
        wallsSpinner.focusedProperty().addListener((obs, was, focused) -> {
            if (!focused) wallsSpinner.increment(0);
        });

        for (Region r : List.<Region>of(modeBox, aiBox, sizeBox, wallsSpinner)) {
            r.setMaxWidth(Double.MAX_VALUE);
        }

        newGameButton = new Button("New Game / Reset");
        newGameButton.setMaxWidth(Double.MAX_VALUE);
        newGameButton.setDefaultButton(false);
        newGameButton.setStyle("-fx-background-color: #2d3a4b; -fx-text-fill: white; -fx-font-weight: bold; "
                + "-fx-background-radius: 6; -fx-padding: 9 14 9 14;");
        newGameButton.setOnAction(e -> startGameFromSettings());

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.addRow(0, formLabel("Mode"), modeBox);
        grid.addRow(1, formLabel("AI level"), aiBox);
        grid.addRow(2, formLabel("Board size"), sizeBox);
        grid.addRow(3, formLabel("Walls each"), wallsSpinner);
        GridPane.setHgrow(modeBox, Priority.ALWAYS);
        GridPane.setHgrow(aiBox, Priority.ALWAYS);
        GridPane.setHgrow(sizeBox, Priority.ALWAYS);
        GridPane.setHgrow(wallsSpinner, Priority.ALWAYS);
        return grid;
    }

    // ------------------------------------------------------------------------------------------
    // Actions
    // ------------------------------------------------------------------------------------------

    /** Reads the setup controls and starts a fresh game through the controller. */
    private void startGameFromSettings() {
        int boardSize = BOARD_SIZES.get(sizeBox.getSelectionModel().getSelectedIndex());
        int walls = readWallCount();

        // Players are passed as (player 1, player 2); a null entry means a human controls that side.
        // In Human vs Computer the human always plays first (top) and the computer second (bottom).
        Player ai = null;
        GameMode mode = GameMode.HUMAN_VS_HUMAN;
        String level = aiBox.getValue();
        if (MODE_HVC.equals(modeBox.getValue())) {
            switch (level) {
                case AI_EASY_RANDOM -> { ai = new EasyAI(false); mode = GameMode.HUMAN_VS_EASY; }
                case AI_EASY_GREEDY -> { ai = new EasyAI(true); mode = GameMode.HUMAN_VS_EASY; }
                case AI_MEDIUM -> { ai = new MediumAI(MEDIUM_DEPTH, new BoardEvaluator()); mode = GameMode.HUMAN_VS_MEDIUM; }
                default -> { ai = new HardAI(true, new BoardEvaluator()); mode = GameMode.HUMAN_VS_HARD; }
            }
            playerNames = new String[] {"You", "Computer (" + level.replace("Easy - ", "Easy ") + ")"};
        } else {
            playerNames = new String[] {"Player 1", "Player 2"};
        }

        boardView.setPlayerNames(playerNames[0], playerNames[1]);
        cards[0].name.setText(playerNames[0]);
        cards[1].name.setText(playerNames[1]);

        // New games always start in "move pawn" mode.
        pawnModeButton.setSelected(true);
        statusLabel.setText("New game started.");

        controller.startNewGame(null, ai, mode, boardSize, walls);
        refreshHud();
    }

    private int readWallCount() {
        try {
            // Make sure text typed into the editable spinner is committed before reading it.
            String text = wallsSpinner.getEditor().getText().trim();
            int value = Integer.parseInt(text);
            int clamped = Math.max(0, Math.min(20, value));
            wallsSpinner.getValueFactory().setValue(clamped);
            return clamped;
        } catch (NumberFormatException ex) {
            wallsSpinner.getValueFactory().setValue(BoardState.DEFAULT_INITIAL_WALLS);
            return BoardState.DEFAULT_INITIAL_WALLS;
        }
    }

    private void saveGame(Stage stage) {
        FileChooser chooser = quoridorFileChooser("Save Game");
        chooser.setInitialFileName("quoridor-save.qsave");
        File file = chooser.showSaveDialog(stage);
        if (file != null) {
            controller.saveGame(file);
            statusLabel.setText("Game saved to " + file.getName());
        }
    }

    private void loadGame(Stage stage) {
        File file = quoridorFileChooser("Load Game").showOpenDialog(stage);
        if (file != null) {
            controller.loadGame(file);
            syncSetupFromLoadedGame();
            refreshHud();
        }
    }

    private FileChooser quoridorFileChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Quoridor saves (*.qsave)", "*.qsave"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        return chooser;
    }

    /** After loading, make the labels and setup boxes describe the game that is now on screen. */
    private void syncSetupFromLoadedGame() {
        GameMode mode = controller.getGameMode();
        BoardState state = controller.getState();
        if (mode == null || state == null) return;

        switch (mode) {
            case HUMAN_VS_HUMAN -> {
                modeBox.getSelectionModel().select(MODE_HVH);
                playerNames = new String[] {"Player 1", "Player 2"};
            }
            case HUMAN_VS_EASY -> selectComputer(AI_EASY_RANDOM, "Easy");
            case HUMAN_VS_MEDIUM -> selectComputer(AI_MEDIUM, "Medium");
            case HUMAN_VS_HARD -> selectComputer(AI_HARD, "Hard");
        }
        int sizeIndex = BOARD_SIZES.indexOf(state.getBoardSize());
        if (sizeIndex >= 0) sizeBox.getSelectionModel().select(sizeIndex);
        wallsSpinner.getValueFactory().setValue(Math.min(20, state.getInitialWalls()));

        boardView.setPlayerNames(playerNames[0], playerNames[1]);
        cards[0].name.setText(playerNames[0]);
        cards[1].name.setText(playerNames[1]);
    }

    private void selectComputer(String level, String label) {
        modeBox.getSelectionModel().select(MODE_HVC);
        // A save file records only the difficulty tier, so show the generic tier name for Easy.
        if (!AI_EASY_RANDOM.equals(level)) aiBox.getSelectionModel().select(level);
        playerNames = new String[] {"You", "Computer (" + label + ")"};
    }

    // ------------------------------------------------------------------------------------------
    // HUD refresh
    // ------------------------------------------------------------------------------------------

    /** Re-reads the controller's state and updates every live label and button. */
    private void refreshHud() {
        BoardState state = controller.getState();
        boolean thinking = controller.isAIThinking();

        // Buttons that must not be used while the computer is searching.
        undoButton.setDisable(!controller.canUndo());
        redoButton.setDisable(!controller.canRedo());
        saveButton.setDisable(thinking || state == null);
        loadButton.setDisable(thinking);
        newGameButton.setDisable(thinking);

        if (state == null) {
            turnLabel.setText("-");
            return;
        }

        for (int id = 0; id < 2; id++) {
            int left = state.getWallsRemaining(id);
            int total = Math.max(1, state.getInitialWalls());
            cards[id].walls.setText("Walls: " + left + " / " + state.getInitialWalls());
            cards[id].bar.setProgress((double) left / total);
        }

        if (state.isGameOver()) {
            int winner = state.getWinner();
            String name = playerNames[winner];
            turnLabel.setText(name.equals("You") ? "You win!" : name + " wins!");
            turnLabel.setTextFill(winner == 0 ? BoardView.PLAYER0_COLOR : BoardView.PLAYER1_COLOR);
            highlightCard(-1);
            statusLabel.setText("Game over. Press New Game / Reset to play again.");
        } else {
            int current = state.getCurrentPlayer();
            String name = playerNames[current];
            if (thinking) {
                turnLabel.setText(name + " is thinking...");
            } else if (name.equals("You")) {
                turnLabel.setText("Your turn");
            } else {
                turnLabel.setText(name + "'s turn");
            }
            turnLabel.setTextFill(current == 0 ? BoardView.PLAYER0_COLOR : BoardView.PLAYER1_COLOR);
            highlightCard(current);
        }
    }

    private void highlightCard(int activePlayer) {
        for (int id = 0; id < 2; id++) {
            cards[id].setActive(id == activePlayer);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Keyboard shortcuts
    // ------------------------------------------------------------------------------------------

    private void installKeyboardShortcuts(Scene scene) {
        // A filter (instead of a handler) so shortcuts still work while a combo box or button has focus.
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (wallsSpinner.getEditor().isFocused()) return; // let the user type digits normally

            if (e.isShortcutDown() && e.getCode() == KeyCode.Z) {
                if (controller.canUndo()) controller.undo();
                e.consume();
            } else if (e.isShortcutDown() && e.getCode() == KeyCode.Y) {
                if (controller.canRedo()) controller.redo();
                e.consume();
            } else if (e.isShortcutDown() || e.isAltDown()) {
                // other shortcuts are left alone
            } else if (e.getCode() == KeyCode.R) {
                if (wallModeButton.isSelected()) {
                    (boardView.isHorizontalWall() ? verticalButton : horizontalButton).setSelected(true);
                }
                e.consume();
            } else if (e.getCode() == KeyCode.W) {
                (wallModeButton.isSelected() ? pawnModeButton : wallModeButton).setSelected(true);
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                pawnModeButton.setSelected(true);
                e.consume();
            }
        });
    }

    /** Keeps the orientation toggle buttons matching the board after a right-click rotation. */
    private void syncWallToggles() {
        (boardView.isHorizontalWall() ? horizontalButton : verticalButton).setSelected(true);
    }

    // ------------------------------------------------------------------------------------------
    // Small UI helpers
    // ------------------------------------------------------------------------------------------

    private static void runOnFx(Runnable action) {
        if (Platform.isFxApplicationThread()) action.run();
        else Platform.runLater(action);
    }

    private static Label sectionTitle(String text) {
        Label label = new Label(text);
        label.setStyle(SECTION_TITLE_STYLE);
        return label;
    }

    private static Label formLabel(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-text-fill: #4a5568;");
        label.setMinWidth(80);
        return label;
    }

    private static Button button(String text, String tip) {
        Button b = new Button(text);
        b.setTooltip(new Tooltip(tip));
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    private static ToggleButton toggle(String text, ToggleGroup group, String tip) {
        ToggleButton b = new ToggleButton(text);
        b.setToggleGroup(group);
        b.setTooltip(new Tooltip(tip));
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    /** A ToggleGroup lets the user deselect the selected button by clicking it; this prevents that. */
    private static void keepOneSelected(ToggleGroup group, ToggleButton fallback) {
        group.selectedToggleProperty().addListener((obs, old, now) -> {
            if (now == null) (old != null ? old : fallback).setSelected(true);
        });
    }

    private static HBox equalRow(Region left, Region right) {
        HBox row = new HBox(8, left, right);
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        return row;
    }

    /** One player's panel: colour dot, name, walls remaining and a progress bar. */
    private static final class PlayerCard {
        final VBox root = new VBox(5);
        final Label name = new Label();
        final Label walls = new Label();
        final WallsBar bar;
        private final Color color;

        PlayerCard(Color color) {
            this.color = color;
            Circle dot = new Circle(7, color);
            name.setStyle("-fx-font-weight: bold; -fx-font-size: 14px;");
            walls.setStyle("-fx-text-fill: #4a5568; -fx-font-size: 12px;");
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox header = new HBox(8, dot, name, spacer, walls);
            header.setAlignment(Pos.CENTER_LEFT);

            bar = new WallsBar(toHex(color));
            root.getChildren().addAll(header, bar.node);
            setActive(false);
        }

        void setActive(boolean active) {
            root.setStyle(CARD_STYLE + (active ? "-fx-border-color: " + toHex(color) + ";" : ""));
        }

        private static String toHex(Color c) {
            return String.format("#%02x%02x%02x",
                    (int) Math.round(c.getRed() * 255),
                    (int) Math.round(c.getGreen() * 255),
                    (int) Math.round(c.getBlue() * 255));
        }
    }

    /** Thin horizontal bar showing the fraction of walls a player still has. */
    private static final class WallsBar {
        final StackPane node = new StackPane();
        private final SimpleDoubleProperty progress = new SimpleDoubleProperty(1);

        WallsBar(String colorHex) {
            Region track = new Region();
            track.setStyle("-fx-background-color: #dde3ea; -fx-background-radius: 4;");
            Region fill = new Region();
            fill.setStyle("-fx-background-color: " + colorHex + "; -fx-background-radius: 4;");
            fill.maxWidthProperty().bind(node.widthProperty().multiply(progress));
            fill.minWidthProperty().bind(fill.maxWidthProperty());
            node.getChildren().addAll(track, fill);
            StackPane.setAlignment(fill, Pos.CENTER_LEFT);
            node.setPrefHeight(8);
            node.setMinHeight(8);
            node.setMaxHeight(8);
        }

        void setProgress(double value) {
            progress.set(Math.max(0, Math.min(1, value)));
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}