package org.project.quoridor.ai;

import org.junit.jupiter.api.Test;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.PathFinder;
import org.project.quoridor.rules.RuleEngine;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EasyMediumAITest {

    /**
     * Moves both pawns directly to {@code p0} and {@code p1} via two pawn moves,
     * leaving {@code currentPlayer == 0} with wall counts intact.
     */
    private static void setPawns(BoardState state, Position p0, Position p1) {
        state.applyMove(Move.pawn(p0));
        state.applyMove(Move.pawn(p1));
    }

    private static void assertSameState(BoardState expected, BoardState actual) {
        assertEquals(expected.getBoardSize(), actual.getBoardSize());
        assertEquals(expected.getCurrentPlayer(), actual.getCurrentPlayer());
        for (int p = 0; p < expected.getPlayerCount(); p++) {
            assertEquals(expected.getPawnPosition(p), actual.getPawnPosition(p));
            assertEquals(expected.getWallsRemaining(p), actual.getWallsRemaining(p));
        }
        int wallGrid = expected.getWallGridSize();
        for (int r = 0; r < wallGrid; r++) {
            for (int c = 0; c < wallGrid; c++) {
                assertEquals(expected.hasHorizontalWall(r, c), actual.hasHorizontalWall(r, c));
                assertEquals(expected.hasVerticalWall(r, c), actual.hasVerticalWall(r, c));
            }
        }
    }

    @Test
    void easyRandomReturnsLegalMoveWithoutMutatingState() {
        BoardState state = new BoardState();
        BoardState before = state.copy();
        EasyAI seededRandom = new EasyAI(false, 42L);

        for (int i = 0; i < 50; i++) {
            Move move = seededRandom.chooseMove(state);
            assertNotNull(move);
            assertTrue(RuleEngine.isValidMove(state, move), "Move must be legal: " + move);
            assertSameState(before, state);
        }

        EasyAI defaultRandom = new EasyAI(false);
        Move defaultMove = defaultRandom.chooseMove(state);
        assertNotNull(defaultMove);
        assertTrue(RuleEngine.isValidMove(state, defaultMove));
        assertSameState(before, state);

        BoardState terminal = new BoardState();
        setPawns(terminal, new Position(8, 4), new Position(4, 4));
        assertTrue(terminal.isGameOver());
        assertNull(seededRandom.chooseMove(terminal));
    }

    @Test
    void easyGreedyReducesShortestPathOnOpenBoard() {
        BoardState state = new BoardState();
        BoardState before = state.copy();
        int initialPath = PathFinder.shortestPathLength(state, 0);
        assertEquals(8, initialPath);

        EasyAI greedySeeded = new EasyAI(true, 42L);
        Move move = greedySeeded.chooseMove(state);
        assertNotNull(move);
        assertEquals(Move.Type.PAWN, move.type());
        assertEquals(Move.pawn(1, 4), move);
        assertTrue(RuleEngine.isValidMove(state, move));
        assertSameState(before, state);

        BoardState after = state.copy();
        after.applyMove(move);
        assertEquals(initialPath - 1, PathFinder.shortestPathLength(after, 0));

        Move defaultMove = new EasyAI(true).chooseMove(state);
        assertEquals(Move.pawn(1, 4), defaultMove);

        // Adjacent opponent jump: P0 at (3,4) jumps straight over P1 at (4,4) to (5,4).
        BoardState jumpState = new BoardState();
        setPawns(jumpState, new Position(3, 4), new Position(4, 4));
        Move jumpMove = greedySeeded.chooseMove(jumpState);
        assertEquals(Move.pawn(5, 4), jumpMove);
        assertTrue(RuleEngine.isValidMove(jumpState, jumpMove));

        // Immediate 1-step win: P0 at (7,4) must step onto goal row 8.
        BoardState winSetup = new BoardState();
        setPawns(winSetup, new Position(7, 4), new Position(8, 0));
        assertEquals(Move.pawn(8, 4), greedySeeded.chooseMove(winSetup));
    }

    @Test
    void boardEvaluatorScoresWinLossAndProgressCorrectly() {
        BoardEvaluator evaluator = new BoardEvaluator();

        // Terminal win and loss for Player 0
        BoardState p0Win = new BoardState();
        setPawns(p0Win, new Position(8, 4), new Position(4, 4));
        assertTrue(evaluator.evaluate(p0Win, 0) >= BoardEvaluator.WIN_SCORE);
        assertTrue(evaluator.evaluate(p0Win, 1) <= -BoardEvaluator.WIN_SCORE);

        BoardState p0Loss = new BoardState();
        setPawns(p0Loss, new Position(4, 4), new Position(0, 4));
        assertTrue(evaluator.evaluate(p0Loss, 0) <= -BoardEvaluator.WIN_SCORE);
        assertTrue(evaluator.evaluate(p0Loss, 1) >= BoardEvaluator.WIN_SCORE);

        // Symmetric starting position evaluates to 0.0 for both players
        BoardState start = new BoardState();
        assertEquals(0.0, evaluator.evaluate(start, 0), 1e-9);
        assertEquals(0.0, evaluator.evaluate(start, 1), 1e-9);

        // Stepping forward improves Player 0's score and hurts Player 1's score
        BoardState progressed = start.copy();
        progressed.applyMove(Move.pawn(1, 4));
        assertTrue(evaluator.evaluate(progressed, 0) > 0.0);
        assertTrue(evaluator.evaluate(progressed, 1) < 0.0);

        // Zero-sum symmetry on an asymmetric mid-game position
        BoardState mid = new BoardState();
        setPawns(mid, new Position(4, 4), new Position(6, 1));
        mid.applyMove(Move.wall(2, 3, true));
        assertEquals(-evaluator.evaluate(mid, 1), evaluator.evaluate(mid, 0), 1e-9);

        // Isolated path weight: (1, 0, 0) -> oppPath - myPath
        BoardEvaluator pathOnly = new BoardEvaluator(1.0, 0.0, 0.0);
        double expectedPathDiff = PathFinder.shortestPathLength(mid, 1) - PathFinder.shortestPathLength(mid, 0);
        assertEquals(expectedPathDiff, pathOnly.evaluate(mid, 0), 1e-9);

        // Isolated wall weight: (0, 1, 0) -> myWalls - oppWalls
        BoardEvaluator wallOnly = new BoardEvaluator(0.0, 1.0, 0.0);
        assertEquals(-1.0, wallOnly.evaluate(mid, 0), 1e-9); // P0 spent 1 wall -> 9 vs 10
        assertEquals(1.0, wallOnly.evaluate(mid, 1), 1e-9);

        // Isolated mobility weight: (0, 0, 1) -> myMobility - oppMobility
        BoardState mobState = new BoardState();
        setPawns(mobState, new Position(4, 4), new Position(8, 0)); // center has 4 moves, corner has 2 moves
        BoardEvaluator mobOnly = new BoardEvaluator(0.0, 0.0, 1.0);
        assertEquals(2.0, mobOnly.evaluate(mobState, 0), 1e-9);
        assertEquals(-2.0, mobOnly.evaluate(mobState, 1), 1e-9);
    }

    @Test
    void boardEvaluatorWeightChangeFlipsDecision() {
        // Mid-game board: P0 at (4,4) (path=4, mob=4), P1 at (3,0) (path=3, mob=3), P0 to move.
        // Blocking P1's left-edge corridor with a horizontal wall (e.g., at (2,0)) adds 2 steps
        // to P1's path (and cuts P1's mobility by 1) at the cost of 1 wall.
        BoardState state = new BoardState();
        setPawns(state, new Position(4, 4), new Position(3, 0));
        BoardState before = state.copy();

        BoardEvaluator lowWallCost = new BoardEvaluator(10.0, 3.0, 1.0);
        BoardEvaluator highWallCost = new BoardEvaluator(10.0, 15.0, 1.0);

        Move aggressiveWallMove = new MediumAI(2, lowWallCost).chooseMove(state);
        Move conservativePawnMove = new MediumAI(2, highWallCost).chooseMove(state);

        assertNotNull(aggressiveWallMove);
        assertNotNull(conservativePawnMove);
        assertTrue(RuleEngine.isValidMove(state, aggressiveWallMove));
        assertTrue(RuleEngine.isValidMove(state, conservativePawnMove));

        assertEquals(Move.Type.WALL, aggressiveWallMove.type());
        assertEquals(Move.Type.PAWN, conservativePawnMove.type());
        assertEquals(Move.pawn(5, 4), conservativePawnMove);
        assertNotEquals(aggressiveWallMove, conservativePawnMove);
        assertSameState(before, state);

        // Print concrete candidate scores for Report Section 3.4 verification.
        BoardState afterWall = state.copy();
        afterWall.applyMove(aggressiveWallMove);
        BoardState afterPawn = state.copy();
        afterPawn.applyMove(conservativePawnMove);

        System.out.printf("Weight-flip example: lowWallCost move=%s (1-ply eval=%.1f vs pawn=%.1f)%n",
                aggressiveWallMove,
                lowWallCost.evaluate(afterWall, 0),
                lowWallCost.evaluate(afterPawn, 0));
        System.out.printf("Weight-flip example: highWallCost move=%s (1-ply eval=%.1f vs wall=%.1f)%n",
                conservativePawnMove,
                highWallCost.evaluate(afterPawn, 0),
                highWallCost.evaluate(afterWall, 0));
    }

    @Test
    void mediumAIReturnsLegalMoveCountsNodesAndDoesNotMutateState() {
        assertThrows(IllegalArgumentException.class, () -> new MediumAI(0, new BoardEvaluator()));
        assertThrows(IllegalArgumentException.class, () -> new MediumAI(-1, new BoardEvaluator()));

        BoardState state = new BoardState();
        BoardState before = state.copy();
        MediumAI ai = new MediumAI(2, new BoardEvaluator());

        Move chosen = ai.chooseMove(state);
        assertNotNull(chosen);
        assertTrue(RuleEngine.isValidMove(state, chosen));
        assertSameState(before, state);
        assertTrue(ai.getLastNodesSearched() > 0);

        // Verify the exact shared node-counting convention:
        // root (1) + sum over depth-1 moves of (1 + number of depth-2 leaf replies).
        BoardState counterBoard = state.copy();
        int expectedNodes = 1;
        List<Move> rootMoves = RuleEngine.getLegalMoves(counterBoard);
        Position p0 = counterBoard.getPawnPosition(0);
        for (Move m1 : rootMoves) {
            counterBoard.applyMove(m1);
            expectedNodes += 1;
            if (!counterBoard.isGameOver()) {
                expectedNodes += RuleEngine.getLegalMoves(counterBoard).size();
            }
            counterBoard.undoMove(m1, p0);
        }
        assertEquals(expectedNodes, ai.getLastNodesSearched());
    }

    @Test
    void mediumAITakesImmediateWinningMove() {
        // Depth 3 on wall-free 9x9 board for fast execution
        BoardState p0WinState = new BoardState(9, 0);
        setPawns(p0WinState, new Position(7, 4), new Position(1, 0));
        MediumAI depth3AI = new MediumAI(3, new BoardEvaluator());
        assertEquals(Move.pawn(8, 4), depth3AI.chooseMove(p0WinState));

        // Depth 2 on standard 9x9 board with 10 walls per player
        BoardState standardWinState = new BoardState();
        setPawns(standardWinState, new Position(7, 4), new Position(4, 4));
        MediumAI depth2AI = new MediumAI(2, new BoardEvaluator());
        assertEquals(Move.pawn(8, 4), depth2AI.chooseMove(standardWinState));

        // Player 1 perspective at depth 3 (P1 is 1 step from goal row 0 and it is P1's turn)
        BoardState p1TurnState = new BoardState(9, 0);
        p1TurnState.applyMove(Move.pawn(1, 4)); // P0 -> (1,4), turn=1
        p1TurnState.applyMove(Move.pawn(1, 5)); // P1 -> (1,5), turn=0
        p1TurnState.applyMove(Move.pawn(2, 4)); // P0 -> (2,4), turn=1 (P1 at (1,5), 1 step from row 0)
        assertEquals(1, p1TurnState.getCurrentPlayer());
        assertEquals(Move.pawn(0, 5), depth3AI.chooseMove(p1TurnState));
    }
}
