package com.hezric.earshot.gate;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageButton;
import com.hezric.sill.UiGeometry;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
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
 * Opens Earshot's compact settings sheet and reports both windows to the shared UI gate.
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
            Dialog dialog = null;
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
            UiGeometry.Report merged = new UiGeometry.Report();
            merge(merged, mainReport[0]);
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
            checkStepperAlignment(merged, activity.getResources().getDisplayMetrics().density);
            final JSONObject window = new JSONObject();
            runOnMainSync(() -> {
                try {
                    fillWindow(activity, window);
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
            captureCell(activity, dialog);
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

    private void captureCell(Activity activity, Dialog dialog) throws IOException {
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
        Configuration config = activity.getResources().getConfiguration();
        String night = nightMode(config);
        if (!"yes".equals(night) && !"no".equals(night)) {
            throw new IllegalStateException("Unknown night mode before screenshot");
        }
        Rect bounds = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
        String cell = (bounds.width() >= 1500 ? "inner" : "cover")
                + ("yes".equals(night) ? "-dark" : "-light");
        String remote = "/data/local/tmp/earshot-" + cell + ".png";
        UiAutomation automation = getUiAutomation();
        shell(automation, "rm -f " + remote);
        shell(automation, "screencap -p " + remote);
        String size = shell(automation, "wc -c " + remote).trim();
        String[] parts = size.split("\\s+");
        if (parts.length == 0 || Long.parseLong(parts[0]) <= 0L) {
            throw new IllegalStateException("Screencap produced no data for " + cell);
        }
    }

    private static String shell(UiAutomation automation, String command) throws IOException {
        ParcelFileDescriptor descriptor = automation.executeShellCommand(command);
        try (FileInputStream input = new FileInputStream(descriptor.getFileDescriptor())) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[256];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        } finally {
            descriptor.close();
        }
    }

    private static void merge(UiGeometry.Report target, UiGeometry.Report source) {
        target.anchors.addAll(source.anchors);
        target.overlaps.addAll(source.overlaps);
        target.errors.addAll(source.errors);
    }

    private static void checkStepperAlignment(UiGeometry.Report report, float density) {
        String[] labels = {"guard_trigger_label", "guard_target_label"};
        String[] values = {"guard_trigger_value", "guard_target_value"};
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

    private static String string(Resources resources, String packageName, String name) {
        int id = resources.getIdentifier(name, "string", packageName);
        if (id == 0) throw new IllegalArgumentException("missing string resource: " + name);
        return resources.getString(id);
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
            case "guard_mute": return string(resources, packageName, "guard_mute");
            case "guard_limit": return string(resources, packageName, "guard_limit");
            case "guard_trigger_label": return string(resources, packageName, "guard_trigger");
            case "guard_trigger_value": return "100";
            case "guard_target_label": return string(resources, packageName, "guard_target");
            case "guard_target_value": return "20";
            default: return null;
        }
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
