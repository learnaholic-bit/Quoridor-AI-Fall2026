package org.project.quoridor.ui;

import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Position;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Draws the Quoridor board and translates mouse positions into {@link Move}s.
 *
 * <p>The view is purely presentational: it never changes the game state. The controller pushes a
 * state plus the current legal pawn moves through {@link #updateBoard}, and the view reports the
 * player's clicks back through {@link #setOnMoveSelected}.
 *
 * <p>Geometry: the board is an N x N grid of cells separated by thin "grooves". Row {@code 0} is
 * rendered at the bottom and row {@code N-1} at the top so Player 0 ("You" / "Player 1") starts at
 * the bottom and advances upward. A wall stored at {@code (r, c)} sits on the intersection of the
 * four cells {@code (r,c) (r,c+1) (r+1,c) (r+1,c+1)}. A horizontal wall fills the groove between row
 * {@code r} and row {@code r+1} across columns {@code c..c+1}; a vertical wall fills the groove
 * right of column {@code c} across rows {@code r..r+1}. This matches {@code RuleEngine.isStepBlockedByWall}.
 */
public class BoardView extends Pane {

    // ---- Shared palette (also used by the sidebar in Main so the HUD matches the board) ----
    public static final Color PLAYER0_COLOR = Color.web("#8e44ad");
    public static final Color PLAYER1_COLOR = Color.web("#0984e3");

    private static final Color FRAME_COLOR = Color.web("#2d3a4b");
    private static final Color CELL_COLOR = Color.web("#ecf0f1");
    private static final Color LABEL_COLOR = Color.web("#8795a8");
    private static final Color WALL_FILL = Color.web("#c0782f");
    private static final Color WALL_STROKE = Color.web("#f3cf94");
    private static final Color LEGAL_COLOR = Color.web("#2ecc71");
    private static final Color ILLEGAL_COLOR = Color.web("#e74c3c");

    /** Space reserved around the board for the a-i / 1-9 coordinate labels. */
    private static final double LABEL_MARGIN = 30;

    private final Canvas canvas = new Canvas();

    private BoardState currentState;
    private Set<Move> currentLegalMoves = Set.of();
    private boolean wallMode = false;
    private boolean horizontalWall = true;
    private Move hoverPreview = null;
    private Consumer<Move> onMoveSelected;
    private Runnable onWallSettingsChanged;
    private String player0Name = "Player 1";
    private String player1Name = "Player 2";

    public BoardView() {
        setPrefSize(630, 630);
        getChildren().add(canvas);

        setOnMouseMoved(e -> {
            if (currentState == null) return;
            hoverPreview = pixelToMove(e.getX(), e.getY());
            setCursor(isClickable(hoverPreview) ? Cursor.HAND : Cursor.DEFAULT);
            render();
        });

        setOnMouseExited(e -> {
            hoverPreview = null;
            setCursor(Cursor.DEFAULT);
            render();
        });

        setOnMouseClicked(e -> {
            if (currentState == null) return;

            // Right click rotates the wall while placing walls (same as pressing R).
            if (e.getButton() == MouseButton.SECONDARY) {
                if (wallMode) {
                    setHorizontalWall(!horizontalWall);
                    hoverPreview = pixelToMove(e.getX(), e.getY());
                    render();
                    if (onWallSettingsChanged != null) onWallSettingsChanged.run();
                }
                return;
            }

            if (onMoveSelected == null || e.getButton() != MouseButton.PRIMARY) return;
            Move clicked = pixelToMove(e.getX(), e.getY());
            if (clicked != null) {
                onMoveSelected.accept(clicked);
            }
        });
    }

    public void updateBoard(BoardState state, List<Move> legalMoves) {
        this.currentState = state;
        this.currentLegalMoves = legalMoves != null ? Set.copyOf(legalMoves) : Set.of();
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

    /** Called when the wall orientation is changed from inside the view (right click). */
    public void setOnWallSettingsChanged(Runnable onWallSettingsChanged) {
        this.onWallSettingsChanged = onWallSettingsChanged;
    }

    /** Names shown in the winner banner, e.g. "You" / "Computer". */
    public void setPlayerNames(String player0Name, String player1Name) {
        this.player0Name = player0Name;
        this.player1Name = player1Name;
        render();
    }

    public boolean isWallMode() { return wallMode; }
    public boolean isHorizontalWall() { return horizontalWall; }

    // ------------------------------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------------------------------

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        render();
    }

    /** Pixel geometry of the board for the current pane size. */
    private record Geometry(double x0, double y0, double cell, double groove, int n) {
        double cellX(int col) { return x0 + col * cell; }
        double cellY(int row) { return y0 + (n - 1 - row) * cell; }
        double centerX(int col) { return cellX(col) + cell / 2; }
        double centerY(int row) { return cellY(row) + cell / 2; }
        double size() { return n * cell; }
    }

    private Geometry geometry() {
        int n = currentState.getBoardSize();
        double w = getWidth() > 0 ? getWidth() : getPrefWidth();
        double h = getHeight() > 0 ? getHeight() : getPrefHeight();
        double available = Math.min(w, h) - 2 * LABEL_MARGIN;
        double cell = Math.max(1, available / n);
        double side = cell * n;
        // Groove width scales with the cell but is capped so big boards (e.g. 5x5) keep room for labels.
        double groove = Math.max(3, Math.min(12, cell * 0.14));
        return new Geometry((w - side) / 2, (h - side) / 2, cell, groove, n);
    }

    // ------------------------------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------------------------------

    public void render() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, canvas.getWidth(), canvas.getHeight());
        if (currentState == null || canvas.getWidth() <= 0 || canvas.getHeight() <= 0) return;

        Geometry geo = geometry();
        drawFrameAndCells(g, geo);
        drawLabels(g, geo);
        if (!currentState.isGameOver()) {
            if (!wallMode) drawLegalMoves(g, geo);
        }
        drawPlacedWalls(g, geo);
        if (!currentState.isGameOver()) drawHoverPreview(g, geo);
        drawPawns(g, geo);
        if (currentState.isGameOver()) drawWinnerBanner(g, geo);
    }

    private void drawFrameAndCells(GraphicsContext g, Geometry geo) {
        double pad = framePadding(geo);
        g.setFill(FRAME_COLOR);
        g.fillRoundRect(geo.x0() - pad, geo.y0() - pad, geo.size() + 2 * pad, geo.size() + 2 * pad, 14, 14);

        double inset = geo.groove() / 2;
        double arc = geo.cell() * 0.12;
        int n = geo.n();
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                g.setFill(CELL_COLOR);
                g.fillRoundRect(geo.cellX(c) + inset, geo.cellY(r) + inset,
                        geo.cell() - geo.groove(), geo.cell() - geo.groove(), arc, arc);

                // Tint each player's goal row with that player's colour.
                Color goalTint = null;
                if (r == currentState.getGoalRow(0)) goalTint = PLAYER0_COLOR;
                else if (r == currentState.getGoalRow(1)) goalTint = PLAYER1_COLOR;
                if (goalTint != null) {
                    g.setFill(withAlpha(goalTint, 0.14));
                    g.fillRoundRect(geo.cellX(c) + inset, geo.cellY(r) + inset,
                            geo.cell() - geo.groove(), geo.cell() - geo.groove(), arc, arc);
                }
            }
        }
    }

    /** Thickness of the dark frame around the cells. */
    private static double framePadding(Geometry geo) {
        return geo.groove() * 0.75;
    }

    private void drawLabels(GraphicsContext g, Geometry geo) {
        double fontSize = Math.max(9, Math.min(15, geo.cell() * 0.26));
        g.setFont(Font.font("System", FontWeight.BOLD, fontSize));
        g.setFill(LABEL_COLOR);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        double pad = framePadding(geo);
        double gap = pad + (LABEL_MARGIN - pad) / 2; // centre of the strip between frame and pane edge
        for (int i = 0; i < geo.n(); i++) {
            g.fillText(String.valueOf((char) ('a' + i)), geo.centerX(i), geo.y0() + geo.size() + gap);
            g.fillText(String.valueOf(i + 1), geo.x0() - gap, geo.centerY(i));
        }
    }

    private void drawLegalMoves(GraphicsContext g, Geometry geo) {
        double inset = geo.groove() / 2;
        double arc = geo.cell() * 0.12;
        for (Move m : currentLegalMoves) {
            if (m.type() != Move.Type.PAWN) continue;
            int r = m.target().row();
            int c = m.target().col();
            g.setFill(withAlpha(LEGAL_COLOR, 0.22));
            g.fillRoundRect(geo.cellX(c) + inset, geo.cellY(r) + inset,
                    geo.cell() - geo.groove(), geo.cell() - geo.groove(), arc, arc);
            g.setFill(withAlpha(LEGAL_COLOR, 0.85));
            double radius = geo.cell() * 0.13;
            g.fillOval(geo.centerX(c) - radius, geo.centerY(r) - radius, 2 * radius, 2 * radius);
        }
    }

    private void drawPlacedWalls(GraphicsContext g, Geometry geo) {
        int wn = currentState.getWallGridSize();
        for (int r = 0; r < wn; r++) {
            for (int c = 0; c < wn; c++) {
                if (currentState.hasHorizontalWall(r, c)) drawWall(g, geo, r, c, true, WALL_FILL, WALL_STROKE);
                if (currentState.hasVerticalWall(r, c)) drawWall(g, geo, r, c, false, WALL_FILL, WALL_STROKE);
            }
        }
    }

    /** Draws one wall (two cells long) centred on the groove it occupies. */
    private void drawWall(GraphicsContext g, Geometry geo, int r, int c, boolean horizontal,
                          Color fill, Color stroke) {
        double thickness = geo.groove();
        double length = 2 * geo.cell() - geo.groove();
        double x;
        double y;
        double w;
        double h;
        if (horizontal) {
            x = geo.cellX(c) + geo.groove() / 2;
            y = geo.cellY(r) - thickness / 2;
            w = length;
            h = thickness;
        } else {
            x = geo.cellX(c + 1) - thickness / 2;
            y = geo.cellY(r + 1) + geo.groove() / 2;
            w = thickness;
            h = length;
        }
        g.setFill(fill);
        g.fillRoundRect(x, y, w, h, thickness, thickness);
        if (stroke != null) {
            g.setStroke(stroke);
            g.setLineWidth(1);
            g.strokeRoundRect(x + 0.5, y + 0.5, w - 1, h - 1, thickness, thickness);
        }
    }

    private void drawHoverPreview(GraphicsContext g, Geometry geo) {
        if (hoverPreview == null) return;
        int r = hoverPreview.target().row();
        int c = hoverPreview.target().col();
        boolean legal = isPreviewLegal(hoverPreview);
        Color base = legal ? LEGAL_COLOR : ILLEGAL_COLOR;

        if (hoverPreview.type() == Move.Type.PAWN) {
            double inset = geo.groove() / 2;
            double arc = geo.cell() * 0.12;
            g.setFill(withAlpha(base, 0.45));
            g.fillRoundRect(geo.cellX(c) + inset, geo.cellY(r) + inset,
                    geo.cell() - geo.groove(), geo.cell() - geo.groove(), arc, arc);
        } else {
            drawWall(g, geo, r, c, hoverPreview.isHorizontal(), withAlpha(base, 0.75), null);
        }
    }

    private void drawPawns(GraphicsContext g, Geometry geo) {
        int current = currentState.isGameOver() ? currentState.getWinner() : currentState.getCurrentPlayer();
        // Draw the idle pawn first so the active one is never hidden underneath it.
        for (int pass = 0; pass < 2; pass++) {
            for (int id = 0; id < currentState.getPlayerCount(); id++) {
                boolean isCurrent = id == current;
                if (isCurrent == (pass == 0)) continue;
                drawPawn(g, geo, id, isCurrent);
            }
        }
    }

    private void drawPawn(GraphicsContext g, Geometry geo, int playerId, boolean highlight) {
        Position p = currentState.getPawnPosition(playerId);
        Color base = playerId == 0 ? PLAYER0_COLOR : PLAYER1_COLOR;
        double cx = geo.centerX(p.col());
        double cy = geo.centerY(p.row());
        double radius = geo.cell() * 0.32;

        if (highlight) {
            g.setStroke(withAlpha(base, 0.55));
            g.setLineWidth(Math.max(2, geo.cell() * 0.06));
            double ring = radius + geo.cell() * 0.09;
            g.strokeOval(cx - ring, cy - ring, 2 * ring, 2 * ring);
        }

        // Soft drop shadow.
        g.setFill(Color.rgb(0, 0, 0, 0.22));
        g.fillOval(cx - radius + 2, cy - radius + 3, 2 * radius, 2 * radius);

        g.setFill(new RadialGradient(0, 0, cx - radius * 0.35, cy - radius * 0.4, radius * 1.4, false,
                CycleMethod.NO_CYCLE, new Stop(0, base.brighter().brighter()), new Stop(1, base.darker())));
        g.fillOval(cx - radius, cy - radius, 2 * radius, 2 * radius);
        g.setStroke(base.darker().darker());
        g.setLineWidth(Math.max(1.5, geo.cell() * 0.03));
        g.strokeOval(cx - radius, cy - radius, 2 * radius, 2 * radius);

        // Player number so the pawns are distinguishable without relying on colour alone.
        g.setFill(Color.WHITE);
        g.setFont(Font.font("System", FontWeight.BOLD, Math.max(10, radius * 0.95)));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        g.fillText(String.valueOf(playerId + 1), cx, cy + 1);
    }

    private void drawWinnerBanner(GraphicsContext g, Geometry geo) {
        int winner = currentState.getWinner();
        String name = winner == 0 ? player0Name : player1Name;
        String text = name.equals("You") ? "You win!" : name + " wins!";

        double bandHeight = Math.max(48, Math.min(92, geo.size() * 0.14));
        double y = geo.y0() + (geo.size() - bandHeight) / 2;
        g.setFill(Color.rgb(20, 28, 38, 0.9));
        g.fillRoundRect(geo.x0(), y, geo.size(), bandHeight, 16, 16);
        g.setStroke(winner == 0 ? PLAYER0_COLOR : PLAYER1_COLOR);
        g.setLineWidth(3);
        g.strokeRoundRect(geo.x0() + 1.5, y + 1.5, geo.size() - 3, bandHeight - 3, 16, 16);

        g.setFill(Color.WHITE);
        double fontSize = Math.max(18, Math.min(36, geo.size() * 0.055));
        g.setFont(Font.font("System", FontWeight.BOLD, fontSize));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        g.fillText(text, geo.x0() + geo.size() / 2, y + bandHeight / 2, Math.max(1, geo.size() - 32));
    }

    // ------------------------------------------------------------------------------------------
    // Input mapping
    // ------------------------------------------------------------------------------------------

    public Move pixelToMove(double mouseX, double mouseY) {
        if (currentState == null) return null;

        Geometry geo = geometry();
        double relX = mouseX - geo.x0();
        double relY = mouseY - geo.y0();
        if (relX < 0 || relY < 0 || relX >= geo.size() || relY >= geo.size()) return null;

        if (!wallMode) {
            int col = (int) (relX / geo.cell());
            int row = (geo.n() - 1) - (int) (relY / geo.cell());
            return Move.pawn(row, col);
        }

        // Wall mode: snap to the nearest grid intersection. With row 0 at the bottom,
        // the groove between row r and row r+1 sits (wallGridSize - r) cells down from the top.
        int maxIndex = currentState.getWallGridSize() - 1;
        if (maxIndex < 0) return null; // 1x1 board: no walls possible
        int col = clamp((int) Math.round(relX / geo.cell()) - 1, 0, maxIndex);
        int row = clamp(currentState.getWallGridSize() - (int) Math.round(relY / geo.cell()), 0, maxIndex);
        return Move.wall(row, col, horizontalWall);
    }

    // ------------------------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------------------------

    private boolean isPreviewLegal(Move move) {
        return currentLegalMoves.contains(move);
    }

    private boolean isClickable(Move move) {
        return move != null && currentState != null && !currentState.isGameOver() && isPreviewLegal(move);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Color withAlpha(Color c, double alpha) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
    }
}