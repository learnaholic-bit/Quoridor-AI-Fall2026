package org.project.quoridor.ai;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@Disabled("TODO (Role 3): Implement these tests and remove @Disabled once EasyAI, BoardEvaluator, and MediumAI are complete")
class EasyMediumAITest {

    @Test
    void easyRandomReturnsLegalMoveWithoutMutatingState() {
        // TODO: Call EasyAI(false).chooseMove(state) on a fresh BoardState
        // TODO: Verify returned move is non-null, passes RuleEngine.isValidMove(), and caller state is unchanged
    }

    @Test
    void easyGreedyReducesShortestPathOnOpenBoard() {
        // TODO: Measure PathFinder.shortestPathLength(state, 0) before the move
        // TODO: Call EasyAI(true).chooseMove(state) and verify it picks a legal pawn move reducing path length by 1
    }

    @Test
    void boardEvaluatorScoresWinLossAndProgressCorrectly() {
        // TODO: Verify terminal win returns a large positive score and terminal loss returns a large negative score
        // TODO: Verify a state where Player 0 is closer to goal scores higher than the symmetric starting state
        // TODO: Verify extra walls / mobility features behave in the intended direction
    }

    @Test
    void boardEvaluatorWeightChangeFlipsDecision() {
        // TODO: Build a concrete mid-game board position (also used in Report Section 3.4)
        // TODO: Show that changing one feature weight (e.g., pathWeight vs wallWeight) changes the chosen move
    }

    @Test
    void mediumAIReturnsLegalMoveCountsNodesAndDoesNotMutateState() {
        // TODO: Run MediumAI(2, evaluator).chooseMove(state) for a fast test (use depth >= 3 in gameplay/experiments)
        // TODO: Verify move is legal, getLastNodesSearched() > 0, and caller state is unchanged
    }

    @Test
    void mediumAITakesImmediateWinningMove() {
        // TODO: Place Player 0 one step from goal row 8 and verify MediumAI chooses Move.pawn(8, col)
    }
}
