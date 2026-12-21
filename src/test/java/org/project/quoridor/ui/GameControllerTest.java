package org.project.quoridor.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.GameMode;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GameControllerTest {


    private static BoardView headlessView() {
        return new BoardView() {
            @Override
            public void render() {
                // no-op in tests
            }
        };
    }

    private static GameController newHumanGame(int size, int walls) {
        GameController controller = new GameController(headlessView());
        controller.startNewGame(null, null, GameMode.HUMAN_VS_HUMAN, size, walls);
        return controller;
    }

    /** Plays a move and asserts it was accepted (turn must have switched). */
    private static void play(GameController controller, Move move) {
        int before = controller.getState().getCurrentPlayer();
        controller.onHumanMoveAttempt(move);
        assertNotEquals(before, controller.getState().getCurrentPlayer(), "Move was rejected: " + move);
    }

    @Test
    void startNewGameInitializesStateAndNotifiesCallbacks() {
        GameController controller = new GameController(headlessView());
        AtomicInteger updates = new AtomicInteger();
        controller.setOnBoardUpdated(updates::incrementAndGet);

        assertNull(controller.getState());

        controller.startNewGame(null, null, GameMode.HUMAN_VS_HUMAN, 9, 10);

        assertNotNull(controller.getState());
        assertEquals(GameMode.HUMAN_VS_HUMAN, controller.getGameMode());
        assertEquals(9, controller.getState().getBoardSize());
        assertEquals(10, controller.getState().getWallsRemaining(0));
        assertTrue(updates.get() >= 1);
        assertFalse(controller.canUndo());
        assertFalse(controller.canRedo());
        assertFalse(controller.isAIThinking());
        assertTrue(controller.isHumanTurn());
    }

    @Test
    void validHumanMoveUpdatesStateAndSwitchesTurn() {
        GameController controller = newHumanGame(9, 10);

        controller.onHumanMoveAttempt(Move.pawn(1, 4));

        assertEquals(new Position(1, 4), controller.getState().getPawnPosition(0));
        assertEquals(1, controller.getState().getCurrentPlayer());
        assertTrue(controller.canUndo());
        assertFalse(controller.canRedo());
    }

    @Test
    void invalidHumanMoveDoesNotMutateStateAndNotifiesStatus() {
        GameController controller = new GameController(headlessView());
        List<String> messages = new ArrayList<>();
        controller.setOnStatusMessage(messages::add);
        controller.startNewGame(null, null, GameMode.HUMAN_VS_HUMAN, 9, 10);
        messages.clear();

        controller.onHumanMoveAttempt(Move.pawn(5, 5)); // far away from (0,4)

        assertEquals(new Position(0, 4), controller.getState().getPawnPosition(0));
        assertEquals(0, controller.getState().getCurrentPlayer());
        assertFalse(controller.canUndo());
        assertEquals(1, messages.size());
        assertTrue(messages.get(0).toLowerCase().contains("invalid"));
    }

    @Test
    void undoAndRedoRestoreExactBoardState() {
        GameController controller = newHumanGame(9, 10);
        play(controller, Move.pawn(1, 4));        // P0 pawn
        play(controller, Move.wall(3, 3, true));  // P1 wall

        BoardState s = controller.getState();
        assertTrue(s.hasHorizontalWall(3, 3));
        assertEquals(9, s.getWallsRemaining(1));

        controller.undo(); // undo wall
        assertFalse(s.hasHorizontalWall(3, 3));
        assertEquals(10, s.getWallsRemaining(1));
        assertEquals(1, s.getCurrentPlayer());
        assertTrue(controller.canRedo());
        assertTrue(controller.canUndo());

        controller.undo(); // undo pawn move
        assertEquals(new Position(0, 4), s.getPawnPosition(0));
        assertEquals(0, s.getCurrentPlayer());
        assertFalse(controller.canUndo());

        controller.redo();
        controller.redo();
        assertEquals(new Position(1, 4), s.getPawnPosition(0));
        assertTrue(s.hasHorizontalWall(3, 3));
        assertEquals(9, s.getWallsRemaining(1));
        assertEquals(0, s.getCurrentPlayer());
        assertFalse(controller.canRedo());

        // A new move after an undo must clear the redo history.
        controller.undo();
        assertTrue(controller.canRedo());
        play(controller, Move.wall(5, 5, false));
        assertFalse(controller.canRedo());
    }

    @Test
    void undoRedoEdgeCasesEmptyStacksAndGameOver() {
        GameController controller = new GameController(headlessView());
        List<String> messages = new ArrayList<>();
        controller.setOnStatusMessage(messages::add);
        controller.startNewGame(null, null, GameMode.HUMAN_VS_HUMAN, 3, 0);

        // Empty stacks: must be harmless no-ops.
        assertDoesNotThrow(controller::undo);
        assertDoesNotThrow(controller::redo);
        assertFalse(controller.canUndo());
        assertFalse(controller.canRedo());

        play(controller, Move.pawn(1, 1)); // P0 forward
        play(controller, Move.pawn(2, 0)); // P1 sidestep
        play(controller, Move.pawn(2, 1)); // P0 reaches goal row 2

        BoardState s = controller.getState();
        assertTrue(s.isGameOver());
        assertEquals(0, s.getWinner());
        assertEquals("Player 1 Wins!", messages.get(messages.size() - 1));

        // Input is ignored after game over.
        controller.onHumanMoveAttempt(Move.pawn(0, 1));
        assertEquals(new Position(2, 0), s.getPawnPosition(1));
        assertEquals(1, s.getCurrentPlayer());

        // Undo is still allowed after game over and resumes the game.
        controller.undo();
        assertFalse(s.isGameOver());
        assertEquals(new Position(1, 1), s.getPawnPosition(0));

        controller.redo();
        assertTrue(s.isGameOver());
    }

    @Test
    void saveAndLoadRoundTripRestoresBoardAndMode(@TempDir Path tempDir) {
        GameController original = newHumanGame(7, 6);
        play(original, Move.pawn(1, 3));
        play(original, Move.wall(2, 2, true));
        play(original, Move.wall(4, 4, false));
        play(original, Move.pawn(5, 3));
        play(original, Move.pawn(2, 3));
        play(original, Move.wall(1, 0, true));

        File file = tempDir.resolve("quoridor-save.txt").toFile();
        original.saveGame(file);
        assertTrue(file.exists());

        GameController restored = new GameController(headlessView());
        restored.loadGame(file);

        BoardState a = original.getState();
        BoardState b = restored.getState();
        assertNotNull(b);
        assertEquals(original.getGameMode(), restored.getGameMode());
        assertEquals(a.getBoardSize(), b.getBoardSize());
        assertEquals(a.getInitialWalls(), b.getInitialWalls());
        assertEquals(a.getCurrentPlayer(), b.getCurrentPlayer());
        for (int p = 0; p < a.getPlayerCount(); p++) {
            assertEquals(a.getPawnPosition(p), b.getPawnPosition(p));
            assertEquals(a.getWallsRemaining(p), b.getWallsRemaining(p));
        }
        assertTrue(Arrays.deepEquals(a.getHorizontalWalls(), b.getHorizontalWalls()));
        assertTrue(Arrays.deepEquals(a.getVerticalWalls(), b.getVerticalWalls()));

        // History survives the round trip, so undo works on the loaded game.
        assertTrue(restored.canUndo());
        assertFalse(restored.canRedo());
        restored.undo();
        assertFalse(b.hasHorizontalWall(1, 0));
        assertEquals(5, b.getWallsRemaining(0)); // P0 placed one wall
        assertEquals(5, b.getWallsRemaining(1)); // P1 placed two walls; the last one was just undone
    }

    @Test
    void loadingCorruptOrIllegalFileLeavesCurrentGameUntouched(@TempDir Path tempDir) throws IOException {
        GameController controller = new GameController(headlessView());
        List<String> messages = new ArrayList<>();
        controller.setOnStatusMessage(messages::add);
        controller.startNewGame(null, null, GameMode.HUMAN_VS_HUMAN, 9, 10);
        controller.onHumanMoveAttempt(Move.pawn(1, 4));
        messages.clear();

        File garbage = tempDir.resolve("garbage.txt").toFile();
        Files.writeString(garbage.toPath(), "hello world");
        controller.loadGame(garbage);

        File illegal = tempDir.resolve("illegal.txt").toFile();
        Files.write(illegal.toPath(), List.of(
                "QUORIDOR_SAVE_V1", "mode=HUMAN_VS_HUMAN", "boardSize=9", "initialWalls=10", "moves=1", "P 5 5"));
        controller.loadGame(illegal);

        controller.loadGame(tempDir.resolve("missing.txt").toFile());

        assertEquals(3, messages.size());
        messages.forEach(m -> assertTrue(m.startsWith("Failed to load game")));
        assertEquals(new Position(1, 4), controller.getState().getPawnPosition(0));
        assertEquals(1, controller.getState().getCurrentPlayer());
        assertTrue(controller.canUndo());
    }
}