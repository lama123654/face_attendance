package com.example.attendancesystem.face;

import android.content.Context;
import android.graphics.Bitmap;

import org.tensorflow.lite.Interpreter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Runs MobileFaceNet: turns an aligned 112 x 112 face into 128 numbers (an embedding).
 *
 * About this model file (Qualcomm AI Hub export of foamliu/MobileFaceNet):
 * - input: RGB, values 0-1, layout [1, 3, 112, 112] (all red, then all green, then all blue)
 * - it has TWO image inputs and gives TWO embeddings; the first embedding depends only on
 *   the first image, so we pass the same face twice and use the first result
 * - normalisation and mirror-averaging happen inside the model
 */
public class FaceEmbedder implements AutoCloseable {

    public static final String MODEL_FILE = "face_recognizer.tflite";
    public static final String MODEL_VERSION = "mobilefacenet-qaihub-v1";
    public static final int EMBEDDING_SIZE = 128;

    private static final int PIXELS = FaceAligner.SIZE * FaceAligner.SIZE;

    private final Interpreter interpreter;
    private final ByteBuffer input = ByteBuffer.allocateDirect(4 * 3 * PIXELS)
            .order(ByteOrder.nativeOrder());

    public FaceEmbedder(Context context) throws IOException {
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(4);
        interpreter = new Interpreter(loadModel(context), options);
    }

    /** Reads the model from app/src/main/assets into memory. */
    private static ByteBuffer loadModel(Context context) throws IOException {
        try (InputStream stream = context.getAssets().open(MODEL_FILE)) {
            byte[] bytes = new byte[stream.available()];
            int offset = 0;
            while (offset < bytes.length) {
                int read = stream.read(bytes, offset, bytes.length - offset);
                if (read < 0) {
                    break;
                }
                offset += read;
            }
            ByteBuffer buffer = ByteBuffer.allocateDirect(offset).order(ByteOrder.nativeOrder());
            buffer.put(bytes, 0, offset);
            buffer.rewind();
            return buffer;
        }
    }

    /** @param face a 112 x 112 aligned face from FaceAligner */
    public synchronized float[] embed(Bitmap face) {
        int[] pixels = new int[PIXELS];
        face.getPixels(pixels, 0, FaceAligner.SIZE, 0, 0, FaceAligner.SIZE, FaceAligner.SIZE);

        // Channel-first layout: [R R R ... G G G ... B B B ...], values 0-1
        float[] values = new float[3 * PIXELS];
        for (int i = 0; i < PIXELS; i++) {
            int p = pixels[i];
            values[i] = ((p >> 16) & 0xFF) / 255f;
            values[PIXELS + i] = ((p >> 8) & 0xFF) / 255f;
            values[2 * PIXELS + i] = (p & 0xFF) / 255f;
        }
        input.rewind();
        FloatBuffer floats = input.asFloatBuffer();
        floats.put(values);
        input.rewind();

        float[][] output = new float[2][EMBEDDING_SIZE];
        Map<Integer, Object> outputs = new HashMap<>();
        outputs.put(0, output);
        interpreter.runForMultipleInputsOutputs(new Object[]{input, input}, outputs);
        return output[0];
    }

    /** 1 = same direction (very similar faces), 0 = unrelated. */
    public static float cosineSimilarity(float[] a, float[] b) {
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            return 0f;
        }
        return (float) (dot / (Math.sqrt(normA) * Math.sqrt(normB)));
    }

    @Override
    public void close() {
        interpreter.close();
    }
}
