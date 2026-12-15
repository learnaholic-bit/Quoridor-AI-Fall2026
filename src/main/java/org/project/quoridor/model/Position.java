package org.project.quoridor.model;

public record Position(int row, int col) {
    public Position step(Direction dir) {
        return new Position(row + dir.dRow, col + dir.dCol);
    }
}