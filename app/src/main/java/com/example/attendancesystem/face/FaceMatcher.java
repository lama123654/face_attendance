package com.example.attendancesystem.face;

import com.example.attendancesystem.network.FaceTemplate;

import java.util.List;

/**
 * Finds which enrolled employee a face belongs to.
 * For each employee, the best of their 5 samples counts. The top employee is
 * accepted only if their score is above the threshold AND clearly ahead of the
 * second-best employee; otherwise the face is "not recognised" (safer than guessing).
 *
 * Thresholds come from testing on the target phone: same person 0.85-0.92,
 * different people 0.08-0.17 (see the face test results).
 */
public final class FaceMatcher {

    public static final float THRESHOLD = 0.55f;
    public static final float MARGIN = 0.10f;

    private FaceMatcher() {
    }

    public static class Match {
        public final FaceTemplate employee; // null = not recognised
        public final float score;
        public final float secondScore;

        Match(FaceTemplate employee, float score, float secondScore) {
            this.employee = employee;
            this.score = score;
            this.secondScore = secondScore;
        }
    }

    public static Match find(float[] embedding, List<FaceTemplate> templates) {
        FaceTemplate best = null;
        float bestScore = -1f, secondScore = -1f;
        for (FaceTemplate t : templates) {
            if (!FaceEmbedder.MODEL_VERSION.equals(t.modelVersion) || t.embeddings == null) {
                continue; // samples from a different model can't be compared
            }
            float score = -1f;
            for (float[] sample : t.embeddings) {
                score = Math.max(score, FaceEmbedder.cosineSimilarity(embedding, sample));
            }
            if (score > bestScore) {
                secondScore = bestScore;
                bestScore = score;
                best = t;
            } else if (score > secondScore) {
                secondScore = score;
            }
        }
        boolean accepted = best != null && bestScore >= THRESHOLD && bestScore - secondScore >= MARGIN;
        return new Match(accepted ? best : null, bestScore, secondScore);
    }
}
