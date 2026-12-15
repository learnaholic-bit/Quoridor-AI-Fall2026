package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;

public class EasyAI implements Player {
    private final boolean useGreedy;

    public EasyAI(boolean useGreedy) {
        this.useGreedy = useGreedy;
    }

    @Override
    public Move chooseMove(BoardState state) {
        // TODO: Fetch all legal moves from RuleEngine.getLegalMoves(state)
        // TODO: If useGreedy is false, return a uniformly random legal move
        // TODO: If useGreedy is true, pick the legal pawn move that minimizes PathFinder.shortestPathLength()
        return null;
    }
}