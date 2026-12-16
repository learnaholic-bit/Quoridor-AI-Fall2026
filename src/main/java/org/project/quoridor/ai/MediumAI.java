package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.RuleEngine;

import java.util.List;
import java.util.Objects;

/**
 * Medium AI player using fixed-depth Minimax without Alpha-Beta pruning.
 *
 * <p>Gameplay and benchmark experiments use {@code fixedDepth >= 3} per the project
 * specification; smaller positive depths ({@code 1} or {@code 2}) are permitted for fast
 * unit testing.
 */
public class MediumAI implements Player {
    private final int fixedDepth;
    private final BoardEvaluator evaluator;
    private int lastNodesSearched;

    /**
     * Creates a MediumAI player.
     *
     * @param fixedDepth search depth in plies (must be {@code >= 1}; {@code >= 3} for gameplay/experiments)
     * @param evaluator  heuristic evaluator used at leaf and terminal nodes
     */
    public MediumAI(int fixedDepth, BoardEvaluator evaluator) {
        if (fixedDepth < 1) {
            throw new IllegalArgumentException("fixedDepth must be >= 1");
        }
        this.fixedDepth = fixedDepth;
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator must not be null");
    }

    public int getFixedDepth() {
        return fixedDepth;
    }

    @Override
    public Move chooseMove(BoardState state) {
        if (state == null || state.isGameOver()) {
            lastNodesSearched = 0;
            return null;
        }

        // Work on a copy so the caller's BoardState is never mutated.
        BoardState work = state.copy();
        int aiPlayerId = work.getCurrentPlayer();
        List<Move> legalMoves = RuleEngine.getLegalMoves(work);
        if (legalMoves.isEmpty()) {
            lastNodesSearched = 0;
            return null;
        }

        // NODE COUNTING CONVENTION (matches HardAI.chooseMoveFixedDepth):
        // Root node = 1, then increment at the very start of minimax() before base-case checks.
        lastNodesSearched = 1;
        Move bestMove = legalMoves.get(0);
        double bestScore = Double.NEGATIVE_INFINITY;
        Position prevPawnPos = work.getPawnPosition(aiPlayerId);

        for (Move move : legalMoves) {
            work.applyMove(move);
            double score = minimax(work, fixedDepth - 1, false, aiPlayerId);
            work.undoMove(move, prevPawnPos);

            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
            }
        }

        return bestMove;
    }

    private double minimax(BoardState state, int depth, boolean maximizing, int aiPlayerId) {
        lastNodesSearched++;

        if (depth == 0 || state.isGameOver()) {
            return evaluateNode(state, depth, aiPlayerId);
        }

        List<Move> legalMoves = RuleEngine.getLegalMoves(state);
        if (legalMoves.isEmpty()) {
            return evaluateNode(state, depth, aiPlayerId);
        }

        Position prevPawnPos = state.getPawnPosition(state.getCurrentPlayer());
        double bestScore = maximizing ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;

        for (Move move : legalMoves) {
            state.applyMove(move);
            double score = minimax(state, depth - 1, !maximizing, aiPlayerId);
            state.undoMove(move, prevPawnPos);

            if (maximizing) {
                if (score > bestScore) {
                    bestScore = score;
                }
            } else {
                if (score < bestScore) {
                    bestScore = score;
                }
            }
        }

        return bestScore;
    }

    private double evaluateNode(BoardState state, int depth, int aiPlayerId) {
        double score = evaluator.evaluate(state, aiPlayerId);
        if (state.isGameOver()) {
            // Prefer faster wins and slower losses when multiple lines reach a terminal state.
            return state.getWinner() == aiPlayerId ? score + depth : score - depth;
        }
        return score;
    }

    public int getLastNodesSearched() {
        return lastNodesSearched;
    }
}
