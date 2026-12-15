package org.project.quoridor.rules;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Direction;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;

import java.util.ArrayList;
import java.util.List;

public class RuleEngine {

    public static List<Move> getLegalMoves(BoardState state) {
        if (state.isGameOver()) {
            return List.of();
        }
        List<Move> moves = new ArrayList<>();
        moves.addAll(getLegalPawnMoves(state));
        moves.addAll(getLegalWallMoves(state));
        return moves;
    }

    public static boolean isValidMove(BoardState state, Move move) {
        if (move == null || move.target() == null || state.isGameOver()) {
            return false;
        }

        if (move.type() == Move.Type.PAWN) {
            return getLegalPawnMoves(state).contains(move);
        }

        int currentPlayer = state.getCurrentPlayer();
        if (state.getWallsRemaining(currentPlayer) <= 0) {
            return false;
        }

        int r = move.target().row();
        int c = move.target().col();
        boolean isHorizontal = move.isHorizontal();

        return state.isValidWallCoord(r, c)
                && !overlapsOrCrossesExistingWall(state, r, c, isHorizontal)
                && leavesPathForAllPlayers(state, r, c, isHorizontal);
    }

    public static List<Move> getLegalPawnMoves(BoardState state) {
        return getLegalPawnMoves(state, state.getCurrentPlayer());
    }

    public static List<Move> getLegalPawnMoves(BoardState state, int playerId) {
        List<Move> moves = new ArrayList<>(5);
        Position myPos = state.getPawnPosition(playerId);

        for (Direction dir : Direction.values()) {
            Position next = myPos.step(dir);

            if (!state.isInsideBoard(next) || isStepBlockedByWall(state, myPos, next)) {
                continue;
            }

            // Adjacent square is empty: normal 1-step orthogonal move
            if (!state.isCellOccupied(next)) {
                moves.add(Move.pawn(next));
                continue;
            }

            // Adjacent square is occupied: try straight jump over opponent
            Position jump = next.step(dir);
            if (canStepToEmptyCell(state, next, jump)) {
                moves.add(Move.pawn(jump));
            } else {
                // Straight jump blocked by wall, edge, or another pawn: try diagonal jumps
                addDiagonalJumpMoves(state, next, dir, moves);
            }
        }

        return moves;
    }

    private static void addDiagonalJumpMoves(BoardState state, Position oppPos,
                                             Direction blockedDir, List<Move> moves) {
        Direction[] sideDirs = { blockedDir.rotateLeft(), blockedDir.rotateRight() };

        for (Direction side : sideDirs) {
            Position diag = oppPos.step(side);
            if (canStepToEmptyCell(state, oppPos, diag)) {
                moves.add(Move.pawn(diag));
            }
        }
    }

    private static boolean canStepToEmptyCell(BoardState state, Position from, Position to) {
        return state.isInsideBoard(to)
                && !isStepBlockedByWall(state, from, to)
                && !state.isCellOccupied(to);
    }

    public static List<Move> getLegalWallMoves(BoardState state) {
        int currentPlayer = state.getCurrentPlayer();
        if (state.getWallsRemaining(currentPlayer) <= 0) {
            return List.of();
        }

        int playerCount = state.getPlayerCount();
        List<List<Position>> cachedPaths = new ArrayList<>(playerCount);
        for (int playerId = 0; playerId < playerCount; playerId++) {
            cachedPaths.add(PathFinder.findShortestPath(state, playerId));
        }

        int wallGridSize = state.getWallGridSize();
        List<Move> moves = new ArrayList<>();

        for (int r = 0; r < wallGridSize; r++) {
            for (int c = 0; c < wallGridSize; c++) {
                if (isLegalWallPlacement(state, r, c, true, cachedPaths)) {
                    moves.add(Move.wall(r, c, true));
                }
                if (isLegalWallPlacement(state, r, c, false, cachedPaths)) {
                    moves.add(Move.wall(r, c, false));
                }
            }
        }

        return moves;
    }

    private static boolean isLegalWallPlacement(BoardState state, int r, int c, boolean isHorizontal,
                                                List<List<Position>> cachedPaths) {
        if (overlapsOrCrossesExistingWall(state, r, c, isHorizontal)) {
            return false;
        }
        // A wall with < 2 joints touching other walls or the board edge cannot enclose any region.
        if (!touchesAtLeastTwoObstacles(state, r, c, isHorizontal)) {
            return true;
        }

        int playerCount = cachedPaths.size();
        boolean[] pathCut = new boolean[playerCount];
        boolean needsBfsCheck = false;
        for (int playerId = 0; playerId < playerCount; playerId++) {
            List<Position> path = cachedPaths.get(playerId);
            if (path.isEmpty() || PathFinder.doesWallCutPath(path, r, c, isHorizontal)) {
                pathCut[playerId] = true;
                needsBfsCheck = true;
            }
        }
        if (!needsBfsCheck) {
            return true;
        }

        state.setWall(r, c, isHorizontal, true);
        boolean allHavePath = true;
        for (int playerId = 0; playerId < playerCount; playerId++) {
            // Only re-run BFS for players whose existing shortest path was actually cut by this wall.
            if (pathCut[playerId] && !PathFinder.hasPathToGoal(state, playerId)) {
                allHavePath = false;
                break;
            }
        }
        state.setWall(r, c, isHorizontal, false);
        return allHavePath;
    }

    private static boolean touchesAtLeastTwoObstacles(BoardState state, int r, int c, boolean isHorizontal) {
        int wallGridSize = state.getWallGridSize();
        int touchedJoints = 0;

        if (isHorizontal) {
            // Left joint (r+1, c)
            if (c == 0 || state.hasHorizontalWall(r, c - 2) || hasVerticalWallNear(state, r, c - 1)) {
                touchedJoints++;
            }
            // Middle joint (r+1, c+1)
            if (state.hasVerticalWall(r - 1, c) || state.hasVerticalWall(r + 1, c)) {
                touchedJoints++;
            }
            // Right joint (r+1, c+2)
            if (c == wallGridSize - 1 || state.hasHorizontalWall(r, c + 2) || hasVerticalWallNear(state, r, c + 1)) {
                touchedJoints++;
            }
        } else {
            // Top joint (r, c+1)
            if (r == 0 || state.hasVerticalWall(r - 2, c) || hasHorizontalWallNear(state, r - 1, c)) {
                touchedJoints++;
            }
            // Middle joint (r+1, c+1)
            if (state.hasHorizontalWall(r, c - 1) || state.hasHorizontalWall(r, c + 1)) {
                touchedJoints++;
            }
            // Bottom joint (r+2, c+1)
            if (r == wallGridSize - 1 || state.hasVerticalWall(r + 2, c) || hasHorizontalWallNear(state, r + 1, c)) {
                touchedJoints++;
            }
        }

        return touchedJoints >= 2;
    }

    private static boolean hasVerticalWallNear(BoardState state, int row, int col) {
        return state.hasVerticalWall(row - 1, col)
                || state.hasVerticalWall(row, col)
                || state.hasVerticalWall(row + 1, col);
    }

    private static boolean hasHorizontalWallNear(BoardState state, int row, int col) {
        return state.hasHorizontalWall(row, col - 1)
                || state.hasHorizontalWall(row, col)
                || state.hasHorizontalWall(row, col + 1);
    }

    private static boolean overlapsOrCrossesExistingWall(BoardState state, int r, int c, boolean isHorizontal) {
        if (isHorizontal) {
            return state.hasHorizontalWall(r, c)
                    || state.hasHorizontalWall(r, c - 1)
                    || state.hasHorizontalWall(r, c + 1)
                    || state.hasVerticalWall(r, c);
        } else {
            return state.hasVerticalWall(r, c)
                    || state.hasVerticalWall(r - 1, c)
                    || state.hasVerticalWall(r + 1, c)
                    || state.hasHorizontalWall(r, c);
        }
    }

    private static boolean leavesPathForAllPlayers(BoardState state, int r, int c, boolean isHorizontal) {
        state.setWall(r, c, isHorizontal, true);

        boolean allHavePath = true;
        for (int playerId = 0; playerId < state.getPlayerCount(); playerId++) {
            if (!PathFinder.hasPathToGoal(state, playerId)) {
                allHavePath = false;
                break;
            }
        }

        state.setWall(r, c, isHorizontal, false);
        return allHavePath;
    }

    public static boolean isStepBlockedByWall(BoardState state, Position from, Position to) {
        return isStepBlockedByWall(state, from.row(), from.col(), to.row(), to.col());
    }

    public static boolean isStepBlockedByWall(BoardState state, int fromRow, int fromCol, int toRow, int toCol) {
        if (fromRow == toRow) {
            int leftCol = Math.min(fromCol, toCol);
            return state.hasVerticalWall(fromRow, leftCol) || state.hasVerticalWall(fromRow - 1, leftCol);
        } else if (fromCol == toCol) {
            int topRow = Math.min(fromRow, toRow);
            return state.hasHorizontalWall(topRow, fromCol) || state.hasHorizontalWall(topRow, fromCol - 1);
        }
        return true;
    }
}