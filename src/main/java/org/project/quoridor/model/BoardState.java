package org.project.quoridor.model;

public class BoardState {
    public static final int DEFAULT_BOARD_SIZE = 9;
    public static final int DEFAULT_INITIAL_WALLS = 10;

    private final int boardSize;
    private final int wallGridSize;
    private final int initialWalls;
    private final Position[] pawns;
    private final int[] wallsRemaining;
    private final boolean[][] horizontalWalls;
    private final boolean[][] verticalWalls;
    private int currentPlayer;

    public BoardState() {
        this(DEFAULT_BOARD_SIZE, DEFAULT_INITIAL_WALLS);
    }

    public BoardState(int boardSize, int initialWalls) {
        this.boardSize = boardSize;
        this.wallGridSize = boardSize - 1;
        this.initialWalls = initialWalls;
        int centerCol = boardSize / 2;

        this.pawns = new Position[] {
                new Position(0, centerCol),             // Player 0 starts at top-center
                new Position(boardSize - 1, centerCol)  // Player 1 starts at bottom-center
        };
        this.wallsRemaining = new int[] { initialWalls, initialWalls };
        this.horizontalWalls = new boolean[wallGridSize][wallGridSize];
        this.verticalWalls = new boolean[wallGridSize][wallGridSize];
        this.currentPlayer = 0;
    }

    private BoardState(int boardSize, int initialWalls, Position[] pawns, int[] wallsRemaining,
                       boolean[][] horizontalWalls, boolean[][] verticalWalls, int currentPlayer) {
        this.boardSize = boardSize;
        this.wallGridSize = boardSize - 1;
        this.initialWalls = initialWalls;
        this.pawns = pawns;
        this.wallsRemaining = wallsRemaining;
        this.horizontalWalls = horizontalWalls;
        this.verticalWalls = verticalWalls;
        this.currentPlayer = currentPlayer;
    }

    public BoardState copy() {
        return new BoardState(
                boardSize,
                initialWalls,
                pawns.clone(),
                wallsRemaining.clone(),
                copyGrid(horizontalWalls),
                copyGrid(verticalWalls),
                currentPlayer
        );
    }

    private static boolean[][] copyGrid(boolean[][] source) {
        boolean[][] copy = new boolean[source.length][];
        for (int r = 0; r < source.length; r++) {
            copy[r] = source[r].clone();
        }
        return copy;
    }

    public void applyMove(Move move) {
        if (move.type() == Move.Type.PAWN) {
            pawns[currentPlayer] = move.target();
        } else {
            setWall(move.target().row(), move.target().col(), move.isHorizontal(), true);
            wallsRemaining[currentPlayer]--;
        }
        currentPlayer = getNextPlayer(currentPlayer);
    }

    public void undoMove(Move move, Position previousPawnPos) {
        currentPlayer = getPreviousPlayer(currentPlayer);
        if (move.type() == Move.Type.PAWN) {
            pawns[currentPlayer] = previousPawnPos;
        } else {
            setWall(move.target().row(), move.target().col(), move.isHorizontal(), false);
            wallsRemaining[currentPlayer]++;
        }
    }

    public void undoMove(MoveRecord record) {
        undoMove(record.move(), record.previousPawnPos());
    }

    public boolean isGameOver() {
        return getWinner() != -1;
    }

    public int getWinner() {
        for (int id = 0; id < pawns.length; id++) {
            if (pawns[id].row() == getGoalRow(id)) {
                return id;
            }
        }
        return -1;
    }

    public int getGoalRow(int playerId) {
        return playerId == 0 ? boardSize - 1 : 0;
    }

    public boolean isInsideBoard(Position pos) {
        return isInsideBoard(pos.row(), pos.col());
    }

    public boolean isInsideBoard(int row, int col) {
        return row >= 0 && row < boardSize && col >= 0 && col < boardSize;
    }

    public boolean isValidWallCoord(int row, int col) {
        return row >= 0 && row < wallGridSize && col >= 0 && col < wallGridSize;
    }

    public boolean hasHorizontalWall(int row, int col) {
        return isValidWallCoord(row, col) && horizontalWalls[row][col];
    }

    public boolean hasVerticalWall(int row, int col) {
        return isValidWallCoord(row, col) && verticalWalls[row][col];
    }

    public void setWall(int row, int col, boolean isHorizontal, boolean placed) {
        if (!isValidWallCoord(row, col)) {
            throw new IllegalArgumentException("Wall out of bounds: (" + row + ", " + col + ")");
        }
        boolean[][] grid = isHorizontal ? horizontalWalls : verticalWalls;
        if (placed && grid[row][col]) {
            throw new IllegalStateException("Wall already exists at (" + row + ", " + col + ")");
        }
        grid[row][col] = placed;
    }

    public int getBoardSize() { return boardSize; }
    public int getWallGridSize() { return wallGridSize; }
    public int getInitialWalls() { return initialWalls; }
    public Position getPawnPosition(int playerId) { return pawns[playerId]; }
    public int getWallsRemaining(int playerId) { return wallsRemaining[playerId]; }
    public boolean[][] getHorizontalWalls() { return horizontalWalls; }
    public boolean[][] getVerticalWalls() { return verticalWalls; }
    public int getCurrentPlayer() { return currentPlayer; }
    public int getPlayerCount() { return pawns.length; }
    public int getNextPlayer(int playerId) { return (playerId + 1) % pawns.length; }
    public int getPreviousPlayer(int playerId) { return (playerId - 1 + pawns.length) % pawns.length; }

    public boolean isCellOccupied(Position pos) {
        return isCellOccupied(pos.row(), pos.col());
    }

    public boolean isCellOccupied(int row, int col) {
        for (Position pawn : pawns) {
            if (pawn.row() == row && pawn.col() == col) {
                return true;
            }
        }
        return false;
    }
}