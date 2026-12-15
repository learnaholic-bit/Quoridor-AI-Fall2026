package org.project.quoridor.ai;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@Disabled("TODO (Role 4): Implement these tests and remove @Disabled once HardAI (and BoardEvaluator) are complete")
class HardAITest {

    @Test
    void hardAIReturnsLegalMoveWithinTimeLimitAndDoesNotMutateState() {
        // TODO: Time HardAI(true, evaluator).chooseMove(state) on a fresh/mid-game BoardState
        // TODO: Verify returned move is legal, elapsed time stays within the 2000ms cap,
        //       getLastDepthReached() >= 1, getLastNodesSearched() > 0, and caller state is unchanged
    }

    @Test
    void hardAITakesImmediateWinningMove() {
        // TODO: Place Player 0 one step from goal row 8 and verify HardAI immediately selects the winning move
    }

    @Test
    void fixedDepthAlphaBetaReturnsLegalMoveAndReducesNodesVsMinimax() {
        // TODO: Compare HardAI(false, evaluator).chooseMoveFixedDepth(state, 2) and HardAI(true, evaluator)
        //       against MediumAI(2, evaluator) on the same board position
        // TODO: Verify moves are legal and Alpha-Beta searches <= the nodes of plain Minimax
    }
}
