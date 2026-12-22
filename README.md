# Quoridor with Classical AI

A two-player desktop implementation of Quoridor built in Java 23 and JavaFX 21 for CSE472s (Fall 2026). It supports local two-player matches and three classical AI levels, along with hover previews, undo/redo, and save/load support.

[Watch the demo video](https://drive.google.com/file/d/1X_WmoPzq6StcQ2wJKOw5NZOqlj7pE1Vi/view)

## About the game

Quoridor is played on a 9x9 grid where each player starts at the center of their own base line with 10 walls. The first player to reach any square on the opposite base line wins. On each turn, a player either moves one pawn or places one wall.

- **Moving:** Move one square orthogonally. Pawns cannot cross walls or land on the opponent's square.
- **Jumping:** When the two pawns are adjacent, you may jump straight over the opponent if no wall blocks the landing square. If a wall or the board edge blocks the straight jump, you may move diagonally around the opponent instead.
- **Walls:** Each wall spans two squares along the grooves between tiles. Walls cannot overlap, cross another wall, or move after placement.
- **Path rule:** A wall may never completely block either player from reaching their goal. A Breadth-First Search (BFS) check verifies that both players keep a valid path before placing a wall.

## Screenshots

![Starting board and sidebar HUD](docs/screenshots/board-start.png)

![Mid-game wall placement hover preview](docs/screenshots/wall-placement.png)

![End-of-game winner banner](docs/screenshots/game-over.png)

## Features

- **Game modes:** Human vs Human on the same computer, and Human vs Computer.
- **Easy AI:** Supports both Random (uniformly random legal move) and Greedy (pawn move minimizing the shortest path to the goal).
- **Medium AI:** Fixed-depth Minimax at depth 3 using the shared evaluation function.
- **Hard AI:** Minimax with Alpha-Beta pruning, iterative deepening, and move ordering within a 1900 ms limit (under the 2-second cap).
- **Undo and redo:** Steps back and forward cleanly, undoing 2 plies in Human vs Computer mode so control returns to the human player.
- **Save and load:** Stores matches in plain-text `.qsave` files and replays every move on load to verify legality.
- **Custom games:** Select 5x5, 7x7, or 9x9 boards and 0 to 20 walls per player from the sidebar.
- **Move ordering:** Dedicated `MoveOrderer` class benchmarked against plain Alpha-Beta in `ExperimentRunner`.

## Controls

| Input | Action |
| --- | --- |
| Left-click a highlighted tile | Move the active pawn |
| Left-click a groove intersection | Place a wall when the preview is green |
| `W` | Toggle between Move Pawn and Place Wall mode |
| `R` or right-click | Rotate the wall (horizontal / vertical) |
| `Esc` | Return to Move Pawn mode |
| `Ctrl+Z` / Undo button | Undo the last move |
| `Ctrl+Y` / Redo button | Redo an undone move |
| Save Game / Load Game | Save or reopen a `.qsave` match |
| New Game / Reset | Start a new match with the selected sidebar settings |

In Human vs Computer games, Player 1 starts at the bottom and moves upward while the computer starts at the top and moves downward. Hover previews appear in green for legal moves and red for illegal moves (or while the AI is thinking).

## How to run

### Option 1: Windows executable (no Java required)

A portable Windows build will be available on [GitHub Releases](https://github.com/learnaholic-bit/Quoridor-AI-Fall2026/releases/tag/v1.0.0):

1. Download `Quoridor-win-x64.zip` from the Releases page.
2. Extract the `Quoridor` folder to a local directory.
3. Run `Quoridor.exe` inside the extracted folder.

### Option 2: Run from source

Requires JDK 23. The Maven Wrapper is included, so a separate Maven installation is not needed.

- **Windows:** `.\mvnw.cmd javafx:run`
- **macOS / Linux:** `./mvnw javafx:run`
- **IntelliJ IDEA:** Open the repository and use one of the shared run configurations in `.run/` (`Quoridor UI`, `Experiment Runner`, or `All Tests`).

### Tests, experiments, and building the executable

- **Unit tests (40 JUnit 5 tests):**
  `.\mvnw.cmd test`
- **AI benchmarks (Section 3.5):**
  Run `Experiment Runner` from IntelliJ. CSV outputs are saved to `target/experiment-results/`. Optional flags can be passed to customize a run, for example:
  `--only=all --games=50 --positions=20 --pruning-depth=2 --medium-depth=3 --hard-time-ms=1900 --max-plies=200 --seed=4722026 --threads=1 --out=target/experiment-results`
- **Building the Windows `.exe` and release zip:**
  With JDK 23 (including `jpackage`) on `PATH`, run `.\build.bat` to generate `dist\Quoridor\Quoridor.exe` and `dist\Quoridor-win-x64.zip`.

## Project structure

Game state, rules, AI, and UI are separated into four packages under `src/main/java/org/project/quoridor/`.

```mermaid
flowchart TD
    Main["Main"] --> BoardView["ui.BoardView"]
    Main --> GameController["ui.GameController"]
    GameController --> BoardView
    GameController --> AI["ai: EasyAI, MediumAI, HardAI"]
    ExperimentRunner["ai.ExperimentRunner"] --> AI
    HardAI["ai.HardAI"] --> MoveOrderer["ai.MoveOrderer"]
    AI --> BoardEvaluator["ai.BoardEvaluator"]
    MoveOrderer --> PathFinder["rules.PathFinder"]
    BoardEvaluator --> PathFinder
    BoardEvaluator --> RuleEngine["rules.RuleEngine"]
    GameController --> RuleEngine
    AI --> RuleEngine
    RuleEngine --> PathFinder
    RuleEngine --> Model["model: BoardState, Move, Position, Player"]
    PathFinder --> Model
    BoardView --> Model
```

- **`model/`:** Core data and board state (`BoardState`, `Direction`, `GameMode`, `Move`, `MoveRecord`, `Player`, `Position`).
- **`rules/`:** Move legality, jumping, wall overlap and crossing checks, and BFS path enforcement (`RuleEngine`, `PathFinder`).
- **`ai/`:** Evaluation heuristic, all three AI levels, move ordering, and the benchmark runner (`BoardEvaluator`, `EasyAI`, `MediumAI`, `HardAI`, `MoveOrderer`, `ExperimentRunner`).
- **`ui/`:** Canvas rendering, mouse mapping, turn management, async AI turns, undo/redo, and save/load (`BoardView`, `GameController`).
- **`Main.java`:** JavaFX window, sidebar HUD, keyboard shortcuts, and file dialogs.
- **`src/test/java/org/project/quoridor/`:** JUnit 5 tests covering the model, rules, all AI levels, and controller persistence.

## Team

- George Medhat Makram, ID: 2200291
- Hania Mohamed Elsayed, ID: 2201471
- Mark Amir Ayad, ID: 2300453
- Mina Magdy Fayez, ID: 2200675
- Sohaila Tamer Ali, ID: 2200154
