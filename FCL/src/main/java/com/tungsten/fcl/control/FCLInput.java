package com.tungsten.fcl.control;

import static com.tungsten.fclauncher.keycodes.MinecraftKeyBindingMapper.mapBindingToKeycode;

import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;

import com.tungsten.fcl.control.gamepad.Gamepad;
import com.tungsten.fcl.game.sdl.GamepadInputMode;
import com.tungsten.fcl.game.sdl.GamepadModePromptDialog;
import com.tungsten.fcl.game.sdl.SdlBridge;
import com.tungsten.fcl.game.sdl.SdlSettings;
import com.tungsten.fcl.setting.GameOption;
import com.tungsten.fcl.setting.MenuSetting;
import com.mio.util.AndroidUtilKt;
import com.tungsten.fclauncher.bridge.FCLBridge;
import com.tungsten.fclauncher.keycodes.AndroidKeycodeMap;
import com.tungsten.fclauncher.keycodes.EfficientAndroidLWJGLKeycode;
import com.tungsten.fclauncher.keycodes.FCLKeycodes;
import com.tungsten.fclauncher.keycodes.LwjglKeycodeMap;

import org.libsdl.app.SDLActivity;
import org.lwjgl.glfw.CallbackBridge;

import java.util.HashMap;
import java.util.Map;

public class FCLInput implements View.OnCapturedPointerListener {

    public static final int MOUSE_LEFT = 1000;
    public static final int MOUSE_MIDDLE = 1001;
    public static final int MOUSE_RIGHT = 1002;
    public static final int MOUSE_SCROLL_UP = 1003;
    public static final int MOUSE_SCROLL_DOWN = 1004;

    public static final String EXTERNAL_MOUSE_ID = "External";

    private final int screenWidth;
    private final int screenHeight;

    private Gamepad gamepad;
    private int currentDirection = -1;
    private long lastFrameTime;
    private Choreographer choreographer;
    private float lastAxisZ;
    private float lastAxisRZ;

    public static final HashMap<Integer, Integer> MOUSE_MAP = new HashMap<Integer, Integer>() {
        {
            put(MOUSE_LEFT, FCLBridge.Button1);
            put(MOUSE_MIDDLE, FCLBridge.Button3);
            put(MOUSE_RIGHT, FCLBridge.Button2);
            put(MOUSE_SCROLL_UP, FCLBridge.Button4);
            put(MOUSE_SCROLL_DOWN, FCLBridge.Button5);
        }
    };

    @NonNull
    private final GameMenu menu;

    private final Map<Integer, Boolean> mouseButtonState = new HashMap<>();
    private int lastExternalMouseButtons;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final long CAPTURE_RETRY_FAST_MS = 500;
    private static final long CAPTURE_RETRY_SLOW_MS = 2000;
    private static final int CAPTURE_MAX_FAST_RETRIES = 3;
    private boolean captureWatchdogRunning;
    private int captureRetryCount;

    private static final int MANUAL_CAPTURE_AUTO = 0;
    private static final int MANUAL_CAPTURE_REQUEST = 1;
    private static final int MANUAL_CAPTURE_RELEASE = 2;
    private int manualCaptureIntent = MANUAL_CAPTURE_AUTO;
    private boolean hoverFallbackEnabled;
    private float lastHoverRawX;
    private float lastHoverRawY;
    private boolean lastHoverValid;

    public GameMenu getMenu() {
        return menu;
    }

    private String pointerId;

    public void setPointerId(String pointerId) {
        if (pointerId == null) {
            this.pointerId = null;
        } else if (this.pointerId == null) {
            this.pointerId = pointerId;
        }
    }

    public String getPointerId() {
        return pointerId;
    }

    public FCLInput(@NonNull GameMenu menu) {
        this.menu = menu;
        this.screenWidth = AndroidUtilKt.getScreenWidth();
        this.screenHeight = AndroidUtilKt.getScreenHeight();
    }

    public void setPointer(float x, float y, String id) {
        if (id.equals(pointerId) || id.equals("Gyro")) {
            setPointer(x, y);
        }
    }

    public void setPointer(float x, float y) {
        if (menu.getCursorMode() == FCLBridge.CursorEnabled) {
            menu.getCursor().setX(x);
            menu.getCursor().setY(y);
            menu.setCursorX(x);
            menu.setCursorY(y);
        }
        menu.setPointerX(x);
        menu.setPointerY(y);
        if (menu.getBridge() != null) {
            menu.getBridge().pushEventPointer(x, y);
        }
    }

    public void sendKeyEvent(int keycode, boolean press) {
        sendKeyEvent(keycode, 0, press);
    }

    @SuppressWarnings("ConstantConditions")
    public void sendKeyEvent(int keycode, int keyChar, boolean press) {
        if (menu.getBridge() != null) {
            if (MOUSE_MAP.containsKey(keycode) && MOUSE_MAP.get(keycode) != null) {
                if (isDuplicateMouseButtonEvent(keycode, press)) {
                    return;
                }
                menu.getBridge().pushEventMouseButton(MOUSE_MAP.get(keycode), press);
            } else {
                int code = LwjglKeycodeMap.convertKeycode(keycode);
                if (code >= 0) {
                    CallbackBridge.setModifiers(code, press);
                }
                menu.getBridge().pushEventKey(keycode, keyChar, press);
            }
        }
    }

    private boolean isDuplicateMouseButtonEvent(int keycode, boolean press) {
        if (keycode != MOUSE_LEFT && keycode != MOUSE_MIDDLE && keycode != MOUSE_RIGHT) {
            return false;
        }
        Boolean pressed = mouseButtonState.get(keycode);
        if (pressed != null && pressed == press) {
            return true;
        }
        mouseButtonState.put(keycode, press);
        return false;
    }

    public void resetExternalMouseState() {
        if (menu.getBridge() != null) {
            for (Integer keycode : MOUSE_MAP.keySet()) {
                if (Boolean.TRUE.equals(mouseButtonState.get(keycode))) {
                    menu.getBridge().pushEventMouseButton(MOUSE_MAP.get(keycode), false);
                }
            }
        }
        mouseButtonState.clear();
        lastExternalMouseButtons = 0;
    }

    public void onCursorModeChanged() {
        lastHoverValid = false;
    }

    public void sendBoundKeyEvent(GameOption option, String binding, int defaultKeycode, boolean press) {
        String key = binding == null ? null : option.get(binding);
        int keycode = mapBindingToKeycode(key, defaultKeycode);
        sendKeyEvent(keycode, press);
    }

    public void sendChar(char keyChar) {
        if (menu.getBridge() != null) {
            if (CallbackBridge.isCleanroomActive()) {
                int androidKeycode = EfficientAndroidLWJGLKeycode.getAndroidKeycode(keyChar);
                int keycode = AndroidKeycodeMap.convertKeycode(androidKeycode);
                if (keycode != FCLKeycodes.KEY_UNKNOWN) {
                    menu.getBridge().pushEventKey(keycode, keyChar, true);
                    menu.getBridge().pushEventKey(keycode, keyChar, false);
                    return;
                }
            }
            menu.getBridge().pushEventChar(keyChar);
        }
    }

    private View focusableView;

    public View getFocusableView() {
        return focusableView;
    }

    public void initExternalController(View view) {
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        view.setOnCapturedPointerListener(this);
        view.getViewTreeObserver().addOnWindowFocusChangeListener(hasFocus -> {
            if (hasFocus && !menu.getMenuSetting().isPhysicalMouseMode()) {
                tryCapturePointer(view);
            }
        });
        view.requestFocus();

        this.focusableView = view;
        startCaptureWatchdog();
    
    }

    private void tryCapturePointer(View view) {
        if (manualCaptureIntent == MANUAL_CAPTURE_RELEASE) {
            return;
        }
        if (view.isAttachedToWindow() && view.hasWindowFocus() && !view.hasPointerCapture()) {
            try {
                view.requestPointerCapture();
            } catch (Throwable ignored) {
            }
        }
    }

    public void ensurePointerCapture() {
        View view = focusableView;
        if (view == null || menu.getMenuSetting().isPhysicalMouseMode()) {
            return;
        }
        tryCapturePointer(view);
    }

    public void startCaptureWatchdog() {
        if (captureWatchdogRunning) {
            return;
        }
        captureWatchdogRunning = true;
        mainHandler.postDelayed(captureWatchdog, CAPTURE_RETRY_FAST_MS);
    }

    public void stopCaptureWatchdog() {
        captureWatchdogRunning = false;
        mainHandler.removeCallbacks(captureWatchdog);
    }

    private final Runnable captureWatchdog = new Runnable() {
        @Override
        public void run() {
            View view = focusableView;
            if (view == null || !view.isAttachedToWindow()
                    || menu.getActivity().isDestroyed() || menu.getActivity().isFinishing()) {
                captureWatchdogRunning = false;
                return;
            }
            boolean captureWanted;
            if (manualCaptureIntent == MANUAL_CAPTURE_REQUEST) {
                captureWanted = true;
            } else if (manualCaptureIntent == MANUAL_CAPTURE_RELEASE) {
                captureWanted = false;
            } else {
                captureWanted = !menu.getMenuSetting().isPhysicalMouseMode()
                        || menu.getCursorMode() == FCLBridge.CursorDisabled;
            }
            long nextDelay;
            if (!captureWanted) {
                hoverFallbackEnabled = false;
                captureRetryCount = 0;
                if (view.hasPointerCapture()) {
                    view.releasePointerCapture();
                }
                nextDelay = CAPTURE_RETRY_SLOW_MS;
            } else if (view.hasPointerCapture()) {
                captureRetryCount = 0;
                hoverFallbackEnabled = false;
                lastHoverValid = false;
                nextDelay = CAPTURE_RETRY_SLOW_MS;
            } else {
                if (view.hasWindowFocus()) {
                    try {
                        view.requestPointerCapture();
                    } catch (Throwable ignored) {
                    }
                }
                captureRetryCount++;
                if (captureRetryCount > CAPTURE_MAX_FAST_RETRIES) {
                    hoverFallbackEnabled = true;
                    nextDelay = CAPTURE_RETRY_SLOW_MS;
                } else {
                    nextDelay = CAPTURE_RETRY_FAST_MS;
                }
            }
            mainHandler.postDelayed(this, nextDelay);
        }
    };

    public boolean handleExternalMouseEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_BUTTON_PRESS || event.getActionMasked() == MotionEvent.ACTION_BUTTON_RELEASE) {
            boolean press = event.getActionMasked() == MotionEvent.ACTION_BUTTON_PRESS;
            if (event.getActionButton() == MotionEvent.BUTTON_PRIMARY) {
                sendKeyEvent(MOUSE_LEFT, press);
            } else if (event.getActionButton() == MotionEvent.BUTTON_SECONDARY) {
                sendKeyEvent(MOUSE_RIGHT, press);
            } else if (event.getActionButton() == MotionEvent.BUTTON_TERTIARY) {
                sendKeyEvent(MOUSE_MIDDLE, press);
            }
        } else if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            for (int i = 0; i < Math.abs((int) event.getAxisValue(MotionEvent.AXIS_VSCROLL)); i++) {
                sendKeyEvent(event.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0 ? MOUSE_SCROLL_UP : MOUSE_SCROLL_DOWN, true);
            }
        }
        return true;
    }

    @Override
    public boolean onCapturedPointer(View view, MotionEvent event) {
        return handleMouse(event, 0);
    }

    private boolean handleMouse(MotionEvent event, float deltaTimeScale) {
        if (event == null || event.getAction() == MotionEvent.ACTION_MOVE) {
            double deltaX;
            double deltaY;
            if (event != null) {
                double tX = event.getX();
                double tY = event.getY();
                final int historySize = event.getHistorySize();
                for (int i = 0; i < historySize; i++) {
                    tX += event.getHistoricalX(i);
                    tY += event.getHistoricalY(i);
                }
                deltaX = tX * menu.getMenuSetting().getMouseSensitivity();
                deltaY = tY * menu.getMenuSetting().getMouseSensitivity();
            } else {
                deltaX = lastAxisZ * deltaTimeScale * 10 * menu.getMenuSetting().getMouseSensitivity();
                deltaY = lastAxisRZ * deltaTimeScale * 10 * menu.getMenuSetting().getMouseSensitivity();
            }
            if (menu.getCursorMode() == FCLBridge.CursorEnabled) {
                float targetX = (float) Math.max(0, Math.min(screenWidth, menu.getCursorX() + deltaX * menu.getMenuSetting().getMouseSensitivityCursor()));
                float targetY = (float) Math.max(0, Math.min(screenHeight, menu.getCursorY() + deltaY * menu.getMenuSetting().getMouseSensitivityCursor()));
                setPointerId(EXTERNAL_MOUSE_ID);
                setPointer(targetX, targetY, EXTERNAL_MOUSE_ID);
                setPointerId(null);
            } else {
                sendLookDelta((float) deltaX, (float) deltaY);
            }
        }
        if (event != null) {
            return handleExternalMouseEvent(event);
        }
        return false;
    }

    private void sendLookDelta(float deltaX, float deltaY) {
        if (menu.getBridge() == null) {
            return;
        }
        float scaleFactor = FCLBridge.FORCE_RESOLUTION ? 1f : (float) menu.getBridge().getScaleFactor();
        FCLBridge.pushEventLookDelta(deltaX * scaleFactor, deltaY * scaleFactor);
    }

    private String lookOwner;

    public boolean acquireLookOwner(String owner) {
        if (menu.getMenuSetting().isSimultaneousViewControl()) {
            return true;
        }
        if (lookOwner == null) {
            lookOwner = owner;
        }
        return owner.equals(lookOwner);
    }

    public void releaseLookOwner(String owner) {
        if (owner.equals(lookOwner)) {
            lookOwner = null;
        }
    }

    public void resetLookOwner() {
        lookOwner = null;
    }

    private void applyPointerDelta(float deltaX, float deltaY) {
        if (menu.getCursorMode() == FCLBridge.CursorEnabled) {
            float targetX = (float) Math.max(0, Math.min(screenWidth, menu.getCursorX() + deltaX * menu.getMenuSetting().getMouseSensitivityCursor()));
            float targetY = (float) Math.max(0, Math.min(screenHeight, menu.getCursorY() + deltaY * menu.getMenuSetting().getMouseSensitivityCursor()));
            setPointerId(EXTERNAL_MOUSE_ID);
            setPointer(targetX, targetY, EXTERNAL_MOUSE_ID);
            setPointerId(null);
        } else {
            sendLookDelta(deltaX, deltaY);
        }
    }

    public boolean handleKeyEvent(KeyEvent event) {
        if (menu.isKeyBindListening()) {
            menu.handleKeyBindCaptured(event);
            return true;
        }
        InputDevice keyDevice = event.getDevice();
        int scanCode = event.getScanCode();
        boolean physicalKey = keyDevice != null && !keyDevice.isVirtual()
                && keyDevice.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC
                && scanCode > 0 && scanCode < 128
                && !isMouseOriginatedEvent(event);
        if (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN || event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP)
            return false;
        int fclKeycode = physicalKey ? scanCode : AndroidKeycodeMap.convertKeycode(event.getKeyCode());
        if (event.getAction() == KeyEvent.ACTION_MULTIPLE
                || (!physicalKey && event.getKeyCode() == KeyEvent.KEYCODE_UNKNOWN))
            return true;
        if (event.getAction() == KeyEvent.ACTION_UP && (event.getFlags() & KeyEvent.FLAG_CANCELED) != 0) {
            if (physicalKey) {
                sendKeyEvent(fclKeycode, false);
            }
            return true;
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && isMouseOriginatedEvent(event)) {
            sendKeyEvent(MOUSE_RIGHT, event.getAction() == KeyEvent.ACTION_DOWN);
            return true;
        }
        if (!physicalKey && (event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) == KeyEvent.FLAG_SOFT_KEYBOARD) {
            if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER)
                return true;
            menu.getTouchCharInput().dispatchKeyEvent(event);
            return true;
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                && event.getAction() == KeyEvent.ACTION_UP) {
            menu.getTouchCharInput().hide();
        }
        if (!physicalKey && menu.isGamepadControl() && Gamepad.isGamepadEvent(event)) {
            if (GamepadModePromptDialog.checkAndShow(menu.getActivity())) {
                return true;
            }
            checkGamepad();
            if (SdlSettings.getGamepadInputMode().getValue() == GamepadInputMode.SDL_DIRECT) {
                if (SdlBridge.getSdlEnabled()) {
                    return SDLActivity.handleKeyEvent(null, event.getKeyCode(), event, null);
                }
                return true;
            }
            return gamepad.handleKeyEvent(event);
        }
        if (fclKeycode == FCLKeycodes.KEY_UNKNOWN)
            return (event.getFlags() & KeyEvent.FLAG_FALLBACK) == KeyEvent.FLAG_FALLBACK;
        boolean press = event.getAction() == KeyEvent.ACTION_DOWN;
        if (press && SdlBridge.getSdlEnabled() && SdlBridge.isSdlRenderActive()
                && SDLActivity.isTextInputEvent(event) && SdlBridge.isNativeTextInputActive()) {
            int unicode = event.getUnicodeChar();
            if (unicode != 0) {
                SDLActivity.commitTextInput(String.valueOf((char) unicode));
            }
        }
        int keyChar = press && menu.getCursorMode() == FCLBridge.CursorEnabled ? event.getUnicodeChar() : 0;
        sendKeyEvent(fclKeycode, keyChar, press);
        return true;
    }

    public void togglePointerCapture() {
        View view = focusableView;
        if (view == null) {
            return;
        }
        if (view.hasPointerCapture()) {
            manualCaptureIntent = MANUAL_CAPTURE_RELEASE;
            view.releasePointerCapture();
        } else {
            manualCaptureIntent = MANUAL_CAPTURE_REQUEST;
            try {
                view.requestPointerCapture();
            } catch (Throwable ignored) {
            }
        }
    }

    public void resetManualCaptureControl() {
        manualCaptureIntent = MANUAL_CAPTURE_AUTO;
    }

    private boolean isMouseOriginatedEvent(KeyEvent event) {
        int source = event.getSource();
        if ((source & InputDevice.SOURCE_MOUSE_RELATIVE) != 0
                || (source & InputDevice.SOURCE_MOUSE) != 0) {
            return true;
        }
        InputDevice device = event.getDevice();
        if (device == null) {
            return false;
        }
        int sources = device.getSources();
        return (sources & InputDevice.SOURCE_MOUSE) != 0
                && (sources & InputDevice.SOURCE_KEYBOARD) == 0;
    }

    public boolean handleGenericMotionEvent(MotionEvent event) {
        if (menu.isGamepadControl() && Gamepad.isGamepadEvent(event)) {
            if (GamepadModePromptDialog.checkAndShow(menu.getActivity())) {
                return true;
            }
            checkGamepad();
            if (SdlSettings.getGamepadInputMode().getValue() == GamepadInputMode.SDL_DIRECT) {
                if (SdlBridge.getSdlEnabled()) {
                    try {
                        return SDLActivity.forwardGenericMotionToSDL(null, event);
                    } catch (Throwable ignored) {
                    }
                }
                return true;
            }
            if (choreographer == null) {
                choreographer = Choreographer.getInstance();
                Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
                    @Override
                    public void doFrame(long frameTimeNanos) {
                        doTick();
                        choreographer.postFrameCallback(this);
                    }
                };
                choreographer.postFrameCallback(frameCallback);
            }
            return gamepad.handleMotionEventInput(event);
        } else if (event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE) {
                return handleExternalMouseEvent(event);
            }
            if (action == MotionEvent.ACTION_SCROLL) {
                for (int i = 0; i < Math.abs((int) event.getAxisValue(MotionEvent.AXIS_VSCROLL)); i++) {
                    sendKeyEvent(event.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0 ? MOUSE_SCROLL_UP : MOUSE_SCROLL_DOWN, true);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_HOVER_MOVE) {
                if (menu.getMenuSetting().isPhysicalMouseMode() && menu.getCursorMode() == FCLBridge.CursorEnabled) {
                    setPointer(event.getRawX(), event.getRawY());
                    return true;
                }
                if (hoverFallbackEnabled) {
                    applyHoverFallbackDelta(event);
                    return true;
                }
            }
        }
        return false;
    }

    private void applyHoverFallbackDelta(MotionEvent event) {
        float rawX = event.getRawX();
        float rawY = event.getRawY();
        if (!lastHoverValid) {
            lastHoverRawX = rawX;
            lastHoverRawY = rawY;
            lastHoverValid = true;
            return;
        }
        float deltaX = (float) ((rawX - lastHoverRawX) * menu.getMenuSetting().getMouseSensitivity());
        float deltaY = (float) ((rawY - lastHoverRawY) * menu.getMenuSetting().getMouseSensitivity());
        lastHoverRawX = rawX;
        lastHoverRawY = rawY;
        if (deltaX != 0 || deltaY != 0) {
            applyPointerDelta(deltaX, deltaY);
        }
    }

    public void handleExternalTouchButtons(MotionEvent event) {
        int action = event.getActionMasked();
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_UP
                && action != MotionEvent.ACTION_CANCEL && action != MotionEvent.ACTION_POINTER_DOWN
                && action != MotionEvent.ACTION_POINTER_UP) {
            return;
        }
        int buttonState = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                ? 0 : event.getButtonState();
        int changed = lastExternalMouseButtons ^ buttonState;
        lastExternalMouseButtons = buttonState;
        if ((changed & MotionEvent.BUTTON_PRIMARY) != 0) {
            sendKeyEvent(MOUSE_LEFT, (buttonState & MotionEvent.BUTTON_PRIMARY) != 0);
        }
        if ((changed & MotionEvent.BUTTON_SECONDARY) != 0) {
            sendKeyEvent(MOUSE_RIGHT, (buttonState & MotionEvent.BUTTON_SECONDARY) != 0);
        }
        if ((changed & MotionEvent.BUTTON_TERTIARY) != 0) {
            sendKeyEvent(MOUSE_MIDDLE, (buttonState & MotionEvent.BUTTON_TERTIARY) != 0);
        }
    }

    public void handleLeftJoyStick(float xAxis, float yAxis) {
        double dist = Math.hypot(Math.abs(xAxis), Math.abs(yAxis));
        if (dist >= menu.getMenuSetting().getGamepadDeadzone()) {
            double degrees = Math.toDegrees(-Math.atan2(yAxis, xAxis));
            if (degrees < 0) {
                degrees += 360;
            }
            int lastDirection = currentDirection;
            currentDirection = ((int) ((degrees + 22.5) / 45)) % 8;
            sendDirection(lastDirection, false);
            sendDirection(currentDirection, true);
        } else {
            sendDirection(0, false);
            sendDirection(2, false);
            sendDirection(4, false);
            sendDirection(6, false);
        }
    }

    private void sendDirection(int direction, boolean press) {
        switch (direction) {
            case 0:
                gamepad.getCurrentMap().DIRECTION_RIGHT.update(press);
                break;
            case 1:
                gamepad.getCurrentMap().DIRECTION_RIGHT.update(press);
                gamepad.getCurrentMap().DIRECTION_FORWARD.update(press);
                break;
            case 2:
                gamepad.getCurrentMap().DIRECTION_FORWARD.update(press);
                break;
            case 3:
                gamepad.getCurrentMap().DIRECTION_FORWARD.update(press);
                gamepad.getCurrentMap().DIRECTION_LEFT.update(press);
                break;
            case 4:
                gamepad.getCurrentMap().DIRECTION_LEFT.update(press);
                break;
            case 5:
                gamepad.getCurrentMap().DIRECTION_BACKWARD.update(press);
                gamepad.getCurrentMap().DIRECTION_LEFT.update(press);
                break;
            case 6:
                gamepad.getCurrentMap().DIRECTION_BACKWARD.update(press);
                break;
            case 7:
                gamepad.getCurrentMap().DIRECTION_BACKWARD.update(press);
                gamepad.getCurrentMap().DIRECTION_RIGHT.update(press);
                break;
        }
    }

    public void handleRightJoyStick(float axisZ, float axisRZ) {
        double dist = Math.hypot(Math.abs(axisZ), Math.abs(axisRZ));
        if (dist < menu.getMenuSetting().getGamepadDeadzone()) {
            lastAxisZ = 0;
            lastAxisRZ = 0;
            return;
        }
        if (lastAxisZ != axisZ || lastAxisRZ != axisRZ) {
            lastAxisZ = axisZ;
            lastAxisRZ = axisRZ;
            doTick();
        }
    }

    private void doTick() {
        long newFrameTime = System.nanoTime();
        if (lastAxisZ != 0 || lastAxisRZ != 0) {
            float deltaTimeScale = ((newFrameTime - lastFrameTime) / 16666666f);
            handleMouse(null, deltaTimeScale);
        }
        lastFrameTime = newFrameTime;
    }

    public void resetMapper() {
        if (gamepad != null)
            gamepad.resetMapper();
    }

    public void checkGamepad() {
        if (gamepad == null) {
            gamepad = new Gamepad(menu.getActivity(), this);
        }
    }

    public Gamepad getGamepad() {
        return gamepad;
    }
}
