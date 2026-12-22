package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.PathFinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Heuristic move ordering used by {@link HardAI} to improve Alpha-Beta cutoffs
 * without removing any legal candidate moves.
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
final class MoveOrderer {

    private record ScoredMove(Move move, int priority) {}

    private record OrderingContext(
            Move priorityMove,
            Position myPos,
            Position oppPos,
            int myGoalRow,
            int oppGoalRow,
            int centerCol,
            Position nextOnMyPath,
            List<Position> myPath,
            List<Position> oppPath,
            boolean usePathAnalysis
    ) {}

    private MoveOrderer() {}

    static List<Move> orderMoves(BoardState state, List<Move> moves, Move priorityMove, boolean usePathAnalysis) {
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

        List<Position> myPath = null;
        List<Position> oppPath = null;
        Position nextOnMyPath = null;

        if (usePathAnalysis) {
            myPath = PathFinder.findShortestPath(state, moverId);
            if (myPath.size() >= 2) {
                nextOnMyPath = myPath.get(1);
            }
            if (state.getWallsRemaining(moverId) > 0) {
                oppPath = PathFinder.findShortestPath(state, oppId);
            }
        }

        OrderingContext ctx = new OrderingContext(
                priorityMove, myPos, oppPos, myGoalRow, oppGoalRow,
                centerCol, nextOnMyPath, myPath, oppPath, usePathAnalysis
        );

        List<ScoredMove> scored = new ArrayList<>(count);
        for (Move move : moves) {
            scored.add(new ScoredMove(move, scoreMoveForOrdering(state, move, ctx)));
        }
        // TimSort is stable, preserving the original legal-move order on priority ties.
        scored.sort(Comparator.comparingInt(ScoredMove::priority).reversed());

        List<Move> ordered = new ArrayList<>(count);
        for (ScoredMove entry : scored) {
            ordered.add(entry.move());
        }
        return ordered;
    }

    private static int scoreMoveForOrdering(BoardState state, Move move, OrderingContext ctx) {
        if (ctx.priorityMove() != null && ctx.priorityMove().equals(move)) {
            return 1_000_000;
        }
        if (move.type() == Move.Type.PAWN) {
            return scorePawnMove(move, ctx);
        }
        return scoreWallMove(state, move, ctx);
    }

    private static int scorePawnMove(Move move, OrderingContext ctx) {
        Position target = move.target();
        if (target.row() == ctx.myGoalRow()) {
            return 900_000;
        }
        int rowProgress = Math.abs(ctx.myPos().row() - ctx.myGoalRow())
                - Math.abs(target.row() - ctx.myGoalRow());
        int centerBonus = -500 * Math.abs(target.col() - ctx.centerCol());

        if (rowProgress >= 2) {
            return 550_000 + centerBonus; // Forward jump over opponent
        }
        if (ctx.nextOnMyPath() != null && target.equals(ctx.nextOnMyPath())) {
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

    private static int scoreWallMove(BoardState state, Move move, OrderingContext ctx) {
        Position wallPos = move.target();
        boolean horiz = move.isHorizontal();

        int distToOpp2 = scaledDistanceToWall(ctx.oppPos(), wallPos);
        int distToMe2 = scaledDistanceToWall(ctx.myPos(), wallPos);
        boolean inFrontOfOpp = isWallInFrontOfPawn(wallPos, ctx.oppPos(), ctx.oppGoalRow());

        if (ctx.usePathAnalysis() && ctx.oppPath() != null) {
            boolean cutsOpp = PathFinder.doesWallCutPath(ctx.oppPath(), move);
            boolean cutsMe = PathFinder.doesWallCutPath(ctx.myPath(), move);
            boolean adjacentToExisting = hasAdjacentWall(state, wallPos);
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
        if (horiz && inFrontOfOpp && Math.abs(ctx.oppPos().col() - wallPos.col()) <= 1) {
            return 340_000 - 4_000 * distToOpp2; // Horizontal block directly in front of opponent
        }
        if (distToOpp2 <= 4) {
            return 160_000 - 6_000 * distToOpp2 + bonus;
        }
        return -5_000 * Math.min(distToOpp2, distToMe2) + bonus;
    }

    /**
     * Manhattan distance from a pawn to a wall's center {@code (row + 0.5, col + 0.5)},
     * scaled by 2 to keep arithmetic exact using integers instead of floating point.
     */
    private static int scaledDistanceToWall(Position pawn, Position wallPos) {
        return Math.abs(2 * pawn.row() - (2 * wallPos.row() + 1))
                + Math.abs(2 * pawn.col() - (2 * wallPos.col() + 1));
    }

    private static boolean isWallInFrontOfPawn(Position wallPos, Position pawnPos, int goalRow) {
        if (goalRow > pawnPos.row()) {
            return wallPos.row() >= pawnPos.row() && wallPos.row() <= pawnPos.row() + 1;
        } else {
            return wallPos.row() <= pawnPos.row() - 1 && wallPos.row() >= pawnPos.row() - 2;
        }
    }

    private static boolean hasAdjacentWall(BoardState state, Position wallPos) {
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) {
                    continue;
                }
                int nr = wallPos.row() + dr;
                int nc = wallPos.col() + dc;
                if (state.hasHorizontalWall(nr, nc) || state.hasVerticalWall(nr, nc)) {
                    return true;
                }
            }
        }
        return false;
    }
}
