package org.project.quoridor.ui;

import javafx.concurrent.Task;
import org.project.quoridor.ai.BoardEvaluator;
import org.project.quoridor.ai.EasyAI;
import org.project.quoridor.ai.HardAI;
import org.project.quoridor.ai.MediumAI;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.GameMode;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.MoveRecord;
import org.project.quoridor.model.Player;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.RuleEngine;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;


public class GameController {
    private static final String SAVE_HEADER = "QUORIDOR_SAVE_V1";

    private BoardState state;
    private GameMode gameMode;
    private final Player[] players; // null element represents a Human player
    private final BoardView boardView;
    private final Deque<MoveRecord> undoStack; // newest move on top (push/pop = addFirst/removeFirst)
    private final Deque<MoveRecord> redoStack;
    private boolean aiThinking;

    // Incremented every time a game is (re)started or loaded, so a late AI result
    // that belongs to an old game is ignored instead of corrupting the new one.
    private int gameId;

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
        if (boardSize < 3) {
            throw new IllegalArgumentException("Board size must be at least 3: " + boardSize);
        }
        if (initialWalls < 0) {
            throw new IllegalArgumentException("Initial walls cannot be negative: " + initialWalls);
        }

        gameId++;
        aiThinking = false;
        state = new BoardState(boardSize, initialWalls);
        gameMode = (mode != null) ? mode : inferGameMode(p1, p2);
        players[0] = p1;
        players[1] = p2;
        undoStack.clear();
        redoStack.clear();

        refreshView();
        notifyBoardUpdated();
        advanceTurn(); // announces turn, or starts the AI if Player 0 is a computer
    }

    private static GameMode inferGameMode(Player p1, Player p2) {
        return (p1 == null && p2 == null) ? GameMode.HUMAN_VS_HUMAN : GameMode.HUMAN_VS_EASY;
    }

    public void onHumanMoveAttempt(Move move) {
        if (state == null || state.isGameOver() || aiThinking || move == null
                || players[state.getCurrentPlayer()] != null) {
            return;
        }
        if (!RuleEngine.isValidMove(state, move)) {
            notifyStatus("Invalid move!");
            return;
        }

        applyAndRecord(move);
        refreshView();
        notifyBoardUpdated();
        advanceTurn();
    }

    /** Applies a (already validated) move, records it for undo, and invalidates redo history. */
    private void applyAndRecord(Move move) {
        Position previousPawnPos = state.getPawnPosition(state.getCurrentPlayer());
        state.applyMove(move);
        undoStack.push(new MoveRecord(move, previousPawnPos));
        redoStack.clear();
    }

    /** After any change of turn: announce the winner, start the AI, or announce the human's turn. */
    private void advanceTurn() {
        if (state.isGameOver()) {
            notifyStatus(winMessage());
        } else if (players[state.getCurrentPlayer()] != null) {
            runAITurnAsync();
        } else {
            notifyStatus(turnMessage());
        }
    }

    // Wording matches the sidebar HUD: "Player N" in Human vs Human, "You" / "Computer" against the AI.
    private String winMessage() {
        int winner = state.getWinner();
        if (gameMode == GameMode.HUMAN_VS_HUMAN) {
            return "Player " + (winner + 1) + " Wins!";
        }
        return players[winner] == null ? "You win!" : "Computer wins!";
    }

    private String turnMessage() {
        int current = state.getCurrentPlayer();
        if (gameMode == GameMode.HUMAN_VS_HUMAN) {
            return "Player " + (current + 1) + "'s turn";
        }
        return players[current] == null ? "Your turn" : "Computer's turn";
    }

    private void runAITurnAsync() {
        final Player ai = players[state.getCurrentPlayer()];
        final BoardState snapshot = state.copy(); // AI must never touch the live state
        final int token = gameId;

        aiThinking = true;
        notifyStatus("AI thinking...");
        refreshView();
        notifyBoardUpdated();

        Task<Move> task = new Task<>() {
            @Override
            protected Move call() {
                return ai.chooseMove(snapshot);
            }
        };

        task.setOnSucceeded(e -> {
            if (token != gameId) {
                return; // game was reset/loaded while the AI was thinking
            }
            aiThinking = false;

            Move move = task.getValue();
            if (move == null || !RuleEngine.isValidMove(state, move)) {
                // Safety net so a buggy/unfinished AI can never freeze the game.
                List<Move> fallback = RuleEngine.getLegalPawnMoves(state);
                if (fallback.isEmpty()) {
                    notifyStatus("AI has no legal move.");
                    refreshView();
                    notifyBoardUpdated();
                    return;
                }
                move = fallback.get(0);
                notifyStatus("AI returned an invalid move; a fallback move was played.");
            }

            applyAndRecord(move);
            refreshView();
            notifyBoardUpdated();
            advanceTurn(); // also handles AI-vs-AI chaining
        });

        task.setOnFailed(e -> {
            if (token != gameId) {
                return;
            }
            aiThinking = false;
            Throwable err = task.getException();
            notifyStatus("AI failed: " + (err != null ? err.getMessage() : "unknown error"));
            refreshView();
            notifyBoardUpdated();
        });

        Thread thread = new Thread(task, "quoridor-ai");
        thread.setDaemon(true);
        thread.start();
    }

    public void undo() {
        if (state == null || aiThinking || undoStack.isEmpty()) {
            return;
        }

        undoOne();
        // Human vs AI: keep undoing until it is a human's turn again (2-ply undo).
        while (players[state.getCurrentPlayer()] != null && !undoStack.isEmpty()) {
            undoOne();
        }

        refreshView();
        notifyBoardUpdated();
        if (players[state.getCurrentPlayer()] != null) {
            advanceTurn(); // history exhausted and the AI moves first: let it play
        } else {
            notifyStatus("Move undone. " + turnMessage());
        }
    }

    private void undoOne() {
        MoveRecord record = undoStack.pop();
        state.undoMove(record);
        redoStack.push(record);
    }

    public void redo() {
        if (state == null || aiThinking || redoStack.isEmpty()) {
            return;
        }

        redoOne();
        // Human vs AI: also re-apply the AI's reply so control returns to the human.
        while (players[state.getCurrentPlayer()] != null && !state.isGameOver() && !redoStack.isEmpty()) {
            redoOne();
        }

        refreshView();
        notifyBoardUpdated();
        if (state.isGameOver()) {
            notifyStatus(winMessage());
        } else {
            notifyStatus("Move redone. " + turnMessage());
        }
    }

    private void redoOne() {
        MoveRecord record = redoStack.pop();
        state.applyMove(record.move());
        undoStack.push(record);
    }

    /**
     * Save format (plain text):
     * <pre>
     * QUORIDOR_SAVE_V1
     * mode=HUMAN_VS_HUMAN
     * boardSize=9
     * initialWalls=10
     * moves=3
     * P 1 4        (pawn move: row col)
     * W 3 4 H      (wall move: row col H|V)
     * ...
     * </pre>
     * Moves are written oldest first. The redo history is not saved.
     */
    public boolean saveGame(File file) {
        if (state == null || file == null) {
            notifyStatus("Nothing to save.");
            return false;
        }
        if (aiThinking) {
            notifyStatus("Wait for the AI to finish before saving.");
            return false;
        }

        List<String> lines = new ArrayList<>();
        lines.add(SAVE_HEADER);
        lines.add("mode=" + gameMode.name());
        lines.add("boardSize=" + state.getBoardSize());
        lines.add("initialWalls=" + state.getInitialWalls());
        lines.add("moves=" + undoStack.size());

        Iterator<MoveRecord> oldestFirst = undoStack.descendingIterator();
        while (oldestFirst.hasNext()) {
            Move m = oldestFirst.next().move();
            if (m.type() == Move.Type.PAWN) {
                lines.add("P " + m.target().row() + " " + m.target().col());
            } else {
                lines.add("W " + m.target().row() + " " + m.target().col() + " " + (m.isHorizontal() ? "H" : "V"));
            }
        }

        try {
            Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
            notifyStatus("Game saved to " + file.getName());
            return true;
        } catch (IOException e) {
            notifyStatus("Failed to save game: " + e.getMessage());
            return false;
        }
    }

    public boolean loadGame(File file) {
        if (file == null) {
            return false;
        }
        if (aiThinking) {
            notifyStatus("Wait for the AI to finish before loading.");
            return false;
        }

        try {
            List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);

            GameMode mode = null;
            Integer boardSize = null;
            Integer initialWalls = null;
            Integer declaredMoves = null;
            List<Move> moves = new ArrayList<>();
            boolean headerSeen = false;

            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (!headerSeen) {
                    if (!line.equals(SAVE_HEADER)) {
                        throw new IllegalArgumentException("not a Quoridor save file");
                    }
                    headerSeen = true;
                } else if (line.startsWith("mode=")) {
                    mode = GameMode.valueOf(line.substring(5).trim());
                } else if (line.startsWith("boardSize=")) {
                    boardSize = Integer.parseInt(line.substring(10).trim());
                } else if (line.startsWith("initialWalls=")) {
                    initialWalls = Integer.parseInt(line.substring(13).trim());
                } else if (line.startsWith("moves=")) {
                    declaredMoves = Integer.parseInt(line.substring(6).trim());
                } else {
                    moves.add(parseMove(line));
                }
            }

            if (!headerSeen || mode == null || boardSize == null || initialWalls == null) {
                throw new IllegalArgumentException("missing header fields");
            }
            if (boardSize < 3 || initialWalls < 0) {
                throw new IllegalArgumentException("invalid board settings");
            }
            if (declaredMoves != null && declaredMoves != moves.size()) {
                throw new IllegalArgumentException("move count mismatch (file truncated?)");
            }

            // Replay on a temporary state first so a bad file never damages the current game.
            BoardState loaded = new BoardState(boardSize, initialWalls);
            List<MoveRecord> records = new ArrayList<>();
            for (int i = 0; i < moves.size(); i++) {
                Move move = moves.get(i);
                if (!RuleEngine.isValidMove(loaded, move)) {
                    throw new IllegalArgumentException("illegal move #" + (i + 1) + " in save file");
                }
                Position prev = loaded.getPawnPosition(loaded.getCurrentPlayer());
                loaded.applyMove(move);
                records.add(new MoveRecord(move, prev));
            }

            Player[] newPlayers = createPlayersFor(mode);
            // Keep the currently selected AI instance (e.g. Easy random vs greedy) if the mode is unchanged.
            if (gameMode == mode && players[1] != null && newPlayers[1] != null) {
                newPlayers[1] = players[1];
            }

            // Commit.
            gameId++;
            aiThinking = false;
            state = loaded;
            gameMode = mode;
            players[0] = newPlayers[0];
            players[1] = newPlayers[1];
            undoStack.clear();
            redoStack.clear();
            for (MoveRecord record : records) {
                undoStack.push(record);
            }

            refreshView();
            notifyBoardUpdated();
            notifyStatus("Game loaded.");
            if (state.isGameOver() || players[state.getCurrentPlayer()] != null) {
                advanceTurn();
            }
            return true;
        } catch (IOException e) {
            notifyStatus("Failed to load game: " + e.getMessage());
            return false;
        } catch (RuntimeException e) {
            notifyStatus("Failed to load game: " + e.getMessage());
            return false;
        }
    }

    private static Move parseMove(String line) {
        String[] parts = line.split("\\s+");
        if (parts[0].equals("P") && parts.length == 3) {
            return Move.pawn(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }
        if (parts[0].equals("W") && parts.length == 4
                && (parts[3].equals("H") || parts[3].equals("V"))) {
            return Move.wall(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), parts[3].equals("H"));
        }
        throw new IllegalArgumentException("unrecognised line: " + line);
    }

    /** Human is always Player 0 (null); the computer, if any, is Player 1. */
    private static Player[] createPlayersFor(GameMode mode) {
        return switch (mode) {
            case HUMAN_VS_HUMAN -> new Player[] { null, null };
            case HUMAN_VS_EASY -> new Player[] { null, new EasyAI(true) };
            case HUMAN_VS_MEDIUM -> new Player[] { null, new MediumAI(3, new BoardEvaluator()) };
            case HUMAN_VS_HARD -> new Player[] { null, new HardAI(true, new BoardEvaluator()) };
        };
    }

    /** Pushes the current state to the view; legal moves are only provided on a human's turn. */
    private void refreshView() {
        List<Move> legal = isHumanTurn() ? RuleEngine.getLegalMoves(state) : List.of();
        boardView.updateBoard(state, legal);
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