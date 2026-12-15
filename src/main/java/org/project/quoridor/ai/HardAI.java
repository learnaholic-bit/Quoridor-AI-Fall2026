package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;
import java.util.List;

public class HardAI implements Player {
    private static final long TIME_LIMIT_MS = 1900; // Buffer under the 2000ms hard cap

    private final boolean useMoveOrdering;
    private final BoardEvaluator evaluator;
    private int lastNodesSearched;
    private int lastDepthReached;

    public HardAI(boolean useMoveOrdering, BoardEvaluator evaluator) {
        this.useMoveOrdering = useMoveOrdering;
        this.evaluator = evaluator;
    }

    @Override
    public Move chooseMove(BoardState state) {
        // TODO: Record startTime = System.currentTimeMillis() and clone state
        // TODO: Run Iterative Deepening loop (depth = 1, 2, 3, ...) until time limit approaches
        // TODO: Only update bestMove when a depth completes fully without timing out; record lastDepthReached
        return null;
    }

    private double alphaBeta(BoardState state, int depth, double alpha, double beta,
                             boolean maximizing, int aiPlayerId, long startTime) {
        // TODO: Periodically check if (System.currentTimeMillis() - startTime >= TIME_LIMIT_MS) and abort search
        // NODE COUNTING CONVENTION (must match MediumAI):
        // Increment lastNodesSearched++ right here (before the depth == 0 / isGameOver() base-case check)
        // so both internal and leaf nodes are counted identically across Minimax and Alpha-Beta.
        // TODO: If depth == 0 or state.isGameOver(), return evaluator.evaluate(state, aiPlayerId)
        // TODO: Generate legal moves and sort via orderMoves() if useMoveOrdering is true
        // TODO: Execute alpha-beta search with applyMove()/undoMove(move, prevPawnPos) and prune when beta <= alpha
        return 0.0;
    }

    private List<Move> orderMoves(BoardState state, List<Move> moves) {
        // TODO: Order moves to improve alpha-beta cutoffs.
        // Points to consider (optional ideas, choose/adjust what works best):
        //  - Try the best move from the previous Iterative Deepening depth (PV move) first
        //  - Rank pawn moves that shorten our path to the goal ahead of sideways/backward steps
        //  - Rank walls near either pawn or along the opponent's shortest path ahead of distant walls
        return moves;
    }

    // Runs Alpha-Beta (with or without move ordering) to an exact depth instead of the 2s timer for comparing
    // average nodes searched at the same depth against MediumAI.
    // Set lastNodesSearched = 1 for the root node and call alphaBeta(..., depth - 1, ...) with no time abort
    // so node counts match MediumAI's convention on the exact same tree depth.
    public Move chooseMoveFixedDepth(BoardState state, int depth){
        return null;
    }

    public int getLastNodesSearched() { return lastNodesSearched; }
    public int getLastDepthReached() { return lastDepthReached; }
}