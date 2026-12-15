package org.project.quoridor.ui;

import org.project.quoridor.model.*;
import java.io.File;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;


public class GameController {
    private BoardState state;
    private GameMode gameMode;
    private final Player[] players; // null element represents a Human player
    private final BoardView boardView;
    private final Deque<MoveRecord> undoStack;
    private final Deque<MoveRecord> redoStack;
    private boolean aiThinking;

    private Runnable onBoardUpdated;
    private Consumer<String> onStatusMessage;

    public GameController(BoardView boardView) {
        this.boardView = boardView;
        this.players = new Player[2];
        this.undoStack = new ArrayDeque<>();
        this.redoStack = new ArrayDeque<>();
        this.boardView.setOnMoveSelected(this::onHumanMoveAttempt);
    }

    public void startNewGame(Player p1, Player p2) {
        startNewGame(p1, p2, inferGameMode(p1, p2), BoardState.DEFAULT_BOARD_SIZE, BoardState.DEFAULT_INITIAL_WALLS);
    }

    public void startNewGame(Player p1, Player p2, GameMode mode) {
        startNewGame(p1, p2, mode, BoardState.DEFAULT_BOARD_SIZE, BoardState.DEFAULT_INITIAL_WALLS);
    }

    public void startNewGame(Player p1, Player p2, GameMode mode, int boardSize, int initialWalls) {
        // TODO: Initialize BoardState(boardSize, initialWalls), set gameMode, clear undo/redo stacks, assign players[0] and players[1]
        // TODO: Refresh BoardView and notify callbacks (onBoardUpdated / onStatusMessage)
        // TODO: If players[0] != null (is an AI), trigger runAITurnAsync()
    }

    private static GameMode inferGameMode(Player p1, Player p2) {
        return (p1 == null && p2 == null) ? GameMode.HUMAN_VS_HUMAN : GameMode.HUMAN_VS_EASY;
    }

    public void onHumanMoveAttempt(Move move) {
        // TODO: Ignore input if state == null, state.isGameOver(), aiThinking, or current player is AI (players[state.getCurrentPlayer()] != null)
        // TODO: Validate move with RuleEngine.isValidMove(); if invalid, call notifyStatus("Invalid move!") and return
        // TODO: Record previous pawn position, call state.applyMove(move), push MoveRecord to undoStack, clear redoStack
        // TODO: Refresh BoardView and notifyBoardUpdated(); check winner or trigger runAITurnAsync() if next player is AI
    }

    private void runAITurnAsync() {
        // TODO: Set aiThinking = true, notifyStatus("AI thinking..."), notifyBoardUpdated()
        // TODO: Run players[state.getCurrentPlayer()].chooseMove(state.copy()) inside a background JavaFX Task
        // TODO: On Task completion (FX Application Thread), set aiThinking = false, record previousPawnPos, apply returned move, push MoveRecord, clear redoStack, update view, notifyBoardUpdated(), and check winner
        // TODO: On Task failure, set aiThinking = false and notifyStatus(...)
    }

    public void undo() {
        // TODO: Ignore if aiThinking or undoStack is empty
        // TODO: Pop MoveRecord from undoStack, call state.undoMove(record), and push to redoStack
        // TODO: If playing Human vs AI and current player is AI (and undoStack not empty), pop a second move so turn returns to human
        // TODO: Refresh BoardView, notifyBoardUpdated(), and notifyStatus(...)
    }

    public void redo() {
        // TODO: Ignore if aiThinking or redoStack is empty
        // TODO: Pop MoveRecord from redoStack, re-apply move to state, push back to undoStack
        // TODO: If playing Human vs AI and current player is AI (and redoStack not empty), redo AI's response move too
        // TODO: Refresh BoardView, notifyBoardUpdated(), and notifyStatus(...)
    }

    public void saveGame(File file) {
        // TODO: Write gameMode, boardSize, initialWalls, and ordered move history from undoStack to file
    }

    public void loadGame(File file) {
        // TODO: Read saved file, reconstruct players for saved GameMode, initialize fresh BoardState, replay each Move sequentially, and refresh UI
    }

    public void setOnBoardUpdated(Runnable onBoardUpdated) {
        this.onBoardUpdated = onBoardUpdated;
    }

    public void setOnStatusMessage(Consumer<String> onStatusMessage) {
        this.onStatusMessage = onStatusMessage;
    }

    protected void notifyBoardUpdated() {
        if (onBoardUpdated != null) {
            onBoardUpdated.run();
        }
    }

    protected void notifyStatus(String message) {
        if (onStatusMessage != null) {
            onStatusMessage.accept(message);
        }
    }

    public BoardState getState() { return state; }
    public GameMode getGameMode() { return gameMode; }
    public boolean isAIThinking() { return aiThinking; }
    public boolean canUndo() { return !aiThinking && !undoStack.isEmpty(); }
    public boolean canRedo() { return !aiThinking && !redoStack.isEmpty(); }
    public boolean isHumanTurn() { return state != null && !state.isGameOver() && !aiThinking && players[state.getCurrentPlayer()] == null; }
}