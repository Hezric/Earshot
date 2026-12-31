package com.hezric.earshot.gate;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.Switch;
import android.widget.TextView;
import com.hezric.sill.UiGeometry;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Drives Earshot's main screen and Sound guard subpage for the shared UI gate.
 * The release APK stays unchanged; this instrumentation lives only in the test APK.
 */
public final class EarshotGateInstrumentation extends Instrumentation {
    private Bundle arguments;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        this.arguments = arguments;
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        JSONObject output = new JSONObject();
        try {
            String payload = arguments == null ? null : arguments.getString("scenario_b64");
            if (payload == null || payload.isEmpty()) {
                throw new IllegalArgumentException("missing scenario_b64 instrumentation argument");
            }
            String screenshotPath = arguments.getString("screenshot_path");
            JSONObject scenario = new JSONObject(new String(
                    Base64.decode(payload, Base64.DEFAULT), StandardCharsets.UTF_8));
            String packageName = scenario.getString("target_package");
            String activityName = scenario.getString("activity");
            List<String[]> pairs = readPairs(scenario);
            Intent intent = new Intent();
            intent.setClassName(packageName, activityName);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            final Activity activity = startActivitySync(intent);
            waitForLayout(activity);
            final Resources resources = activity.getResources();
            List<UiGeometry.Anchor> anchors = readAnchors(scenario, resources, packageName);
            boolean soundGuardScene = hasAnchor(scenario, "guard_mute");
            UiGeometry.Report merged;
            JSONObject window = new JSONObject();
            if (soundGuardScene) {
                merged = inspectSoundGuard(activity, resources, packageName, anchors, pairs,
                        window, screenshotPath);
            } else {
                Dialog dialog = null;
                View mainRoot = activity.getWindow().getDecorView();
                Set<String> mainIds = new HashSet<>();
                for (UiGeometry.Anchor anchor : anchors) {
                    if (findById(mainRoot, resources, packageName, anchor.id) != null) {
                        mainIds.add(anchor.id);
                    }
                }
                List<UiGeometry.Anchor> remaining = new ArrayList<>();
                for (UiGeometry.Anchor anchor : anchors) {
                    if (!mainIds.contains(anchor.id)) remaining.add(anchor);
                }
                View dialogRoot = null;
                Set<String> dialogIds = new HashSet<>();
                List<UiGeometry.Anchor> missing = new ArrayList<>();
                if (!remaining.isEmpty()) {
                    dialog = openSettings(activity);
                    dialogRoot = dialog.getWindow().getDecorView();
                    for (UiGeometry.Anchor anchor : remaining) {
                        if (findById(dialogRoot, resources, packageName, anchor.id) != null) {
                            dialogIds.add(anchor.id);
                        } else {
                            missing.add(anchor);
                        }
                    }
                }
                List<UiGeometry.Anchor> mainAnchors = new ArrayList<>();
                Set<String> missingIds = new HashSet<>();
                for (UiGeometry.Anchor anchor : missing) missingIds.add(anchor.id);
                for (UiGeometry.Anchor anchor : anchors) {
                    if (mainIds.contains(anchor.id) || missingIds.contains(anchor.id)) {
                        mainAnchors.add(anchor);
                    }
                }
                List<UiGeometry.Anchor> dialogAnchors = new ArrayList<>();
                for (UiGeometry.Anchor anchor : anchors) {
                    if (dialogIds.contains(anchor.id)) dialogAnchors.add(anchor);
                }
                List<String[]> mainPairs = new ArrayList<>();
                List<String[]> dialogPairs = new ArrayList<>();
                for (String[] pair : pairs) {
                    if (dialogIds.contains(pair[0]) && dialogIds.contains(pair[1])) {
                        dialogPairs.add(pair);
                    } else {
                        mainPairs.add(pair);
                    }
                }
                final List<UiGeometry.Anchor> inspectMain = mainAnchors;
                final List<String[]> inspectMainPairs = mainPairs;
                final UiGeometry.Report[] mainReport = new UiGeometry.Report[1];
                runOnMainSync(() -> mainReport[0] = UiGeometry.inspect(activity, inspectMain,
                        inspectMainPairs));
                merged = mainReport[0];
                if (dialog != null) {
                    final Dialog opened = dialog;
                    final List<UiGeometry.Anchor> inspectDialog = dialogAnchors;
                    final List<String[]> inspectDialogPairs = dialogPairs;
                    final UiGeometry.Report[] dialogReport = new UiGeometry.Report[1];
                    runOnMainSync(() -> dialogReport[0] = UiGeometry.inspect(
                            new WindowHost(activity, opened.getWindow()), inspectDialog,
                            inspectDialogPairs));
                    merge(merged, dialogReport[0]);
                }
                checkSettingsHeading(activity, dialog, resources, packageName, merged);
                if (dialog != null) {
                    checkCloseButton(merged, dialog, resources, packageName,
                            string(resources, packageName, "close"),
                            activity.getResources().getDisplayMetrics().density, "Settings sheet");
                }
                JSONObject shield = checkMainShield(activity, resources, packageName, dialog, merged);
                final JSONObject windowResult = window;
                final Activity windowActivity = activity;
                runOnMainSync(() -> {
                    try {
                        fillWindow(windowActivity, windowResult);
                    } catch (JSONException error) {
                        throw new IllegalStateException(error);
                    }
                });
                output.put("ok", merged.ok());
                output.put("scenario", scenario.optString("name", ""));
                output.put("target_package", packageName);
                output.put("activity", activityName);
                output.put("window", window);
                output.put("anchors", anchorsJson(merged));
                output.put("overlaps", overlapsJson(merged));
                output.put("errors", strings(merged.errors));
                output.put("shield", shield);
                captureCell(activity, dialog, screenshotPath);
                result.putString("ui_gate_result", output.toString());
                finish(merged.ok() ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
                return;
            }
            checkStepperAlignment(merged, activity.getResources().getDisplayMetrics().density);
            output.put("ok", merged.ok());
            output.put("scenario", scenario.optString("name", ""));
            output.put("target_package", packageName);
            output.put("activity", activityName);
            output.put("window", window);
            output.put("anchors", anchorsJson(merged));
            output.put("overlaps", overlapsJson(merged));
            output.put("errors", strings(merged.errors));
            result.putString("ui_gate_result", output.toString());
            finish(merged.ok() ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
            return;
        } catch (Throwable error) {
            try {
                output.put("ok", false);
                JSONArray errors = new JSONArray();
                errors.put(error.getClass().getSimpleName() + ": " + String.valueOf(error.getMessage()));
                output.put("errors", errors);
                result.putString("ui_gate_result", output.toString());
            } catch (Throwable ignored) {
                result.putString("ui_gate_result",
                        "{\"ok\":false,\"errors\":[\"instrumentation serialization failed\"]}");
            }
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private UiGeometry.Report inspectSoundGuard(final Activity main, Resources resources,
            String packageName, List<UiGeometry.Anchor> anchors, List<String[]> pairs,
            JSONObject window, String screenshotPath) throws Exception {
        Dialog[] dialogHolder = new Dialog[1];
        View entry = guardEntry(main, resources, packageName, dialogHolder);
        Dialog guard = openGuardSheet(main, entry);
        final UiGeometry.Report[] report = new UiGeometry.Report[1];
        runOnMainSync(() -> report[0] = UiGeometry.inspect(
                new WindowHost(main, guard.getWindow()), anchors, pairs));
        UiGeometry.Report merged = report[0];
        final JSONObject windowResult = window;
        runOnMainSync(() -> {
            try {
                fillWindow(main, windowResult);
            } catch (JSONException error) {
                throw new IllegalStateException(error);
            }
        });
        float density = main.getResources().getDisplayMetrics().density;
        checkSheetLayout(merged, main, guard, density);
        checkSheetChrome(merged, guard, resources, packageName, density);
        checkNoExplanations(merged, guard, resources, packageName);
        checkDefaultControls(merged, guard, resources, packageName);
        captureCell(main, guard, screenshotPath);
        checkSummarySync(merged, main, resources, packageName, dialogHolder, guard);
        return merged;
    }

    private void checkSheetLayout(UiGeometry.Report report, Activity main, Dialog guard,
            float density) {
        final int[] metrics = new int[10];
        final boolean[] flags = new boolean[2];
        final String[] failure = new String[1];
        runOnMainSync(() -> {
            try {
                View root = guard.getWindow().getDecorView();
                View content = root.findViewById(android.R.id.content);
                if (!(content instanceof ViewGroup) || ((ViewGroup) content).getChildCount() != 1) {
                    failure[0] = "unexpected sheet window content";
                    return;
                }
                View backdrop = ((ViewGroup) content).getChildAt(0);
                if (!(backdrop instanceof ViewGroup) || ((ViewGroup) backdrop).getChildCount() < 1) {
                    failure[0] = "missing sheet backdrop";
                    return;
                }
                View sheet = ((ViewGroup) backdrop).getChildAt(0);
                metrics[0] = backdrop.getWidth();
                metrics[1] = backdrop.getHeight();
                metrics[2] = sheet.getLeft();
                metrics[3] = sheet.getRight();
                metrics[4] = sheet.getTop();
                metrics[5] = sheet.getBottom();
                flags[0] = backdrop.hasOnClickListeners();
                if (sheet.getBackground() instanceof GradientDrawable) {
                    float[] radii = ((GradientDrawable) sheet.getBackground()).getCornerRadii();
                    if (radii != null && radii.length == 8) {
                        flags[1] = radii[0] > 0 && radii[2] > 0
                                && radii[4] == 0 && radii[6] == 0;
                    }
                }
                Object screen = field(main, "screen");
                View stage = (View) field(screen, "stage");
                int[] stageLocation = new int[2];
                stage.getLocationOnScreen(stageLocation);
                metrics[7] = stageLocation[0] + stage.getWidth();
                int[] sheetLocation = new int[2];
                sheet.getLocationOnScreen(sheetLocation);
                metrics[8] = sheetLocation[0];
            } catch (ReflectiveOperationException error) {
                failure[0] = "cannot inspect sheet layout: " + error;
            }
        });
        if (failure[0] != null) {
            report.errors.add(failure[0]);
            return;
        }
        int parentWidth = metrics[0], parentHeight = metrics[1];
        int left = metrics[2], right = metrics[3], top = metrics[4], bottom = metrics[5];
        int tolerance = Math.max(1, Math.round(density));
        boolean wide = parentWidth >= Math.round(600f * density);
        if (Math.abs(bottom - parentHeight) > tolerance) {
            report.errors.add("Sound guard sheet is not anchored to the bottom: bottom=" + bottom
                    + " parent=" + parentHeight);
        }
        if (top <= 0) {
            report.errors.add("Sound guard sheet fills the full height instead of rising from the bottom");
        }
        if (wide) {
            if (left < parentWidth / 2 - tolerance) {
                report.errors.add("Sound guard sheet starts left of the right pane: left=" + left
                        + " pane=" + (parentWidth / 2));
            }
            if (Math.abs(right - parentWidth) > tolerance) {
                report.errors.add("Sound guard sheet is not anchored to the trailing edge: right="
                        + right + " parent=" + parentWidth);
            }
            if (right - left > parentWidth / 2 + tolerance) {
                report.errors.add("Sound guard sheet is wider than the right pane");
            }
            if (metrics[7] > metrics[8] + tolerance) {
                report.errors.add("Sound guard sheet covers the left stage: stageRight="
                        + metrics[7] + " sheetLeft=" + metrics[8]);
            }
        } else if (left > tolerance || Math.abs(right - parentWidth) > tolerance) {
            report.errors.add("compact Sound guard sheet does not span the screen width: left="
                    + left + " right=" + right + " parent=" + parentWidth);
        }
        if (!flags[0]) report.errors.add("sheet backdrop has no click-to-dismiss listener");
        if (!flags[1]) {
            report.errors.add("sheet must have rounded top corners and square bottom corners");
        }
    }

    private void checkSheetChrome(UiGeometry.Report report, Dialog guard, Resources resources,
            String packageName, float density) {
        final String title = string(resources, packageName, "guard_title");
        final boolean[] titleFound = new boolean[1];
        runOnMainSync(() -> titleFound[0] = countText(guard.getWindow().getDecorView(), title) == 1);
        if (!titleFound[0]) report.errors.add("Sound guard sheet title missing or repeated");
        checkCloseButton(report, guard, resources, packageName,
                string(resources, packageName, "close"), density, "Sound guard sheet");
    }

    private static final class CloseMetrics {
        int width, height, left, top, right, bottom;
        boolean centerOpaque;
        boolean[] cardinal = new boolean[4];

        int boxWidth() {
            return right >= left ? right - left + 1 : 0;
        }

        int boxHeight() {
            return bottom >= top ? bottom - top + 1 : 0;
        }
    }

    private static CloseMetrics measureClose(ImageButton button, float density) {
        CloseMetrics result = new CloseMetrics();
        result.width = button.getWidth();
        result.height = button.getHeight();
        if (result.width <= 0 || result.height <= 0) return result;
        result.left = result.width;
        result.top = result.height;
        result.right = -1;
        result.bottom = -1;
        Bitmap bitmap = Bitmap.createBitmap(result.width, result.height, Bitmap.Config.ARGB_8888);
        button.draw(new Canvas(bitmap));
        for (int y = 0; y < result.height; y++) {
            for (int x = 0; x < result.width; x++) {
                if (Color.alpha(bitmap.getPixel(x, y)) != 0) {
                    result.left = Math.min(result.left, x);
                    result.top = Math.min(result.top, y);
                    result.right = Math.max(result.right, x);
                    result.bottom = Math.max(result.bottom, y);
                }
            }
        }
        int cx = result.width / 2, cy = result.height / 2;
        result.centerOpaque = Color.alpha(bitmap.getPixel(cx, cy)) != 0;
        int offset = Math.round(14f * density);
        int[][] points = {{cx - offset, cy}, {cx + offset, cy},
                {cx, cy - offset}, {cx, cy + offset}};
        for (int index = 0; index < points.length; index++) {
            int x = Math.max(0, Math.min(result.width - 1, points[index][0]));
            int y = Math.max(0, Math.min(result.height - 1, points[index][1]));
            result.cardinal[index] = Color.alpha(bitmap.getPixel(x, y)) != 0;
        }
        bitmap.recycle();
        return result;
    }

    private void checkCloseButton(UiGeometry.Report report, Dialog dialog, Resources resources,
            String packageName, String label, float density, String owner) {
        final ImageButton[] buttonRef = new ImageButton[1];
        final String[] description = new String[1];
        final CloseMetrics[] restRef = new CloseMetrics[1];
        final String[] structureError = new String[1];
        runOnMainSync(() -> {
            View root = dialog.getWindow().getDecorView();
            ImageButton button = findImageButtonByDescription(root, label);
            if (button == null) return;
            buttonRef[0] = button;
            description[0] = String.valueOf(button.getContentDescription());
            button.setPressed(false);
            button.jumpDrawablesToCurrentState();
            restRef[0] = measureClose(button, density);
            Drawable background = button.getBackground();
            if (!(background instanceof InsetDrawable)) {
                structureError[0] = "close background is not an inset drawable";
                return;
            }
            Drawable wrapped = ((InsetDrawable) background).getDrawable();
            if (!(wrapped instanceof RippleDrawable)) {
                structureError[0] = "close inset does not wrap a ripple drawable";
                return;
            }
            RippleDrawable ripple = (RippleDrawable) wrapped;
            Rect insetBounds = wrapped.getBounds();
            int expectedRipple = Math.round(32f * density);
            int expectedInset = Math.round(8f * density);
            boolean boundsOk = Math.abs(insetBounds.left - expectedInset) <= 1
                    && Math.abs(insetBounds.top - expectedInset) <= 1
                    && Math.abs(insetBounds.width() - expectedRipple) <= 1
                    && Math.abs(insetBounds.height() - expectedRipple) <= 1;
            if (!boundsOk) {
                structureError[0] = "close ripple bounds are " + insetBounds
                        + ", expected 8dp inset 32dp target";
                return;
            }
            if (ripple.getEffectColor() == null) {
                structureError[0] = "close ripple has no press color";
                return;
            }
            boolean ovalMask = false;
            for (int index = 0; index < ripple.getNumberOfLayers(); index++) {
                Drawable layer = ripple.getDrawable(index);
                if (layer instanceof GradientDrawable) {
                    GradientDrawable shape = (GradientDrawable) layer;
                    Rect bounds = layer.getBounds();
                    if (shape.getShape() == GradientDrawable.OVAL && shape.getColor() != null
                            && Math.abs(bounds.width() - expectedRipple) <= 1
                            && Math.abs(bounds.height() - expectedRipple) <= 1) {
                        ovalMask = true;
                        break;
                    }
                }
            }
            if (!ovalMask) {
                structureError[0] = "close ripple does not retain a 32dp oval mask";
            }
        });
        if (buttonRef[0] == null) {
            report.errors.add(owner + " close button missing");
            return;
        }
        CloseMetrics rest = restRef[0];
        float target = 48f * density;
        if (rest.width < target || rest.height < target) {
            report.errors.add(owner + " close touch target is " + rest.width + "x" + rest.height
                    + " px, expected at least 48dp");
        }
        if (!label.equals(description[0])) {
            report.errors.add(owner + " close content description does not match close label");
        }
        if (structureError[0] != null) {
            report.errors.add(owner + " " + structureError[0]);
        }
        float glyphLimit = 24f * density;
        if (!rest.centerOpaque || rest.boxWidth() <= 0 || rest.boxHeight() <= 0
                || rest.boxWidth() > glyphLimit || rest.boxHeight() > glyphLimit) {
            report.errors.add(owner + " close resting state is not just the centered glyph: "
                    + rest.boxWidth() + "x" + rest.boxHeight() + " px");
        }
        if (Math.abs(rest.left + rest.right + 1 - rest.width) > Math.round(3f * density)
                || Math.abs(rest.top + rest.bottom + 1 - rest.height)
                > Math.round(3f * density)) {
            report.errors.add(owner + " close glyph is not centered");
        }
        for (int index = 0; index < rest.cardinal.length; index++) {
            if (rest.cardinal[index]) {
                report.errors.add(owner + " close has a persistent resting circle");
                break;
            }
        }
    }

    private JSONObject checkMainShield(Activity main, Resources resources, String packageName,
            Dialog existing, UiGeometry.Report report) throws Exception {
        JSONObject evidence = new JSONObject();
        final View[] art = new View[1];
        runOnMainSync(() -> {
            try {
                Object candidate = field(main, "art");
                if (candidate instanceof View) art[0] = (View) candidate;
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("cannot read DeviceArt", error);
            }
        });
        if (art[0] == null) {
            report.errors.add("main badge DeviceArt view missing");
            return evidence;
        }
        readShieldState(art[0], evidence, "default");
        if (!evidence.optBoolean("default_active", false)) {
            report.errors.add("shield is not active with default two guards");
        }
        if (Math.abs(evidence.optDouble("default_level", 0) - 1d) > 0.001d) {
            report.errors.add("shield default render level is not fully active");
        }
        if (art[0].getWidth() <= 0 || art[0].getHeight() <= 0) {
            report.errors.add("main badge art has no laid-out size");
        }
        evidence.put("art_width", art[0].getWidth());
        evidence.put("art_height", art[0].getHeight());
        Dialog[] dialogHolder = {existing};
        checkSummaryText(report, main, dialogHolder, resources, packageName, 2);
        View entry = guardEntry(main, resources, packageName, dialogHolder);
        Dialog guard = openGuardSheet(main, entry);
        Switch[] controls = switches(guard, resources, packageName);
        if (!controls[0].isChecked() || !controls[1].isChecked() || controls[2].isChecked()) {
            report.errors.add("shield check did not start from default guard controls");
        }
        clickSwitch(controls[0]);
        clickSwitch(controls[1]);
        readShieldState(art[0], evidence, "off");
        checkSummaryText(report, main, dialogHolder, resources, packageName, 0);
        if (evidence.optBoolean("off_active", true)) {
            report.errors.add("shield stays active after all guards are off");
        }
        if (Math.abs(evidence.optDouble("off_level", 1) - 0d) > 0.001d) {
            report.errors.add("shield did not retract after all guards are off");
        }
        clickSwitch(controls[0]);
        clickSwitch(controls[1]);
        readShieldState(art[0], evidence, "restored");
        checkSummaryText(report, main, dialogHolder, resources, packageName, 2);
        if (!evidence.optBoolean("restored_active", false)) {
            report.errors.add("shield did not return after guards were restored");
        }
        if (Math.abs(evidence.optDouble("restored_level", 0) - 1d) > 0.001d) {
            report.errors.add("shield restored render level is not fully active");
        }
        runOnMainSync(guard::cancel);
        waitForDismiss(guard);
        readShieldState(art[0], evidence, "dismissed");
        if (!evidence.optBoolean("dismissed_active", false)) {
            report.errors.add("shield did not remain active after closing guard sheet");
        }
        return evidence;
    }

    private Switch[] switches(Dialog guard, Resources resources, String packageName) {
        final Switch[][] found = new Switch[1][];
        runOnMainSync(() -> {
            View root = guard.getWindow().getDecorView();
            Switch[] controls = new Switch[3];
            String[] ids = {"guard_mute", "guard_limit", "guard_cap"};
            for (int index = 0; index < ids.length; index++) {
                View view = findById(root, resources, packageName, ids[index]);
                if (!(view instanceof Switch)) {
                    throw new IllegalStateException("missing guard switch " + ids[index]);
                }
                controls[index] = (Switch) view;
            }
            found[0] = controls;
        });
        return found[0];
    }

    private void clickSwitch(Switch control) {
        runOnMainSync(control::performClick);
        waitForIdleSync();
        SystemClock.sleep(120L);
        waitForIdleSync();
    }

    private void readShieldState(View art, JSONObject target, String prefix) throws Exception {
        final boolean[] active = new boolean[1];
        final float[] level = new float[1];
        runOnMainSync(() -> {
            try {
                active[0] = (Boolean) field(art, "shieldOn");
                level[0] = (Float) field(art, "shieldT");
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("cannot read shield state", error);
            }
        });
        target.put(prefix + "_active", active[0]);
        target.put(prefix + "_level", Double.parseDouble(Float.toString(level[0])));
    }

    private void checkNoExplanations(UiGeometry.Report report, Dialog guard,
            Resources resources, String packageName) {
        for (String name : new String[]{"guard_mute_detail", "guard_limit_detail", "guard_cap_detail"}) {
            if (resources.getIdentifier(name, "string", packageName) != 0) {
                report.errors.add("unexpected explanation string packaged: " + name);
            }
        }
        final String[] failure = new String[1];
        runOnMainSync(() -> {
            View root = guard.getWindow().getDecorView();
            for (String id : new String[]{"guard_mute", "guard_limit", "guard_cap"}) {
                View control = findById(root, resources, packageName, id);
                if (!(control instanceof Switch)) {
                    failure[0] = "missing switch " + id;
                    return;
                }
                if (!(control.getParent() instanceof ViewGroup)
                        || ((ViewGroup) control.getParent()).getChildCount() != 1) {
                    failure[0] = "switch row has an explanation or extra child: " + id;
                    return;
                }
                if (((TextView) control).getMaxLines() != 1) {
                    failure[0] = "switch label is not single-line: " + id;
                    return;
                }
            }
        });
        if (failure[0] != null) report.errors.add(failure[0]);
    }

    private void checkDefaultControls(UiGeometry.Report report, Dialog guard,
            Resources resources, String packageName) {
        final Switch[] switches = new Switch[3];
        runOnMainSync(() -> {
            View root = guard.getWindow().getDecorView();
            View mute = findById(root, resources, packageName, "guard_mute");
            View limit = findById(root, resources, packageName, "guard_limit");
            View cap = findById(root, resources, packageName, "guard_cap");
            if (!(mute instanceof Switch) || !(limit instanceof Switch) || !(cap instanceof Switch)) {
                throw new IllegalStateException("Sound guard switches missing");
            }
            switches[0] = (Switch) mute;
            switches[1] = (Switch) limit;
            switches[2] = (Switch) cap;
        });
        if (!switches[0].isChecked() || !switches[1].isChecked() || switches[2].isChecked()) {
            report.errors.add("unexpected default sound guard switch state");
        }
        checkStepperState(report, guard, resources, packageName, "guard_trigger_label", true);
        checkStepperState(report, guard, resources, packageName, "guard_target_label", true);
        checkStepperState(report, guard, resources, packageName, "guard_cap_label", false);

        runOnMainSync(switches[1]::performClick);
        waitForIdleSync();
        SystemClock.sleep(220L);
        checkStepperState(report, guard, resources, packageName, "guard_trigger_label", false);
        checkStepperState(report, guard, resources, packageName, "guard_target_label", false);
        runOnMainSync(switches[1]::performClick);
        waitForIdleSync();
        SystemClock.sleep(220L);
        checkStepperState(report, guard, resources, packageName, "guard_trigger_label", true);
        checkStepperState(report, guard, resources, packageName, "guard_target_label", true);
        runOnMainSync(switches[2]::performClick);
        waitForIdleSync();
        SystemClock.sleep(220L);
        checkStepperState(report, guard, resources, packageName, "guard_cap_label", true);
        runOnMainSync(switches[2]::performClick);
        waitForIdleSync();
        SystemClock.sleep(220L);
        checkStepperState(report, guard, resources, packageName, "guard_cap_label", false);
    }

    private void checkStepperState(UiGeometry.Report report, Dialog guard,
            Resources resources, String packageName, String labelId, boolean enabled) {
        final boolean[] state = new boolean[2];
        final float[] alpha = new float[1];
        final String[] failure = new String[1];
        runOnMainSync(() -> {
            View root = guard.getWindow().getDecorView();
            View label = findById(root, resources, packageName, labelId);
            if (!(label instanceof TextView) || !(label.getParent() instanceof View)) {
                failure[0] = "missing stepper label " + labelId;
                return;
            }
            state[0] = label.isEnabled();
            alpha[0] = ((View) label.getParent()).getAlpha();
        });
        if (failure[0] != null) {
            report.errors.add(failure[0]);
            return;
        }
        if (state[0] != enabled) {
            report.errors.add(labelId + " enabled state is " + state[0] + ", expected " + enabled);
        }
        float expectedAlpha = enabled ? 1f : 0.42f;
        if (Math.abs(alpha[0] - expectedAlpha) > 0.03f) {
            report.errors.add(labelId + " row alpha is " + alpha[0] + ", expected " + expectedAlpha);
        }
    }

    private void checkSummarySync(UiGeometry.Report report, Activity main, Resources resources,
            String packageName, Dialog[] dialogHolder, Dialog guard) {
        final Switch[] capRef = new Switch[1];
        runOnMainSync(() -> {
            View root = guard.getWindow().getDecorView();
            View cap = findById(root, resources, packageName, "guard_cap");
            if (!(cap instanceof Switch)) {
                throw new IllegalStateException("Sound guard cap switch missing before summary check");
            }
            capRef[0] = (Switch) cap;
        });
        runOnMainSync(capRef[0]::performClick);
        waitForIdleSync();
        checkSummaryText(report, main, dialogHolder, resources, packageName, 3);

        runOnMainSync(guard::cancel);
        waitForDismiss(guard);
        checkSummaryText(report, main, dialogHolder, resources, packageName, 3);

        View entry = guardEntry(main, resources, packageName, dialogHolder);
        Dialog second = openGuardSheet(main, entry);
        final Switch[] secondCap = new Switch[1];
        runOnMainSync(() -> {
            View root = second.getWindow().getDecorView();
            View cap = findById(root, resources, packageName, "guard_cap");
            if (!(cap instanceof Switch)) {
                throw new IllegalStateException("Sound guard controls missing on reopen");
            }
            secondCap[0] = (Switch) cap;
        });
        if (!secondCap[0].isChecked()) {
            report.errors.add("sound guard cap switch did not persist after reopening");
        }
        runOnMainSync(secondCap[0]::performClick);
        waitForIdleSync();
        checkSummaryText(report, main, dialogHolder, resources, packageName, 2);
        final String close = string(resources, packageName, "close");
        final ImageButton[] closeButton = new ImageButton[1];
        runOnMainSync(() -> {
            closeButton[0] = findImageButtonByDescription(second.getWindow().getDecorView(), close);
            if (closeButton[0] == null) {
                throw new IllegalStateException("Sound guard close button missing on reopen");
            }
            closeButton[0].performClick();
        });
        waitForDismiss(second);
        checkSummaryText(report, main, dialogHolder, resources, packageName, 2);
    }

    private void checkSummaryText(UiGeometry.Report report, Activity main, Dialog[] dialogHolder,
            Resources resources, String packageName, int active) {
        View summary = summaryView(main, resources, packageName, dialogHolder);
        if (!(summary instanceof TextView)) {
            report.errors.add("missing main Sound guard summary");
            return;
        }
        String expected = active == 0 ? string(resources, packageName, "guard_summary_off")
                : string(resources, packageName, "guard_summary_on", active);
        CharSequence actual = ((TextView) summary).getText();
        if (!expected.contentEquals(actual)) {
            report.errors.add("Sound guard summary is " + actual + ", expected " + expected);
        }
    }

    private View summaryView(Activity main, Resources resources, String packageName,
            Dialog[] dialogHolder) {
        View summary = findInActivity(main, resources, packageName, "guard_summary");
        if (summary != null) return summary;
        Dialog dialog = dialogHolder[0];
        if (dialog == null || !dialog.isShowing()) {
            dialog = openSettings(main);
            dialogHolder[0] = dialog;
        }
        return findInWindow(dialog.getWindow().getDecorView(), resources, packageName, "guard_summary");
    }

    private View guardEntry(Activity main, Resources resources, String packageName,
            Dialog[] dialogHolder) {
        View entry = findInActivity(main, resources, packageName, "guard_entry");
        if (entry != null) return entry;
        Dialog dialog = dialogHolder[0];
        if (dialog == null || !dialog.isShowing()) {
            dialog = openSettings(main);
            dialogHolder[0] = dialog;
        }
        entry = findInWindow(dialog.getWindow().getDecorView(), resources, packageName, "guard_entry");
        if (entry == null) throw new IllegalStateException("Sound guard entry not found");
        return entry;
    }

    private View findInActivity(Activity activity, Resources resources, String packageName, String id) {
        final View[] result = new View[1];
        runOnMainSync(() -> {
            View found = findById(activity.getWindow().getDecorView(), resources, packageName, id);
            result[0] = found != null && found.isShown() ? found : null;
        });
        return result[0];
    }

    private View findInWindow(final View window, Resources resources, String packageName, String id) {
        final View[] result = new View[1];
        runOnMainSync(() -> result[0] = findById(window, resources, packageName, id));
        return result[0];
    }

    private Dialog openGuardSheet(Activity main, final View entry) {
        runOnMainSync(entry::performClick);
        long deadline = SystemClock.uptimeMillis() + 10000L;
        while (SystemClock.uptimeMillis() < deadline) {
            waitForIdleSync();
            final Dialog[] opened = new Dialog[1];
            runOnMainSync(() -> {
                try {
                    Object candidate = field(main, "guardPanel");
                    if (candidate instanceof Dialog) {
                        Dialog dialog = (Dialog) candidate;
                        if (dialog.isShowing()) {
                            View decor = dialog.getWindow().getDecorView();
                            if (decor.isAttachedToWindow() && decor.getWidth() > 0
                                    && decor.getHeight() > 0 && decor.hasWindowFocus()) {
                                opened[0] = dialog;
                            }
                        }
                    }
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Cannot read Earshot guard sheet", error);
                }
            });
            if (opened[0] != null) {
                waitForIdleSync();
                return opened[0];
            }
            SystemClock.sleep(100L);
        }
        throw new IllegalStateException("Sound guard sheet did not open");
    }

    private void waitForDismiss(final Dialog dialog) {
        long deadline = SystemClock.uptimeMillis() + 10000L;
        while (SystemClock.uptimeMillis() < deadline) {
            waitForIdleSync();
            final boolean[] showing = new boolean[1];
            runOnMainSync(() -> showing[0] = dialog.isShowing());
            if (!showing[0]) return;
            SystemClock.sleep(100L);
        }
        throw new IllegalStateException("Sound guard sheet did not dismiss");
    }

    private void checkSettingsHeading(Activity activity, Dialog dialog, Resources resources,
            String packageName, UiGeometry.Report report) {
        final String label = string(resources, packageName, "section_settings");
        final int[] mainCount = new int[1];
        final int[] dialogCount = new int[1];
        runOnMainSync(() -> {
            mainCount[0] = countText(activity.getWindow().getDecorView(), label);
            if (dialog != null) {
                dialogCount[0] = countText(dialog.getWindow().getDecorView(), label);
            }
        });
        if (dialog == null) {
            if (mainCount[0] != 0) {
                report.errors.add("wide settings pane unexpectedly shows a standalone Settings heading");
            }
        } else if (mainCount[0] != 0 || dialogCount[0] != 1) {
            report.errors.add("compact settings sheet has " + dialogCount[0]
                    + " Settings headings, expected only the sheet title");
        }
    }

    private static int countText(View view, String expected) {
        int count = 0;
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null && expected.contentEquals(text)) count++;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                count += countText(group.getChildAt(index), expected);
            }
        }
        return count;
    }

    private void captureCell(Activity activity, Dialog dialog, String screenshotPath)
            throws Exception {
        waitForIdleSync();
        final boolean[] focused = new boolean[1];
        runOnMainSync(() -> {
            if (dialog != null) {
                View decor = dialog.getWindow().getDecorView();
                focused[0] = dialog.isShowing() && decor.isAttachedToWindow()
                        && decor.getWidth() > 0 && decor.hasWindowFocus();
            } else {
                View decor = activity.getWindow().getDecorView();
                focused[0] = !activity.isFinishing() && !activity.isDestroyed()
                        && decor.isAttachedToWindow() && decor.getWidth() > 0
                        && activity.hasWindowFocus();
            }
        });
        if (!focused[0]) {
            throw new IllegalStateException("Target window lost focus before screenshot");
        }
        if (screenshotPath == null || screenshotPath.isEmpty()) return;
        if (!screenshotPath.matches("/data/local/tmp/[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("invalid screenshot path");
        }
        SystemClock.sleep(500L);
        ParcelFileDescriptor descriptor = getUiAutomation()
                .executeShellCommand("screencap -p " + screenshotPath);
        try (ParcelFileDescriptor.AutoCloseInputStream input =
                     new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            while (input.read() != -1) {
                // Wait until screencap exits and closes the pipe.
            }
        }
    }

    private static void merge(UiGeometry.Report target, UiGeometry.Report source) {
        target.anchors.addAll(source.anchors);
        target.overlaps.addAll(source.overlaps);
        target.errors.addAll(source.errors);
    }

    private static void checkStepperAlignment(UiGeometry.Report report, float density) {
        String[] labels = {"guard_trigger_label", "guard_target_label", "guard_cap_label"};
        String[] values = {"guard_trigger_value", "guard_target_value", "guard_cap_value"};
        float tolerance = 2f * density;
        for (int index = 0; index < labels.length; index++) {
            UiGeometry.AnchorReport label = findAnchor(report, labels[index]);
            UiGeometry.AnchorReport value = findAnchor(report, values[index]);
            if (label == null || value == null || !label.found || !value.found
                    || label.visibleRect == null || value.visibleRect == null) {
                report.errors.add("missing stepper geometry: " + labels[index]);
                continue;
            }
            if (label.lines != 1 || value.lines != 1) {
                report.errors.add(labels[index] + "/" + values[index]
                        + " must stay single-line");
            }
            float labelCenter = (label.visibleRect.top + label.visibleRect.bottom) / 2f;
            float valueCenter = (value.visibleRect.top + value.visibleRect.bottom) / 2f;
            if (Math.abs(labelCenter - valueCenter) > tolerance) {
                report.errors.add(labels[index] + "/" + values[index]
                        + " must share one vertically centered row");
            }
        }
    }

    private static UiGeometry.AnchorReport findAnchor(UiGeometry.Report report, String id) {
        for (UiGeometry.AnchorReport anchor : report.anchors) {
            if (anchor.id.equals(id)) return anchor;
        }
        return null;
    }

    private static View findById(View root, Resources resources, String packageName, String id) {
        int resourceId = resources.getIdentifier(id, "id", packageName);
        return resourceId == 0 ? null : root.findViewById(resourceId);
    }

    private static ImageButton findImageButton(View view) {
        if (view instanceof ImageButton && view.isShown()) return (ImageButton) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                ImageButton found = findImageButton(group.getChildAt(index));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ImageButton findImageButtonByDescription(View view, String description) {
        if (view instanceof ImageButton && view.isShown()
                && description.contentEquals(view.getContentDescription())) {
            return (ImageButton) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                ImageButton found = findImageButtonByDescription(group.getChildAt(index), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private Dialog openSettings(Activity activity) {
        final ImageButton gear = findImageButton(activity.getWindow().getDecorView());
        if (gear == null) {
            throw new IllegalStateException("Settings button not found");
        }
        runOnMainSync(gear::performClick);
        long deadline = SystemClock.uptimeMillis() + 10000L;
        while (SystemClock.uptimeMillis() < deadline) {
            waitForIdleSync();
            final Dialog[] opened = new Dialog[1];
            runOnMainSync(() -> {
                try {
                    Object screen = field(activity, "screen");
                    Object candidate = field(screen, "dialog");
                    if (candidate instanceof Dialog) {
                        Dialog dialog = (Dialog) candidate;
                        if (dialog.isShowing()) {
                            View decor = dialog.getWindow().getDecorView();
                            if (decor.isAttachedToWindow() && decor.getWidth() > 0
                                    && decor.getHeight() > 0 && decor.hasWindowFocus()) {
                                opened[0] = dialog;
                            }
                        }
                    }
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException("Cannot read Earshot settings sheet", error);
                }
            });
            if (opened[0] != null) return opened[0];
            SystemClock.sleep(100L);
        }
        throw new IllegalStateException("Settings sheet did not open");
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        Field item = target.getClass().getDeclaredField(name);
        item.setAccessible(true);
        return item.get(target);
    }

    private static void waitForLayout(Instrumentation instrumentation, Activity activity) {
        long deadline = SystemClock.uptimeMillis() + 10000L;
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            final boolean[] ready = new boolean[1];
            instrumentation.runOnMainSync(() -> {
                View decor = activity.getWindow().getDecorView();
                ready[0] = !activity.isFinishing() && !activity.isDestroyed()
                        && decor.isAttachedToWindow() && decor.isLaidOut()
                        && decor.getWidth() > 0 && decor.getHeight() > 0
                        && activity.hasWindowFocus();
            });
            if (ready[0]) {
                instrumentation.waitForIdleSync();
                return;
            }
            SystemClock.sleep(100L);
        }
        throw new IllegalStateException("Target activity did not gain window focus");
    }

    private void waitForLayout(Activity activity) {
        waitForLayout(this, activity);
    }

    private static void fillWindow(Activity activity, JSONObject window) throws JSONException {
        Configuration config = activity.getResources().getConfiguration();
        WindowManager manager = activity.getWindowManager();
        Rect current = manager.getCurrentWindowMetrics().getBounds();
        Rect maximum = manager.getMaximumWindowMetrics().getBounds();
        View decor = activity.getWindow().getDecorView();
        window.put("screen_width_dp", config.screenWidthDp);
        window.put("screen_height_dp", config.screenHeightDp);
        window.put("density_dpi", config.densityDpi);
        window.put("night_mode", nightMode(config));
        window.put("window_width_px", current.width());
        window.put("window_height_px", current.height());
        window.put("display_width_px", maximum.width());
        window.put("display_height_px", maximum.height());
        window.put("root_width_px", decor.getWidth());
        window.put("root_height_px", decor.getHeight());
    }

    private static String nightMode(Configuration config) {
        int mode = config.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (mode == Configuration.UI_MODE_NIGHT_YES) return "yes";
        if (mode == Configuration.UI_MODE_NIGHT_NO) return "no";
        return "unknown";
    }

    private static String string(Resources resources, String packageName, String name,
            Object... formatArgs) {
        int id = resources.getIdentifier(name, "string", packageName);
        if (id == 0) throw new IllegalArgumentException("missing string resource: " + name);
        return formatArgs.length == 0 ? resources.getString(id)
                : resources.getString(id, formatArgs);
    }

    private static String expectedText(String anchor, Resources resources, String packageName) {
        switch (anchor) {
            case "app_title": return string(resources, packageName, "app");
            case "status_title": return string(resources, packageName, "waiting");
            case "status_hint": return string(resources, packageName, "hint");
            case "device_heading": return string(resources, packageName, "icons");
            case "device_tile_auto": return string(resources, packageName, "standard");
            case "device_tile_earbuds": return string(resources, packageName, "buds");
            case "guard_title": return string(resources, packageName, "guard_title");
            case "guard_summary": return string(resources, packageName, "guard_summary_on", 2);
            case "backup_title": return string(resources, packageName, "backup_title");
            case "guard_mute": return string(resources, packageName, "guard_mute");
            case "guard_limit": return string(resources, packageName, "guard_limit");
            case "guard_trigger_label": return string(resources, packageName, "guard_trigger");
            case "guard_trigger_value": return "60";
            case "guard_target_label": return string(resources, packageName, "guard_target");
            case "guard_target_value": return "20";
            case "guard_cap": return string(resources, packageName, "guard_cap");
            case "guard_cap_label": return string(resources, packageName, "guard_cap_limit");
            case "guard_cap_value": return "60";
            default: return null;
        }
    }

    private static boolean hasAnchor(JSONObject scenario, String id) throws JSONException {
        JSONArray array = scenario.getJSONArray("anchors");
        for (int index = 0; index < array.length(); index++) {
            if (id.equals(array.getJSONObject(index).getString("id"))) return true;
        }
        return false;
    }

    private static List<UiGeometry.Anchor> readAnchors(JSONObject scenario, Resources resources,
                                                       String packageName) throws JSONException {
        List<UiGeometry.Anchor> anchors = new ArrayList<>();
        JSONArray array = scenario.getJSONArray("anchors");
        for (int index = 0; index < array.length(); index++) {
            JSONObject item = array.getJSONObject(index);
            String id = item.getString("id");
            String text = item.has("text") && !item.isNull("text")
                    ? item.getString("text") : expectedText(id, resources, packageName);
            anchors.add(new UiGeometry.Anchor(id, item.getString("kind"), text,
                    item.optInt("max_lines", -1), item.optBoolean("allow_ellipsis", false)));
        }
        return anchors;
    }

    private static List<String[]> readPairs(JSONObject scenario) throws JSONException {
        List<String[]> pairs = new ArrayList<>();
        JSONArray array = scenario.optJSONArray("non_overlapping");
        if (array == null) return pairs;
        for (int index = 0; index < array.length(); index++) {
            JSONArray pair = array.getJSONArray(index);
            pairs.add(new String[] {pair.getString(0), pair.getString(1)});
        }
        return pairs;
    }

    private static JSONArray anchorsJson(UiGeometry.Report report) throws JSONException {
        JSONArray array = new JSONArray();
        for (UiGeometry.AnchorReport anchor : report.anchors) {
            JSONObject item = new JSONObject();
            item.put("id", anchor.id);
            item.put("kind", anchor.kind);
            item.put("found", anchor.found);
            item.put("matches", anchor.matches);
            item.put("attached", anchor.attached);
            item.put("shown", anchor.shown);
            item.put("alpha", anchor.alpha);
            item.put("ancestor_alpha", anchor.ancestorAlpha);
            item.put("width_px", anchor.width);
            item.put("height_px", anchor.height);
            item.put("content_width_px", anchor.contentWidth);
            item.put("content_height_px", anchor.contentHeight);
            item.put("text", anchor.text == null ? JSONObject.NULL : anchor.text);
            item.put("is_text_view", anchor.isTextView);
            item.put("has_layout", anchor.hasLayout);
            item.put("lines", anchor.lines);
            item.put("max_lines", anchor.maxLines);
            item.put("ellipsis", anchor.ellipsis);
            item.put("line_right", anchor.lineRight);
            item.put("line_bottom", anchor.lineBottom);
            item.put("layout_width_px", anchor.layoutWidth);
            item.put("layout_height_px", anchor.layoutHeight);
            putRect(item, "screen_rect", anchor.screenRect);
            putRect(item, "visible_rect", anchor.visibleRect);
            putRect(item, "full_rect", anchor.fullRect);
            putRect(item, "safe_rect", anchor.safeRect);
            item.put("errors", strings(anchor.errors));
            array.put(item);
        }
        return array;
    }

    private static JSONArray overlapsJson(UiGeometry.Report report) throws JSONException {
        JSONArray array = new JSONArray();
        for (UiGeometry.OverlapReport overlap : report.overlaps) {
            JSONObject item = new JSONObject();
            item.put("first", overlap.first);
            item.put("second", overlap.second);
            item.put("ancestor_containment", overlap.ancestorContainment);
            item.put("overlap", overlap.overlap);
            putRect(item, "first_rect", overlap.firstRect);
            putRect(item, "second_rect", overlap.secondRect);
            item.put("errors", strings(overlap.errors));
            array.put(item);
        }
        return array;
    }

    private static void putRect(JSONObject target, String key, Rect rect) throws JSONException {
        if (rect == null) {
            target.put(key, JSONObject.NULL);
            return;
        }
        JSONArray values = new JSONArray();
        values.put(rect.left);
        values.put(rect.top);
        values.put(rect.right);
        values.put(rect.bottom);
        target.put(key, values);
    }

    private static JSONArray strings(List<String> values) {
        JSONArray array = new JSONArray();
        for (String value : values) array.put(value);
        return array;
    }

    private static final class WindowHost extends Activity {
        private final Window hostWindow;
        private final Resources hostResources;
        private final String hostPackage;

        WindowHost(Activity source, Window window) {
            super();
            hostWindow = window;
            hostResources = source.getResources();
            hostPackage = source.getPackageName();
        }

        @Override public Window getWindow() {
            return hostWindow;
        }

        @Override public Resources getResources() {
            return hostResources;
        }

        @Override public String getPackageName() {
            return hostPackage;
        }
    }
}
