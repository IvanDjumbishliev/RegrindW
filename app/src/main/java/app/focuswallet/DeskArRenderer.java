package app.focuswallet;

import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;

import com.google.ar.core.Anchor;
import com.google.ar.core.Camera;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.FatalException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.concurrent.atomic.AtomicReference;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

final class DeskArRenderer implements GLSurfaceView.Renderer {
    private record Tap(float x, float y) {}

    private final FloatBuffer quad = floats(-1, -1, 1, -1, -1, 1, 1, 1);
    private final FloatBuffer cameraUvs = floats(0, 0, 0, 0, 0, 0, 0, 0);
    private final FloatBuffer corners = floats(
            -.5f, 0, -.5f, .5f, 0, -.5f, .5f, 0, .5f, -.5f, 0, .5f,
            -.5f, 1, -.5f, .5f, 1, -.5f, .5f, 1, .5f, -.5f, 1, .5f);
    private final ShortBuffer edges = indexes(0, 1, 1, 2, 2, 3, 3, 0,
            4, 5, 5, 6, 6, 7, 7, 4, 0, 4, 1, 5, 2, 6, 3, 7);
    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] model = new float[16];
    private final float[] cameraMatrix = new float[16];
    private final float[] boxMatrix = new float[16];
    private final AtomicReference<Tap> pendingTap = new AtomicReference<>();
    private final Runnable cameraFailed;

    private record Observation(DeskZone.Reading reading, DeskZone.Size size) {}

    private volatile Observation observation = new Observation(
            new DeskZone.Reading(DeskZone.Position.SCANNING, 0), DeskZone.DEFAULT_SIZE);
    private volatile Session session;
    private volatile int rotation;
    private volatile boolean zoneLocked;
    private volatile DeskZone.Size requestedSize = DeskZone.DEFAULT_SIZE;

    private Anchor anchor;
    private DeskZone.Size size = DeskZone.DEFAULT_SIZE;
    private boolean wasInside;
    private int width;
    private int height;
    private int appliedRotation = -1;
    private int texture;
    private Session textureSession;
    private int cameraProgram;
    private int cameraPosition;
    private int cameraUv;
    private int boxProgram;
    private int boxPosition;
    private int boxMvp;
    private int boxColor;
    private long lastFrameTimestamp;
    private boolean updateGeometry = true;

    DeskArRenderer(Runnable cameraFailed) {
        this.cameraFailed = cameraFailed;
    }

    void setSession(Session session, int rotation) {
        this.session = session;
        this.rotation = rotation;
    }

    void tap(float x, float y) {
        if (!zoneLocked) pendingTap.set(new Tap(x, y));
    }

    void lockZone() {
        zoneLocked = true;
    }

    void setSize(DeskZone.Size size) {
        if (!zoneLocked) requestedSize = size;
    }

    DeskZone.Reading reading() {
        Observation sample = observation;
        if (sample.size().equals(requestedSize)) return sample.reading();
        return new DeskZone.Reading(DeskZone.Position.TRACKING_LOST, 0);
    }

    @Override public void onSurfaceCreated(GL10 unused, EGLConfig config) {
        int[] names = new int[1];
        GLES20.glGenTextures(1, names, 0);
        texture = names[0];
        textureSession = null;
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        cameraProgram = program(
                "attribute vec2 aPosition; attribute vec2 aUv; varying vec2 uv;"
                        + "void main(){uv=aUv;gl_Position=vec4(aPosition,0.0,1.0);}",
                "#extension GL_OES_EGL_image_external : require\n"
                        + "precision mediump float; uniform samplerExternalOES image; varying vec2 uv;"
                        + "void main(){gl_FragColor=texture2D(image,uv);}");
        cameraPosition = GLES20.glGetAttribLocation(cameraProgram, "aPosition");
        cameraUv = GLES20.glGetAttribLocation(cameraProgram, "aUv");
        GLES20.glUseProgram(cameraProgram);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(cameraProgram, "image"), 0);

        boxProgram = program(
                "attribute vec3 aPosition; uniform mat4 mvp;"
                        + "void main(){gl_Position=mvp*vec4(aPosition,1.0);}",
                "precision mediump float; uniform vec4 color; void main(){gl_FragColor=color;}");
        boxPosition = GLES20.glGetAttribLocation(boxProgram, "aPosition");
        boxMvp = GLES20.glGetUniformLocation(boxProgram, "mvp");
        boxColor = GLES20.glGetUniformLocation(boxProgram, "color");
        updateGeometry = true;
    }

    @Override public void onSurfaceChanged(GL10 unused, int width, int height) {
        this.width = width;
        this.height = height;
        GLES20.glViewport(0, 0, width, height);
        updateGeometry = true;
    }

    @Override public void onDrawFrame(GL10 unused) {
        GLES20.glClearColor(0.055f, 0.075f, 0.055f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        Session current = session;
        if (current == null || texture == 0) return;
        if (textureSession != current) {
            current.setCameraTextureName(texture);
            textureSession = current;
        }
        if (updateGeometry || appliedRotation != rotation) {
            appliedRotation = rotation;
            current.setDisplayGeometry(appliedRotation, width, height);
            updateGeometry = true;
        }
        Frame frame;
        try {
            frame = current.update();
        } catch (CameraNotAvailableException | FatalException error) {
            session = null;
            cameraFailed.run();
            return;
        }
        if (frame.hasDisplayGeometryChanged() || updateGeometry) {
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad,
                    Coordinates2d.TEXTURE_NORMALIZED, cameraUvs);
            updateGeometry = false;
        }
        if (frame.getTimestamp() != 0) drawCamera();

        Camera camera = frame.getCamera();
        DeskZone.Size nextSize = requestedSize;
        boolean resized = !nextSize.equals(size);
        if (resized) {
            size = nextSize;
            wasInside = false;
        }
        Tap tap = pendingTap.getAndSet(null);
        boolean tracking = camera.getTrackingState() == TrackingState.TRACKING;
        if (tracking && tap != null && !zoneLocked) placeAnchor(frame, tap);
        if (frame.getTimestamp() != lastFrameTimestamp || tap != null || resized) {
            lastFrameTimestamp = frame.getTimestamp();
            updatePosition(current, camera, tracking);
        }
        if (tracking && anchor != null && anchor.getTrackingState() == TrackingState.TRACKING) {
            drawBox(camera, anchor.getPose());
        }
    }

    private void placeAnchor(Frame frame, Tap tap) {
        for (HitResult hit : frame.hitTest(tap.x(), tap.y())) {
            if (hit.getTrackable() instanceof Plane plane && plane.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING
                    && plane.isPoseInPolygon(hit.getHitPose())) {
                if (anchor != null) anchor.detach();
                anchor = hit.createAnchor();
                wasInside = false;
                return;
            }
        }
    }

    private void updatePosition(Session current, Camera camera, boolean tracking) {
        DeskZone.Position position;
        if (anchor == null) {
            boolean surface = tracking && current.getAllTrackables(Plane.class).stream().anyMatch(plane ->
                    plane.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING
                            && plane.getTrackingState() == TrackingState.TRACKING);
            position = surface ? DeskZone.Position.READY_TO_PLACE : DeskZone.Position.SCANNING;
        } else if (!tracking || anchor.getTrackingState() != TrackingState.TRACKING) {
            position = DeskZone.Position.TRACKING_LOST;
        } else {
            Pose location = anchor.getPose().inverse().compose(camera.getPose());
            wasInside = size.contains(location.tx(), location.ty(), location.tz(), wasInside);
            if (wasInside) {
                position = DeskZone.Position.INSIDE;
            } else if (size.justAbove(location.tx(), location.ty(), location.tz())) {
                position = DeskZone.Position.NEAR_DESK;
            } else {
                position = DeskZone.Position.OUTSIDE;
            }
        }
        observation = new Observation(new DeskZone.Reading(position, SystemClock.elapsedRealtime()), size);
    }

    private void drawCamera() {
        GLES20.glUseProgram(cameraProgram);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture);
        vertex(cameraPosition, 2, quad);
        vertex(cameraUv, 2, cameraUvs);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(cameraPosition);
        GLES20.glDisableVertexAttribArray(cameraUv);
    }

    private void drawBox(Camera camera, Pose pose) {
        camera.getProjectionMatrix(projection, 0, 0.015f, 50f);
        camera.getViewMatrix(view, 0);
        pose.toMatrix(model, 0);
        Matrix.scaleM(model, 0, size.widthMeters(), size.heightMeters(), size.depthMeters());
        Matrix.multiplyMM(cameraMatrix, 0, projection, 0, view, 0);
        Matrix.multiplyMM(boxMatrix, 0, cameraMatrix, 0, model, 0);
        GLES20.glUseProgram(boxProgram);
        GLES20.glUniformMatrix4fv(boxMvp, 1, false, boxMatrix, 0);
        if (zoneLocked && !wasInside) {
            GLES20.glUniform4f(boxColor, 1f, 0.48f, 0.32f, 1f);
        } else {
            GLES20.glUniform4f(boxColor, 0.85f, 0.99f, 0.41f, 1f);
        }
        vertex(boxPosition, 3, corners);
        GLES20.glLineWidth(4f);
        GLES20.glDrawElements(GLES20.GL_LINES, edges.capacity(), GLES20.GL_UNSIGNED_SHORT, edges);
        GLES20.glDisableVertexAttribArray(boxPosition);
    }

    private static void vertex(int index, int size, FloatBuffer data) {
        data.position(0);
        GLES20.glEnableVertexAttribArray(index);
        GLES20.glVertexAttribPointer(index, size, GLES20.GL_FLOAT, false, 0, data);
    }

    private static int program(String vertex, String fragment) {
        int result = GLES20.glCreateProgram();
        int vertexShader = shader(GLES20.GL_VERTEX_SHADER, vertex);
        int fragmentShader = shader(GLES20.GL_FRAGMENT_SHADER, fragment);
        GLES20.glAttachShader(result, vertexShader);
        GLES20.glAttachShader(result, fragmentShader);
        GLES20.glLinkProgram(result);
        GLES20.glDeleteShader(vertexShader);
        GLES20.glDeleteShader(fragmentShader);
        return result;
    }

    private static int shader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        return shader;
    }

    private static FloatBuffer floats(float... values) {
        FloatBuffer buffer = ByteBuffer.allocateDirect(values.length * Float.BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(values).position(0);
        return buffer;
    }

    private static ShortBuffer indexes(int... values) {
        ShortBuffer buffer = ByteBuffer.allocateDirect(values.length * Short.BYTES)
                .order(ByteOrder.nativeOrder()).asShortBuffer();
        for (int value : values) buffer.put((short) value);
        buffer.position(0);
        return buffer;
    }
}
