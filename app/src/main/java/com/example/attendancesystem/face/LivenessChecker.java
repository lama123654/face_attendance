package com.example.attendancesystem.face;

import com.example.attendancesystem.R;
import com.google.mlkit.vision.face.Face;

import java.security.SecureRandom;

/**
 * Active liveness: the person must do a randomly chosen action that a printed
 * photo can't do. It is fed every camera frame and watches the change:
 *  - BLINK:     eyes open -> both eyes closed -> open again
 *  - SMILE:     not smiling -> clearly smiling
 *  - TURN_HEAD: facing the camera -> head clearly turned to either side
 * It fails if time runs out or a different face (new tracking ID) appears,
 * so one person can't start the check and another finish it.
 *
 * Limitation: a video of the person on a screen could still pass. Stopping that
 * needs depth or infrared cameras, which ordinary phones don't have.
 */
public class LivenessChecker {

    public enum Challenge { BLINK, SMILE, TURN_HEAD }

    public enum State { WAITING, PASSED, FAILED_TIMEOUT, FAILED_FACE_CHANGED }

    private static final float EYES_OPEN = 0.7f, EYES_CLOSED = 0.3f;
    private static final float NOT_SMILING = 0.3f, SMILING = 0.8f;
    private static final float FACING = 10f, TURNED = 25f;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Challenge challenge;
    private final long deadline;
    private int stage = 0;
    private Integer trackingId;

    public LivenessChecker(Challenge challenge, long timeoutMs) {
        this.challenge = challenge;
        this.deadline = System.currentTimeMillis() + timeoutMs;
    }

    /** A random challenge, so a prepared video can't know what will be asked. */
    public static LivenessChecker random(long timeoutMs) {
        Challenge[] all = Challenge.values();
        return new LivenessChecker(all[RANDOM.nextInt(all.length)], timeoutMs);
    }

    public Challenge getChallenge() {
        return challenge;
    }

    /** Text resource telling the person what to do. */
    public int instructionRes() {
        switch (challenge) {
            case BLINK:
                return R.string.liveness_blink;
            case SMILE:
                return R.string.liveness_smile;
            default:
                return R.string.liveness_turn;
        }
    }

    /** Call with the single face found in each camera frame. */
    public State update(Face face) {
        if (System.currentTimeMillis() > deadline) {
            return State.FAILED_TIMEOUT;
        }
        Integer id = face.getTrackingId();
        if (id != null) {
            if (trackingId == null) {
                trackingId = id;
            } else if (!trackingId.equals(id)) {
                return State.FAILED_FACE_CHANGED;
            }
        }

        switch (challenge) {
            case BLINK: {
                Float left = face.getLeftEyeOpenProbability();
                Float right = face.getRightEyeOpenProbability();
                if (left == null || right == null) {
                    return State.WAITING;
                }
                if (stage == 0 && left > EYES_OPEN && right > EYES_OPEN) {
                    stage = 1; // eyes seen open
                } else if (stage == 1 && left < EYES_CLOSED && right < EYES_CLOSED) {
                    stage = 2; // both closed
                } else if (stage == 2 && left > EYES_OPEN && right > EYES_OPEN) {
                    return State.PASSED; // open again
                }
                return State.WAITING;
            }
            case SMILE: {
                Float smile = face.getSmilingProbability();
                if (smile == null) {
                    return State.WAITING;
                }
                if (stage == 0 && smile < NOT_SMILING) {
                    stage = 1; // seen not smiling
                } else if (stage == 1 && smile > SMILING) {
                    return State.PASSED;
                }
                return State.WAITING;
            }
            default: {
                float turn = Math.abs(face.getHeadEulerAngleY());
                if (stage == 0 && turn < FACING) {
                    stage = 1; // seen facing the camera
                } else if (stage == 1 && turn > TURNED) {
                    return State.PASSED;
                }
                return State.WAITING;
            }
        }
    }
}
