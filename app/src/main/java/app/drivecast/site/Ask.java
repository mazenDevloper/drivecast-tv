package app.drivecast.site;

import android.app.Activity;
import android.app.AlertDialog;
import java.util.function.BooleanSupplier;
import org.mozilla.geckoview.*;

/** a page's own questions (a country list, a yes / no), shown to the viewer in his turn only; at any other time they are closed unanswered */
final class Ask implements GeckoSession.PromptDelegate {
    private final Activity a; private final BooleanSupplier his;
    Ask(Activity a, BooleanSupplier his) { this.a = a; this.his = his; }
    private AlertDialog.Builder box(BasePrompt p, String m) { AlertDialog.Builder b = new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert); if (p.title != null && !p.title.isEmpty()) b.setTitle(p.title); if (m != null && !m.isEmpty()) b.setMessage(m); return b; }
    @Override public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession s, AlertPrompt p) {
        if (!his.getAsBoolean()) return GeckoResult.fromValue(p.dismiss()); GeckoResult<PromptResponse> r = new GeckoResult<>(); box(p, p.message).setPositiveButton("تمام", null).setOnDismissListener(d -> r.complete(p.dismiss())).show(); return r;
    }
    @Override public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession s, ButtonPrompt p) {
        if (!his.getAsBoolean()) return GeckoResult.fromValue(p.dismiss()); GeckoResult<PromptResponse> r = new GeckoResult<>(); boolean[] done = { false };
        box(p, p.message).setPositiveButton("نعم", (d, w) -> { done[0] = true; r.complete(p.confirm(ButtonPrompt.Type.POSITIVE)); }).setNegativeButton("لا", (d, w) -> { done[0] = true; r.complete(p.confirm(ButtonPrompt.Type.NEGATIVE)); }).setOnDismissListener(d -> { if (!done[0]) r.complete(p.dismiss()); }).show(); return r;
    }
    @Override public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession s, ChoicePrompt p) {
        if (!his.getAsBoolean() || p.type == ChoicePrompt.Type.MULTIPLE) return GeckoResult.fromValue(p.dismiss()); GeckoResult<PromptResponse> r = new GeckoResult<>(); boolean[] done = { false };
        java.util.List<ChoicePrompt.Choice> l = new java.util.ArrayList<>(); for (ChoicePrompt.Choice c : p.choices) { if (c.items != null) for (ChoicePrompt.Choice x : c.items) l.add(x); else l.add(c); } String[] n = new String[l.size()]; int at = 0; for (int i = 0; i < n.length; i++) { n[i] = l.get(i).label; if (l.get(i).selected) at = i; }
        box(p, null).setSingleChoiceItems(n, at, (d, w) -> { done[0] = true; r.complete(p.confirm(l.get(w))); d.dismiss(); }).setOnDismissListener(d -> { if (!done[0]) r.complete(p.dismiss()); }).show(); return r;
    }
}
