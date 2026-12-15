package org.project.quoridor.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoardStateTest {

    @Test
    void defaultConstructorInitializesStandardTwoPlayerBoard() {
        BoardState state = new BoardState();

        assertEquals(9, state.getBoardSize());
        assertEquals(8, state.getWallGridSize());
        assertEquals(10, state.getInitialWalls());
        assertEquals(2, state.getPlayerCount());
        assertEquals(0, state.getCurrentPlayer());

        assertEquals(new Position(0, 4), state.getPawnPosition(0));
        assertEquals(new Position(8, 4), state.getPawnPosition(1));
        assertEquals(8, state.getGoalRow(0));
        assertEquals(0, state.getGoalRow(1));
        assertEquals(10, state.getWallsRemaining(0));
        assertEquals(10, state.getWallsRemaining(1));
        assertFalse(state.isGameOver());
        assertEquals(-1, state.getWinner());
    }

    @Test
    void customBoardSizeAndWallCountAreSupported() {
        BoardState state = new BoardState(5, 4);

        assertEquals(5, state.getBoardSize());
        assertEquals(4, state.getWallGridSize());
        assertEquals(new Position(0, 2), state.getPawnPosition(0));
        assertEquals(new Position(4, 2), state.getPawnPosition(1));
        assertEquals(4, state.getGoalRow(0));
        assertEquals(0, state.getGoalRow(1));
        assertEquals(4, state.getWallsRemaining(0));
        assertEquals(4, state.getWallsRemaining(1));
    }

    @Test
    void applyAndUndoPawnMoveRestoresExactState() {
        BoardState state = new BoardState();
        Position prev = state.getPawnPosition(0);
        Move move = Move.pawn(1, 4);
        MoveRecord record = new MoveRecord(move, prev);

        state.applyMove(move);
        assertEquals(new Position(1, 4), state.getPawnPosition(0));
        assertEquals(1, state.getCurrentPlayer());

        state.undoMove(record);
        assertEquals(prev, state.getPawnPosition(0));
        assertEquals(0, state.getCurrentPlayer());
    }

    @Test
    void applyAndUndoWallMoveRestoresWallGridAndCount() {
        BoardState state = new BoardState();
        Move wallMove = Move.wall(3, 4, true);

        state.applyMove(wallMove);
        assertTrue(state.hasHorizontalWall(3, 4));
        assertEquals(9, state.getWallsRemaining(0));
        assertEquals(1, state.getCurrentPlayer());

        state.undoMove(wallMove, state.getPawnPosition(0));
        assertFalse(state.hasHorizontalWall(3, 4));
        assertEquals(10, state.getWallsRemaining(0));
        assertEquals(0, state.getCurrentPlayer());
    }

    @Test
    void copyCreatesDeepIsolatedState() {
        BoardState original = new BoardState();
        original.applyMove(Move.wall(2, 2, false));

        BoardState copy = original.copy();
        copy.applyMove(Move.pawn(7, 4));
        copy.applyMove(Move.wall(5, 5, true));

        assertEquals(new Position(8, 4), original.getPawnPosition(1));
        assertFalse(original.hasHorizontalWall(5, 5));
        assertEquals(10, original.getWallsRemaining(1));
        assertEquals(1, original.getCurrentPlayer());
    }

    @Test
    void winnerDetectedWhenPawnReachesGoalRow() {
        BoardState state = new BoardState();
        state.applyMove(Move.pawn(8, 2)); // Player 0 reaches bottom row

        assertTrue(state.isGameOver());
        assertEquals(0, state.getWinner());
    }

    @Test
    void setWallThrowsOnOutOfBoundsOrDuplicate() {
        BoardState state = new BoardState();
        assertThrows(IllegalArgumentException.class, () -> state.setWall(-1, 0, true, true));
        assertThrows(IllegalArgumentException.class, () -> state.setWall(0, 8, false, true));

        state.setWall(4, 4, true, true);
        assertThrows(IllegalStateException.class, () -> state.setWall(4, 4, true, true));
    }
}
