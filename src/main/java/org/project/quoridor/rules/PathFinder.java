package org.project.quoridor.rules;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Direction;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Queue;

public class PathFinder {

    public static boolean hasPathToGoal(BoardState state, int playerId) {
        return shortestPathLength(state, playerId) != Integer.MAX_VALUE;
    }

    // Kept separate from findShortestPath() because AI leaf evaluation calls this heavily;
    // computing only the scalar distance avoids allocating parent[][] and rebuilding a path list.
    public static int shortestPathLength(BoardState state, int playerId) {
        int n = state.getBoardSize();
        int goalRow = state.getGoalRow(playerId);
        Position start = state.getPawnPosition(playerId);

        if (start.row() == goalRow) {
            return 0;
        }

        int[][] dist = new int[n][n];
        for (int[] row : dist) {
            Arrays.fill(row, -1);
        }

        Queue<Position> queue = new ArrayDeque<>();
        dist[start.row()][start.col()] = 0;
        queue.add(start);

        while (!queue.isEmpty()) {
            Position curr = queue.poll();
            int nextDist = dist[curr.row()][curr.col()] + 1;

            for (Direction dir : Direction.values()) {
                Position next = curr.step(dir);

                if (!state.isInsideBoard(next) || dist[next.row()][next.col()] != -1) {
                    continue;
                }
                if (RuleEngine.isStepBlockedByWall(state, curr, next)) {
                    continue;
                }
                if (next.row() == goalRow) {
                    return nextDist;
                }

                dist[next.row()][next.col()] = nextDist;
                queue.add(next);
            }
        }

        return Integer.MAX_VALUE;
    }

    /**
     * Returns one shortest path of positions from the player's pawn to its goal row,
     * or an empty list if no path exists.
     */
    public static List<Position> findShortestPath(BoardState state, int playerId) {
        int n = state.getBoardSize();
        int goalRow = state.getGoalRow(playerId);
        Position start = state.getPawnPosition(playerId);

        if (start.row() == goalRow) {
            return List.of(start);
        }

        Position[][] parent = new Position[n][n];
        boolean[][] visited = new boolean[n][n];
        Queue<Position> queue = new ArrayDeque<>();

        visited[start.row()][start.col()] = true;
        queue.add(start);

        Position goalReached = null;
        while (!queue.isEmpty() && goalReached == null) {
            Position curr = queue.poll();

            for (Direction dir : Direction.values()) {
                Position next = curr.step(dir);

                if (!state.isInsideBoard(next) || visited[next.row()][next.col()]) {
                    continue;
                }
                if (RuleEngine.isStepBlockedByWall(state, curr, next)) {
                    continue;
                }

                visited[next.row()][next.col()] = true;
                parent[next.row()][next.col()] = curr;
                if (next.row() == goalRow) {
                    goalReached = next;
                    break;
                }
                queue.add(next);
            }
        }

        if (goalReached == null) {
            return List.of();
        }

        List<Position> path = new ArrayList<>();
        for (Position step = goalReached; step != null; step = parent[step.row()][step.col()]) {
            path.add(step);
        }
        Collections.reverse(path);
        return path;
    }

    /**
     * Returns true if placing the given wall move cuts at least one step along {@code path}.
     */
    public static boolean doesWallCutPath(List<Position> path, Move wallMove) {
        if (wallMove == null || wallMove.type() != Move.Type.WALL || wallMove.target() == null) {
            return false;
        }
        Position target = wallMove.target();
        return doesWallCutPath(path, target.row(), target.col(), wallMove.isHorizontal());
    }

    /**
     * Returns true if placing the given wall cuts at least one step along {@code path}.
     */
    public static boolean doesWallCutPath(List<Position> path, int wallRow, int wallCol, boolean isHorizontal) {
        for (int i = 0; i < path.size() - 1; i++) {
            Position a = path.get(i);
            Position b = path.get(i + 1);

            if (isHorizontal && a.col() == b.col()) {
                int topRow = Math.min(a.row(), b.row());
                if (topRow == wallRow && (a.col() == wallCol || a.col() == wallCol + 1)) {
                    return true;
                }
            } else if (!isHorizontal && a.row() == b.row()) {
                int leftCol = Math.min(a.col(), b.col());
                if (leftCol == wallCol && (a.row() == wallRow || a.row() == wallRow + 1)) {
                    return true;
                }
            }
        }
        return false;
    }
}