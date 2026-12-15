package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;

public class MediumAI implements Player {
    private final int fixedDepth;
    private final BoardEvaluator evaluator;
    private int lastNodesSearched;

    public MediumAI(int fixedDepth, BoardEvaluator evaluator) {
        this.fixedDepth = fixedDepth; // Must be >= 3 per project requirements
        this.evaluator = evaluator;
    }

    @Override
    public Move chooseMove(BoardState state) {
        // NODE COUNTING CONVENTION (must match HardAI.chooseMoveFixedDepth for fair pruning comparison):
        // Set lastNodesSearched = 1 for the root node, then increment lastNodesSearched++ at the
        // very start of minimax() (before the base-case check) so every internal and leaf node is counted once.
        // TODO: Iterate over legal moves on a working copy of state, run minimax() to fixedDepth - 1, and return best move
        return null;
    }

    private double minimax(BoardState state, int depth, boolean maximizing, int aiPlayerId) {
        // TODO: Increment lastNodesSearched++ here (before checking depth == 0 or state.isGameOver())
        // TODO: Base case: if depth == 0 or state.isGameOver(), return evaluator.evaluate(state, aiPlayerId)
        // TODO: Recursively evaluate child moves using applyMove() and undoMove(move, prevPawnPos), returning max or min score
        return 0.0;
    }

    public int getLastNodesSearched() { return lastNodesSearched; }
}