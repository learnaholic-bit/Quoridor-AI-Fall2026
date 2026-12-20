package org.project.quoridor.ai;

import org.project.quoridor.model.BoardState;
import org.project.quoridor.model.Move;
import org.project.quoridor.model.Player;
import org.project.quoridor.rules.PathFinder;
import org.project.quoridor.rules.RuleEngine;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongFunction;

/**
 * Automated benchmark and experiment harness for Section 3.5 of the Quoridor project report.
 *
 * <p>Runs and prints report-ready summary tables (and writes CSV files under
 * {@code target/experiment-results} by default) for:
 * <ol>
 *   <li><b>Pruning comparison</b> across 20+ diverse board positions at the exact same fixed depth
 *       and identical candidate move set: plain Minimax ({@link MediumAI}), plain Alpha-Beta
 *       ({@code HardAI(false)}), and Alpha-Beta with Move Ordering ({@code HardAI(true)}).</li>
 *   <li><b>Iterative deepening depth</b> reached by {@link HardAI} within the 2-second cap across
 *       the benchmark positions (and during full games).</li>
 *   <li><b>Win rates &amp; strength targets</b> over 50+ alternating-side games per matchup with a
 *       max-ply cap and logged random seeds for reproducibility:
 *       <ul>
 *         <li>Easy (Random) vs Medium</li>
 *         <li>Easy (Greedy) vs Medium</li>
 *         <li>Easy (Random) vs Hard (target: Hard &gt;= 90%)</li>
 *         <li>Easy (Greedy) vs Hard (target: Hard &gt;= 70%)</li>
 *         <li>Medium vs Hard</li>
 *       </ul>
 *   </li>
 * </ol>
 *
 * <p>Optional CLI arguments:
 * {@code --games=50 --positions=20 --pruning-depth=2 --medium-depth=3 --hard-time-ms=1900}
 * {@code --max-plies=200 --seed=4722026 --threads=1 --only=all|pruning|id|winrates --out=target/experiment-results}
 */
public class ExperimentRunner {
    private static final int DEFAULT_GAMES_PER_MATCHUP = 50;
    private static final int DEFAULT_PRUNING_POSITIONS = 20;
    private static final int DEFAULT_PRUNING_DEPTH = 2;
    private static final int DEFAULT_MEDIUM_DEPTH = 3;
    private static final long DEFAULT_HARD_TIME_LIMIT_MS = HardAI.TIME_LIMIT_MS;
    private static final int DEFAULT_MAX_PLIES = 200;
    private static final long DEFAULT_BASE_SEED = 472_2026L;

    public static void main(String[] args) {
        Config config = Config.parse(args);
        BoardEvaluator evaluator = new BoardEvaluator();

        System.out.println("========================================================================");
        System.out.println("  Quoridor AI Experiment Runner (CSE472s Section 3.5 Benchmarks)");
        System.out.println("========================================================================");
        System.out.printf(Locale.US,
                "Config: games=%d, positions=%d, pruningDepth=%d, mediumDepth=%d, hardTimeLimitMs=%d, "
                        + "maxPlies=%d, baseSeed=%d, threads=%d, only=%s, out=%s%n%n",
                config.gamesPerMatchup, config.pruningPositions, config.pruningDepth,
                config.mediumDepth, config.hardTimeLimitMs, config.maxPlies,
                config.baseSeed, config.threads, config.only, config.outputDir);

        List<BenchmarkPosition> positions = generateBenchmarkPositions(config.pruningPositions, config.baseSeed);

        if ("all".equals(config.only) || "pruning".equals(config.only)) {
            List<PruningRow> pruningRows = runPruningComparison(positions, config.pruningDepth, evaluator);
            printPruningSummary(pruningRows, config.pruningDepth);
            writeCsv(config.outputDir.resolve("pruning_comparison.csv"), buildPruningCsv(pruningRows));
        }

        if ("all".equals(config.only) || "id".equals(config.only)) {
            List<IterativeDeepeningRow> idRows = runIterativeDeepeningBenchmark(
                    positions, config.hardTimeLimitMs, evaluator);
            printIterativeDeepeningSummary(idRows, config.hardTimeLimitMs);
            writeCsv(config.outputDir.resolve("iterative_deepening.csv"), buildIterativeDeepeningCsv(idRows));
        }

        if ("all".equals(config.only) || "winrates".equals(config.only)
                || "easy-medium".equals(config.only) || "random-hard".equals(config.only)
                || "greedy-hard".equals(config.only) || "medium-hard".equals(config.only)) {
            List<MatchupSummary> summaries = runSelectedWinRateMatchups(config, evaluator);
            printWinRateSummary(summaries);
            writeCsv(config.outputDir.resolve("win_rates.csv"), buildWinRateCsv(summaries));
        }
    }

    /**
     * Generates diverse, realistic 9x9 Quoridor positions spanning opening, early-game,
     * mid-game (with walls), and late-game phases using a deterministic seed.
     */
    private static List<BenchmarkPosition> generateBenchmarkPositions(int count, long seed) {
        Random rng = new Random(seed);
        List<BenchmarkPosition> positions = new ArrayList<>(count);

        // Position 1: standard opening board
        positions.add(new BenchmarkPosition(1, "Opening (ply 0)", new BoardState()));

        // Target ply counts across early, mid, and late game for variety
        int[] targetPlies = { 2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24, 26, 28, 30 };
        int index = 2;
        int attempts = 0;

        while (positions.size() < count && attempts < count * 30) {
            int targetPly = targetPlies[attempts % targetPlies.length];
            attempts++;
            BoardState state = new BoardState();
            EasyAI greedy = createEasyAI(true, seed + attempts * 31L);
            EasyAI random = createEasyAI(false, seed + attempts * 97L);

            boolean reached = true;
            for (int ply = 0; ply < targetPly; ply++) {
                if (state.isGameOver()) {
                    reached = false;
                    break;
                }
                // Mix greedy pawn progress (55%) and random wall/pawn moves (45%) to build realistic wall structures.
                Move move = (rng.nextDouble() < 0.55)
                        ? greedy.chooseMove(state)
                        : random.chooseMove(state);
                if (move == null) {
                    reached = false;
                    break;
                }
                state.applyMove(move);
            }

            if (reached && !state.isGameOver()
                    && PathFinder.shortestPathLength(state, state.getCurrentPlayer()) > 1) {
                int wallsUsed = (2 * state.getInitialWalls())
                        - state.getWallsRemaining(0)
                        - state.getWallsRemaining(1);
                String phase = targetPly <= 8 ? "Early" : (targetPly <= 20 ? "Mid" : "Late");
                String label = String.format(Locale.US, "%s (ply %d, walls %d)", phase, targetPly, wallsUsed);
                positions.add(new BenchmarkPosition(index++, label, state));
            }
        }

        if (positions.size() < count) {
            throw new IllegalStateException(
                    "Generated only " + positions.size() + " of " + count + " benchmark positions");
        }
        return positions;
    }

    /**
     * Compares plain Minimax ({@link MediumAI}), plain Alpha-Beta ({@code HardAI(false)}),
     * and Alpha-Beta with Move Ordering ({@code HardAI(true)}) on the exact same positions,
     * fixed depth, and legal move set.
     */
    private static List<PruningRow> runPruningComparison(List<BenchmarkPosition> positions,
                                                         int depth, BoardEvaluator evaluator) {
        System.out.printf(Locale.US, "--- Running Pruning Comparison (%d positions, depth=%d) ---%n",
                positions.size(), depth);

        MediumAI minimax = new MediumAI(depth, evaluator);
        HardAI plainAB = new HardAI(false, evaluator);
        HardAI orderedAB = new HardAI(true, evaluator);

        List<PruningRow> rows = new ArrayList<>(positions.size());
        for (BenchmarkPosition pos : positions) {
            BoardState s1 = pos.state().copy();
            long t0 = System.nanoTime();
            minimax.chooseMove(s1);
            double minimaxMs = (System.nanoTime() - t0) / 1_000_000.0;
            int minimaxNodes = minimax.getLastNodesSearched();

            BoardState s2 = pos.state().copy();
            long t1 = System.nanoTime();
            plainAB.chooseMoveFixedDepth(s2, depth);
            double plainABMs = (System.nanoTime() - t1) / 1_000_000.0;
            int plainABNodes = plainAB.getLastNodesSearched();

            BoardState s3 = pos.state().copy();
            long t2 = System.nanoTime();
            orderedAB.chooseMoveFixedDepth(s3, depth);
            double orderedABMs = (System.nanoTime() - t2) / 1_000_000.0;
            int orderedABNodes = orderedAB.getLastNodesSearched();

            rows.add(new PruningRow(
                    pos.index(), pos.label(),
                    minimaxNodes, plainABNodes, orderedABNodes,
                    minimaxMs, plainABMs, orderedABMs
            ));
        }
        return rows;
    }

    private static void printPruningSummary(List<PruningRow> rows, int depth) {
        System.out.printf(Locale.US, "%n[Experiment 1: Alpha-Beta & Move Ordering Pruning at Depth %d]%n", depth);
        System.out.println("Pos | Phase                     |  Minimax | Plain AB | Ordered AB | AB Savings | Ordered Savings | Order vs AB");
        System.out.println("----+---------------------------+----------+----------+------------+------------+-----------------+------------");

        long sumMinimax = 0;
        long sumPlainAB = 0;
        long sumOrderedAB = 0;
        double sumMinimaxMs = 0;
        double sumPlainABMs = 0;
        double sumOrderedABMs = 0;

        for (PruningRow r : rows) {
            sumMinimax += r.minimaxNodes();
            sumPlainAB += r.plainABNodes();
            sumOrderedAB += r.orderedABNodes();
            sumMinimaxMs += r.minimaxMs();
            sumPlainABMs += r.plainABMs();
            sumOrderedABMs += r.orderedABMs();

            System.out.printf(Locale.US,
                    "%3d | %-25s | %8d | %8d | %10d | %9.2f%% | %14.2f%% | %10.2f%%%n",
                    r.positionIndex(), r.label(),
                    r.minimaxNodes(), r.plainABNodes(), r.orderedABNodes(),
                    pctReduction(r.minimaxNodes(), r.plainABNodes()),
                    pctReduction(r.minimaxNodes(), r.orderedABNodes()),
                    pctReduction(r.plainABNodes(), r.orderedABNodes()));
        }

        double n = Math.max(1, rows.size());
        double avgMinimax = sumMinimax / n;
        double avgPlainAB = sumPlainAB / n;
        double avgOrderedAB = sumOrderedAB / n;

        System.out.println("----+---------------------------+----------+----------+------------+------------+-----------------+------------");
        System.out.printf(Locale.US,
                "AVG | %-25s | %8.1f | %8.1f | %10.1f | %9.2f%% | %14.2f%% | %10.2f%%%n",
                rows.size() + " positions",
                avgMinimax, avgPlainAB, avgOrderedAB,
                pctReduction(avgMinimax, avgPlainAB),
                pctReduction(avgMinimax, avgOrderedAB),
                pctReduction(avgPlainAB, avgOrderedAB));
        System.out.printf(Locale.US,
                "Average time per move: Minimax=%.2fms, Plain AB=%.2fms, Ordered AB=%.2fms%n%n",
                sumMinimaxMs / n, sumPlainABMs / n, sumOrderedABMs / n);
    }

    /**
     * Measures Iterative Deepening depth reached within the time limit for both
     * plain Alpha-Beta and Move-Ordered Alpha-Beta across the benchmark positions.
     */
    private static List<IterativeDeepeningRow> runIterativeDeepeningBenchmark(
            List<BenchmarkPosition> positions, long timeLimitMs, BoardEvaluator evaluator) {
        System.out.printf(Locale.US, "--- Running Iterative Deepening Benchmark (%d positions, limit=%dms) ---%n",
                positions.size(), timeLimitMs);

        HardAI plainHard = new HardAI(false, evaluator, timeLimitMs);
        HardAI orderedHard = new HardAI(true, evaluator, timeLimitMs);

        // Brief JVM warmup so JIT compilation does not skew position #1.
        orderedHard.chooseMove(new BoardState());

        List<IterativeDeepeningRow> rows = new ArrayList<>(positions.size());
        for (BenchmarkPosition pos : positions) {
            long t0 = System.currentTimeMillis();
            Move plainMove = plainHard.chooseMove(pos.state().copy());
            long plainElapsed = System.currentTimeMillis() - t0;

            long t1 = System.currentTimeMillis();
            Move orderedMove = orderedHard.chooseMove(pos.state().copy());
            long orderedElapsed = System.currentTimeMillis() - t1;

            rows.add(new IterativeDeepeningRow(
                    pos.index(), pos.label(),
                    plainHard.getLastDepthReached(), plainHard.getLastNodesSearched(), plainElapsed,
                    plainMove != null && RuleEngine.isValidMove(pos.state(), plainMove),
                    orderedHard.getLastDepthReached(), orderedHard.getLastNodesSearched(), orderedElapsed,
                    orderedMove != null && RuleEngine.isValidMove(pos.state(), orderedMove)
            ));
        }
        return rows;
    }

    private static void printIterativeDeepeningSummary(List<IterativeDeepeningRow> rows, long timeLimitMs) {
        System.out.printf(Locale.US, "%n[Experiment 2: Iterative Deepening Depth within %dms Limit (Cap: 2000ms)]%n",
                timeLimitMs);
        System.out.println("Pos | Phase                     | Plain Depth | Plain Nodes | Plain ms | Ordered Depth | Ordered Nodes | Ordered ms");
        System.out.println("----+---------------------------+-------------+-------------+----------+---------------+---------------+-----------");

        int sumPlainDepth = 0;
        int sumOrderedDepth = 0;
        int minOrderedDepth = Integer.MAX_VALUE;
        int maxOrderedDepth = 0;
        long sumOrderedNodes = 0;
        long maxOrderedMs = 0;
        boolean allLegal = true;

        for (IterativeDeepeningRow r : rows) {
            sumPlainDepth += r.plainDepth();
            sumOrderedDepth += r.orderedDepth();
            minOrderedDepth = Math.min(minOrderedDepth, r.orderedDepth());
            maxOrderedDepth = Math.max(maxOrderedDepth, r.orderedDepth());
            sumOrderedNodes += r.orderedNodes();
            maxOrderedMs = Math.max(maxOrderedMs, r.orderedElapsedMs());
            allLegal = allLegal && r.plainLegal() && r.orderedLegal();

            System.out.printf(Locale.US,
                    "%3d | %-25s | %11d | %11d | %8d | %13d | %13d | %10d%n",
                    r.positionIndex(), r.label(),
                    r.plainDepth(), r.plainNodes(), r.plainElapsedMs(),
                    r.orderedDepth(), r.orderedNodes(), r.orderedElapsedMs());
        }

        double n = Math.max(1, rows.size());
        System.out.println("----+---------------------------+-------------+-------------+----------+---------------+---------------+-----------");
        System.out.printf(Locale.US,
                "AVG | %-25s | %11.2f |             |          | %13.2f | %13.1f | max=%dms%n",
                rows.size() + " positions",
                sumPlainDepth / n, sumOrderedDepth / n, sumOrderedNodes / n, maxOrderedMs);
        System.out.printf(Locale.US,
                "Hard AI (Move Ordering) depth range: min=%d, max=%d, avg=%.2f | All moves legal: %s | Max time <= 2000ms: %s%n%n",
                minOrderedDepth, maxOrderedDepth, sumOrderedDepth / n, allLegal, maxOrderedMs <= 2000);
    }

    /**
     * Runs the selected alternating-side win-rate matchups (all matchups when {@code --only=all|winrates}).
     */
    private static List<MatchupSummary> runSelectedWinRateMatchups(Config config, BoardEvaluator evaluator) {
        List<MatchupSummary> summaries = new ArrayList<>();
        boolean runAll = "all".equals(config.only) || "winrates".equals(config.only);

        if (runAll || "easy-medium".equals(config.only)) {
            summaries.add(runMatchup(
                    "Easy (Random) vs Medium",
                    "Easy (Random)",
                    "Medium (d=" + config.mediumDepth + ")",
                    seed -> createEasyAI(false, seed),
                    seed -> new MediumAI(config.mediumDepth, evaluator),
                    config.gamesPerMatchup, config.maxPlies, config.baseSeed + 10_000L,
                    config.threads, Double.NaN
            ));

            summaries.add(runMatchup(
                    "Easy (Greedy) vs Medium",
                    "Easy (Greedy)",
                    "Medium (d=" + config.mediumDepth + ")",
                    seed -> createEasyAI(true, seed),
                    seed -> new MediumAI(config.mediumDepth, evaluator),
                    config.gamesPerMatchup, config.maxPlies, config.baseSeed + 20_000L,
                    config.threads, Double.NaN
            ));
        }

        if (runAll || "random-hard".equals(config.only)) {
            summaries.add(runMatchup(
                    "Easy (Random) vs Hard",
                    "Easy (Random)",
                    "Hard (ID+AB+MO)",
                    seed -> createEasyAI(false, seed),
                    seed -> new HardAI(true, evaluator, config.hardTimeLimitMs),
                    config.gamesPerMatchup, config.maxPlies, config.baseSeed + 30_000L,
                    config.threads, 90.0
            ));
        }

        if (runAll || "greedy-hard".equals(config.only)) {
            summaries.add(runMatchup(
                    "Easy (Greedy) vs Hard",
                    "Easy (Greedy)",
                    "Hard (ID+AB+MO)",
                    seed -> createEasyAI(true, seed),
                    seed -> new HardAI(true, evaluator, config.hardTimeLimitMs),
                    config.gamesPerMatchup, config.maxPlies, config.baseSeed + 40_000L,
                    config.threads, 70.0
            ));
        }

        if (runAll || "medium-hard".equals(config.only)) {
            summaries.add(runMatchup(
                    "Medium vs Hard",
                    "Medium (d=" + config.mediumDepth + ")",
                    "Hard (ID+AB+MO)",
                    seed -> new MediumAI(config.mediumDepth, evaluator),
                    seed -> new HardAI(true, evaluator, config.hardTimeLimitMs),
                    config.gamesPerMatchup, config.maxPlies, config.baseSeed + 50_000L,
                    config.threads, Double.NaN
            ));
        }

        return summaries;
    }

    /**
     * Plays {@code numGames} games with sides alternating every game (even index: A is P0,
     * odd index: B is P0) and enforces {@code maxPlies} to guarantee termination.
     */
    private static MatchupSummary runMatchup(String matchupName,
                                             String nameA, String nameB,
                                             LongFunction<Player> factoryA,
                                             LongFunction<Player> factoryB,
                                             int numGames, int maxPlies,
                                             long seedStart, int threads,
                                             double targetWinRateB) {
        System.out.printf(Locale.US, "--- Running Matchup: %s (%d games, alternating sides, seedStart=%d) ---%n",
                matchupName, numGames, seedStart);

        List<GameResult> results = new ArrayList<>(numGames);
        if (threads <= 1) {
            for (int g = 0; g < numGames; g++) {
                long gameSeed = seedStart + g;
                boolean aStarts = (g % 2 == 0);
                GameResult result = playSingleGame(g + 1, gameSeed, aStarts, factoryA, factoryB, maxPlies);
                results.add(result);
                if ((g + 1) % 10 == 0 || g + 1 == numGames) {
                    System.out.printf(Locale.US, "  Progress [%s]: %d/%d games finished%n",
                            matchupName, g + 1, numGames);
                }
            }
        } else {
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            AtomicInteger finishedCount = new AtomicInteger(0);
            try {
                List<Callable<GameResult>> tasks = new ArrayList<>(numGames);
                for (int g = 0; g < numGames; g++) {
                    final int gameNumber = g + 1;
                    final long gameSeed = seedStart + g;
                    final boolean aStarts = (g % 2 == 0);
                    tasks.add(() -> {
                        GameResult res = playSingleGame(gameNumber, gameSeed, aStarts, factoryA, factoryB, maxPlies);
                        int done = finishedCount.incrementAndGet();
                        if (done % 10 == 0 || done == numGames) {
                            System.out.printf(Locale.US, "  Progress [%s]: %d/%d games finished%n",
                                    matchupName, done, numGames);
                        }
                        return res;
                    });
                }
                List<Future<GameResult>> futures = pool.invokeAll(tasks);
                for (Future<GameResult> future : futures) {
                    results.add(future.get());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Experiment execution interrupted", e);
            } catch (ExecutionException e) {
                throw new RuntimeException("Error during automated game execution", e.getCause());
            } finally {
                pool.shutdownNow();
            }
        }

        int winsA = 0;
        int winsB = 0;
        int draws = 0;
        int totalPlies = 0;
        long totalHardDepth = 0;
        int totalHardMoves = 0;

        for (GameResult r : results) {
            totalPlies += r.plies();
            totalHardDepth += r.hardDepthSum();
            totalHardMoves += r.hardMoveCount();
            if (r.winnerSide() == 0) {
                winsA++;
            } else if (r.winnerSide() == 1) {
                winsB++;
            } else {
                draws++;
            }
        }

        double winRateA = 100.0 * winsA / numGames;
        double winRateB = 100.0 * winsB / numGames;
        double avgPlies = (double) totalPlies / numGames;
        double avgHardDepth = totalHardMoves > 0 ? (double) totalHardDepth / totalHardMoves : 0.0;

        return new MatchupSummary(
                matchupName, nameA, nameB, numGames, seedStart,
                winsA, winsB, draws, winRateA, winRateB,
                avgPlies, avgHardDepth, targetWinRateB
        );
    }

    /**
     * Simulates a single 2-player Quoridor game.
     *
     * @return {@code winnerSide == 0} if A won, {@code 1} if B won, {@code -1} if draw/ply-cap reached.
     */
    private static GameResult playSingleGame(int gameNumber, long gameSeed, boolean aStarts,
                                             LongFunction<Player> factoryA,
                                             LongFunction<Player> factoryB,
                                             int maxPlies) {
        BoardState state = new BoardState();
        Player playerA = factoryA.apply(gameSeed * 2L);
        Player playerB = factoryB.apply(gameSeed * 2L + 1L);
        Player[] seats = aStarts ? new Player[] { playerA, playerB } : new Player[] { playerB, playerA };

        int plies = 0;
        long hardDepthSum = 0;
        int hardMoveCount = 0;

        while (!state.isGameOver() && plies < maxPlies) {
            int current = state.getCurrentPlayer();
            Player mover = seats[current];
            Move move = mover.chooseMove(state.copy());

            if (move == null || !RuleEngine.isValidMove(state, move)) {
                throw new IllegalStateException(
                        "Illegal or null move returned in game #" + gameNumber
                                + " (seed=" + gameSeed + ", ply=" + plies + "): " + move);
            }

            if (mover instanceof HardAI hard) {
                hardDepthSum += hard.getLastDepthReached();
                hardMoveCount++;
            }

            state.applyMove(move);
            plies++;
        }

        int winner = state.getWinner();
        int winnerSide;
        if (winner == -1) {
            winnerSide = -1; // Draw / max-ply cap reached
        } else if (aStarts) {
            winnerSide = (winner == 0) ? 0 : 1;
        } else {
            winnerSide = (winner == 0) ? 1 : 0;
        }

        return new GameResult(gameNumber, gameSeed, winnerSide, plies, hardDepthSum, hardMoveCount);
    }

    private static void printWinRateSummary(List<MatchupSummary> summaries) {
        System.out.println("\n[Experiment 3: Alternating-Side Win Rates & Strength Targets]");
        System.out.println("Matchup                 | Games | Wins A | Wins B | Draws | Win% A | Win% B | Avg Plies | Avg Hard Depth | Target");
        System.out.println("------------------------+-------+--------+--------+-------+--------+--------+-----------+----------------+--------------");

        for (MatchupSummary s : summaries) {
            String targetText;
            if (Double.isNaN(s.targetWinRateB())) {
                targetText = "-";
            } else {
                boolean met = s.winRateB() >= s.targetWinRateB();
                targetText = String.format(Locale.US, ">=%.0f%% (%s)",
                        s.targetWinRateB(), met ? "PASS" : "MISS");
            }
            String depthText = s.avgHardDepth() > 0
                    ? String.format(Locale.US, "%.2f", s.avgHardDepth())
                    : "-";

            System.out.printf(Locale.US,
                    "%-23s | %5d | %6d | %6d | %5d | %5.1f%% | %5.1f%% | %9.1f | %14s | %s%n",
                    s.matchupName(), s.games(), s.winsA(), s.winsB(), s.draws(),
                    s.winRateA(), s.winRateB(), s.avgPlies(), depthText, targetText);
        }
        System.out.println();
    }

    /**
     * Instantiates {@link EasyAI} using its seeded constructor {@code EasyAI(boolean, long)}
     * when available, falling back cleanly to {@code EasyAI(boolean)}.
     */
    private static EasyAI createEasyAI(boolean useGreedy, long seed) {
        try {
            Constructor<EasyAI> seeded = EasyAI.class.getConstructor(boolean.class, long.class);
            return seeded.newInstance(useGreedy, seed);
        } catch (ReflectiveOperationException ignored) {
            return new EasyAI(useGreedy);
        }
    }

    private static double pctReduction(double baseline, double optimized) {
        if (baseline <= 0.0) {
            return 0.0;
        }
        return 100.0 * (baseline - optimized) / baseline;
    }

    private static String buildPruningCsv(List<PruningRow> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("position,label,minimax_nodes,plain_ab_nodes,ordered_ab_nodes,")
          .append("ab_savings_pct,ordered_savings_pct,order_vs_ab_pct,")
          .append("minimax_ms,plain_ab_ms,ordered_ab_ms\n");
        for (PruningRow r : rows) {
            sb.append(String.format(Locale.US,
                    "%d,\"%s\",%d,%d,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                    r.positionIndex(), r.label(),
                    r.minimaxNodes(), r.plainABNodes(), r.orderedABNodes(),
                    pctReduction(r.minimaxNodes(), r.plainABNodes()),
                    pctReduction(r.minimaxNodes(), r.orderedABNodes()),
                    pctReduction(r.plainABNodes(), r.orderedABNodes()),
                    r.minimaxMs(), r.plainABMs(), r.orderedABMs()));
        }
        return sb.toString();
    }

    private static String buildIterativeDeepeningCsv(List<IterativeDeepeningRow> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("position,label,plain_depth,plain_nodes,plain_ms,ordered_depth,ordered_nodes,ordered_ms\n");
        for (IterativeDeepeningRow r : rows) {
            sb.append(String.format(Locale.US,
                    "%d,\"%s\",%d,%d,%d,%d,%d,%d%n",
                    r.positionIndex(), r.label(),
                    r.plainDepth(), r.plainNodes(), r.plainElapsedMs(),
                    r.orderedDepth(), r.orderedNodes(), r.orderedElapsedMs()));
        }
        return sb.toString();
    }

    private static String buildWinRateCsv(List<MatchupSummary> summaries) {
        StringBuilder sb = new StringBuilder();
        sb.append("matchup,player_a,player_b,games,seed_start,wins_a,wins_b,draws,win_rate_a_pct,win_rate_b_pct,avg_plies,avg_hard_depth\n");
        for (MatchupSummary s : summaries) {
            sb.append(String.format(Locale.US,
                    "\"%s\",\"%s\",\"%s\",%d,%d,%d,%d,%d,%.2f,%.2f,%.2f,%.2f%n",
                    s.matchupName(), s.nameA(), s.nameB(), s.games(), s.seedStart(),
                    s.winsA(), s.winsB(), s.draws(),
                    s.winRateA(), s.winRateB(), s.avgPlies(), s.avgHardDepth()));
        }
        return sb.toString();
    }

    private static void writeCsv(Path path, String content) {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, content, StandardCharsets.UTF_8);
            System.out.println("Saved CSV: " + path.toAbsolutePath());
        } catch (IOException e) {
            System.err.println("Warning: could not write CSV " + path + ": " + e.getMessage());
        }
    }

    private record BenchmarkPosition(int index, String label, BoardState state) {}

    private record PruningRow(int positionIndex, String label,
                              int minimaxNodes, int plainABNodes, int orderedABNodes,
                              double minimaxMs, double plainABMs, double orderedABMs) {}

    private record IterativeDeepeningRow(int positionIndex, String label,
                                         int plainDepth, int plainNodes, long plainElapsedMs, boolean plainLegal,
                                         int orderedDepth, int orderedNodes, long orderedElapsedMs, boolean orderedLegal) {}

    private record GameResult(int gameNumber, long seed, int winnerSide, int plies,
                              long hardDepthSum, int hardMoveCount) {}

    private record MatchupSummary(String matchupName, String nameA, String nameB,
                                  int games, long seedStart,
                                  int winsA, int winsB, int draws,
                                  double winRateA, double winRateB,
                                  double avgPlies, double avgHardDepth,
                                  double targetWinRateB) {}

    private record Config(int gamesPerMatchup, int pruningPositions, int pruningDepth,
                          int mediumDepth, long hardTimeLimitMs, int maxPlies,
                          long baseSeed, int threads, String only, Path outputDir) {
        static Config parse(String[] args) {
            int games = DEFAULT_GAMES_PER_MATCHUP;
            int positions = DEFAULT_PRUNING_POSITIONS;
            int pruningDepth = DEFAULT_PRUNING_DEPTH;
            int mediumDepth = DEFAULT_MEDIUM_DEPTH;
            long hardTime = DEFAULT_HARD_TIME_LIMIT_MS;
            int maxPlies = DEFAULT_MAX_PLIES;
            long seed = DEFAULT_BASE_SEED;
            int threads = 1;
            String only = "all";
            Path out = Path.of("target", "experiment-results");

            if (args != null) {
                for (String arg : args) {
                    if (arg.startsWith("--games=")) {
                        games = Integer.parseInt(arg.substring("--games=".length()));
                    } else if (arg.startsWith("--positions=")) {
                        positions = Integer.parseInt(arg.substring("--positions=".length()));
                    } else if (arg.startsWith("--pruning-depth=")) {
                        pruningDepth = Integer.parseInt(arg.substring("--pruning-depth=".length()));
                    } else if (arg.startsWith("--medium-depth=")) {
                        mediumDepth = Integer.parseInt(arg.substring("--medium-depth=".length()));
                    } else if (arg.startsWith("--hard-time-ms=")) {
                        hardTime = Long.parseLong(arg.substring("--hard-time-ms=".length()));
                    } else if (arg.startsWith("--max-plies=")) {
                        maxPlies = Integer.parseInt(arg.substring("--max-plies=".length()));
                    } else if (arg.startsWith("--seed=")) {
                        seed = Long.parseLong(arg.substring("--seed=".length()));
                    } else if (arg.startsWith("--threads=")) {
                        threads = Math.max(1, Integer.parseInt(arg.substring("--threads=".length())));
                    } else if (arg.startsWith("--only=")) {
                        only = arg.substring("--only=".length()).toLowerCase(Locale.ROOT);
                    } else if (arg.startsWith("--out=")) {
                        out = Path.of(arg.substring("--out=".length()));
                    }
                }
            }
            return new Config(games, positions, pruningDepth, mediumDepth, hardTime,
                    maxPlies, seed, threads, only, out);
        }
    }
}
