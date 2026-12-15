package org.project.quoridor.ui;

import javafx.scene.layout.Pane;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;

import java.util.List;
import java.util.function.Consumer;

public class BoardView extends Pane {
    private BoardState currentState;
    private List<Move> currentLegalMoves = List.of();
    private boolean wallMode = false;
    private boolean horizontalWall = true;
    private Move hoverPreview = null;
    private Consumer<Move> onMoveSelected;

    public BoardView() {
        setPrefSize(630, 630);

        setOnMouseMoved(e -> {
            if (currentState == null) return;
            hoverPreview = pixelToMove(e.getX(), e.getY());
            render();
        });

        setOnMouseExited(e -> {
            hoverPreview = null;
            render();
        });

        setOnMouseClicked(e -> {
            if (currentState == null || onMoveSelected == null) return;
            Move clicked = pixelToMove(e.getX(), e.getY());
            if (clicked != null) {
                onMoveSelected.accept(clicked);
            }
        });
    }

    public void updateBoard(BoardState state, List<Move> legalMoves) {
        this.currentState = state;
        this.currentLegalMoves = legalMoves != null ? legalMoves : List.of();
        this.hoverPreview = null;
        render();
    }

    public void setWallMode(boolean wallMode) {
        this.wallMode = wallMode;
        this.hoverPreview = null;
        render();
    }

    public void setHorizontalWall(boolean horizontalWall) {
        this.horizontalWall = horizontalWall;
        this.hoverPreview = null;
        render();
    }

    public void setOnMoveSelected(Consumer<Move> onMoveSelected) {
        this.onMoveSelected = onMoveSelected;
    }

    public boolean isWallMode() { return wallMode; }
    public boolean isHorizontalWall() { return horizontalWall; }

    public void render() {
        if (currentState == null) return;
        getChildren().clear();

        // TODO: Calculate cellSize = Math.min(getWidth(), getHeight()) / currentState.getBoardSize()
        // TODO: Draw the NxN board squares and wall grooves
        // TODO: If !wallMode, highlight valid pawn destination squares from currentLegalMoves
        // TODO: Draw placed horizontal and vertical walls from currentState
        // TODO: If hoverPreview != null, draw translucent preview (green if in currentLegalMoves, red if invalid)
        // TODO: Draw both pawns at currentState.getPawnPosition(0) and currentState.getPawnPosition(1)
    }

    public Move pixelToMove(double mouseX, double mouseY) {
        if (currentState == null) return null;

        // TODO: Compute cellSize = Math.min(getWidth(), getHeight()) / currentState.getBoardSize()
        // TODO: If !wallMode, map (mouseX, mouseY) to cell (row, col) and return Move.pawn(row, col) if inside board
        // TODO: If wallMode, snap (mouseX, mouseY) to nearest wall intersection (0..wallGridSize-1) and return Move.wall(r, c, horizontalWall)
        return null;
    }
}