package mu.alma.gtasa.port;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import mu.alma.gtasa.port.ui.ActionRow;
import mu.alma.gtasa.port.ui.Icons;

/** Debug-only entry point that adds the self-test row to the Community page. */
public final class SelfTestEntry {
    private SelfTestEntry() {
    }

    public static void addRowIfAvailable(Activity activity, LinearLayout content) {
        if (!(activity instanceof GateActivity) || content == null)
            return;
        ActionRow row = new ActionRow(activity, Icons.Icon.CHECK, "Run self-test",
                "Debug build: open screens, take screenshots, save a ZIP");
        row.setTag("self_test_entry");
        row.setOnClickListener(v -> LauncherSelfTest.start((GateActivity) activity));
        content.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
