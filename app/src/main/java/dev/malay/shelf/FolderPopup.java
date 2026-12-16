package dev.malay.shelf;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

/** The card that opens when you tap a folder: editable name + the apps inside. */
final class FolderPopup extends FrameLayout {
    static final int COLS = 4;
    private static final int CELL_H_DP = 96;

    private final LauncherActivity host;
    private final LinearLayout card;
    private final EditText title;
    private final ScrollView scroll;
    private final CellLayout grid;
    private final TextView sortBtn;
    private final LinearLayout actions;
    private final TextView takeOutBtn, moveBtn;
    private Item folder;
    private boolean open;

    FolderPopup(final LauncherActivity host) {
        super(host);
        this.host = host;
        setBackgroundColor(Color.argb(110, 0, 0, 0));
        setVisibility(GONE);
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { close(true); }
        });

        card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { /* eat taps on the card */ }
        });
        // Keep initial focus on the card so the name field doesn't pop the keyboard open by itself.
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Th.menuTint(host)); // opaque: it may sit over icons
        bg.setCornerRadius(U.dp(host, 32));
        card.setBackground(bg);
        card.setPadding(U.dp(host, 10), U.dp(host, 14), U.dp(host, 10), U.dp(host, 12));

        int screenW = host.getResources().getDisplayMetrics().widthPixels;
        int cardW = Math.min(screenW - U.dp(host, 32), U.dp(host, 440));
        addView(card, new LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        title = new EditText(host);
        title.setBackground(null);
        title.setTextColor(Th.text(host));
        title.setHintTextColor(Th.textDim(host));
        title.setHint("Folder name");
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        title.setImeOptions(EditorInfo.IME_ACTION_DONE);
        title.setSelectAllOnFocus(true);
        title.setOnEditorActionListener(new android.widget.TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(android.widget.TextView v, int a, android.view.KeyEvent e) {
                commitTitle();
                title.clearFocus();
                hideKeyboard();
                return true;
            }
        });
        // header: centred name, with this folder's sort mode toggle (A-Z / Manual) on the right
        FrameLayout header = new FrameLayout(host);
        title.setPadding(U.dp(host, 72), 0, U.dp(host, 72), 0);
        header.addView(title, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sortBtn = new TextView(host);
        sortBtn.setTextSize(13);
        sortBtn.setGravity(Gravity.CENTER);
        sortBtn.setPadding(U.dp(host, 12), 0, U.dp(host, 12), 0);
        sortBtn.setContentDescription("Folder sort order");
        sortBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { host.toggleFolderSort(folder); }
        });
        LayoutParams slp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(host, 30),
                Gravity.END | Gravity.CENTER_VERTICAL);
        slp.rightMargin = U.dp(host, 4);
        header.addView(sortBtn, slp);
        card.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, U.dp(host, 48)));

        scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        grid = new CellLayout(host, COLS, 1);
        grid.fixedCellHeight = U.dp(host, CELL_H_DP);
        scroll.addView(grid, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // Organize mode only: act on the apps ticked inside this folder.
        actions = new LinearLayout(host);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setVisibility(GONE);
        takeOutBtn = actionButton("Remove from folder", new OnClickListener() {
            @Override public void onClick(View v) { host.drawerTakeOutSelected(); }
        });
        moveBtn = actionButton("Move to\u2026", new OnClickListener() {
            @Override public void onClick(View v) { host.showMoveMenu(v); }
        });
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, U.dp(host, 44), 1f);
        b1.rightMargin = U.dp(host, 6);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, U.dp(host, 44), 1f);
        b2.leftMargin = U.dp(host, 6);
        actions.addView(takeOutBtn, b1);
        actions.addView(moveBtn, b2);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = U.dp(host, 8);
        card.addView(actions, alp);
    }

    private TextView actionButton(String label, OnClickListener l) {
        TextView t = new TextView(host);
        t.setText(label);
        t.setTextColor(Th.text(host));
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Th.withAlpha(Th.accent(host), 70));
        g.setCornerRadius(U.dp(host, 16));
        t.setBackground(g);
        t.setOnClickListener(l);
        return t;
    }

    boolean isOpen() { return open; }

    long folderId() { return folder == null ? 0 : folder.id; }

    /**
     * @param origin the tapped icon in screen coordinates; the card grows out of it and sits next
     *               to it. Null centres the card.
     */
    void open(Item f, Rect origin) {
        folder = f;
        open = true;
        render();
        setVisibility(VISIBLE);
        card.setTranslationY(0);
        card.requestFocus();
        positionCard(origin);
        setAlpha(0f);
        card.setScaleX(0.25f);
        card.setScaleY(0.25f);
        animate().alpha(1f).setDuration(140).start();
        card.animate().scaleX(1f).scaleY(1f).setDuration(230)
                .setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void positionCard(Rect origin) {
        LayoutParams lp = (LayoutParams) card.getLayoutParams();
        android.util.DisplayMetrics dm = host.getResources().getDisplayMetrics();
        int sw = dm.widthPixels, sh = dm.heightPixels, cardW = lp.width;
        int scrollH = scroll.getLayoutParams().height;
        int estH = U.dp(host, 14 + 12 + 48) + scrollH + (host.organizing() ? U.dp(host, 52) : 0);
        if (origin == null) {
            lp.gravity = Gravity.CENTER;
            lp.leftMargin = 0;
            lp.topMargin = 0;
            card.setLayoutParams(lp);
            card.setPivotX(cardW / 2f);
            card.setPivotY(estH / 2f);
            return;
        }
        int edge = U.dp(host, 12), gap = U.dp(host, 8);
        int left = clamp(origin.centerX() - cardW / 2, edge, Math.max(edge, sw - cardW - edge));
        int top = origin.bottom + gap;
        if (top + estH > sh - host.insetBottom - edge) top = origin.top - gap - estH; // no room below
        top = Math.max(top, host.insetTop + edge);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = left;
        lp.topMargin = top;
        card.setLayoutParams(lp);
        card.setPivotX(clamp(origin.centerX() - left, 0, cardW));
        card.setPivotY(clamp(origin.centerY() - top, 0, estH));
    }

    /** Lifts the card just enough that the keyboard (renaming the folder) never covers it. */
    void avoidIme(int imeBottom) {
        if (!open || imeBottom == 0) {
            card.setTranslationY(0);
            return;
        }
        int edge = U.dp(host, 12);
        int overlap = card.getBottom() - (getHeight() - imeBottom - edge);
        int maxLift = card.getTop() - host.insetTop - edge;
        card.setTranslationY(-clamp(overlap, 0, Math.max(0, maxLift)));
    }

    /** Re-read the folder from the model (after a rebind or reorder). */
    void refresh() {
        if (!open) return;
        Item current = host.store.find(folder.id);
        if (current == null) {
            close(false); // folder dissolved
            return;
        }
        folder = current; // undo replaces every Item object: follow the live one
        render();
    }

    private void render() {
        if (!title.hasFocus()) title.setText(folder.title);
        boolean az = folder.sort == 1;
        sortBtn.setText(az ? "A\u2013Z" : "Manual");
        sortBtn.setTextColor(Th.text(host));
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(az ? Th.withAlpha(Th.accent(host), 130) : Th.fill(host));
        sb.setCornerRadius(U.dp(host, 15));
        sortBtn.setBackground(sb);
        ArrayList<Item> ch = host.store.children(folder.id);
        int rows = Math.max(1, (ch.size() + COLS - 1) / COLS);
        grid.rows = rows;
        grid.removeAllViews();
        boolean organizing = host.organizing();
        for (int i = 0; i < ch.size(); i++) {
            IconView v = host.makeView(ch.get(i), true);
            if (v == null) continue;
            v.setOnSurface();
            if (organizing) v.setChecked(host.isTicked(ch.get(i).key()));
            grid.addView(v, new CellLayout.LP(i % COLS, i / COLS));
        }
        actions.setVisibility(organizing ? VISIBLE : GONE);
        float a = host.tickedCount() > 0 ? 1f : 0.4f;
        takeOutBtn.setAlpha(a);
        moveBtn.setAlpha(a);
        int maxH = (int) (host.getResources().getDisplayMetrics().heightPixels * 0.5f);
        int h = Math.min(rows * U.dp(host, CELL_H_DP), maxH);
        ViewGroup.LayoutParams lp = scroll.getLayoutParams();
        lp.height = h;
        scroll.setLayoutParams(lp);
        grid.requestLayout();
    }

    /** @param animate false when we are closing because a drag left the card */
    void close(boolean animate) {
        if (!open) return;
        open = false;
        commitTitle();
        hideKeyboard();
        title.clearFocus();
        if (animate) {
            animate().alpha(0f).setDuration(130).withEndAction(new Runnable() {
                @Override public void run() { if (!open) setVisibility(GONE); }
            }).start();
        } else {
            animate().cancel();
            setVisibility(GONE);
        }
    }

    private void commitTitle() {
        if (folder == null) return;
        String t = title.getText().toString().trim();
        if (t.isEmpty()) t = "Folder";
        if (!t.equals(folder.title)) {
            folder.title = t;
            host.store.save();
            host.rebind();
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    /** Is a raw screen point inside the card? */
    boolean contains(float rawX, float rawY) {
        int[] l = new int[2];
        card.getLocationOnScreen(l);
        return rawX >= l[0] && rawX <= l[0] + card.getWidth() && rawY >= l[1] && rawY <= l[1] + card.getHeight();
    }

    /** Slot index (in folder order) under a raw screen point, for drag-reordering. */
    int indexAt(float rawX, float rawY) {
        int[] l = new int[2];
        grid.getLocationOnScreen(l);
        int[] c = grid.cellAt(rawX - l[0], rawY - l[1]);
        int idx = c[1] * COLS + c[0];
        return Math.min(idx, Math.max(0, host.store.children(folder.id).size() - 1));
    }
}
