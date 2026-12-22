package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.rules.PathFinder;
import org.project.quoridor.rules.RuleEngine;

/**
 * Heuristic evaluation function for 2-player Quoridor states.
 *
 * <p>For non-terminal states, the score from {@code playerId}'s perspective is:
 * {@code pathWeight * (oppPath - myPath) + wallWeight * (myWalls - oppWalls) + mobilityWeight * (myMobility - oppMobility)}.
 * Because every term is antisymmetric between the two players, the evaluation is zero-sum.
 */
public class BoardEvaluator {
    public static final double WIN_SCORE = 100_000.0;
    public static final double DEFAULT_PATH_WEIGHT = 10.0;
    public static final double DEFAULT_WALL_WEIGHT = 3.0;
    public static final double DEFAULT_MOBILITY_WEIGHT = 1.0;

    private final double pathWeight;
    private final double wallWeight;
    private final double mobilityWeight;

    /**
     * Creates a BoardEvaluator with the team's tuned default weights.
     */
    public BoardEvaluator() {
        this(DEFAULT_PATH_WEIGHT, DEFAULT_WALL_WEIGHT, DEFAULT_MOBILITY_WEIGHT);
    }

    /**
     * Creates a BoardEvaluator with custom feature weights.
     *
     * @param pathWeight     weight applied to {@code oppShortestPath - myShortestPath}
     * @param wallWeight     weight applied to {@code myWallsRemaining - oppWallsRemaining}
     * @param mobilityWeight weight applied to {@code myLegalPawnMoves - oppLegalPawnMoves}
     */
    public BoardEvaluator(double pathWeight, double wallWeight, double mobilityWeight) {
        this.pathWeight = pathWeight;
        this.wallWeight = wallWeight;
        this.mobilityWeight = mobilityWeight;
    }

    public double getPathWeight() {
        return pathWeight;
    }

    public double getWallWeight() {
        return wallWeight;
    }

    public double getMobilityWeight() {
        return mobilityWeight;
    }

    /**
     * Evaluates {@code state} from {@code playerId}'s perspective.
     *
     * @param state    board position to evaluate
     * @param playerId player index ({@code 0} or {@code 1})
     * @return heuristic utility favoring {@code playerId}
     */
    public double evaluate(BoardState state, int playerId) {
        int winner = state.getWinner();
        if (winner != -1) {
            return winner == playerId ? WIN_SCORE : -WIN_SCORE;
        }

        int opponentId = state.getNextPlayer(playerId);

        int myPath = PathFinder.shortestPathLength(state, playerId);
        int oppPath = PathFinder.shortestPathLength(state, opponentId);

        // Guard against Integer.MAX_VALUE on synthetic unreachable states to avoid int overflow.
        double pathDiff;
        if (myPath == Integer.MAX_VALUE && oppPath == Integer.MAX_VALUE) {
            pathDiff = 0.0;
        } else if (myPath == Integer.MAX_VALUE) {
            return -WIN_SCORE;
        } else if (oppPath == Integer.MAX_VALUE) {
            return WIN_SCORE;
        } else {
            pathDiff = (double) oppPath - (double) myPath;
        }

        double wallDiff = state.getWallsRemaining(playerId) - state.getWallsRemaining(opponentId);
        double mobilityDiff = RuleEngine.getLegalPawnMoves(state, playerId).size()
                - RuleEngine.getLegalPawnMoves(state, opponentId).size();

        return pathWeight * pathDiff
                + wallWeight * wallDiff
                + mobilityWeight * mobilityDiff;
    }

    /**
     * Evaluates {@code state} from {@code playerId}'s perspective during tree search,
     * adjusting terminal win/loss scores by {@code remainingDepth} so faster wins and
     * slower losses are preferred.
     */
    public double evaluate(BoardState state, int playerId, int remainingDepth) {
        double score = evaluate(state, playerId);
        if (state.isGameOver()) {
            return state.getWinner() == playerId ? score + remainingDepth : score - remainingDepth;
        }
        return score;
    }
}
