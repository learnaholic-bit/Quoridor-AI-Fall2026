package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;
import org.project.quoridor.model.Position;
import org.project.quoridor.rules.PathFinder;
import org.project.quoridor.rules.RuleEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Easy AI player supporting two baseline modes:
 * <ul>
 *   <li>{@code useGreedy == false}: picks uniformly at random from all legal moves.</li>
 *   <li>{@code useGreedy == true}: picks a legal pawn move that minimizes the mover's
 *       remaining shortest path length to the goal row, breaking ties randomly.</li>
 * </ul>
 */
public class EasyAI implements Player {
    private final boolean useGreedy;
    private final Random random;

    /**
     * Creates an EasyAI with a default random number generator.
     *
     * @param useGreedy {@code false} for uniform random moves, {@code true} for greedy shortest-path pawn moves
     */
    public EasyAI(boolean useGreedy) {
        this(useGreedy, new Random());
    }

    /**
     * Creates a reproducible EasyAI initialized with an explicit random seed.
     *
     * @param useGreedy {@code false} for uniform random moves, {@code true} for greedy shortest-path pawn moves
     * @param seed      random seed for reproducible experiments
     */
    public EasyAI(boolean useGreedy, long seed) {
        this(useGreedy, new Random(seed));
    }

    private EasyAI(boolean useGreedy, Random random) {
        this.useGreedy = useGreedy;
        this.random = random;
    }

    public boolean isUseGreedy() {
        return useGreedy;
    }

    @Override
    public Move chooseMove(BoardState state) {
        if (state == null || state.isGameOver()) {
            return null;
        }

        // Work on a copy so caller state is never mutated.
        BoardState work = state.copy();
        if (!useGreedy) {
            return chooseRandomLegalMove(work);
        }
        return chooseGreedyPawnMove(work);
    }

    private Move chooseRandomLegalMove(BoardState work) {
        List<Move> legalMoves = RuleEngine.getLegalMoves(work);
        if (legalMoves.isEmpty()) {
            return null;
        }
        return legalMoves.get(random.nextInt(legalMoves.size()));
    }

    private Move chooseGreedyPawnMove(BoardState work) {
        int playerId = work.getCurrentPlayer();
        List<Move> pawnMoves = RuleEngine.getLegalPawnMoves(work);
        if (pawnMoves.isEmpty()) {
            // Defensive fallback in case no pawn move is available.
            return chooseRandomLegalMove(work);
        }

        Position prevPos = work.getPawnPosition(playerId);
        int bestDist = Integer.MAX_VALUE;
        List<Move> bestMoves = new ArrayList<>();

        for (Move move : pawnMoves) {
            work.applyMove(move);
            int dist = PathFinder.shortestPathLength(work, playerId);
            work.undoMove(move, prevPos);

            if (dist < bestDist) {
                bestDist = dist;
                bestMoves.clear();
                bestMoves.add(move);
            } else if (dist == bestDist) {
                bestMoves.add(move);
            }
        }

        // Random tie-breaking avoids deterministic back-and-forth oscillation.
        return bestMoves.get(random.nextInt(bestMoves.size()));
    }
}
