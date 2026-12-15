package org.project.quoridor.ai;

public class ExperimentRunner {

    public static void main(String[] args) {
        // TODO: Run 50+ alternating-side games for Easy vs Medium, Easy vs Hard, and Medium vs Hard
        //       NOTE (Easy / automated games): Enforce a max-ply turn cap (e.g., 200 plies -> draw/abort)
        //       so random/greedy EasyAI games cannot loop indefinitely, and record random seeds for reproducibility.
        // TODO: Verify Hard AI win rates against Random (>= 90%) and Greedy (>= 70%)
        // TODO: Compare average nodes searched on 20+ board positions (Minimax vs Alpha-Beta vs Move Ordering)
        //       IMPORTANT (Section 3.5 fairness): Ensure MediumAI and HardAI.chooseMoveFixedDepth() search
        //       the exact same candidate move set at the same depth (no extra move-filtering in fixed-depth mode)
        //       so node-count savings reflect pure Alpha-Beta pruning and move ordering.
        // TODO: Record average Iterative Deepening depth reached by Hard AI within the 2s limit and print summary tables
    }
}