package com.hzsetka.setka;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.app.KeyguardManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** PIN + fingerprint gate shown before the calculator. */
public class LockActivity extends Activity {
    static final String EXTRA_CHANGE = "change_pin";
    private static final int PIN_LEN = 4;

    private enum Mode { SETUP, CONFIRM, UNLOCK, DEVICE }

    private TextView title, subtitle, dots, error, bioBtn, deviceBtn;
    private LinearLayout pad;
    private Mode mode = Mode.UNLOCK;
    private static final int REQ_DEVICE = 1001;
    private final StringBuilder input = new StringBuilder();
    private String firstPin;
    private boolean changePending;
    private boolean bioPrompted;
    private boolean finished;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable lockTicker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);

        changePending = getIntent().getBooleanExtra(EXTRA_CHANGE, false);
        setContentView(buildUi());

        boolean deviceLock = isDeviceSecure() && Prefs.useDeviceLock(this);
        if (deviceLock) {
            mode = Mode.DEVICE;
        } else if (!LockStore.hasPin(this)) {
            mode = Mode.SETUP;
        } else {
            mode = Mode.UNLOCK;
        }
        if (changePending && mode != Mode.UNLOCK) changePending = false;
        applyMode();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bioPrompted = false;
        if (mode == Mode.DEVICE) {
            if (!bioPrompted) {
                bioPrompted = true;
                promptDeviceCredential();
            }
        } else {
            maybeAutoBiometric();
        }
        if (mode != Mode.DEVICE && LockStore.remainingLock(this) > 0) startLockout();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (lockTicker != null) handler.removeCallbacks(lockTicker);
    }

    @Override
    public void onBackPressed() {
        // Lock screen cannot be dismissed with back.
    }

    private View buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(Ui.BG);

        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 24);
        root.setPadding(p, p, p, p);

        title = Ui.bold(this, "", 22f, Ui.TEXT);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        subtitle = Ui.tv(this, "", 13f, Ui.MUTED);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 8);
        root.addView(subtitle, slp);

        dots = Ui.bold(this, "", 26f, Ui.ACCENT);
        dots.setGravity(Gravity.CENTER);
        dots.setLetterSpacing(0.28f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(this, 26);
        root.addView(dots, dlp);

        error = Ui.tv(this, "", 12f, 0xFFFF6B6B);
        error.setGravity(Gravity.CENTER);
        error.setMinHeight(Ui.dp(this, 22));
        root.addView(error);

        pad = Ui.column(this);
        pad.setPadding(0, Ui.dp(this, 10), 0, 0);
        root.addView(pad, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}};
        for (String[] row : rows) {
            LinearLayout r = Ui.row(this);
            for (String label : row) r.addView(key(label, () -> onDigit(label)), keyLp());
            pad.addView(r);
        }

        LinearLayout last = Ui.row(this);
        bioBtn = Ui.tv(this, "☝", 22f, Ui.ACCENT);
        styleKey(bioBtn);
        bioBtn.setOnClickListener(v -> promptBiometric());
        last.addView(bioBtn, keyLp());
        last.addView(key("0", () -> onDigit("0")), keyLp());

        TextView del = Ui.tv(this, "⌫", 22f, Ui.TEXT);
        styleKey(del);
        del.setOnClickListener(v -> onDelete());
        del.setOnLongClickListener(v -> {
            input.setLength(0);
            paintDots();
            return true;
        });
        last.addView(del, keyLp());
        pad.addView(last);

        deviceBtn = button(getString(R.string.lock_device_button),
                this::promptDeviceCredential);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(this, 18);
        root.addView(deviceBtn, blp);
        deviceBtn.setVisibility(View.GONE);

        sv.addView(root);
        return sv;
    }

    private LinearLayout.LayoutParams keyLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                Ui.dp(this, 60), 1f);
        lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
        return lp;
    }

    private TextView button(String text, Runnable action) {
        TextView b = Ui.bold(this, text, 14f, 0xFF12151A);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.box(this, Ui.ACCENT, 12, 0));
        b.setPadding(0, Ui.dp(this, 13), 0, Ui.dp(this, 13));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private TextView key(String label, Runnable action) {
        TextView t = Ui.bold(this, label, 22f, Ui.TEXT);
        styleKey(t);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private void styleKey(TextView t) {
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.box(this, Ui.FIELD, 14, Ui.LINE));
        t.setClickable(true);
        t.setFocusable(true);
    }

    private void applyMode() {
        if (mode == Mode.DEVICE) {
            title.setText(getString(R.string.lock_device_title));
            subtitle.setText(getString(R.string.lock_device_sub));
            pad.setVisibility(View.GONE);
            dots.setVisibility(View.GONE);
            error.setVisibility(View.GONE);
            deviceBtn.setVisibility(View.VISIBLE);
            if (bioBtn != null) bioBtn.setVisibility(View.GONE);
            return;
        }
        if (pad != null) pad.setVisibility(View.VISIBLE);
        if (dots != null) dots.setVisibility(View.VISIBLE);
        if (error != null) error.setVisibility(View.VISIBLE);
        if (deviceBtn != null) deviceBtn.setVisibility(View.GONE);

        if (mode == Mode.SETUP) {
            title.setText(getString(R.string.lock_set_title));
            subtitle.setText(getString(R.string.lock_pin_hint));
        } else if (mode == Mode.CONFIRM) {
            title.setText(getString(R.string.lock_confirm_title));
            subtitle.setText(getString(R.string.lock_pin_hint));
        } else {
            title.setText(getString(R.string.lock_enter_title));
            subtitle.setText(changePending
                    ? getString(R.string.lock_enter_old)
                    : getString(R.string.lock_pin_hint));
        }
        boolean showBio = mode == Mode.UNLOCK && LockStore.biometricEnabled(this)
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
        if (bioBtn != null) bioBtn.setVisibility(showBio ? View.VISIBLE : View.INVISIBLE);
        paintDots();
    }

    private void paintDots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < PIN_LEN; i++) {
            sb.append(i < input.length() ? "●" : "○");
            if (i < PIN_LEN - 1) sb.append(" ");
        }
        dots.setText(sb.toString());
    }

    private void onDigit(String d) {
        if (finished) return;
        if (LockStore.remainingLock(this) > 0) {
            startLockout();
            return;
        }
        if (input.length() >= PIN_LEN) return;
        input.append(d);
        paintDots();
        if (input.length() == PIN_LEN) {
            handler.postDelayed(this::submit, 110);
        }
    }

    private void onDelete() {
        if (input.length() > 0) {
            input.setLength(input.length() - 1);
            paintDots();
        }
    }

    private void submit() {
        String pin = input.toString();
        if (pin.length() != PIN_LEN) return;

        if (mode == Mode.SETUP) {
            firstPin = pin;
            input.setLength(0);
            mode = Mode.CONFIRM;
            error.setText("");
            applyMode();
            return;
        }

        if (mode == Mode.CONFIRM) {
            if (pin.equals(firstPin)) {
                LockStore.setPin(this, pin);
                input.setLength(0);
                firstPin = null;
                if (changePending) {
                    toast(getString(R.string.lock_pin_changed));
                    finish();
                } else {
                    askEnableBiometric();
                }
            } else {
                firstPin = null;
                input.setLength(0);
                mode = Mode.SETUP;
                error.setText(getString(R.string.lock_mismatch));
                applyMode();
            }
            return;
        }

        // UNLOCK
        if (LockStore.checkPin(this, pin)) {
            LockStore.resetFails(this);
            input.setLength(0);
            if (changePending) {
                mode = Mode.SETUP;
                error.setText("");
                applyMode();
            } else {
                unlockSuccess();
            }
        } else {
            long remain = LockStore.registerFailure(this);
            input.setLength(0);
            paintDots();
            if (remain > 0) {
                startLockout();
            } else {
                error.setText(getString(R.string.lock_wrong) + " ("
                        + LockStore.fails(this) + "/5)");
            }
        }
    }

    private void startLockout() {
        if (lockTicker != null) handler.removeCallbacks(lockTicker);
        lockTicker = new Runnable() {
            @Override
            public void run() {
                long remain = LockStore.remainingLock(LockActivity.this);
                if (remain <= 0) {
                    error.setText("");
                    return;
                }
                error.setText(getString(R.string.lock_locked, (remain + 999) / 1000));
                handler.postDelayed(this, 500);
            }
        };
        handler.post(lockTicker);
    }

    private void askEnableBiometric() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            unlockSuccess();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.lock_bio_title))
                .setMessage(getString(R.string.lock_bio_ask))
                .setPositiveButton(getString(R.string.lock_bio_yes), (d, w) -> {
                    LockStore.setBiometricEnabled(this, true);
                    toast(getString(R.string.lock_bio_enabled));
                    unlockSuccess();
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> unlockSuccess())
                .show();
    }

    private void maybeAutoBiometric() {
        if (mode != Mode.UNLOCK || bioPrompted) return;
        if (!LockStore.biometricEnabled(this)) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        if (LockStore.remainingLock(this) > 0) return;
        bioPrompted = true;
        promptBiometric();
    }

    private void promptBiometric() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            toast(getString(R.string.lock_bio_unavailable));
            return;
        }
        try {
            java.util.concurrent.Executor exec = getMainExecutor();
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                    .setTitle(getString(R.string.lock_bio_title))
                    .setSubtitle(getString(R.string.lock_bio_sub))
                    .setNegativeButton(getString(R.string.lock_use_pin), exec, (d, w) -> {
                    })
                    .setConfirmationRequired(false)
                    .build();
            prompt.authenticate(new CancellationSignal(), exec,
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(
                                BiometricPrompt.AuthenticationResult result) {
                            unlockSuccess();
                        }

                        @Override
                        public void onAuthenticationError(int code, CharSequence msg) {
                            // User cancelled or fell back to PIN.
                        }
                    });
        } catch (Exception e) {
            toast(getString(R.string.lock_bio_unavailable));
        }
    }

    private boolean isDeviceSecure() {
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            return km != null && km.isDeviceSecure();
        } catch (Exception e) {
            return false;
        }
    }

    private void promptDeviceCredential() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                java.util.concurrent.Executor exec = getMainExecutor();
                BiometricPrompt.Builder builder = new BiometricPrompt.Builder(this)
                        .setTitle(getString(R.string.lock_device_title))
                        .setSubtitle(getString(R.string.lock_device_sub))
                        .setConfirmationRequired(false);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG
                                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                } else {
                    builder.setDeviceCredentialAllowed(true);
                }
                BiometricPrompt prompt = builder.build();
                prompt.authenticate(new CancellationSignal(), exec,
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(
                                    BiometricPrompt.AuthenticationResult result) {
                                unlockSuccess();
                            }
                        });
                return;
            } catch (Exception ignored) {
                // Fall through to the system keyguard screen.
            }
        }
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km == null) {
                toast(getString(R.string.lock_bio_unavailable));
                return;
            }
            Intent intent = km.createConfirmDeviceCredentialIntent(
                    getString(R.string.lock_device_title),
                    getString(R.string.lock_device_sub));
            if (intent == null) {
                toast(getString(R.string.lock_device_no_lock));
                return;
            }
            startActivityForResult(intent, REQ_DEVICE);
        } catch (Exception e) {
            toast(getString(R.string.lock_bio_unavailable));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DEVICE && resultCode == RESULT_OK) {
            unlockSuccess();
        }
    }

    private void unlockSuccess() {
        if (finished) return;
        finished = true;
        LockStore.resetFails(this);
        Prefs.clearLockAt(this);
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
