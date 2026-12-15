package org.project.quoridor.ui;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

@Disabled("TODO (Role 2): Implement these tests and remove @Disabled once GameController is complete")
class GameControllerTest {

    @Test
    void startNewGameInitializesStateAndNotifiesCallbacks() {
        // TODO: Instantiate GameController with new BoardView(), register onBoardUpdated callback
        // TODO: Call startNewGame(null, null, GameMode.HUMAN_VS_HUMAN, 9, 10)
        // TODO: Verify getState() != null, getGameMode() matches, callback fired, and canUndo()/canRedo() are false
    }

    @Test
    void validHumanMoveUpdatesStateAndSwitchesTurn() {
        // TODO: Start a Human vs Human game and call onHumanMoveAttempt(Move.pawn(1, 4))
        // TODO: Verify Player 0 moved to (1, 4), currentPlayer switched to 1, and canUndo() is true
    }

    @Test
    void invalidHumanMoveDoesNotMutateStateAndNotifiesStatus() {
        // TODO: Register onStatusMessage callback, start a game, and attempt an illegal move (e.g., Move.pawn(5, 5))
        // TODO: Verify pawn position and currentPlayer did not change, canUndo() stayed false, and status message fired
    }

    @Test
    void undoAndRedoRestoreExactBoardState() {
        // TODO: Play a pawn move and a wall move in Human vs Human mode
        // TODO: Call undo() and verify wall grid, wallsRemaining, currentPlayer, and canRedo() are restored
        // TODO: Call redo() and verify the undone move is re-applied cleanly
        // TODO: Also check edge cases: undo/redo when stacks are empty or after game over
    }

    @Test
    void saveAndLoadRoundTripRestoresBoardAndMode(@TempDir Path tempDir) {
        // TODO: Start a game with custom size/walls (e.g., 7x7, 6 walls), play several pawn and wall moves
        // TODO: Call saveGame(tempDir.resolve("quoridor-save.txt").toFile())
        // TODO: Create a fresh GameController, call loadGame(file), and verify GameMode, boardSize, initialWalls,
        //       pawn positions, placed walls, remaining walls, and currentPlayer all match
    }
}
