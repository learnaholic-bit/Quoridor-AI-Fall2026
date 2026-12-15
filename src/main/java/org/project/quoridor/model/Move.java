package org.project.quoridor.model;

public record Move(Type type, Position target, boolean isHorizontal) {
    public enum Type { PAWN, WALL }

    public static Move pawn(int row, int col) {
        return new Move(Type.PAWN, new Position(row, col), false);
    }

    public static Move pawn(Position target) {
        return new Move(Type.PAWN, target, false);
    }

    public static Move wall(int row, int col, boolean isHorizontal) {
        return new Move(Type.WALL, new Position(row, col), isHorizontal);
    }
}