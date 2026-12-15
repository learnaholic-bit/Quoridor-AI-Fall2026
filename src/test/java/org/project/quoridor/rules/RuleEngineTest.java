package org.project.quoridor.rules;

import org.junit.jupiter.api.Test;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RuleEngineTest {

    @Test
    void initialPositionHasThreePawnMovesAndAllWallMoves() {
        BoardState state = new BoardState();

        List<Move> pawnMoves = RuleEngine.getLegalPawnMoves(state);
        assertEquals(3, pawnMoves.size());
        assertTrue(pawnMoves.containsAll(List.of(
                Move.pawn(1, 4),
                Move.pawn(0, 3),
                Move.pawn(0, 5)
        )));

        List<Move> wallMoves = RuleEngine.getLegalWallMoves(state);
        assertEquals(8 * 8 * 2, wallMoves.size());
    }

    @Test
    void horizontalAndVerticalWallsBlockAdjacentStepsAlongBothSegments() {
        BoardState state = new BoardState();
        // Horizontal wall at (1, 3) blocks (1,3)<->(2,3) AND (1,4)<->(2,4)
        state.setWall(1, 3, true, true);
        // Vertical wall at (1, 4) blocks (1,4)<->(1,5) AND (2,4)<->(2,5)
        state.setWall(1, 4, false, true);

        state.applyMove(Move.pawn(1, 4)); // P0 -> (1,4)
        state.applyMove(Move.pawn(8, 0)); // P1 -> (8,0), back to P0 turn

        List<Move> moves = RuleEngine.getLegalPawnMoves(state);
        assertTrue(moves.contains(Move.pawn(0, 4)));
        assertTrue(moves.contains(Move.pawn(1, 3)));
        assertFalse(moves.contains(Move.pawn(2, 4))); // blocked by horizontal wall
        assertFalse(moves.contains(Move.pawn(1, 5))); // blocked by vertical wall
    }

    @Test
    void straightJumpOverAdjacentOpponentWhenUnblocked() {
        BoardState state = new BoardState();
        state.applyMove(Move.pawn(4, 4)); // P0
        state.applyMove(Move.pawn(5, 4)); // P1, back to P0 turn

        List<Move> moves = RuleEngine.getLegalPawnMoves(state);
        assertFalse(moves.contains(Move.pawn(5, 4))); // cannot land on opponent
        assertTrue(moves.contains(Move.pawn(6, 4)));  // straight jump over opponent
    }

    @Test
    void diagonalJumpsAllowedWhenStraightJumpBlockedByWall() {
        BoardState state = new BoardState();
        state.applyMove(Move.pawn(4, 4)); // P0
        state.applyMove(Move.pawn(5, 4)); // P1, back to P0 turn
        // Wall behind P1 blocks (5,4)->(6,4)
        state.setWall(5, 4, true, true);

        List<Move> moves = RuleEngine.getLegalPawnMoves(state);
        assertFalse(moves.contains(Move.pawn(6, 4)));
        assertTrue(moves.contains(Move.pawn(5, 3)));
        assertTrue(moves.contains(Move.pawn(5, 5)));
    }

    @Test
    void diagonalJumpsRespectBoardEdgeAndSideWalls() {
        BoardState state = new BoardState();
        state.applyMove(Move.pawn(7, 4)); // P0
        state.applyMove(Move.pawn(8, 4)); // P1 on bottom edge; straight jump off board blocked
        // Side wall blocks (8,4)->(8,5), leaving only (8,4)->(8,3)
        state.setWall(7, 4, false, true);

        List<Move> moves = RuleEngine.getLegalPawnMoves(state);
        assertTrue(moves.contains(Move.pawn(8, 3)));
        assertFalse(moves.contains(Move.pawn(8, 5)));
    }

    @Test
    void overlappingAndCrossingWallsAreRejected() {
        BoardState state = new BoardState();
        state.applyMove(Move.wall(3, 3, true)); // P0 places H(3,3)

        assertFalse(RuleEngine.isValidMove(state, Move.wall(3, 3, true)));  // exact overlap
        assertFalse(RuleEngine.isValidMove(state, Move.wall(3, 2, true)));  // left overlap
        assertFalse(RuleEngine.isValidMove(state, Move.wall(3, 4, true)));  // right overlap
        assertFalse(RuleEngine.isValidMove(state, Move.wall(3, 3, false))); // crossing

        assertTrue(RuleEngine.isValidMove(state, Move.wall(3, 5, true)));   // adjacent non-overlapping
        assertTrue(RuleEngine.isValidMove(state, Move.wall(3, 4, false)));  // non-crossing vertical
    }

    @Test
    void wallThatCompletelyBlocksAnyPlayerPathIsRejected() {
        BoardState state = new BoardState();
        // Build a nearly closed box around Player 0 at (0,4); cols 5..6 on row 1->2 remain open
        state.setWall(0, 2, false, true);
        state.setWall(0, 6, false, true);
        state.setWall(1, 3, true, true);
        assertTrue(PathFinder.hasPathToGoal(state, 0));

        // Placing H(1,5) would seal the last exit
        Move sealingWall = Move.wall(1, 5, true);
        assertFalse(RuleEngine.isValidMove(state, sealingWall));
        assertFalse(RuleEngine.getLegalWallMoves(state).contains(sealingWall));
    }

    @Test
    void noWallMovesWhenPlayerHasZeroWallsRemaining() {
        BoardState state = new BoardState(9, 1);
        state.applyMove(Move.wall(0, 0, true)); // P0 uses its only wall
        state.applyMove(Move.pawn(7, 4));       // P1 moves, back to P0

        assertEquals(0, state.getWallsRemaining(0));
        assertTrue(RuleEngine.getLegalWallMoves(state).isEmpty());
        assertFalse(RuleEngine.isValidMove(state, Move.wall(4, 4, true)));
    }

    @Test
    void noLegalMovesAfterGameOverAndNullMovesInvalid() {
        BoardState state = new BoardState();
        assertFalse(RuleEngine.isValidMove(state, null));

        state.applyMove(Move.pawn(8, 4)); // P0 wins
        assertTrue(state.isGameOver());
        assertTrue(RuleEngine.getLegalMoves(state).isEmpty());
        assertFalse(RuleEngine.isValidMove(state, Move.pawn(7, 4)));
    }

    @Test
    void optimizedLegalWallMovesMatchesBruteForceValidityAcrossClutteredBoards() {
        Random rng = new Random(472L);
        for (int trial = 0; trial < 5; trial++) {
            BoardState state = new BoardState();
            // Place up to 12 random legal walls (plus move pawns) to create T-junctions & near-border corridors
            for (int step = 0; step < 12; step++) {
                List<Move> wallMoves = RuleEngine.getLegalWallMoves(state);
                if (wallMoves.isEmpty()) break;
                state.applyMove(wallMoves.get(rng.nextInt(wallMoves.size())));
                if (!RuleEngine.getLegalPawnMoves(state).isEmpty()) {
                    List<Move> pawnMoves = RuleEngine.getLegalPawnMoves(state);
                    state.applyMove(pawnMoves.get(rng.nextInt(pawnMoves.size())));
                }
            }

            Set<Move> optimized = new HashSet<>(RuleEngine.getLegalWallMoves(state));
            Set<Move> bruteForce = new HashSet<>();
            int wallGrid = state.getWallGridSize();
            for (int r = 0; r < wallGrid; r++) {
                for (int c = 0; c < wallGrid; c++) {
                    Move h = Move.wall(r, c, true);
                    if (RuleEngine.isValidMove(state, h)) bruteForce.add(h);
                    Move v = Move.wall(r, c, false);
                    if (RuleEngine.isValidMove(state, v)) bruteForce.add(v);
                }
            }
            assertEquals(bruteForce, optimized, "Mismatch on trial " + trial);
        }
    }
}
