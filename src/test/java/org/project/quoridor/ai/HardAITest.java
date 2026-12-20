package org.project.quoridor.ai;

import org.junit.jupiter.api.Test;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.RuleEngine;

import static org.junit.jupiter.api.Assertions.*;

class HardAITest {

    /**
     * Places both pawns at {@code p0} and {@code p1} via two pawn moves,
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

    private static BoardState createMidGameState() {
        BoardState state = new BoardState();
        setPawns(state, new Position(3, 4), new Position(5, 4));
        // Place two realistic mid-game walls (one by each player, keeping turn = 0).
        state.applyMove(Move.wall(4, 3, true));
        state.applyMove(Move.wall(2, 4, true));
        return state;
    }

    @Test
    void hardAIReturnsLegalMoveWithinTimeLimitAndDoesNotMutateState() {
        BoardEvaluator evaluator = new BoardEvaluator();
        assertThrows(NullPointerException.class, () -> new HardAI(true, null));
        assertThrows(IllegalArgumentException.class, () -> new HardAI(true, evaluator, 0));
        assertThrows(IllegalArgumentException.class, () -> new HardAI(true, evaluator, -100));

        HardAI hardAI = new HardAI(true, evaluator);

        // Fresh starting board
        BoardState fresh = new BoardState();
        BoardState freshBefore = fresh.copy();
        long startFresh = System.currentTimeMillis();
        Move freshMove = hardAI.chooseMove(fresh);
        long elapsedFresh = System.currentTimeMillis() - startFresh;

        assertNotNull(freshMove);
        assertTrue(RuleEngine.isValidMove(fresh, freshMove), "Move must be legal: " + freshMove);
        assertTrue(elapsedFresh <= 2000, "HardAI exceeded 2000ms cap: " + elapsedFresh + "ms");
        assertTrue(hardAI.getLastDepthReached() >= 1, "Expected depth >= 1");
        assertTrue(hardAI.getLastNodesSearched() > 0, "Expected nodes searched > 0");
        assertSameState(freshBefore, fresh);

        // Mid-game board with walls
        BoardState midGame = createMidGameState();
        BoardState midBefore = midGame.copy();
        long startMid = System.currentTimeMillis();
        Move midMove = hardAI.chooseMove(midGame);
        long elapsedMid = System.currentTimeMillis() - startMid;

        assertNotNull(midMove);
        assertTrue(RuleEngine.isValidMove(midGame, midMove), "Mid-game move must be legal: " + midMove);
        assertTrue(elapsedMid <= 2000, "HardAI exceeded 2000ms cap on mid-game: " + elapsedMid + "ms");
        assertTrue(hardAI.getLastDepthReached() >= 1);
        assertTrue(hardAI.getLastNodesSearched() > 0);
        assertSameState(midBefore, midGame);

        // Null and terminal board handling
        assertNull(hardAI.chooseMove(null));
        BoardState terminal = new BoardState();
        setPawns(terminal, new Position(8, 4), new Position(4, 4));
        assertTrue(terminal.isGameOver());
        assertNull(hardAI.chooseMove(terminal));
        assertEquals(0, hardAI.getLastNodesSearched());
        assertEquals(0, hardAI.getLastDepthReached());
    }

    @Test
    void hardAITakesImmediateWinningMove() {
        BoardEvaluator evaluator = new BoardEvaluator();
        HardAI orderedAI = new HardAI(true, evaluator);
        HardAI plainAI = new HardAI(false, evaluator);

        // Player 0 is one step from goal row 8
        BoardState p0WinState = new BoardState();
        setPawns(p0WinState, new Position(7, 4), new Position(4, 4));
        BoardState p0Before = p0WinState.copy();

        assertEquals(Move.pawn(8, 4), orderedAI.chooseMove(p0WinState));
        assertEquals(Move.pawn(8, 4), plainAI.chooseMove(p0WinState));
        assertEquals(Move.pawn(8, 4), orderedAI.chooseMoveFixedDepth(p0WinState, 2));
        assertSameState(p0Before, p0WinState);

        // Player 1 is one step from goal row 0 on Player 1's turn
        BoardState p1WinState = new BoardState();
        p1WinState.applyMove(Move.pawn(2, 4)); // P0 -> (2,4), turn = 1
        p1WinState.applyMove(Move.pawn(1, 5)); // P1 -> (1,5), turn = 0
        p1WinState.applyMove(Move.pawn(3, 4)); // P0 -> (3,4), turn = 1
        assertEquals(1, p1WinState.getCurrentPlayer());

        assertEquals(Move.pawn(0, 5), orderedAI.chooseMove(p1WinState));
        assertEquals(Move.pawn(0, 5), orderedAI.chooseMoveFixedDepth(p1WinState, 2));
    }

    @Test
    void fixedDepthAlphaBetaReturnsLegalMoveAndReducesNodesVsMinimax() {
        BoardEvaluator evaluator = new BoardEvaluator();
        HardAI plainAB = new HardAI(false, evaluator);
        HardAI orderedAB = new HardAI(true, evaluator);
        MediumAI minimaxDepth1 = new MediumAI(1, evaluator);
        MediumAI minimaxDepth2 = new MediumAI(2, evaluator);

        assertThrows(IllegalArgumentException.class, () -> orderedAB.chooseMoveFixedDepth(new BoardState(), 0));
        assertThrows(IllegalArgumentException.class, () -> orderedAB.chooseMoveFixedDepth(new BoardState(), -2));

        // Verify shared node-counting convention at depth 1 (no pruning possible at depth 1):
        // root (1) + legalMoves.size() must match MediumAI(1) identically.
        BoardState midGame = createMidGameState();
        BoardState before = midGame.copy();
        int expectedDepth1Nodes = 1 + RuleEngine.getLegalMoves(midGame).size();

        minimaxDepth1.chooseMove(midGame);
        plainAB.chooseMoveFixedDepth(midGame, 1);
        orderedAB.chooseMoveFixedDepth(midGame, 1);

        assertEquals(expectedDepth1Nodes, minimaxDepth1.getLastNodesSearched());
        assertEquals(expectedDepth1Nodes, plainAB.getLastNodesSearched());
        assertEquals(expectedDepth1Nodes, orderedAB.getLastNodesSearched());

        // Compare plain Minimax vs plain Alpha-Beta vs Alpha-Beta + Move Ordering at depth 2
        Move minimaxMove = minimaxDepth2.chooseMove(midGame);
        int minimaxNodes = minimaxDepth2.getLastNodesSearched();

        Move plainABMove = plainAB.chooseMoveFixedDepth(midGame, 2);
        int plainABNodes = plainAB.getLastNodesSearched();

        Move orderedABMove = orderedAB.chooseMoveFixedDepth(midGame, 2);
        int orderedABNodes = orderedAB.getLastNodesSearched();

        assertNotNull(minimaxMove);
        assertNotNull(plainABMove);
        assertNotNull(orderedABMove);
        assertTrue(RuleEngine.isValidMove(midGame, plainABMove));
        assertTrue(RuleEngine.isValidMove(midGame, orderedABMove));
        assertEquals(2, plainAB.getLastDepthReached());
        assertEquals(2, orderedAB.getLastDepthReached());
        assertSameState(before, midGame);

        assertTrue(plainABNodes < minimaxNodes,
                "Plain Alpha-Beta should search strictly fewer nodes than Minimax ("
                        + plainABNodes + " vs " + minimaxNodes + ")");
        assertTrue(orderedABNodes < minimaxNodes,
                "Ordered Alpha-Beta should search strictly fewer nodes than Minimax ("
                        + orderedABNodes + " vs " + minimaxNodes + ")");
        assertTrue(orderedABNodes <= plainABNodes,
                "Move ordering should not expand more nodes than plain Alpha-Beta ("
                        + orderedABNodes + " vs " + plainABNodes + ")");
    }
}
