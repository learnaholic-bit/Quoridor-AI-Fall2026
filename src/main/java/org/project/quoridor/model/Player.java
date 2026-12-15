package org.project.quoridor.model;

public interface Player {
    Move chooseMove(BoardState state);
}