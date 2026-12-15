# Quoridor Project: Team Roles

> **Scope:** 2-player standard Quoridor (9x9 default, 10 walls per player) with Classical AI. **No 4-player bonus.**
> **Selected Bonus Features:** Undo/Redo, Game Save/Load, Custom Board Size & Wall Counts, and AI Move Ordering.
> **Final Deliverables:** The Base Owner handles final integration, `README.md`, the Demo Video, and assembling the Project Report PDF (Role 3 writes the Evaluation Function section of the report).

---

## 1. File Ownership Matrix (Zero Overlap)

All 4 roles work in parallel on separate files. **Do not edit files outside your ownership.**

| Role | Files Owned | Focus Area | Grading Coverage |
| :--- | :--- | :--- | :--- |
| **Role 1: UI & Visual Experience** | `ui/BoardView.java`, `Main.java` | Board rendering, input mapping, sidebar HUD, custom size/walls UI | User Interface (15%), Custom Size/Walls Bonus |
| **Role 2: Controller, Persistence & Tests** | `ui/GameController.java`, `src/test/java/org/project/quoridor/ui/GameControllerTest.java` | Game flow, async AI turns, Undo/Redo, Save/Load, controller/persistence tests | Game Flow & Integration (25%), Undo/Redo & Save/Load Bonus, Code Quality (10%) |
| **Role 3: AI Core & Evaluator** | `ai/BoardEvaluator.java`, `ai/EasyAI.java`, `ai/MediumAI.java`, `src/test/java/org/project/quoridor/ai/EasyMediumAITest.java` | Heuristic design & tuning, Easy AI, Medium AI, AI unit tests, Report Section 3.4 | Easy & Medium AI (part of 15%), Evaluation Function (10%) |
| **Role 4: Hard AI & Experiments** | `ai/HardAI.java`, `ai/ExperimentRunner.java`, `src/test/java/org/project/quoridor/ai/HardAITest.java` | Alpha-Beta, Iterative Deepening, Move Ordering, Hard AI unit tests, automated benchmarks | Hard AI (part of 15%), Experiments & Analysis (10%), Move Ordering Bonus |
| **Base Owner** | Base setup, `README.md`, Demo Video, Final Report PDF | Integration, README, Demo Video, compiling the final Project Report PDF | Architecture, Integration, Documentation (15%) |

---

## 2. Detailed Role Breakdown

### Role 1: UI & Visual Experience
**Owns:** `src/main/java/org/project/quoridor/ui/BoardView.java`, `src/main/java/org/project/quoridor/Main.java`

- **Core Tasks:**
  - Implement `BoardView.render()` and `BoardView.pixelToMove(double mouseX, double mouseY)`:
    - Responsive `cellSize` supporting any `boardSize` (default 9x9) with clear wall grooves.
    - Highlight legal pawn moves from `currentLegalMoves` when `!wallMode`.
    - Draw placed horizontal and vertical walls (2 cells long, centered on grooves).
    - Draw translucent hover previews (`green` if legal, `red` if illegal) for pawn and wall mode.
    - Render Player 0 and Player 1 pawns clearly.
  - Build the `Main.java` layout and sidebar HUD:
    - Game mode selector (`Human vs Human`, `Human vs Computer`) and AI difficulty selector (`Easy - Random`, `Easy - Greedy`, `Medium`, `Hard`).
    - Wall mode toggle (`Move Pawn` / `Place Wall`), orientation toggle (`Horizontal` / `Vertical`), and keyboard shortcut (e.g., `R` to rotate).
    - Buttons wired to `GameController`: `New Game / Reset`, `Undo`, `Redo`, `Save Game`, `Load Game` (`FileChooser`).
    - Live HUD labels via `GameController` callbacks: current turn, walls remaining per player, and status messages (`"Invalid move"`, `"AI thinking..."`, `"Player X Wins!"`).
    - Call `controller.startNewGame(p1, p2, mode, boardSize, initialWalls)` so `GameMode` and board settings stay in sync.
- **Bonus Task:**
  - GUI selectors for **Custom Board Size** (e.g., 5x5, 7x7, 9x9) and **Initial Wall Count**.
- **Testing:**
  - Verify visually and interactively via the `Quoridor UI` IntelliJ run configuration (no headless JUnit UI tests required).

---

### Role 2: Game Controller, Persistence & Tests
**Owns:** `src/main/java/org/project/quoridor/ui/GameController.java`, `src/test/java/org/project/quoridor/ui/GameControllerTest.java`

- **Core Tasks:**
  - Implement `GameController` lifecycle:
    - `startNewGame(...)`: initialize `BoardState(boardSize, initialWalls)`, set `gameMode`, clear `undoStack`/`redoStack`, assign `players` (`null` = Human), update `BoardView` and callbacks, and trigger `runAITurnAsync()` if Player 0 is AI.
    - `onHumanMoveAttempt(Move)`: ignore input if `state == null`, `state.isGameOver()`, `aiThinking`, or current player is AI; validate via `RuleEngine.isValidMove(state, move)`; show status message on invalid move; save `previousPawnPos`, apply move, push `MoveRecord`, clear `redoStack`, refresh UI, check winner, or trigger `runAITurnAsync()`.
    - `runAITurnAsync()`: run `chooseMove(state.copy())` on a background JavaFX `Task`; lock input (`aiThinking = true`) while searching; apply the move on the FX Application Thread.
- **Bonus Tasks:**
  - Implement `undo()` and `redo()` (2-ply undo/redo in Human vs AI mode so control returns to the human player).
  - Implement `saveGame(File)` and `loadGame(File)` (save `GameMode`, `boardSize`, `initialWalls`, and ordered move history; reconstruct players and replay moves on load).
- **Testing Tasks (`GameControllerTest.java`):**
  - Complete the TODO test checklist in `GameControllerTest.java` (game init/callbacks, valid vs invalid move handling, Undo/Redo restoration, Save/Load round-trip) and remove `@Disabled` so `All Tests` passes.

---

### Role 3: AI Core & Evaluator
**Owns:** `src/main/java/org/project/quoridor/ai/BoardEvaluator.java`, `src/main/java/org/project/quoridor/ai/EasyAI.java`, `src/main/java/org/project/quoridor/ai/MediumAI.java`, `src/test/java/org/project/quoridor/ai/EasyMediumAITest.java`

- **Core Tasks:**
  - Implement `EasyAI`:
    - `useGreedy == false`: uniformly random legal move from `RuleEngine.getLegalMoves(state)`.
    - `useGreedy == true`: legal pawn move minimizing `PathFinder.shortestPathLength(...)` after the move (with safe tie-breaking).
  - Implement `BoardEvaluator.evaluate(BoardState state, int playerId)`:
    - Handle terminal win/loss states first.
    - Combine shortest path difference (`oppShortestPath - myShortestPath`), remaining walls difference (`myWalls - oppWalls`), and at least one additional justified feature (e.g., pawn mobility via `RuleEngine.getLegalPawnMoves` or jump advantage).
    - Fill in the tuned default weights in `BoardEvaluator()`.
  - Implement `MediumAI`:
    - Fixed-depth Minimax (`fixedDepth >= 3`) using `applyMove()` and `undoMove(move, prevPawnPos)` on a working `BoardState.copy()`.
    - Follow the documented node-counting convention in `MediumAI.java` so `lastNodesSearched` aligns with `HardAI`.
- **Testing Tasks (`EasyMediumAITest.java`):**
  - Complete the TODO test checklist in `EasyMediumAITest.java` (Easy Random/Greedy legality & path reduction, evaluator win/loss/progress scoring, weight-flip case, MediumAI node counting, state immutability, and 1-step win) and remove `@Disabled` so `All Tests` passes.
- **Report Section Ownership (Section 3.4: Evaluation Function):**
  - Author the complete **Evaluation Function** section of the report: explain each feature, justify why it was included and how its weight was chosen, and include **at least one concrete board example** showing how changing a weight changes the AI's chosen move.

---

### Role 4: Hard AI, Move Ordering & Experiments
**Owns:** `src/main/java/org/project/quoridor/ai/HardAI.java`, `src/main/java/org/project/quoridor/ai/ExperimentRunner.java`, `src/test/java/org/project/quoridor/ai/HardAITest.java`

- **Core Tasks:**
  - Implement `HardAI`:
    - **Minimax + Alpha-Beta Pruning + Iterative Deepening** (`depth = 1, 2, 3, ...`) within `TIME_LIMIT_MS = 1900` (under the 2000ms cap).
    - Periodically check elapsed time inside `alphaBeta`; abort cleanly on timeout so incomplete depth results never overwrite the last completed depth's `bestMove`, and always return a legal move.
    - Record `lastDepthReached` and `lastNodesSearched` using the shared convention documented in `HardAI.java`.
    - Implement `chooseMoveFixedDepth(BoardState state, int depth)` without the timer for exact-depth pruning comparisons against `MediumAI`.
  - **Bonus AI Innovation (`orderMoves`):**
    - Implement `orderMoves(BoardState state, List<Move> moves)` to improve Alpha-Beta cutoffs and compare against plain Alpha-Beta.
  - Implement `ExperimentRunner.main(...)` for all **Section 3.5** experiments:
    - **Win rates (>= 50 alternating-side games each):** `Easy (Random) vs Medium`, `Easy (Random) vs Hard` (target **>= 90%**), `Easy (Greedy) vs Hard` (target **>= 70%**), and `Medium vs Hard` (with a max-ply turn cap and logged random seeds).
    - **Pruning comparison (>= 20 positions, same depth and same candidate move set):** compare average `lastNodesSearched` across `MediumAI` (plain Minimax), `HardAI(false, ...)` (Alpha-Beta), and `HardAI(true, ...)` (Alpha-Beta + Move Ordering).
    - **Iterative deepening:** record average `lastDepthReached` within the 2s limit.
    - Output clean summary tables or CSVs ready for the report.
- **Testing Tasks (`HardAITest.java`):**
  - Complete the TODO test checklist in `HardAITest.java` (legal move within 2s cap, depth/node reporting, state immutability, 1-step win, and fixed-depth Alpha-Beta node reduction vs Minimax) and remove `@Disabled` so `All Tests` passes.
