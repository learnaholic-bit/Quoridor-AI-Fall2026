package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.RuleEngine;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Hard AI player using Minimax with Alpha-Beta pruning, Iterative Deepening,
 * and optional domain-specific Move Ordering.
 *
 * <p>In timed gameplay ({@link #chooseMove(BoardState)}), Iterative Deepening searches
 * depths {@code 1, 2, 3, ...} within {@link #TIME_LIMIT_MS} (safely under the 2000ms cap)
 * and only adopts a deeper depth's result when that depth completes without timing out.
 *
 * <p>In fixed-depth benchmark mode ({@link #chooseMoveFixedDepth(BoardState, int)}),
 * Alpha-Beta searches the exact same move set to a fixed depth with no timer and the
 * exact same node-counting convention as {@link MediumAI} for fair pruning comparisons.
 */
public class HardAI implements Player {
    public static final long TIME_LIMIT_MS = 1900; // Buffer under the 2000ms hard cap
    private static final int MAX_ITERATIVE_DEPTH = 32;
    private static final long NO_TIME_LIMIT = -1L;
    private static final int TIME_CHECK_INTERVAL = 64; // Check wall clock every 64 nodes

    private final boolean useMoveOrdering;
    private final BoardEvaluator evaluator;
    private final long timeLimitMs;
    private int lastNodesSearched;
    private int lastDepthReached;

    // Transient search state reset on every move search.
    private boolean timeExpired;
    private int timeCheckCounter;
    private final Move[] killerMoves = new Move[MAX_ITERATIVE_DEPTH + 1];

    /**
     * Creates a HardAI with the default 1900ms time limit.
     *
     * @param useMoveOrdering whether to apply heuristic move ordering before Alpha-Beta search
     * @param evaluator       heuristic evaluator used at leaf and terminal nodes
     */
    public HardAI(boolean useMoveOrdering, BoardEvaluator evaluator) {
        this(useMoveOrdering, evaluator, TIME_LIMIT_MS);
    }

    /**
     * Creates a HardAI with a configurable time limit (useful for experiments or tests).
     *
     * @param useMoveOrdering whether to apply heuristic move ordering before Alpha-Beta search
     * @param evaluator       heuristic evaluator used at leaf and terminal nodes
     * @param timeLimitMs     maximum search time in milliseconds (must be {@code > 0})
     */
    public HardAI(boolean useMoveOrdering, BoardEvaluator evaluator, long timeLimitMs) {
        if (timeLimitMs <= 0) {
            throw new IllegalArgumentException("timeLimitMs must be > 0");
        }
        this.useMoveOrdering = useMoveOrdering;
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator must not be null");
        this.timeLimitMs = timeLimitMs;
    }

    @Override
    public Move chooseMove(BoardState state) {
        if (state == null || state.isGameOver()) {
            lastNodesSearched = 0;
            lastDepthReached = 0;
            return null;
        }

        long startTime = System.currentTimeMillis();
        long deadline = startTime + timeLimitMs;

        // Work on a copy so caller state is never mutated.
        BoardState work = state.copy();
        int aiPlayerId = work.getCurrentPlayer();
        List<Move> rootMoves = RuleEngine.getLegalMoves(work);
        if (rootMoves.isEmpty()) {
            lastNodesSearched = 0;
            lastDepthReached = 0;
            return null;
        }

        // Safe legal fallback ensures we always return a valid move even under heavy CPU load.
        Move bestMove = rootMoves.get(0);
        if (rootMoves.size() == 1) {
            lastNodesSearched = 1;
            lastDepthReached = 1;
            return bestMove;
        }

        lastNodesSearched = 0;
        lastDepthReached = 0;
        timeCheckCounter = 0;
        Move pvMove = null;
        Position prevPawnPos = work.getPawnPosition(aiPlayerId);

        for (int depth = 1; depth <= MAX_ITERATIVE_DEPTH; depth++) {
            if (depth > 1 && System.currentTimeMillis() >= deadline) {
                break;
            }

            // Reset killer moves per iteration so entries keyed by remaining depth do not leak across MAX/MIN parity.
            Arrays.fill(killerMoves, null);
            timeExpired = false;
            List<Move> orderedMoves = useMoveOrdering
                    ? MoveOrderer.orderMoves(work, rootMoves, pvMove, true)
                    : rootMoves;

            // Count the root node for this depth iteration.
            lastNodesSearched++;
            Move depthBestMove = null;
            double depthBestScore = Double.NEGATIVE_INFINITY;
            double alpha = Double.NEGATIVE_INFINITY;
            double beta = Double.POSITIVE_INFINITY;
            long searchDeadline = (depth == 1) ? NO_TIME_LIMIT : deadline;

            for (Move move : orderedMoves) {
                if (searchDeadline != NO_TIME_LIMIT && System.currentTimeMillis() >= searchDeadline) {
                    timeExpired = true;
                    break;
                }

                work.applyMove(move);
                double score = alphaBeta(work, depth - 1, alpha, beta, false, aiPlayerId, searchDeadline);
                work.undoMove(move, prevPawnPos);

                if (timeExpired) {
                    break;
                }

                if (depthBestMove == null || score > depthBestScore) {
                    depthBestScore = score;
                    depthBestMove = move;
                }
                if (score > alpha) {
                    alpha = score;
                }
            }

            // Only accept results from depths that finished completely without timing out.
            if (!timeExpired && depthBestMove != null) {
                bestMove = depthBestMove;
                pvMove = depthBestMove;
                lastDepthReached = depth;

                // Stop early if we already have an immediate 1-move victory.
                if (isImmediateWin(work, bestMove, aiPlayerId)) {
                    break;
                }
            } else {
                break;
            }
        }

        return bestMove;
    }

    /**
     * Runs Alpha-Beta (with or without move ordering) to an exact fixed depth with no timer.
     *
     * <p>Sets {@code lastNodesSearched = 1} for the root node and calls
     * {@link #alphaBeta(BoardState, int, double, double, boolean, int, long)} with
     * {@code depth - 1} and no time limit, matching {@link MediumAI}'s node-counting
     * convention on the exact same candidate move set.
     *
     * @param state current board state (not mutated)
     * @param depth fixed search depth in plies (must be {@code >= 1})
     * @return chosen legal move, or {@code null} if {@code state} is null or game over
     */
    public Move chooseMoveFixedDepth(BoardState state, int depth) {
        if (depth < 1) {
            throw new IllegalArgumentException("depth must be >= 1");
        }
        if (state == null || state.isGameOver()) {
            lastNodesSearched = 0;
            lastDepthReached = 0;
            return null;
        }

        BoardState work = state.copy();
        int aiPlayerId = work.getCurrentPlayer();
        List<Move> rootMoves = RuleEngine.getLegalMoves(work);
        if (rootMoves.isEmpty()) {
            lastNodesSearched = 0;
            lastDepthReached = 0;
            return null;
        }

        Arrays.fill(killerMoves, null);
        List<Move> orderedMoves = useMoveOrdering
                ? MoveOrderer.orderMoves(work, rootMoves, null, true)
                : rootMoves;

        // Shared node-counting convention: root = 1, then increment at start of alphaBeta().
        lastNodesSearched = 1;
        lastDepthReached = depth;
        timeExpired = false;

        Move bestMove = orderedMoves.get(0);
        double bestScore = Double.NEGATIVE_INFINITY;
        double alpha = Double.NEGATIVE_INFINITY;
        double beta = Double.POSITIVE_INFINITY;
        Position prevPawnPos = work.getPawnPosition(aiPlayerId);

        for (Move move : orderedMoves) {
            work.applyMove(move);
            double score = alphaBeta(work, depth - 1, alpha, beta, false, aiPlayerId, NO_TIME_LIMIT);
            work.undoMove(move, prevPawnPos);

            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
            }
            if (score > alpha) {
                alpha = score;
            }
        }

        return bestMove;
    }

    private double alphaBeta(BoardState state, int depth, double alpha, double beta,
                             boolean maximizing, int aiPlayerId, long deadline) {
        if (deadline != NO_TIME_LIMIT
                && (++timeCheckCounter % TIME_CHECK_INTERVAL) == 0
                && System.currentTimeMillis() >= deadline) {
            timeExpired = true;
            return 0.0;
        }

        // NODE COUNTING CONVENTION (must match MediumAI):
        // Increment right here before depth == 0 / isGameOver() so both internal
        // and leaf nodes are counted identically across Minimax and Alpha-Beta.
        lastNodesSearched++;

        if (depth == 0 || state.isGameOver()) {
            return evaluator.evaluate(state, aiPlayerId, depth);
        }

        List<Move> legalMoves = RuleEngine.getLegalMoves(state);
        if (legalMoves.isEmpty()) {
            return evaluator.evaluate(state, aiPlayerId, depth);
        }

        if (useMoveOrdering) {
            Move killer = (depth < killerMoves.length) ? killerMoves[depth] : null;
            // Use full BFS-guided wall-cut ordering at depth >= 2; use fast O(1) geometric ordering at depth == 1
            // so we avoid running 2 extra BFS calls right above leaves where cutoffs happen after 1-2 moves.
            legalMoves = MoveOrderer.orderMoves(state, legalMoves, killer, depth >= 2);
        }

        Position prevPawnPos = state.getPawnPosition(state.getCurrentPlayer());

        if (maximizing) {
            double bestScore = Double.NEGATIVE_INFINITY;
            for (Move move : legalMoves) {
                state.applyMove(move);
                double score = alphaBeta(state, depth - 1, alpha, beta, false, aiPlayerId, deadline);
                state.undoMove(move, prevPawnPos);

                if (timeExpired) {
                    return 0.0;
                }
                if (score > bestScore) {
                    bestScore = score;
                }
                if (bestScore > alpha) {
                    alpha = bestScore;
                }
                if (beta <= alpha) {
                    if (useMoveOrdering && depth < killerMoves.length) {
                        killerMoves[depth] = move;
                    }
                    break; // Beta cutoff
                }
            }
            return bestScore;
        } else {
            double bestScore = Double.POSITIVE_INFINITY;
            for (Move move : legalMoves) {
                state.applyMove(move);
                double score = alphaBeta(state, depth - 1, alpha, beta, true, aiPlayerId, deadline);
                state.undoMove(move, prevPawnPos);

                if (timeExpired) {
                    return 0.0;
                }
                if (score < bestScore) {
                    bestScore = score;
                }
                if (bestScore < beta) {
                    beta = bestScore;
                }
                if (beta <= alpha) {
                    if (useMoveOrdering && depth < killerMoves.length) {
                        killerMoves[depth] = move;
                    }
                    break; // Alpha cutoff
                }
            }
            return bestScore;
        }
    }

    private boolean isImmediateWin(BoardState state, Move move, int playerId) {
        return move.type() == Move.Type.PAWN && move.target().row() == state.getGoalRow(playerId);
    }

    public boolean isUseMoveOrdering() { return useMoveOrdering; }
    public long getTimeLimitMs() { return timeLimitMs; }
    public int getLastNodesSearched() { return lastNodesSearched; }
    public int getLastDepthReached() { return lastDepthReached; }
}
