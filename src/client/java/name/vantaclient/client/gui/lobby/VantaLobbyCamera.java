package name.vantaclient.client.gui.lobby;

/**
 * Cinematic camera and subject controller for the title lobby.
 *
 * The opening move is a short, eased crane-in. Once it settles, low-amplitude
 * environmental drift keeps the world alive while bounded pointer parallax
 * preserves the sense of depth without making the camera feel attached to the mouse.
 */
public final class VantaLobbyCamera {
    private static final float MAX_SCENE_YAW = 1.6f;
    private static final float MAX_SCENE_PITCH = 0.45f;
    private static final float MAX_SUBJECT_YAW = 18.0f;
    private static final float MAX_SUBJECT_PITCH = 8.0f;
    private static final float FOLLOW_RATE = 6.0f;
    private static final float REST_RATE = 2.5f;

    private static final double INTRO_SECONDS = 5.0;
    private static final float INTRO_CAMERA_X = -1.85f;
    private static final float INTRO_CAMERA_Y = 1.10f;
    private static final float INTRO_CAMERA_Z = 4.20f;
    private static final float INTRO_YAW = -8.5f;
    private static final float INTRO_PITCH = -2.6f;
    private static final float SWAY_YAW = 0.13f;
    private static final float SWAY_PITCH = 0.09f;
    private static final float DRIFT_X = 0.055f;
    private static final float DRIFT_Y = 0.035f;
    private static final float DRIFT_Z = 0.075f;

    private float pointerX = 0.5f;
    private float pointerY = 0.5f;
    private float pointerSceneYaw;
    private float pointerScenePitch;
    private float pointerSceneYawVelocity;
    private float pointerScenePitchVelocity;
    private float subjectYawVelocity;
    private float subjectPitchVelocity;
    private float sceneYaw;
    private float scenePitch;
    private float subjectYaw;
    private float subjectPitch;
    private float cameraOffsetX;
    private float cameraOffsetY;
    private float cameraOffsetZ;
    private float avatarHeadYaw;
    private float avatarBodyYaw;
    private float avatarBreathOffset;
    private float avatarWalkOffsetZ;
    private float avatarWalkSpeed;
    private float lastDelta;
    public float lastDeltaSeconds() { return lastDelta; }

    private static final double WALK_SECONDS = 3.4;
    private static final float WALK_DISTANCE = 4.6f;

    /** How far behind its mark the avatar still is, in blocks (0 once it has arrived). */
    public float avatarWalkOffsetZ() { return avatarWalkOffsetZ; }
    /** Limb swing amount, 0 when standing. */
    public float avatarWalkSpeed() { return avatarWalkSpeed; }

    // Player-driven state: spin the character by dragging, push the camera in and out by scrolling.
    private float userSpin;
    private float userSpinTarget;
    private float userZoom;
    private float userZoomTarget;

    /** Turns the character by the given number of degrees; the turn stays where it is left. */
    public void spinBy(float degrees) {
        if (!Float.isFinite(degrees)) return;
        userSpinTarget += degrees;
        userSpin += degrees;
    }

    /** Moves the camera toward (negative) or away from (positive) the character, within limits. */
    public void zoomBy(float blocks) {
        if (!Float.isFinite(blocks)) return;
        userZoomTarget = clamp(userZoomTarget + blocks, -3.2f, 2.2f);
    }

    private float panX, panY, panXTarget, panYTarget;

    /** Slides the camera sideways/up in blocks, within limits. */
    public void panBy(float dx, float dy) {
        if (!Float.isFinite(dx) || !Float.isFinite(dy)) return;
        panXTarget = clamp(panXTarget + dx, -4.0f, 4.0f);
        panYTarget = clamp(panYTarget + dy, -2.5f, 3.0f);
    }

    public float userSpin() { return userSpinTarget; }
    public float userZoom() { return userZoomTarget; }

    /** Restores a saved view instantly (used when the lobby opens). */
    public void restoreUser(float spin, float zoom) {
        if (!Float.isFinite(spin) || !Float.isFinite(zoom)) return;
        userSpin = userSpinTarget = spin;
        userZoom = userZoomTarget = clamp(zoom, -3.2f, 2.2f);
    }

    /** Eases the character and camera back to their resting pose. */
    public void resetUser() {
        // Take the short way round so a full turn does not unwind visibly.
        userSpinTarget = Math.round(userSpin / 360.0f) * 360.0f;
        userZoomTarget = 0.0f;
        panXTarget = 0.0f;
        panYTarget = 0.0f;
    }

    private void advanceUser(float deltaSeconds) {
        float dt = Float.isFinite(deltaSeconds) ? clamp(deltaSeconds, 0.0f, 0.05f) : 0.0f;
        float follow = 1.0f - (float) Math.exp(-dt * 9.0f);
        userZoom += (userZoomTarget - userZoom) * follow;
        panX += (panXTarget - panX) * follow;
        panY += (panYTarget - panY) * follow;
        // Dragging writes spin directly; only a reset leaves a gap between value and target.
        userSpin += (userSpinTarget - userSpin) * follow;
    }

    public void reset() {
        pointerX = 0.5f;
        pointerY = 0.5f;
        pointerSceneYaw = 0.0f;
        pointerScenePitch = 0.0f;
        pointerSceneYawVelocity = 0.0f;
        pointerScenePitchVelocity = 0.0f;
        subjectYawVelocity = 0.0f;
        subjectPitchVelocity = 0.0f;
        sceneYaw = 0.0f;
        scenePitch = 0.0f;
        subjectYaw = 0.0f;
        subjectPitch = 0.0f;
        cameraOffsetX = 0.0f;
        cameraOffsetY = 0.0f;
        cameraOffsetZ = 0.0f;
        avatarHeadYaw = 0.0f;
        avatarBodyYaw = 0.0f;
        avatarBreathOffset = 0.0f;
        avatarWalkOffsetZ = 0.0f;
        avatarWalkSpeed = 0.0f;
        userSpin = 0.0f;
        userSpinTarget = 0.0f;
        userZoom = 0.0f;
        userZoomTarget = 0.0f;
        panX = panY = panXTarget = panYTarget = 0.0f;
    }

    /**
     * Retains the original pointer-only controller for callers that do not own
     * the lobby scene clock (including the focused camera regression test).
     */
    public void update(int mouseX, int mouseY, int width, int height, float deltaSeconds) {
        updatePointer(mouseX, mouseY, width, height, deltaSeconds);
        sceneYaw = pointerSceneYaw;
        scenePitch = pointerScenePitch;
        cameraOffsetX = 0.0f;
        cameraOffsetY = 0.0f;
        cameraOffsetZ = 0.0f;
        avatarHeadYaw = subjectYaw;
        avatarBodyYaw = subjectYaw;
        avatarBreathOffset = 0.0f;
    }

    /** Advances the complete lobby camera, opening choreography and idle motion. */
    public void update(int mouseX, int mouseY, int width, int height, float deltaSeconds,
                       double elapsedSeconds, boolean animationsEnabled) {
        if (!animationsEnabled) {
            // Reduced motion also disables pointer-driven camera parallax; snapping the
            // camera to the cursor would still create large, immediate viewpoint changes.
            reset();
            return;
        }
        lastDelta = Float.isFinite(deltaSeconds) ? deltaSeconds : 0.0f;
        updatePointer(mouseX, mouseY, width, height, deltaSeconds);

        double time = Double.isFinite(elapsedSeconds) ? Math.max(0.0, elapsedSeconds) : 0.0;
        float settled = easeOutCubic((float) (time / INTRO_SECONDS));
        float opening = 1.0f - settled;
        sceneYaw = pointerSceneYaw + INTRO_YAW * opening
                + (float) Math.sin(time * 0.17) * SWAY_YAW * settled;
        scenePitch = pointerScenePitch + INTRO_PITCH * opening
                + (float) Math.sin(time * 0.23 + 0.7) * SWAY_PITCH * settled;

        // A small lateral arc during the crane-in gives the camera a real 3D path,
        // followed by barely perceptible positional drift once it reaches its mark.
        float arc = (float) Math.sin(Math.PI * clamp((float) (time / INTRO_SECONDS), 0.0f, 1.0f));
        cameraOffsetX = INTRO_CAMERA_X * opening + arc * 0.32f
                + (float) Math.sin(time * 0.11) * DRIFT_X * settled;
        cameraOffsetY = INTRO_CAMERA_Y * opening + arc * 0.16f
                + (float) Math.sin(time * 0.29) * DRIFT_Y * settled;
        cameraOffsetZ = INTRO_CAMERA_Z * opening
                + (float) Math.cos(time * 0.13) * DRIFT_Z * settled;

        // The avatar has its own restrained idle pose instead of remaining a rigid statue.
        avatarHeadYaw = subjectYaw + (float) Math.sin(time * 0.41) * 1.1f;
        avatarBodyYaw = subjectYaw * 0.55f + (float) Math.sin(time * 0.25) * 0.32f;
        avatarBreathOffset = (float) Math.sin(time * 1.15) * 0.018f;

        // The character walks in from behind its mark toward the camera, slowing to a stop.
        float walk = clamp((float) (time / WALK_SECONDS), 0.0f, 1.0f);
        float remaining = 1.0f - easeOutCubic(walk);
        avatarWalkOffsetZ = -WALK_DISTANCE * remaining;
        avatarWalkSpeed = walk >= 1.0f ? 0.0f : 0.25f + 0.75f * (float) Math.sqrt(remaining);

        advanceUser(deltaSeconds);
        avatarHeadYaw += userSpin;
        avatarBodyYaw += userSpin;
        cameraOffsetZ += userZoom;
        cameraOffsetX += panX;
        cameraOffsetY += panY;
    }

    private void updatePointer(int mouseX, int mouseY, int width, int height, float deltaSeconds) {
        if (width <= 0 || height <= 0) return;

        boolean pointerInside = mouseX >= 0 && mouseX < width && mouseY >= 0 && mouseY < height;
        pointerX = pointerInside ? clamp(mouseX / (float) width, 0.0f, 1.0f) : 0.5f;
        pointerY = pointerInside ? clamp(mouseY / (float) height, 0.0f, 1.0f) : 0.5f;

        float horizontal = (pointerX - 0.5f) * 2.0f;
        float vertical = (pointerY - 0.5f) * 2.0f;
        float targetSceneYaw = -horizontal * MAX_SCENE_YAW;
        float targetScenePitch = vertical * MAX_SCENE_PITCH;
        float targetSubjectYaw = horizontal * MAX_SUBJECT_YAW;
        float targetSubjectPitch = vertical * MAX_SUBJECT_PITCH;

        float delta = Float.isFinite(deltaSeconds) ? clamp(deltaSeconds, 0.0f, 0.05f) : 0.0f;
        boolean resting = Math.abs(horizontal) < 0.015f && Math.abs(vertical) < 0.015f;
        float rate = resting ? REST_RATE : FOLLOW_RATE;
        SpringState yaw = spring(pointerSceneYaw, pointerSceneYawVelocity, targetSceneYaw, rate, delta);
        pointerSceneYaw = yaw.value();
        pointerSceneYawVelocity = yaw.velocity();
        SpringState pitch = spring(pointerScenePitch, pointerScenePitchVelocity, targetScenePitch, rate, delta);
        pointerScenePitch = pitch.value();
        pointerScenePitchVelocity = pitch.velocity();
        SpringState headYaw = spring(subjectYaw, subjectYawVelocity, targetSubjectYaw, rate, delta);
        subjectYaw = headYaw.value();
        subjectYawVelocity = headYaw.velocity();
        SpringState headPitch = spring(subjectPitch, subjectPitchVelocity, targetSubjectPitch, rate, delta);
        subjectPitch = headPitch.value();
        subjectPitchVelocity = headPitch.velocity();
    }

    public float sceneYaw() { return sceneYaw; }
    public float scenePitch() { return scenePitch; }
    public float subjectYaw() { return subjectYaw; }
    public float subjectPitch() { return subjectPitch; }
    public float cameraOffsetX() { return cameraOffsetX; }
    public float cameraOffsetY() { return cameraOffsetY; }
    public float cameraOffsetZ() { return cameraOffsetZ; }
    public float avatarHeadYaw() { return avatarHeadYaw; }
    public float avatarBodyYaw() { return avatarBodyYaw; }
    public float avatarBreathOffset() { return avatarBreathOffset; }

    /** Opposing offsets create a subtle depth separation between the brand and avatar. */
    public float brandOffsetX() { return sceneYaw * 1.8f; }
    public float brandOffsetY() { return scenePitch * 1.4f; }
    public float cardOffsetX() { return -sceneYaw * 1.5f; }
    public float cardOffsetY() { return -scenePitch * 1.2f; }

    private static float easeOutCubic(float value) {
        float t = clamp(value, 0.0f, 1.0f);
        float inverse = 1.0f - t;
        return 1.0f - inverse * inverse * inverse;
    }

    private record SpringState(float value, float velocity) {}

    /** Exact critically damped spring step; stable across frame rates and free of overshoot. */
    private static SpringState spring(float current, float velocity, float target,
                                      float angularFrequency, float deltaSeconds) {
        if (deltaSeconds <= 0.0f) return new SpringState(current, velocity);
        float displacement = current - target;
        float coupling = velocity + angularFrequency * displacement;
        float decay = (float) Math.exp(-angularFrequency * deltaSeconds);
        float value = target + (displacement + coupling * deltaSeconds) * decay;
        float nextVelocity = (velocity - angularFrequency * coupling * deltaSeconds) * decay;
        return new SpringState(value, nextVelocity);
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
