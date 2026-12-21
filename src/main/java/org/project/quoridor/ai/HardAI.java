package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.PathFinder;
import org.project.quoridor.rules.RuleEngine;

import java.util.ArrayList;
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
    private static final int TIME_CHECK_MASK = 63; // Check wall clock every 64 nodes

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
        Arrays.fill(killerMoves, null);
        Move pvMove = null;
        Position prevPawnPos = work.getPawnPosition(aiPlayerId);

        for (int depth = 1; depth <= MAX_ITERATIVE_DEPTH; depth++) {
            if (depth > 1 && System.currentTimeMillis() >= deadline) {
                break;
            }

            timeExpired = false;
            List<Move> orderedMoves = useMoveOrdering
                    ? orderMoves(work, rootMoves, pvMove, true)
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
                ? orderMoves(work, rootMoves, null, true)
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
                && (++timeCheckCounter & TIME_CHECK_MASK) == 0
                && System.currentTimeMillis() >= deadline) {
            timeExpired = true;
            return 0.0;
        }

        // NODE COUNTING CONVENTION (must match MediumAI):
        // Increment right here before depth == 0 / isGameOver() so both internal
        // and leaf nodes are counted identically across Minimax and Alpha-Beta.
        lastNodesSearched++;

        if (depth == 0 || state.isGameOver()) {
            return evaluateNode(state, depth, aiPlayerId);
        }

        List<Move> legalMoves = RuleEngine.getLegalMoves(state);
        if (legalMoves.isEmpty()) {
            return evaluateNode(state, depth, aiPlayerId);
        }

        if (useMoveOrdering) {
            Move killer = (depth < killerMoves.length) ? killerMoves[depth] : null;
            // Use full BFS-guided wall-cut ordering at depth >= 2; use fast O(1) geometric ordering at depth == 1
            // so we avoid running 2 extra BFS calls right above leaves where cutoffs happen after 1-2 moves.
            legalMoves = orderMoves(state, legalMoves, killer, depth >= 2);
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

    /**
     * Evaluates a leaf or terminal node from {@code aiPlayerId}'s perspective.
     * Matches {@link MediumAI}'s depth-aware terminal scoring so faster wins
     * and slower losses are always preferred.
     */
    private double evaluateNode(BoardState state, int depth, int aiPlayerId) {
        double score = evaluator.evaluate(state, aiPlayerId);
        if (state.isGameOver()) {
            return state.getWinner() == aiPlayerId ? score + depth : score - depth;
        }
        return score;
    }

    private boolean isImmediateWin(BoardState state, Move move, int playerId) {
        return move.type() == Move.Type.PAWN && move.target().row() == state.getGoalRow(playerId);
    }

    private List<Move> orderMoves(BoardState state, List<Move> moves) {
        return orderMoves(state, moves, null, true);
    }

    /**
     * Orders legal moves heuristically without removing any candidate moves,
     * placing the strongest moves for the current mover first to maximize
     * Alpha-Beta cutoffs at both MAX and MIN nodes.
     *
     * <p>Priority tiers:
     * <ol>
     *   <li>Principal-variation (PV) or killer move from this ply.</li>
     *   <li>Immediate winning pawn moves, forward jumps, and steps along the mover's shortest path.</li>
     *   <li>Walls that cut the opponent's shortest path (especially close to and ahead of the opponent)
     *       without blocking the mover's own shortest path.</li>
     *   <li>Sideways pawn moves and walls near either pawn or extending existing walls.</li>
     *   <li>Backward pawn moves and distant walls far from both pawns.</li>
     * </ol>
     */
    private List<Move> orderMoves(BoardState state, List<Move> moves, Move priorityMove, boolean usePathAnalysis) {
        int count = moves.size();
        if (count <= 1) {
            return moves;
        }

        int moverId = state.getCurrentPlayer();
        int oppId = state.getNextPlayer(moverId);
        Position myPos = state.getPawnPosition(moverId);
        Position oppPos = state.getPawnPosition(oppId);
        int myGoalRow = state.getGoalRow(moverId);
        int oppGoalRow = state.getGoalRow(oppId);
        int centerCol = state.getBoardSize() / 2;
        int wallGrid = state.getWallGridSize();

        Position nextOnMyPath = null;
        boolean[][] cutsOppH = null;
        boolean[][] cutsOppV = null;
        boolean[][] cutsMeH = null;
        boolean[][] cutsMeV = null;

        if (usePathAnalysis) {
            // Compute shortest paths once per node and pre-mark cut walls in O(pathLength)
            // so checking whether any of ~128 candidate walls cuts a path is O(1).
            List<Position> myPath = PathFinder.findShortestPath(state, moverId);
            if (myPath.size() >= 2) {
                nextOnMyPath = myPath.get(1);
            }
            if (state.getWallsRemaining(moverId) > 0) {
                List<Position> oppPath = PathFinder.findShortestPath(state, oppId);
                cutsOppH = new boolean[wallGrid][wallGrid];
                cutsOppV = new boolean[wallGrid][wallGrid];
                markPathCuttingWalls(oppPath, wallGrid, cutsOppH, cutsOppV);

                cutsMeH = new boolean[wallGrid][wallGrid];
                cutsMeV = new boolean[wallGrid][wallGrid];
                markPathCuttingWalls(myPath, wallGrid, cutsMeH, cutsMeV);
            }
        }

        // Pack (invertedPriority << 16) | originalIndex into a primitive long[] to sort
        // descending by priority with zero object allocation and stable tie preservation.
        long[] sortKeys = new long[count];
        for (int i = 0; i < count; i++) {
            Move move = moves.get(i);
            int priority = scoreMoveForOrdering(
                    state, move, priorityMove, myPos, oppPos, myGoalRow, oppGoalRow,
                    centerCol, nextOnMyPath, cutsOppH, cutsOppV, cutsMeH, cutsMeV, usePathAnalysis
            );
            long inverted = 2_000_000L - priority;
            sortKeys[i] = (inverted << 16) | (i & 0xFFFFL);
        }

        Arrays.sort(sortKeys);

        List<Move> ordered = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ordered.add(moves.get((int) (sortKeys[i] & 0xFFFFL)));
        }
        return ordered;
    }

    private static void markPathCuttingWalls(List<Position> path, int wallGrid,
                                             boolean[][] horizCuts, boolean[][] vertCuts) {
        for (int i = 0; i < path.size() - 1; i++) {
            Position a = path.get(i);
            Position b = path.get(i + 1);
            if (a.col() == b.col()) {
                int topRow = Math.min(a.row(), b.row());
                int col = a.col();
                if (topRow >= 0 && topRow < wallGrid) {
                    if (col < wallGrid) {
                        horizCuts[topRow][col] = true;
                    }
                    if (col - 1 >= 0) {
                        horizCuts[topRow][col - 1] = true;
                    }
                }
            } else if (a.row() == b.row()) {
                int leftCol = Math.min(a.col(), b.col());
                int row = a.row();
                if (leftCol >= 0 && leftCol < wallGrid) {
                    if (row < wallGrid) {
                        vertCuts[row][leftCol] = true;
                    }
                    if (row - 1 >= 0) {
                        vertCuts[row - 1][leftCol] = true;
                    }
                }
            }
        }
    }

    private int scoreMoveForOrdering(BoardState state, Move move, Move priorityMove,
                                     Position myPos, Position oppPos,
                                     int myGoalRow, int oppGoalRow, int centerCol,
                                     Position nextOnMyPath,
                                     boolean[][] cutsOppH, boolean[][] cutsOppV,
                                     boolean[][] cutsMeH, boolean[][] cutsMeV,
                                     boolean usePathAnalysis) {
        if (priorityMove != null && priorityMove.equals(move)) {
            return 1_000_000;
        }

        if (move.type() == Move.Type.PAWN) {
            Position target = move.target();
            if (target.row() == myGoalRow) {
                return 900_000;
            }
            int rowProgress = Math.abs(myPos.row() - myGoalRow) - Math.abs(target.row() - myGoalRow);
            int centerBonus = -500 * Math.abs(target.col() - centerCol);

            if (rowProgress >= 2) {
                return 550_000 + centerBonus; // Forward jump over opponent
            }
            if (nextOnMyPath != null && target.equals(nextOnMyPath)) {
                return 500_000 + centerBonus; // Exact next step on shortest path
            }
            if (rowProgress == 1) {
                return 420_000 + centerBonus; // Forward step
            }
            if (rowProgress == 0) {
                return 200_000 + centerBonus; // Sideways step
            }
            return 80_000 + centerBonus; // Backward step
        }

        // Wall move scoring
        int r = move.target().row();
        int c = move.target().col();
        boolean horiz = move.isHorizontal();

        // Distance from wall center (r + 0.5, c + 0.5) to each pawn (scaled x2 to stay integer).
        int distToOpp2 = Math.abs(2 * oppPos.row() - (2 * r + 1))
                + Math.abs(2 * oppPos.col() - (2 * c + 1));
        int distToMe2 = Math.abs(2 * myPos.row() - (2 * r + 1))
                + Math.abs(2 * myPos.col() - (2 * c + 1));
        boolean inFrontOfOpp = isWallInFrontOfPawn(r, oppPos.row(), oppGoalRow);

        if (usePathAnalysis && cutsOppH != null) {
            boolean cutsOpp = horiz ? cutsOppH[r][c] : cutsOppV[r][c];
            boolean cutsMe = horiz ? cutsMeH[r][c] : cutsMeV[r][c];
            boolean adjacentToExisting = hasAdjacentWall(state, r, c);
            int structureBonus = (adjacentToExisting ? 12_000 : 0) + (inFrontOfOpp ? 18_000 : 0);

            if (cutsOpp && !cutsMe) {
                return 380_000 - 4_000 * distToOpp2 + structureBonus;
            }
            if (cutsOpp) {
                return 170_000 - 4_000 * distToOpp2 + structureBonus;
            }
            if (!cutsMe && distToOpp2 <= 4) {
                return 150_000 - 6_000 * distToOpp2 + structureBonus;
            }
            if (!cutsMe && distToMe2 <= 4) {
                return 70_000 - 4_000 * distToMe2 + (adjacentToExisting ? 8_000 : 0);
            }
            int minDist2 = Math.min(distToOpp2, distToMe2);
            return -5_000 * minDist2 + (adjacentToExisting ? 5_000 : 0) - (cutsMe ? 40_000 : 0);
        }

        // Fast O(1) geometric wall ordering at depth == 1 (just above leaves)
        int bonus = inFrontOfOpp ? 25_000 : 0;
        if (horiz && inFrontOfOpp && Math.abs(oppPos.col() - c) <= 1) {
            return 340_000 - 4_000 * distToOpp2; // Horizontal block directly in front of opponent
        }
        if (distToOpp2 <= 4) {
            return 160_000 - 6_000 * distToOpp2 + bonus;
        }
        return -5_000 * Math.min(distToOpp2, distToMe2) + bonus;
    }

    private boolean isWallInFrontOfPawn(int wallRow, int pawnRow, int goalRow) {
        if (goalRow > pawnRow) {
            return wallRow >= pawnRow && wallRow <= pawnRow + 1;
        } else {
            return wallRow <= pawnRow - 1 && wallRow >= pawnRow - 2;
        }
    }

    private boolean hasAdjacentWall(BoardState state, int r, int c) {
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) {
                    continue;
                }
                if (state.hasHorizontalWall(r + dr, c + dc) || state.hasVerticalWall(r + dr, c + dc)) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isUseMoveOrdering() { return useMoveOrdering; }
    public long getTimeLimitMs() { return timeLimitMs; }
    public int getLastNodesSearched() { return lastNodesSearched; }
    public int getLastDepthReached() { return lastDepthReached; }
}
