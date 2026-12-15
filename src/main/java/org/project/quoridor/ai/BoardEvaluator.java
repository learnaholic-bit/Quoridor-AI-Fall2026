package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;

public class BoardEvaluator {
    private final double pathWeight;
    private final double wallWeight;
    private final double mobilityWeight;

    public BoardEvaluator() {
        // TODO: Replace placeholders with the team's final tuned default weights
        this(0.0, 0.0, 0.0);
    }

    public BoardEvaluator(double pathWeight, double wallWeight, double mobilityWeight) {
        this.pathWeight = pathWeight;
        this.wallWeight = wallWeight;
        this.mobilityWeight = mobilityWeight;
    }

    public double evaluate(BoardState state, int playerId) {
        // TODO: Handle terminal win/loss states first (return large positive/negative score)
        // TODO: Compute shortest path lengths for both players via PathFinder.shortestPathLength()
        // TODO: Compute wall difference (myWalls - opponentWalls) and optional pawn mobility/jump features
        // TODO: Combine weighted features into a single heuristic score favoring playerId
        return 0.0;
    }
}