package org.project.quoridor.rules;

import org.junit.jupiter.api.Test;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PathFinderTest {

    @Test
    void initialShortestPathOnStandardBoardIsEightForBothPlayers() {
        BoardState state = new BoardState();

        assertTrue(PathFinder.hasPathToGoal(state, 0));
        assertTrue(PathFinder.hasPathToGoal(state, 1));
        assertEquals(8, PathFinder.shortestPathLength(state, 0));
        assertEquals(8, PathFinder.shortestPathLength(state, 1));
    }

    @Test
    void shortestPathIsZeroWhenAlreadyOnGoalRow() {
        BoardState state = new BoardState();
        state.applyMove(Move.pawn(8, 4));

        assertEquals(0, PathFinder.shortestPathLength(state, 0));
    }

    @Test
    void wallDetourIncreasesShortestPathLength() {
        BoardState state = new BoardState();
        // Horizontal wall at (0, 3) blocks (0,4)->(1,4) and (0,3)->(1,3), forcing a 2-step detour
        state.setWall(0, 3, true, true);

        assertEquals(9, PathFinder.shortestPathLength(state, 0));
    }

    @Test
    void completelyBlockedPlayerHasNoPath() {
        BoardState state = new BoardState();
        // Box in columns 3..6 on rows 0..1 using 4 walls
        state.setWall(0, 2, false, true); // blocks col 2<->3 on rows 0..1
        state.setWall(0, 6, false, true); // blocks col 6<->7 on rows 0..1
        state.setWall(1, 3, true, true);  // blocks row 1<->2 on cols 3..4
        state.setWall(1, 5, true, true);  // blocks row 1<->2 on cols 5..6

        assertFalse(PathFinder.hasPathToGoal(state, 0));
        assertEquals(Integer.MAX_VALUE, PathFinder.shortestPathLength(state, 0));
        assertTrue(PathFinder.hasPathToGoal(state, 1));
    }

    @Test
    void shortestPathWorksOnCustomBoardSize() {
        BoardState small = new BoardState(5, 3);
        assertEquals(4, PathFinder.shortestPathLength(small, 0));
        assertEquals(4, PathFinder.shortestPathLength(small, 1));
    }

    @Test
    void findShortestPathAndWallCutDetectionAreConsistent() {
        BoardState state = new BoardState();
        List<Position> path = PathFinder.findShortestPath(state, 0);

        assertEquals(9, path.size()); // 8 steps = 9 positions from (0,4) to row 8
        assertEquals(new Position(0, 4), path.get(0));
        assertEquals(8, path.get(path.size() - 1).row());

        // Wall cutting first step (0,4)->(1,4) must be detected, distant wall must not
        assertTrue(PathFinder.doesWallCutPath(path, 0, 4, true));
        assertFalse(PathFinder.doesWallCutPath(path, 0, 0, true));
        assertFalse(PathFinder.doesWallCutPath(path, 3, 2, false));
    }

    @Test
    void findShortestPathReturnsEmptyListWhenBlocked() {
        BoardState state = new BoardState();
        state.setWall(0, 2, false, true);
        state.setWall(0, 6, false, true);
        state.setWall(1, 3, true, true);
        state.setWall(1, 5, true, true);

        assertTrue(PathFinder.findShortestPath(state, 0).isEmpty());
    }
}
