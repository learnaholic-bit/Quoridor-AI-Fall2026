package org.project.quoridor.model;

public record MoveRecord(Move move, Position previousPawnPos) {
    // Pairs a Move with the pawn's prior position so undoMove() works.
}